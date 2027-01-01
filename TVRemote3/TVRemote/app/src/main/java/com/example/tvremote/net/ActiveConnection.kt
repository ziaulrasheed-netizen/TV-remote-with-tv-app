package com.example.tvremote.net

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The one TV connection the app uses. The main screen and the floating remote both send keys through here.
 * Only RemoteViewModel sets [client]; everything else reads it.
 */
object ActiveConnection {
    @Volatile
    var client: TvRemoteClient? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Sends one key press if a TV is connected. Returns false when nothing is connected. */
    fun send(keyCode: Int): Boolean {
        val c = client ?: return false
        scope.launch {
            runCatching { c.sendKey(keyCode) }
        }
        return true
    }
}
