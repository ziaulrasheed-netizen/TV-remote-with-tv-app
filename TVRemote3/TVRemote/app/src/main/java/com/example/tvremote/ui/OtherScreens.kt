package com.example.tvremote.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tvremote.RemoteUiState
import com.example.tvremote.data.AppSettings
import com.example.tvremote.net.ActiveCompanion
import com.example.tvremote.net.CompanionClient
import com.example.tvremote.net.TvApp
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.example.tvremote.data.CustomApp
import com.example.tvremote.data.ThemeMode
import com.example.tvremote.net.AppLinks

/** Page title and a paragraph of explanation, shared by the three tabs. */
@Composable
private fun PageHeader(title: String, body: String) {
    val p = LocalPalette.current
    Text(title, color = p.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(6.dp))
    Text(body, color = p.muted, fontSize = 14.sp)
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(3.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(p.card)
            .padding(16.dp)
    ) {
        content()
    }
}

/**
 * Apps tab. The power bar sits at the top, then the built-in shortcuts and any apps the user added.
 * This connection can open apps by link, but it can't list the apps installed on the TV.
 */
@Composable
fun AppsScreen(
    connected: Boolean,
    deviceName: String,
    tvHost: String?,
    onLaunch: (String, String) -> Unit,
    onPower: () -> Unit,
    onMute: () -> Unit
) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val settings = remember { AppSettings(context) }
    var custom by remember { mutableStateOf(settings.customApps()) }
    var adding by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var website by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    var companionClient by remember { mutableStateOf(ActiveCompanion.client?.takeIf { it.isOpen }) }
    var tvApps by remember { mutableStateOf<List<TvApp>>(emptyList()) }
    var askCompanionCode by remember { mutableStateOf(false) }
    var companionMessage by remember { mutableStateOf<String?>(null) }

    if (askCompanionCode && tvHost != null) {
        CompanionCodeDialog(
            onCancel = { askCompanionCode = false },
            onConnect = { code ->
                askCompanionCode = false
                scope.launch {
                    val client = CompanionClient(tvHost)
                    runCatching {
                        client.connect(code)
                        client
                    }.onSuccess { connected ->
                        ActiveCompanion.client?.close()
                        ActiveCompanion.client = connected
                        companionClient = connected
                        companionMessage = null
                        tvApps = runCatching { connected.listApps() }.getOrDefault(emptyList())
                    }.onFailure {
                        client.close()
                        companionMessage = "Couldn't connect to TV Companion. ${it.message ?: ""}".trim()
                    }
                }
            }
        )
    }

    Column(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (connected) {
            ConnectedTopBar(deviceName, onPower = onPower, onMute = onMute)
        } else {
            Text("Connect to a TV on the Remote tab to use the power button and open apps.", color = p.muted, fontSize = 14.sp)
        }
        PageHeader(
            "Apps",
            "Open apps on your TV. This remote can't list the apps installed on your TV, so each shortcut " +
                "only works if that app is installed and supported on your TV. Nothing is confirmed in advance."
        )
        AppCard("YouTube", "Opens the YouTube app", connected) { onLaunch(AppLinks.YOUTUBE, "YouTube") }
        AppCard("Netflix", "Opens the Netflix app", connected) { onLaunch(AppLinks.NETFLIX, "Netflix") }
        AppCard("Prime Video", "Opens the Prime Video app", connected) { onLaunch(AppLinks.PRIME_VIDEO, "Prime Video") }

        Card {
            Text("Open a website on TV", color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = website,
                onValueChange = { website = it.trim() },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Website address, e.g. https://example.com") }
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onLaunch(website, "website") },
                enabled = connected && website.startsWith("https://"),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Open on TV") }
            Text(
                "Opens the link on the TV. Whether it opens in the TV's browser depends on the TV.",
                color = p.muted,
                fontSize = 12.sp
            )
        }

        // Every app installed on the TV, through the TV Companion app
        Text("All TV apps", color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Card {
            val companion = companionClient
            if (companion == null) {
                Text(
                    "Install TV Companion on your TV, then connect here to see every app installed on it.",
                    color = p.muted,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { askCompanionCode = true },
                    enabled = connected && tvHost != null,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Connect TV Companion") }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Connected", color = p.online, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        companion.close()
                        ActiveCompanion.client = null
                        companionClient = null
                        tvApps = emptyList()
                    }) { Text("Disconnect") }
                }
                OutlinedButton(onClick = {
                    scope.launch {
                        runCatching { companion.listApps() }
                            .onSuccess { tvApps = it; companionMessage = null }
                            .onFailure { companionMessage = "Couldn't load apps: ${it.message}" }
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Refresh app list") }
                if (tvApps.isEmpty()) {
                    Text("No apps listed yet. Tap Refresh app list.", color = p.muted, fontSize = 14.sp)
                }
                tvApps.forEach { app ->
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(app.label, color = p.ink, fontSize = 16.sp, maxLines = 1)
                            Text(app.packageName, color = p.muted, fontSize = 12.sp, maxLines = 1)
                        }
                        Button(onClick = {
                            scope.launch {
                                runCatching { companion.launch(app.packageName) }
                                    .onSuccess { companionMessage = "Opening ${app.label} on the TV." }
                                    .onFailure { companionMessage = it.message ?: "Could not open ${app.label}." }
                            }
                        }) { Text("Open") }
                    }
                }
            }
            companionMessage?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = p.muted, fontSize = 13.sp)
            }
        }

        Text("Your apps", color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        if (custom.isEmpty()) {
            Text("No apps added yet. Add any app that opens from a link on your TV.", color = p.muted, fontSize = 14.sp)
        }
        custom.forEach { app ->
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(app.name, color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(app.link, color = p.muted, fontSize = 12.sp, maxLines = 1)
                    }
                    TextButton(onClick = {
                        settings.removeCustomApp(app)
                        custom = settings.customApps()
                    }) { Text("Remove") }
                    Button(onClick = { onLaunch(app.link, app.name) }, enabled = connected) { Text("Open on TV") }
                }
            }
        }
        OutlinedButton(onClick = { error = null; adding = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Add an app")
        }
        error?.let { Text(it, color = p.power, fontSize = 14.sp) }
    }

    if (adding) {
        AddAppDialog(
            onAdd = { name, link ->
                val app = CustomApp(name = name.trim(), link = link.trim())
                when {
                    !app.link.contains(":") -> error = "Enter a link such as vnd.youtube:// or https://…"
                    !settings.addCustomApp(app) -> error = "That app is already added, or you've reached 20 apps."
                    else -> {
                        custom = settings.customApps()
                        error = null
                        adding = false
                    }
                }
            },
            onCancel = { adding = false }
        )
    }
}

