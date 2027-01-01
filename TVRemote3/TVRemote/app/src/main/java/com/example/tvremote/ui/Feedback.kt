package com.example.tvremote.ui

import android.media.AudioManager
import android.media.ToneGenerator

/** Short click for key presses. Vibration uses the system haptic effect in the UI layer. */
class KeySound {
    private val tone: ToneGenerator? =
        runCatching { ToneGenerator(AudioManager.STREAM_SYSTEM, 35) }.getOrNull()

    fun play() {
        tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 30)
    }

    fun release() {
        tone?.release()
    }
}
