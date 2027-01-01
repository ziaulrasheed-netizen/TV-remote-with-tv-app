package com.example.tvremote.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import com.example.tvremote.net.ActiveCompanion
import com.example.tvremote.net.CompanionClient
import kotlin.math.roundToInt
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tvremote.RemoteUiState
import com.example.tvremote.net.TvProtocol
import kotlin.math.abs

/**
 * The remote, shown when a TV is connected. Every key goes through [press], which adds
 * haptic feedback and a click sound when those settings are on.
 */
@Composable
fun RemoteScreen(
    state: RemoteUiState,
    onKey: (Int) -> Unit,
    onVoice: () -> Unit,
    onDisconnect: () -> Unit
) {
    val p = LocalPalette.current
    val haptic = LocalHapticFeedback.current
    val sound = remember { KeySound() }
    DisposableEffect(sound) { onDispose { sound.release() } }
    var showKeypad by remember { mutableStateOf(false) }
    var showKeyboard by remember { mutableStateOf(false) }
    var showGamepad by remember { mutableStateOf(false) }
    // 0 = touchpad, 1 = arrow keys only, 2 = mouse (needs the TV Companion app)
    var padMode by remember { mutableStateOf(0) }

    val press: (Int) -> Unit = { code ->
        if (state.settings.haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (state.settings.sounds) sound.play()
        onKey(code)
    }
    val tvName = state.connectedName ?: "TV"

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .fillMaxSize()
                .widthIn(max = 480.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top bar: power, connected TV, mute (shared with the Apps page)
            ConnectedTopBar(
                deviceName = tvName,
                onPower = { press(TvProtocol.KEY_POWER) },
                onMute = { press(TvProtocol.KEY_MUTE) }
            )

            TextButton(onClick = onDisconnect) { Text("Disconnect", color = p.muted) }

            // Control mode: touchpad, or arrow keys only (for users who don't want the pad)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeButton("Touchpad", padMode == 0) { padMode = 0 }
                ModeButton("Arrow keys", padMode == 1) { padMode = 1 }
                ModeButton("Mouse", padMode == 2) { padMode = 2 }
            }

            if (padMode == 0) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .shadow(3.dp, RoundedCornerShape(28.dp))
                        .clip(RoundedCornerShape(28.dp))
                        .background(p.card)
                ) {
                    TouchPad(press)
                }
                Text("Swipe to move · tap to select", color = p.muted, fontSize = 13.sp)
            }

            if (padMode == 2) {
                MousePad()
            }

            // Keypad and keyboard, each opened or hidden (opening one closes the other)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showKeypad = !showKeypad; showKeyboard = false },
                    modifier = Modifier.weight(1f)
                ) { Text(if (showKeypad) "Hide keypad" else "Show keypad") }
                OutlinedButton(
                    onClick = { showKeyboard = !showKeyboard; showKeypad = false },
                    modifier = Modifier.weight(1f)
                ) { Text(if (showKeyboard) "Hide keyboard" else "Show keyboard") }
            }
            if (showKeyboard) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .shadow(3.dp, RoundedCornerShape(28.dp))
                        .clip(RoundedCornerShape(28.dp))
                        .background(p.card)
                        .padding(vertical = 10.dp)
                ) {
                    KeyboardPad(press)
                }
            }
            if (showKeypad) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .shadow(3.dp, RoundedCornerShape(28.dp))
                        .clip(RoundedCornerShape(28.dp))
                        .background(p.card)
                ) {
                    NumberPad(press)
                }
            }

            // Directional navigation and OK
            DPad(press)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RaisedKey(Modifier.weight(1f).height(56.dp), RoundedCornerShape(50), "Back", { press(TvProtocol.KEY_BACK) }) {
                    KeyLabel("↶  Back", 16)
                }
                RaisedKey(Modifier.weight(1f).height(56.dp), RoundedCornerShape(50), "Home", { press(TvProtocol.KEY_HOME) }) {
                    KeyLabel("⌂  Home", 16)
                }
                RaisedKey(Modifier.weight(1f).height(56.dp), RoundedCornerShape(50), "Recent apps", { press(KEYCODE_APP_SWITCH) }) {
                    KeyLabel("Recent", 16)
                }
            }

            // Screen on/off and Google Assistant
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RaisedKey(Modifier.weight(1f).height(48.dp), RoundedCornerShape(50), "Screen off", { press(KEYCODE_SLEEP) }) {
                    KeyLabel("Screen off", 15)
                }
                RaisedKey(Modifier.weight(1f).height(48.dp), RoundedCornerShape(50), "Screen on", { press(KEYCODE_WAKEUP) }) {
                    KeyLabel("Screen on", 15)
                }
                RaisedKey(Modifier.weight(1f).height(48.dp), RoundedCornerShape(50), "Google Assistant", { press(KEYCODE_VOICE_ASSIST) }) {
                    KeyLabel("Assistant", 15)
                }
            }

            // Gamepad, opened or hidden
            OutlinedButton(onClick = { showGamepad = !showGamepad }) {
                Text(if (showGamepad) "Hide gamepad" else "Show gamepad")
            }
            if (showGamepad) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .shadow(3.dp, RoundedCornerShape(28.dp))
                        .clip(RoundedCornerShape(28.dp))
                        .background(p.card)
                ) {
                    GamepadPad(press)
                }
            }

            // Play and transport
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TransportKey("⏮", "Previous") { press(TvProtocol.KEY_MEDIA_PREVIOUS) }
                TransportKey("⏪", "Rewind") { press(TvProtocol.KEY_MEDIA_REWIND) }
                TransportKey("⏯", "Play or pause") { press(TvProtocol.KEY_MEDIA_PLAY_PAUSE) }
                TransportKey("⏩", "Fast forward") { press(TvProtocol.KEY_MEDIA_FAST_FORWARD) }
                TransportKey("⏭", "Next") { press(TvProtocol.KEY_MEDIA_NEXT) }
            }

            // Volume, voice, channel
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Rocker(
                    label = "VOL",
                    upLabel = "+",
                    downLabel = "−",
                    upDescription = "Volume up",
                    downDescription = "Volume down",
                    onUp = { press(TvProtocol.KEY_VOLUME_UP) },
                    onDown = { press(TvProtocol.KEY_VOLUME_DOWN) }
                )
                RaisedKey(Modifier.size(76.dp), CircleShape, "Voice control", onVoice) {
                    KeyLabel("🎙", 26, p.accent)
                }
                Rocker(
                    label = "CH",
                    upLabel = "∧",
                    downLabel = "∨",
                    upDescription = "Channel up",
                    downDescription = "Channel down",
                    onUp = { press(TvProtocol.KEY_CHANNEL_UP) },
                    onDown = { press(TvProtocol.KEY_CHANNEL_DOWN) }
                )
            }
        }
    }
}