@Composable
private fun AppCard(name: String, subtitle: String, enabled: Boolean, onOpen: () -> Unit) {
    val p = LocalPalette.current
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = p.muted, fontSize = 13.sp)
            }
            Button(onClick = onOpen, enabled = enabled) { Text("Open on TV") }
        }
    }
}

/** Asks for the 6-digit code shown on the TV running TV Companion. */
@Composable
private fun CompanionCodeDialog(onConnect: (String) -> Unit, onCancel: () -> Unit) {
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Enter the code on your TV") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("The TV Companion app shows a 6-digit code on the TV screen.")
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.filter { c -> c.isDigit() }.take(6) },
                    singleLine = true,
                    label = { Text("6-digit code") }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConnect(code) }, enabled = code.length == 6) { Text("Connect") }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    )
}

/**
 * Cast tab. The remote does not cast or stream video. It only opens Android's cast settings.
 */
@Composable
fun CastScreen() {
    val p = LocalPalette.current
    val context = LocalContext.current
    var unavailable by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PageHeader(
            "Cast",
            "This remote doesn't cast or stream videos. Casting works from phone apps that show a Cast button, " +
                "and only when your TV supports Google Cast and both devices are on the same Wi‑Fi network."
        )
        Card {
            Text("Cast from your phone", color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                "Open an app that has a Cast button, tap it, and choose your TV. Support depends on the app and your TV.",
                color = p.muted,
                fontSize = 14.sp
            )
        }
        Button(onClick = {
            try {
                context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS))
                unavailable = false
            } catch (e: ActivityNotFoundException) {
                unavailable = true
            }
        }) {
            Text("Open Android cast settings")
        }
        if (unavailable) {
            Text("Cast settings aren't available on this phone.", color = p.power, fontSize = 14.sp)
        }
    }
}

