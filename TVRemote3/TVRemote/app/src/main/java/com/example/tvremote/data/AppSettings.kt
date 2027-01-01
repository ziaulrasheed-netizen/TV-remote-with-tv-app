package com.example.tvremote.data

import android.content.Context

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class SavedTv(val name: String, val host: String)

/** An app the user added by name and link, for example a link that opens an app on the TV. */
data class CustomApp(val name: String, val link: String)

/** App preferences, plus the TVs this phone has paired with (saved TVs). */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("tvremote_settings", Context.MODE_PRIVATE)

    fun haptics(): Boolean = prefs.getBoolean(KEY_HAPTICS, true)

    fun setHaptics(on: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTICS, on).apply()
    }

    fun sounds(): Boolean = prefs.getBoolean(KEY_SOUNDS, false)

    fun setSounds(on: Boolean) {
        prefs.edit().putBoolean(KEY_SOUNDS, on).apply()
    }

    fun theme(): ThemeMode =
        runCatching { ThemeMode.valueOf(prefs.getString(KEY_THEME, null) ?: "") }
            .getOrDefault(ThemeMode.SYSTEM)

    fun setTheme(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
    }

    fun savedTvs(): List<SavedTv> =
        (prefs.getStringSet(KEY_TVS, null) ?: emptySet())
            .map { entry ->
                val parts = entry.split('\n', limit = 2)
                SavedTv(name = parts.getOrElse(1) { parts[0] }, host = parts[0])
            }
            .sortedBy { it.name }

    fun saveTv(tv: SavedTv) {
        val updated = (prefs.getStringSet(KEY_TVS, null) ?: emptySet())
            .filterNot { it.startsWith("${tv.host}\n") }
            .toMutableSet()
        updated.add("${tv.host}\n${tv.name}")
        prefs.edit().putStringSet(KEY_TVS, updated).apply()
    }

    fun forgetTv(host: String) {
        val updated = (prefs.getStringSet(KEY_TVS, null) ?: emptySet())
            .filterNot { it.startsWith("$host\n") }
            .toSet()
        prefs.edit().putStringSet(KEY_TVS, updated).apply()
    }

    fun customApps(): List<CustomApp> =
        (prefs.getStringSet(KEY_APPS, null) ?: emptySet())
            .map { entry ->
                val parts = entry.split('\n', limit = 2)
                CustomApp(name = parts[0], link = parts.getOrElse(1) { "" })
            }
            .sortedBy { it.name.lowercase() }

    /** Adds an app. Returns false when the list is full or the app is already there. */
    fun addCustomApp(app: CustomApp): Boolean {
        val current = prefs.getStringSet(KEY_APPS, null) ?: emptySet()
        if (current.size >= MAX_CUSTOM_APPS) return false
        val entry = "${app.name}\n${app.link}"
        if (entry in current) return false
        prefs.edit().putStringSet(KEY_APPS, current + entry).apply()
        return true
    }

    fun removeCustomApp(app: CustomApp) {
        val updated = (prefs.getStringSet(KEY_APPS, null) ?: emptySet())
            .filterNot { it == "${app.name}\n${app.link}" }
            .toSet()
        prefs.edit().putStringSet(KEY_APPS, updated).apply()
    }

    private companion object {
        const val MAX_CUSTOM_APPS = 20
        const val KEY_APPS = "custom_apps"
        const val KEY_HAPTICS = "haptics"
        const val KEY_SOUNDS = "sounds"
        const val KEY_THEME = "theme"
        const val KEY_TVS = "saved_tvs"
    }
}