// Android key codes used by the on-screen keyboard (from android.view.KeyEvent).
private const val KEYCODE_A = 29
private const val KEYCODE_SPACE = 62
private const val KEYCODE_ENTER = 66
private const val KEYCODE_DEL = 67
private const val KEYCODE_SEARCH = 84
private const val KEYCODE_COMMA = 55
private const val KEYCODE_PERIOD = 56
private const val KEYCODE_MINUS = 69
private const val KEYCODE_APOSTROPHE = 75
private const val KEYCODE_SLASH = 76
private const val KEYCODE_AT = 77
private const val KEYCODE_0 = 7

/**
 * Text keyboard for typing into search boxes on the TV. Letters are sent in lowercase: the TV
 * receives key presses, so capital letters depend on the TV's own keyboard.
 */
@Composable
private fun KeyboardPad(press: (Int) -> Unit) {
    val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    val symbols = listOf(
        "1" to KEYCODE_0 + 1, "2" to KEYCODE_0 + 2, "3" to KEYCODE_0 + 3, "4" to KEYCODE_0 + 4, "5" to KEYCODE_0 + 5,
        "6" to KEYCODE_0 + 6, "7" to KEYCODE_0 + 7, "8" to KEYCODE_0 + 8, "9" to KEYCODE_0 + 9, "0" to KEYCODE_0,
        "," to KEYCODE_COMMA, "." to KEYCODE_PERIOD, "/" to KEYCODE_SLASH, "@" to KEYCODE_AT,
        "-" to KEYCODE_MINUS, "'" to KEYCODE_APOSTROPHE
    )
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Digits and symbols
        symbols.chunked(10).forEach { chunk ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                chunk.forEach { (label, code) ->
                    RaisedKey(Modifier.weight(1f).height(40.dp), RoundedCornerShape(10.dp), label, { press(code) }) {
                        KeyLabel(label, 15)
                    }
                }
            }
        }
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { ch ->
                    RaisedKey(
                        Modifier.weight(1f).height(44.dp),
                        RoundedCornerShape(10.dp),
                        ch.toString(),
                        { press(KEYCODE_A + (ch - 'a')) }
                    ) {
                        KeyLabel(ch.toString(), 16)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            RaisedKey(Modifier.weight(3f).height(46.dp), RoundedCornerShape(10.dp), "Space", { press(KEYCODE_SPACE) }) {
                KeyLabel("space", 15)
            }
            RaisedKey(Modifier.weight(1.4f).height(46.dp), RoundedCornerShape(10.dp), "Delete", { press(KEYCODE_DEL) }) {
                KeyLabel("⌫", 18)
            }
            RaisedKey(Modifier.weight(1.4f).height(46.dp), RoundedCornerShape(10.dp), "Enter", { press(KEYCODE_ENTER) }) {
                KeyLabel("Enter", 14)
            }
            RaisedKey(Modifier.weight(1.4f).height(46.dp), RoundedCornerShape(10.dp), "Search", { press(KEYCODE_SEARCH) }) {
                KeyLabel("Search", 14)
            }
        }
    }
}

