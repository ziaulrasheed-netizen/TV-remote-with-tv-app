package com.example.tvremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class NavTab(val title: String, val icon: String) {
    REMOTE("Remote", "▯"),
    APPS("Apps", "▦"),
    CAST("Cast", "⊙"),
    SETTINGS("Settings", "⚙")
}

/** Bottom tab bar with Remote, Apps, Cast and Settings. */
@Composable
fun BottomNav(selected: NavTab, onSelect: (NavTab) -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .shadow(3.dp, RoundedCornerShape(50))
            .clip(RoundedCornerShape(50))
            .background(p.card)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        NavTab.values().forEach { tab ->
            val color = if (tab == selected) p.accent else p.muted
            Column(
                Modifier
                    .clickable(role = Role.Tab, onClick = { onSelect(tab) })
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(tab.icon, color = color, fontSize = 18.sp)
                Text(tab.title, color = color, fontSize = 11.sp)
            }
        }
    }
}
