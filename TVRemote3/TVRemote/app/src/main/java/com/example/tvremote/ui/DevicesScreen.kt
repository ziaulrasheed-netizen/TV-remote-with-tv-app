package com.example.tvremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tvremote.DeviceUi
import com.example.tvremote.RemoteUiState

/** The Remote tab when no TV is connected: lists saved and nearby TVs with their status. */
@Composable
fun DevicesScreen(
    state: RemoteUiState,
    onTap: (DeviceUi) -> Unit,
    onForget: (DeviceUi) -> Unit,
    onRescan: () -> Unit
) {
    val p = LocalPalette.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("TVs on your network", color = p.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (state.scanning) {
                        "Looking for TVs on this Wi‑Fi network…"
                    } else {
                        "Choose a TV to connect. Your phone and TV must be on the same Wi‑Fi network."
                    },
                    color = p.muted,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onRescan, enabled = !state.scanning) { Text("Scan again") }
            }

            items(state.devices, key = { it.host }) { device ->
                DeviceCard(
                    device = device,
                    connected = state.connectedHost == device.host,
                    connecting = state.connectingHost == device.host,
                    onTap = { onTap(device) },
                    onForget = { onForget(device) }
                )
            }

            if (state.devices.isEmpty() && !state.scanning) {
                item {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(p.card)
                            .padding(20.dp)
                    ) {
                        Text("No TVs found", color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Check that this phone and your Android TV are on the same Wi‑Fi network, " +
                                "that the TV is on, and that its network remote is turned on.",
                            color = p.muted,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceCard(
    device: DeviceUi,
    connected: Boolean,
    connecting: Boolean,
    onTap: () -> Unit,
    onForget: () -> Unit
) {
    val p = LocalPalette.current
    val status = when {
        connected -> "Connected"
        connecting -> "Connecting…"
        device.paired && device.discovered -> "Saved · available on this network"
        device.paired -> "Saved · not found on this network"
        device.discovered -> "Not paired · pair with the code shown on the TV"
        else -> "Not found"
    }
    val canTap = !connected && !connecting && device.discovered
    val buttonLabel = when {
        !device.paired -> "Pair"
        else -> "Connect"
    }

    Column(
        Modifier
            .fillMaxWidth()
            .shadow(3.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(p.card)
            .padding(16.dp)
    ) {
        Row(
            Modifier.semantics(mergeDescendants = true) {
                contentDescription = "${device.name}, $status"
            },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (connected) p.online else p.muted)
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(device.name, color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(status, color = p.muted, fontSize = 13.sp)
            }
            if (connecting) CircularProgressIndicator(Modifier.size(22.dp))
        }

        Spacer(Modifier.height(12.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (device.paired) {
                TextButton(onClick = onForget, enabled = !connecting) { Text("Forget") }
                Spacer(Modifier.width(8.dp))
            }
            Button(onClick = onTap, enabled = canTap) {
                Text(if (connected) "Connected" else buttonLabel)
            }
        }
    }
}