/**
 * Mouse mode: drag to move the pointer on the TV, tap to click. Needs the TV Companion app
 * connected from the Apps tab. The air mouse turns the phone's rotation into pointer movement.
 */
@Composable
private fun MousePad() {
    val p = LocalPalette.current
    val companion = ActiveCompanion.client?.takeIf { it.isOpen }
    var airMouse by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModeButton("Touchpad mouse", !airMouse) { airMouse = false }
            ModeButton("Air mouse", airMouse) { airMouse = true }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(240.dp)
                .shadow(3.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(p.card)
                .pointerInput(companion) {
                    detectTapGestures(onTap = { companion?.click() })
                }
                .pointerInput(companion) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        companion?.move(drag.x.roundToInt(), drag.y.roundToInt())
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                when {
                    companion == null -> "Connect TV Companion on the Apps tab to use the mouse."
                    airMouse -> "Tilt your phone to move the pointer. Tap the pad to click."
                    else -> "Drag to move the pointer · tap to click"
                },
                color = p.muted,
                fontSize = 14.sp,
                modifier = Modifier.padding(16.dp)
            )
        }
        if (airMouse && companion != null) {
            AirMouseSensor(companion)
        }
    }
}

/** Reads the phone's rotation sensor and turns changes in direction into pointer movement. */
@Composable
private fun AirMouseSensor(companion: CompanionClient) {
    val context = LocalContext.current
    DisposableEffect(companion) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val rotation = FloatArray(9)
        val orientation = FloatArray(3)
        var lastYaw = Float.NaN
        var lastPitch = Float.NaN
        var accX = 0f
        var accY = 0f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotation, event.values)
                SensorManager.getOrientation(rotation, orientation)
                val yaw = orientation[0]
                val pitch = orientation[1]
                if (!lastYaw.isNaN()) {
                    var dYaw = yaw - lastYaw
                    if (dYaw > PI_F) dYaw -= TWO_PI_F
                    if (dYaw < -PI_F) dYaw += TWO_PI_F
                    // Sign may need flipping on some phones; the sensitivity is set here.
                    accX += -dYaw * AIR_SENSITIVITY
                    accY += -(pitch - lastPitch) * AIR_SENSITIVITY
                    val dx = accX.toInt()
                    val dy = accY.toInt()
                    if (dx != 0 || dy != 0) {
                        accX -= dx
                        accY -= dy
                        companion.move(dx, dy)
                    }
                }
                lastYaw = yaw
                lastPitch = pitch
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensor?.let { sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        onDispose { sensorManager.unregisterListener(listener) }
    }
}

