package com.example.tvremote.voice

import com.example.tvremote.net.AppLinks
import com.example.tvremote.net.TvProtocol

/** What a recognised phrase will do on the TV. */
sealed interface VoiceAction {
    data class Key(val code: Int, val label: String) : VoiceAction
    data class Launch(val link: String, val label: String) : VoiceAction
    /** Opens the TV's own search. Text cannot be typed through this connection. */
    data class Search(val query: String) : VoiceAction
}

/** The voice dialog's states. */
sealed interface VoiceState {
    data object Hidden : VoiceState
    data object Listening : VoiceState
    data object Processing : VoiceState
    data class Confirm(val heard: String, val action: VoiceAction) : VoiceState
    data class Done(val message: String) : VoiceState
    data class Problem(val message: String, val heard: String?) : VoiceState
}

/** Turns recognised speech into a TV action. Returns null when the phrase is not supported. */
object VoiceCommands {
    private val keyPhrases: Map<String, Pair<Int, String>> = buildMap<String, Pair<Int, String>> {
        fun add(code: Int, label: String, vararg phrases: String) {
            phrases.forEach { put(it, code to label) }
        }
        add(TvProtocol.KEY_MEDIA_PLAY_PAUSE, "Play or pause", "pause", "play", "resume", "play pause", "play or pause")
        add(TvProtocol.KEY_MEDIA_STOP, "Stop", "stop")
        add(TvProtocol.KEY_MEDIA_NEXT, "Next", "next")
        add(TvProtocol.KEY_MEDIA_PREVIOUS, "Previous", "previous")
        add(TvProtocol.KEY_MEDIA_REWIND, "Rewind", "rewind")
        add(TvProtocol.KEY_MEDIA_FAST_FORWARD, "Fast forward", "fast forward")
        add(TvProtocol.KEY_VOLUME_UP, "Volume up", "volume up", "louder")
        add(TvProtocol.KEY_VOLUME_DOWN, "Volume down", "volume down", "quieter", "softer")
        add(TvProtocol.KEY_MUTE, "Mute", "mute", "unmute")
        add(TvProtocol.KEY_CHANNEL_UP, "Channel up", "channel up", "next channel")
        add(TvProtocol.KEY_CHANNEL_DOWN, "Channel down", "channel down", "previous channel")
        add(TvProtocol.KEY_HOME, "Home", "home", "go home")
        add(TvProtocol.KEY_BACK, "Back", "back", "go back")
        add(TvProtocol.KEY_MENU, "Menu", "menu")
        add(TvProtocol.KEY_DPAD_CENTER, "Select", "select", "ok", "okay", "enter", "confirm")
        add(TvProtocol.KEY_DPAD_UP, "Up", "up")
        add(TvProtocol.KEY_DPAD_DOWN, "Down", "down")
        add(TvProtocol.KEY_DPAD_LEFT, "Left", "left")
        add(TvProtocol.KEY_DPAD_RIGHT, "Right", "right")
        add(TvProtocol.KEY_POWER, "Power", "power", "power off", "turn off", "turn on", "power on")
    }

    private val appPhrases: Map<String, Pair<String, String>> = mapOf(
        "youtube" to (AppLinks.YOUTUBE to "YouTube"),
        "netflix" to (AppLinks.NETFLIX to "Netflix"),
        "prime video" to (AppLinks.PRIME_VIDEO to "Prime Video"),
        "prime" to (AppLinks.PRIME_VIDEO to "Prime Video")
    )

    fun parse(raw: String): VoiceAction? {
        val text = raw.lowercase().trim().trimEnd('.', '!', '?').replace(Regex("\\s+"), " ")

        keyPhrases[text]?.let { (code, label) -> return VoiceAction.Key(code, label) }

        for (verb in listOf("open ", "launch ", "start ", "go to ")) {
            if (text.startsWith(verb)) {
                val target = text.removePrefix(verb).removePrefix("the ").trim()
                appPhrases[target]?.let { (link, label) -> return VoiceAction.Launch(link, label) }
            }
        }

        for (verb in listOf("search for ", "search ")) {
            if (text.startsWith(verb)) {
                val rest = text.removePrefix(verb).trim()
                if (rest.isEmpty()) return null
                return if (rest.endsWith(" on youtube")) {
                    val query = rest.removeSuffix(" on youtube").trim()
                    VoiceAction.Launch(AppLinks.youtubeSearch(query), "YouTube search for \"$query\"")
                } else {
                    VoiceAction.Search(rest)
                }
            }
        }

        return null
    }
}
