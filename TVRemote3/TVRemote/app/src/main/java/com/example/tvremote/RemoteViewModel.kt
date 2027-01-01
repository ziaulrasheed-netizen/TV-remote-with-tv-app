package com.example.tvremote

import android.app.Application
import android.content.Context
import android.net.wifi.WifiManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.tvremote.data.AppSettings
import com.example.tvremote.data.SavedTv
import com.example.tvremote.data.ThemeMode
import com.example.tvremote.net.ActiveConnection
import com.example.tvremote.net.ClientIdentity
import com.example.tvremote.net.IdentityStore
import com.example.tvremote.net.PairingException
import com.example.tvremote.net.TvDiscovery
import com.example.tvremote.net.TvPairing
import com.example.tvremote.net.TvProtocol
import com.example.tvremote.net.TvRemoteClient
import com.example.tvremote.voice.VoiceAction
import com.example.tvremote.voice.VoiceCommands
import com.example.tvremote.voice.VoiceInput
import com.example.tvremote.voice.VoiceState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A TV in the device list. Saved TVs are paired; discovered TVs are on this network right now. */
data class DeviceUi(val name: String, val host: String, val paired: Boolean, val discovered: Boolean)

data class UiSettings(val haptics: Boolean, val sounds: Boolean, val theme: ThemeMode)

data class RemoteUiState(
    val devices: List<DeviceUi> = emptyList(),
    val scanning: Boolean = false,
    val connectingHost: String? = null,
    val connectedHost: String? = null,
    val connectedName: String? = null,
    val pinRequested: Boolean = false,
    val voice: VoiceState = VoiceState.Hidden,
    val message: String? = null,
    val settings: UiSettings = UiSettings(haptics = true, sounds = false, theme = ThemeMode.SYSTEM)
)

/**
 * Holds app state. Network control is limited to TVs in the device list, and a TV
 * is only used after it has been paired through its own on-screen code.
 */
class RemoteViewModel(application: Application) : AndroidViewModel(application) {
    private val identityStore = IdentityStore(application)
    private val settings = AppSettings(application)
    private val discovery = TvDiscovery(application)
    private val voiceInput = VoiceInput(application)

    private var cachedIdentity: ClientIdentity? = null
    private val discovered = linkedMapOf<String, String>() // host -> TV name, from NSD
    private var discoveryJob: Job? = null
    // The connection lives in ActiveConnection so the floating remote (a separate service) can use it too.
    private var client: TvRemoteClient?
        get() = ActiveConnection.client
        set(value) {
            ActiveConnection.client = value
        }

    /** The TV we are connected to (or retrying), so a dropped link can be restored automatically. */
    private var lastHost: String? = null
    private var reconnectJob: Job? = null

