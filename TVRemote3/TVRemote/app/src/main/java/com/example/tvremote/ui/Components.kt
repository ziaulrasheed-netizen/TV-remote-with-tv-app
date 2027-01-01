package com.example.tvremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.TextField
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier as ComposeModifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import com.example.tvremote.voice.VoiceAction
import com.example.tvremote.voice.VoiceState
import kotlinx.coroutines.delay

/** A soft, raised button in the design's style. `description` is read aloud by screen readers. */
@Composable
fun RaisedKey(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(50),
    description: String? = null,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val p = LocalPalette.current
    val semantics = if (description != null) {
        Modifier.semantics(mergeDescendants = true) { contentDescription = description }
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .then(semantics)
            .shadow(3.dp, shape)
            .clip(shape)
            .background(p.card)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
fun KeyLabel(text: String, size: Int = 18, color: Color? = null) {
    Text(
        text,
        color = color ?: LocalPalette.current.ink,
        fontSize = size.sp,
        fontWeight = FontWeight.Medium
    )
}

/** Asks for the 6-character code shown on the TV. */
@Composable
fun PinDialog(onSubmit: (String) -> Unit, onCancel: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Enter the code on your TV") },
        text = {
            Column {
                Text("Your TV is showing a code. Type it here to pair this phone.")
                OutlinedTextField(
                    value = pin,
                    onValueChange = { new -> pin = new.filter { it.isLetterOrDigit() }.take(6).uppercase() },
                    singleLine = true,
                    label = { Text("6-character code") }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(pin) }, enabled = pin.length == 6) { Text("Pair") }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    )
}

/** The voice dialog: listening, processing, confirm what was heard, result, or error. */
@Composable
fun VoiceDialog(
    state: VoiceState,
    onSend: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit
) {
    val p = LocalPalette.current

    // Close by itself shortly after a successful command.
    LaunchedEffect(state) {
        if (state is VoiceState.Done) {
            delay(1800)
            onCancel()
        }
    }

    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(p.card)
                .padding(24.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (state) {
                VoiceState.Hidden -> Unit
                VoiceState.Listening -> {
                    Text("Listening… speak now", color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    CircularProgressIndicator()
                    OutlinedButton(onClick = onCancel) { Text("Cancel") }
                }
                VoiceState.Processing -> {
                    Text("Processing…", color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    CircularProgressIndicator()
                    OutlinedButton(onClick = onCancel) { Text("Cancel") }
                }
                is VoiceState.Confirm -> {
                    Text("I heard", color = p.muted, fontSize = 14.sp)
                    Text("“${state.heard}”", color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text("Will do: ${describe(state.action)}", color = p.muted, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onCancel) { Text("Cancel") }
                        Button(onClick = onSend) { Text("Send") }
                    }
                }
                is VoiceState.Done -> {
                    Text(state.message, color = p.ink, fontSize = 16.sp)
                    OutlinedButton(onClick = onCancel) { Text("Close") }
                }
                is VoiceState.Problem -> {
                    Text(state.message, color = p.ink, fontSize = 16.sp)
                    state.heard?.let { Text("I heard “$it”", color = p.muted, fontSize = 14.sp) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onCancel) { Text("Close") }
                        Button(onClick = onRetry) { Text("Try again") }
                    }
                }
            }
        }
    }
}

/**
 * Sends [onPress] once when pressed, then again every 120 ms while the finger stays down
 * (after a 400 ms pause). Used for arrows, OK, volume and channel so holding a key repeats it.
 */
fun Modifier.pressAndHold(onPress: () -> Unit): Modifier = composed {
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onPress)
    this.pointerInput(Unit) {
        detectTapGestures(
            onPress = {
                latest()
                val repeater = scope.launch {
                    delay(400)
                    while (true) {
                        latest()
                        delay(120)
                    }
                }
                try {
                    tryAwaitRelease()
                } finally {
                    repeater.cancel()
                }
            }
        )
    }
}

/** A round or pill key that repeats while held. Same look as [RaisedKey]. */
@Composable
fun HoldKey(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(50),
    description: String,
    onPress: () -> Unit,
    content: @Composable () -> Unit
) {
    val p = LocalPalette.current
    Box(
        modifier
            .semantics(mergeDescendants = true) { contentDescription = description }
            .shadow(3.dp, shape)
            .clip(shape)
            .background(p.card)
            .pressAndHold(onPress),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

/** Power symbol drawn as a vector, so it renders on every phone font (text glyphs can show as boxes). */
@Composable
fun PowerIcon(color: Color, iconSize: Dp = 24.dp) {
    Canvas(Modifier.size(iconSize)) {
        val stroke = size.minDimension * 0.11f
        val r = size.minDimension * 0.36f
        val cx = size.width / 2f
        val cy = size.height / 2f + size.minDimension * 0.04f
        drawArc(
            color = color,
            startAngle = -60f,
            sweepAngle = 300f,
            useCenter = false,
            topLeft = Offset(cx - r, cy - r),
            size = Size(r * 2, r * 2),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        drawLine(
            color = color,
            start = Offset(cx, cy - r * 1.15f),
            end = Offset(cx, cy - r * 0.1f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

/** Top bar shown on every connected page: power, the connected TV's name, and mute. */
@Composable
fun ConnectedTopBar(deviceName: String, onPower: () -> Unit, onMute: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RaisedKey(Modifier.size(56.dp), CircleShape, "Power", onPower) {
            PowerIcon(p.power, 24.dp)
        }
        Row(
            Modifier
                .weight(1f)
                .padding(horizontal = 10.dp)
                .height(52.dp)
                .shadow(3.dp, RoundedCornerShape(50))
                .clip(RoundedCornerShape(50))
                .background(p.card)
                .padding(horizontal = 16.dp)
                .semantics(mergeDescendants = true) { contentDescription = "Connected to $deviceName" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(p.online))
            Spacer(Modifier.width(8.dp))
            Text(
                deviceName,
                color = p.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        RaisedKey(Modifier.size(56.dp), CircleShape, "Mute", onMute) {
            KeyLabel("🔇", 18)
        }
    }
}

/** Asks for a name and a link (or app address) for an app that isn't in the built-in list. */
@Composable
fun AddAppDialog(onAdd: (name: String, link: String) -> Unit, onCancel: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Add an app") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Give the app a name, then the link that opens it on your TV.")
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    singleLine = true,
                    label = { Text("App name") }
                )
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it.trim() },
                    singleLine = true,
                    label = { Text("Link, e.g. vnd.youtube:// or https://…") }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(name.trim(), link) },
                enabled = name.isNotBlank() && link.isNotBlank()
            ) { Text("Add") }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    )
}

private fun describe(action: VoiceAction): String = when (action) {
    is VoiceAction.Key -> action.label
    is VoiceAction.Launch -> "Open ${action.label}"
    is VoiceAction.Search -> "Open search on the TV for “${action.query}”"
}