private const val AIR_SENSITIVITY = 1400f
private val PI_F = Math.PI.toFloat()
private val TWO_PI_F = (2.0 * Math.PI).toFloat()

/** One half of the Touchpad / Arrow keys switch. The selected half is filled. */
@Composable
private fun RowScope.ModeButton(label: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) {
        Button(onClick = onClick, modifier = Modifier.weight(1f)) { Text(label) }
    } else {
        OutlinedButton(onClick = onClick, modifier = Modifier.weight(1f)) { Text(label) }
    }
}

/** Swipe to move focus, tap to press OK. Arrows on the right edge scroll up and down. */
@Composable
private fun TouchPad(press: (Int) -> Unit) {
    val p = LocalPalette.current
    val swipeThreshold = with(LocalDensity.current) { 36.dp.toPx() }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val cols = 12
            val rows = 9
            val stepX = size.width / (cols + 1)
            val stepY = size.height / (rows + 1)
            for (c in 1..cols) {
                for (r in 1..rows) {
                    drawCircle(
                        color = p.muted.copy(alpha = 0.3f),
                        radius = 2.dp.toPx(),
                        center = Offset(c * stepX, r * stepY)
                    )
                }
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .semantics(mergeDescendants = true) {
                    contentDescription = "Touchpad. Swipe to move, tap to select."
                }
                .pointerInput(Unit) {
                    var accX = 0f
                    var accY = 0f
                    detectDragGestures(
                        onDragStart = { accX = 0f; accY = 0f },
                        onDrag = { change, drag ->
                            change.consume()
                            accX += drag.x
                            accY += drag.y
                            if (abs(accX) > swipeThreshold) {
                                press(if (accX > 0) TvProtocol.KEY_DPAD_RIGHT else TvProtocol.KEY_DPAD_LEFT)
                                accX = 0f
                            }
                            if (abs(accY) > swipeThreshold) {
                                press(if (accY > 0) TvProtocol.KEY_DPAD_DOWN else TvProtocol.KEY_DPAD_UP)
                                accY = 0f
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { press(TvProtocol.KEY_DPAD_CENTER) })
                }
        )

        Column(
            Modifier.align(Alignment.CenterEnd).padding(end = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "∧",
                color = p.muted,
                fontSize = 18.sp,
                modifier = Modifier
                    .semantics { contentDescription = "Scroll up" }
                    .clickable { press(TvProtocol.KEY_DPAD_UP) }
                    .padding(12.dp)
            )
            Spacer(Modifier.height(120.dp))
            Text(
                "∨",
                color = p.muted,
                fontSize = 18.sp,
                modifier = Modifier
                    .semantics { contentDescription = "Scroll down" }
                    .clickable { press(TvProtocol.KEY_DPAD_DOWN) }
                    .padding(12.dp)
            )
        }
    }
}

/** Digits, comma and backspace. */
@Composable
private fun NumberPad(press: (Int) -> Unit) {
    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceEvenly) {
        listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9)).forEach { row ->
            Row(
                Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { digit ->
                    NumKey(digit.toString(), "Digit $digit") { press(TvProtocol.KEY_0 + digit) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumKey(",", "Comma") { press(TvProtocol.KEY_COMMA) }
            NumKey("0", "Digit 0") { press(TvProtocol.KEY_0) }
            NumKey("⌫", "Backspace") { press(TvProtocol.KEY_DEL) }
        }
    }
}

@Composable
private fun RowScope.NumKey(label: String, description: String, onClick: () -> Unit) {
    RaisedKey(Modifier.weight(1f).fillMaxHeight(), RoundedCornerShape(50), description, onClick) {
        KeyLabel(label, 20)
    }
}

/** Up, down, left, right and OK. */
@Composable
private fun DPad(press: (Int) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NavKey("▲", "Up") { press(TvProtocol.KEY_DPAD_UP) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NavKey("◀", "Left") { press(TvProtocol.KEY_DPAD_LEFT) }
            HoldKey(Modifier.size(84.dp), CircleShape, "Select, OK", { press(TvProtocol.KEY_DPAD_CENTER) }) {
                KeyLabel("OK", 18, LocalPalette.current.accent)
            }
            NavKey("▶", "Right") { press(TvProtocol.KEY_DPAD_RIGHT) }
        }
        NavKey("▼", "Down") { press(TvProtocol.KEY_DPAD_DOWN) }
    }
}