    /** Keeps Wi‑Fi awake while connected, so Android is less likely to pause the TV link. */
    private val wifiLock: WifiManager.WifiLock? by lazy {
        (getApplication<Application>().getSystemService(Context.WIFI_SERVICE) as? WifiManager)
            ?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "tvremote:connection")
            ?.apply { setReferenceCounted(false) }
    }

    private fun holdWifi() {
        wifiLock?.let { if (!it.isHeld) it.acquire() }
    }

    private fun releaseWifi() {
        wifiLock?.let { if (it.isHeld) it.release() }
    }
    private var connectionId = 0
    private var pinInput: CompletableDeferred<String>? = null
    private var pinCancelled = false

    private val _state = MutableStateFlow(RemoteUiState(settings = readSettings()))
    val state: StateFlow<RemoteUiState> = _state.asStateFlow()

    private fun readSettings() = UiSettings(settings.haptics(), settings.sounds(), settings.theme())

    // ---------- Discovery and the device list ----------

    fun startDiscovery() {
        if (discoveryJob == null) rescan()
    }

    /** Looks for TVs on the Wi-Fi network for a fixed time. Saved TVs are listed either way. */
    fun rescan() {
        discoveryJob?.cancel()
        discovered.clear()
        updateDevices(scanning = true)
        discoveryJob = viewModelScope.launch {
            launch {
                discovery.discover().collect { device ->
                    discovered[device.host] = device.name
                    updateDevices()
                }
            }
            delay(SCAN_SECONDS * 1000)
            updateDevices(scanning = false)
        }
    }

    private fun updateDevices(scanning: Boolean? = null) {
        val saved = settings.savedTvs()
        val hosts = (saved.map { it.host } + discovered.keys).distinct()
        val devices = hosts.map { host ->
            val savedTv = saved.firstOrNull { it.host == host }
            DeviceUi(
                name = discovered[host] ?: savedTv?.name ?: host,
                host = host,
                paired = savedTv != null,
                discovered = host in discovered
            )
        }.sortedWith(compareByDescending<DeviceUi> { it.discovered }.thenBy { it.name })
        _state.value = _state.value.copy(devices = devices, scanning = scanning ?: _state.value.scanning)
    }

    // ---------- Pairing and connecting ----------

    /** Tapping a TV pairs with it if it is new, or reconnects if it is saved. */
    fun onDeviceTapped(device: DeviceUi) {
        if (_state.value.connectingHost != null) return
        viewModelScope.launch {
            if (device.paired) connectTo(device.host, device.name) else pairAndConnect(device)
        }
    }

    private suspend fun pairAndConnect(device: DeviceUi) {
        setConnecting(device.host)
        pinCancelled = false
        try {
            TvPairing.pair(device.host, identity(), "TVRemote") {
                val pin = CompletableDeferred<String>()
                pinInput = pin
                _state.value = _state.value.copy(pinRequested = true)
                try {
                    pin.await()
                } finally {
                    _state.value = _state.value.copy(pinRequested = false)
                }
            }
            settings.saveTv(SavedTv(device.name, device.host))
            updateDevices()
            connectTo(device.host, device.name)
        } catch (e: PairingException) {
            fail(if (pinCancelled) "Pairing cancelled." else (e.message ?: "Pairing failed."))
        } catch (e: Exception) {
            fail(unreachableMessage(device.name))
        } finally {
            pinInput = null
        }
    }

    fun submitPin(pin: String) {
        pinInput?.complete(pin)
    }

    fun cancelPin() {
        pinCancelled = true
        pinInput?.complete("")
    }

    private suspend fun connectTo(host: String, name: String) {
        setConnecting(host)
        client?.close()
        client = null
        val id = ++connectionId
        val c = TvRemoteClient(host, identity(), viewModelScope) {
            viewModelScope.launch {
                if (id == connectionId) onConnectionLost(name)
            }
        }
        try {
            c.connect()
            client = c
            lastHost = host
            holdWifi()
            _state.value = _state.value.copy(
                connectingHost = null,
                connectedHost = host,
                connectedName = name,
                message = null
            )
        } catch (e: Exception) {
            c.close()
            fail(unreachableMessage(name))
        }
    }

    private fun unreachableMessage(name: String) =
        "Could not reach $name. Check that the TV is on and that this phone is on the same Wi‑Fi network."

    fun disconnect() {
        connectionId++
        reconnectJob?.cancel()
        lastHost = null
        releaseWifi()
        client?.close()
        client = null
        _state.value = _state.value.copy(
            connectedHost = null,
            connectedName = null,
            message = "Disconnected."
        )
    }

    /** Retries the same TV a few times before asking the user to pick it again. */
    private fun onConnectionLost(name: String) {
        client?.close()
        client = null
        val host = lastHost
        _state.value = _state.value.copy(connectedHost = null, connectedName = null)
        if (host == null) {
            _state.value = _state.value.copy(message = "Lost connection to $name. Choose it in the device list to reconnect.")
            return
        }
        reconnectJob?.cancel()
        reconnectJob = viewModelScope.launch {
            _state.value = _state.value.copy(message = "Connection to $name dropped. Reconnecting…")
            for (waitMs in RECONNECT_DELAYS_MS) {
                delay(waitMs)
                if (lastHost != host) return@launch
                connectTo(host, name)
                if (_state.value.connectedHost == host) {
                    _state.value = _state.value.copy(message = "Reconnected to $name.")
                    return@launch
                }
            }
            lastHost = null
            releaseWifi()
            _state.value = _state.value.copy(
                message = "Lost connection to $name. Choose it in the device list to reconnect."
            )
        }
    }

    /** Removes a saved TV from this phone. The TV keeps this phone in its own list until removed there. */
    fun forget(device: DeviceUi) {
        if (_state.value.connectedHost == device.host) disconnect()
        settings.forgetTv(device.host)
        updateDevices()
        showMessage("Forgot ${device.name}. To remove this phone from the TV too, use the TV's own settings.")
    }

    private fun setConnecting(host: String?) {
        _state.value = _state.value.copy(connectingHost = host)
    }

    private fun fail(message: String) {
        _state.value = _state.value.copy(connectingHost = null, message = message)
    }

    // ---------- Remote control ----------

    fun sendKey(code: Int) {
        val c = client
        if (c == null) {
            showMessage("Connect to a TV first.")
            return
        }
        viewModelScope.launch {
            try {
                c.sendKey(code)
            } catch (e: Exception) {
                onConnectionLost(_state.value.connectedName ?: "the TV")
            }
        }
    }

    /** Opens an app on the TV. Nothing is checked on the TV first, so the message says so. */
    fun launchApp(link: String, label: String) {
        val c = client
        if (c == null) {
            showMessage("Connect to a TV first.")
            return
        }
        viewModelScope.launch {
            try {
                c.launchApp(link)
                showMessage("Opening $label. If it isn't installed on the TV, nothing will open.")
            } catch (e: Exception) {
                onConnectionLost(_state.value.connectedName ?: "the TV")
            }
        }
    }

    // ---------- Voice ----------

    /** Starts listening. The UI asks for microphone permission before calling this. */
    fun startVoice() {
        if (client == null) {
            setVoice(VoiceState.Problem("Connect to a TV before using voice control.", null))
            return
        }
        if (!voiceInput.isAvailable()) {
            setVoice(VoiceState.Problem("Voice recognition isn't available on this phone.", null))
            return
        }
        setVoice(VoiceState.Listening)
        voiceInput.start(object : VoiceInput.Listener {
            override fun onListening() = setVoice(VoiceState.Listening)
            override fun onProcessing() = setVoice(VoiceState.Processing)
            override fun onHeard(text: String) = handleHeard(text)
            override fun onFailed(message: String) = setVoice(VoiceState.Problem(message, null))
        })
    }

    private fun handleHeard(text: String) {
        val action = VoiceCommands.parse(text)
        setVoice(
            if (action == null) {
                VoiceState.Problem(
                    "I can't do that yet. Try “pause”, “volume up”, “open YouTube”, or “search for documentaries”.",
                    text
                )
            } else {
                VoiceState.Confirm(text, action)
            }
        )
    }

    /** Runs the command the user confirmed. */
    fun confirmVoice() {
        val confirm = _state.value.voice as? VoiceState.Confirm ?: return
        when (val action = confirm.action) {
            is VoiceAction.Key -> {
                sendKey(action.code)
                setVoice(VoiceState.Done("Sent ${action.label}."))
            }
            is VoiceAction.Launch -> {
                launchApp(action.link, action.label)
                setVoice(VoiceState.Done("Opening ${action.label}."))
            }
            is VoiceAction.Search -> {
                sendKey(TvProtocol.KEY_SEARCH)
                setVoice(
                    VoiceState.Done(
                        "Opened search on your TV. This connection can't type text, so say or type " +
                            "“${action.query}” on the TV."
                    )
                )
            }
        }
    }

    fun cancelVoice() {
        voiceInput.cancel()
        setVoice(VoiceState.Hidden)
    }

    fun voicePermissionDenied() {
        setVoice(
            VoiceState.Problem(
                "Microphone permission is needed for voice control. You can allow it in Android settings.",
                null
            )
        )
    }

    private fun setVoice(voice: VoiceState) {
        _state.value = _state.value.copy(voice = voice)
    }

    // ---------- Settings and messages ----------

    fun setHaptics(on: Boolean) {
        settings.setHaptics(on)
        updateSettings { it.copy(haptics = on) }
    }

    fun setSounds(on: Boolean) {
        settings.setSounds(on)
        updateSettings { it.copy(sounds = on) }
    }

    fun setTheme(mode: ThemeMode) {
        settings.setTheme(mode)
        updateSettings { it.copy(theme = mode) }
    }

    private fun updateSettings(change: (UiSettings) -> UiSettings) {
        _state.value = _state.value.copy(settings = change(_state.value.settings))
    }

    fun clearMessage() {
        _state.value = _state.value.copy(message = null)
    }

    private fun showMessage(text: String) {
        _state.value = _state.value.copy(message = text)
    }

    // ---------- Identity and lifecycle ----------

    /** Loads or creates the phone's TLS identity off the main thread, since RSA key generation is slow. */
    private suspend fun identity(): ClientIdentity {
        cachedIdentity?.let { return it }
        val loaded = withContext(Dispatchers.IO) {
            identityStore.load() ?: ClientIdentity.generate().also { identityStore.save(it) }
        }
        cachedIdentity = loaded
        return loaded
    }

    override fun onCleared() {
        discoveryJob?.cancel()
        reconnectJob?.cancel()
        releaseWifi()
        client?.close()
        voiceInput.release()
        super.onCleared()
    }

    companion object {
        private const val SCAN_SECONDS = 10L
        private val RECONNECT_DELAYS_MS = listOf(2_000L, 5_000L, 10_000L)
    }
}