/** Settings tab: feedback, theme, saved TVs, and the microphone privacy note. */
@Composable
fun SettingsScreen(
    state: RemoteUiState,
    onHaptics: (Boolean) -> Unit,
    onSounds: (Boolean) -> Unit,
    onTheme: (ThemeMode) -> Unit,
    onForget: (com.example.tvremote.DeviceUi) -> Unit
) {
    val p = LocalPalette.current
    val saved = state.devices.filter { it.paired }

    Column(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PageHeader("Settings", "Adjust how the remote feels and looks, and manage saved TVs.")

        Card {
            SwitchRow("Haptic feedback", "A short vibration when you press a key", state.settings.haptics, onHaptics)
            Spacer(Modifier.height(12.dp))
            SwitchRow("Button sounds", "A short click when you press a key", state.settings.sounds, onSounds)
        }

        Card {
            Text("Theme", color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.values().forEach { mode ->
                    val label = when (mode) {
                        ThemeMode.SYSTEM -> "System"
                        ThemeMode.LIGHT -> "Light"
                        ThemeMode.DARK -> "Dark"
                    }
                    if (state.settings.theme == mode) {
                        Button(onClick = { onTheme(mode) }, modifier = Modifier.weight(1f)) { Text(label) }
                    } else {
                        OutlinedButton(onClick = { onTheme(mode) }, modifier = Modifier.weight(1f)) { Text(label) }
                    }
                }
            }
        }

        Card {
            Text("Saved TVs", color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            if (saved.isEmpty()) {
                Text("No saved TVs yet. Pair a TV on the Remote tab.", color = p.muted, fontSize = 14.sp)
            }
            saved.forEach { device ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(device.name, color = p.ink, fontSize = 15.sp)
                        Text(device.host, color = p.muted, fontSize = 12.sp)
                    }
                    TextButton(onClick = { onForget(device) }) { Text("Forget") }
                }
            }
        }

        Card {
            val context = LocalContext.current
            Text("Floating remote", color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                "A small remote that floats over other apps. Drag its title bar to move it. " +
                    "It needs the 'Display over other apps' permission and a connected TV.",
                color = p.muted,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = {
                if (!Settings.canDrawOverlays(context)) {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.parse("package:${context.packageName}")
                        )
                    )
                } else {
                    context.startForegroundService(
                        Intent(context, com.example.tvremote.overlay.FloatingRemoteService::class.java)
                    )
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Show floating remote") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = {
                context.startService(
                    Intent(context, com.example.tvremote.overlay.FloatingRemoteService::class.java)
                        .setAction(com.example.tvremote.overlay.FloatingRemoteService.ACTION_STOP)
                )
            }, modifier = Modifier.fillMaxWidth()) { Text("Hide floating remote") }
        }

        Card {
            Text("Microphone and privacy", color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                "The microphone is used only when you tap the microphone button. The app asks for permission " +
                    "the first time you use it. Android's speech recognizer turns your words into text. " +
                    "Depending on your phone, that may happen on the device or in Google's speech service. " +
                    "This app doesn't save recordings. It only sends the command you confirm to your TV.",
                color = p.muted,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = p.ink, fontSize = 16.sp)
            Text(subtitle, color = p.muted, fontSize = 13.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