@Composable
private fun NavKey(label: String, description: String, onClick: () -> Unit) {
    HoldKey(Modifier.size(64.dp), CircleShape, description, onClick) {
        KeyLabel(label, 18)
    }
}

// Android key codes for the extra keys (from android.view.KeyEvent).
private const val KEYCODE_APP_SWITCH = 187      // Recent apps
private const val KEYCODE_SLEEP = 223           // Screen off
private const val KEYCODE_WAKEUP = 224          // Screen on
private const val KEYCODE_VOICE_ASSIST = 231    // Google Assistant

// Gamepad button codes (from android.view.KeyEvent, KEYCODE_BUTTON_*).
private const val KEYCODE_BUTTON_A = 96
private const val KEYCODE_BUTTON_B = 97
private const val KEYCODE_BUTTON_X = 99
private const val KEYCODE_BUTTON_Y = 100
private const val KEYCODE_BUTTON_L1 = 102
private const val KEYCODE_BUTTON_R1 = 103
private const val KEYCODE_BUTTON_START = 108
private const val KEYCODE_BUTTON_SELECT = 109

/** Virtual gamepad: the same D-pad as the remote, with A/B/X/Y, shoulder buttons, Start and Select. */
@Composable
private fun GamepadPad(press: (Int) -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            GamepadShoulder("L1") { press(KEYCODE_BUTTON_L1) }
            GamepadShoulder("R1") { press(KEYCODE_BUTTON_R1) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            DPad(press)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GamepadButton("Y", p.accent) { press(KEYCODE_BUTTON_Y) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GamepadButton("X", p.accent) { press(KEYCODE_BUTTON_X) }
                    GamepadButton("B", p.accent) { press(KEYCODE_BUTTON_B) }
                }
                GamepadButton("A", p.accent) { press(KEYCODE_BUTTON_A) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RaisedKey(Modifier.weight(1f).height(44.dp), RoundedCornerShape(50), "Select", { press(KEYCODE_BUTTON_SELECT) }) {
                KeyLabel("Select", 15)
            }
            RaisedKey(Modifier.weight(1f).height(44.dp), RoundedCornerShape(50), "Start", { press(KEYCODE_BUTTON_START) }) {
                KeyLabel("Start", 15)
            }
        }
    }
}

@Composable
private fun GamepadButton(label: String, color: androidx.compose.ui.graphics.Color, onPress: () -> Unit) {
    HoldKey(Modifier.size(60.dp), CircleShape, "Button $label", onPress) {
        KeyLabel(label, 18, color)
    }
}

@Composable
private fun GamepadShoulder(label: String, onPress: () -> Unit) {
    RaisedKey(Modifier.width(100.dp).height(40.dp), RoundedCornerShape(50), "Shoulder $label", onPress) {
        KeyLabel(label, 15)
    }
}

@Composable
private fun RowScope.TransportKey(label: String, description: String, onClick: () -> Unit) {
    RaisedKey(Modifier.weight(1f).height(52.dp), RoundedCornerShape(50), description, onClick) {
        KeyLabel(label, 16)
    }
}

/** Tall pill with a label in the middle and a button at each end. Used for volume and channel. */
@Composable
private fun Rocker(
    label: String,
    upLabel: String,
    downLabel: String,
    upDescription: String,
    downDescription: String,
    onUp: () -> Unit,
    onDown: () -> Unit
) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(39.dp)
    Column(
        Modifier
            .width(78.dp)
            .height(190.dp)
            .shadow(3.dp, shape)
            .clip(shape)
            .background(p.card),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .semantics { contentDescription = upDescription }
                .pressAndHold(onUp),
            contentAlignment = Alignment.Center
        ) {
            KeyLabel(upLabel, 24)
        }
        Text(label, color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .semantics { contentDescription = downDescription }
                .pressAndHold(onDown),
            contentAlignment = Alignment.Center
        ) {
            KeyLabel(downLabel, 24)
        }
    }
}
