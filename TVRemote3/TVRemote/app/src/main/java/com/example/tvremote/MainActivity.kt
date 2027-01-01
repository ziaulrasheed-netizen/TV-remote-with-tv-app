package com.example.tvremote

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.example.tvremote.data.ThemeMode
import com.example.tvremote.net.TvProtocol
import com.example.tvremote.ui.BottomNav
import com.example.tvremote.ui.DarkPalette
import com.example.tvremote.ui.DevicesScreen
import com.example.tvremote.ui.LightPalette
import com.example.tvremote.ui.LocalPalette
import com.example.tvremote.ui.NavTab
import com.example.tvremote.ui.PinDialog
import com.example.tvremote.ui.RemoteScreen
import com.example.tvremote.ui.AppsScreen
import com.example.tvremote.ui.CastScreen
import com.example.tvremote.ui.SettingsScreen
import com.example.tvremote.ui.VoiceDialog
import com.example.tvremote.voice.VoiceState

class MainActivity : ComponentActivity() {
    private val viewModel: RemoteViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val state by viewModel.state.collectAsState()
            val dark = when (state.settings.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            val palette = if (dark) DarkPalette else LightPalette
            val scheme = if (dark) {
                darkColorScheme(
                    primary = palette.accent,
                    onPrimary = Color.Black,
                    background = palette.background,
                    surface = palette.background,
                    onSurface = palette.ink,
                    onBackground = palette.ink
                )
            } else {
                lightColorScheme(
                    primary = palette.accent,
                    onPrimary = Color.White,
                    background = palette.background,
                    surface = palette.background,
                    onSurface = palette.ink,
                    onBackground = palette.ink
                )
            }
            CompositionLocalProvider(LocalPalette provides palette) {
                MaterialTheme(colorScheme = scheme) {
                    Surface(Modifier.fillMaxSize(), color = palette.background) {
                        TvRemoteApp(viewModel)
                    }
                }
            }
        }
    }
}

@Composable
private fun TvRemoteApp(viewModel: RemoteViewModel) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var tab by remember { mutableStateOf(NavTab.REMOTE) }

    // The phone's Back gesture must not finish the activity: that would clear the ViewModel and drop the TV
    // connection. Instead, other tabs go back to Remote, and on Remote the app moves to the background and
    // stays connected until it is closed from the recent apps list.
    BackHandler(enabled = tab != NavTab.REMOTE) { tab = NavTab.REMOTE }
    BackHandler {
        (context as? Activity)?.moveTaskToBack(true)
    }

    // Microphone permission is requested only when voice control is first used.
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startVoice() else viewModel.voicePermissionDenied()
    }
    fun onVoiceTap() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) viewModel.startVoice() else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(Unit) { viewModel.startDiscovery() }

    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        viewModel.clearMessage()
    }

    if (state.pinRequested) {
        PinDialog(onSubmit = viewModel::submitPin, onCancel = viewModel::cancelPin)
    }

    if (state.voice != VoiceState.Hidden) {
        VoiceDialog(
            state = state.voice,
            onSend = viewModel::confirmVoice,
            onCancel = viewModel::cancelVoice,
            onRetry = viewModel::startVoice
        )
    }

    Scaffold(
        containerColor = LocalPalette.current.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { BottomNav(selected = tab, onSelect = { tab = it }) }
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            when (tab) {
                NavTab.REMOTE -> if (state.connectedHost != null) {
                    RemoteScreen(
                        state = state,
                        onKey = viewModel::sendKey,
                        onVoice = ::onVoiceTap,
                        onDisconnect = viewModel::disconnect
                    )
                } else {
                    DevicesScreen(
                        state = state,
                        onTap = viewModel::onDeviceTapped,
                        onForget = viewModel::forget,
                        onRescan = viewModel::rescan
                    )
                }
                NavTab.APPS -> AppsScreen(
                    connected = state.connectedHost != null,
                    deviceName = state.connectedName ?: "TV",
                    tvHost = state.connectedHost,
                    onLaunch = viewModel::launchApp,
                    onPower = { viewModel.sendKey(TvProtocol.KEY_POWER) },
                    onMute = { viewModel.sendKey(TvProtocol.KEY_MUTE) }
                )
                NavTab.CAST -> CastScreen()
                NavTab.SETTINGS -> SettingsScreen(
                    state = state,
                    onHaptics = viewModel::setHaptics,
                    onSounds = viewModel::setSounds,
                    onTheme = viewModel::setTheme,
                    onForget = viewModel::forget
                )
            }
        }
    }
}
