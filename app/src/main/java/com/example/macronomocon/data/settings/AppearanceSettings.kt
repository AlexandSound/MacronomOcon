package com.example.macronomocon.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Device-level display settings. They are not tied to an account, so they survive sign-out. */
interface AppearanceSettings {
    /** True for dark, false for light, null to follow the device setting. */
    val darkMode: StateFlow<Boolean?>

    fun setDarkMode(enabled: Boolean)
}

/** Keeps the choice only for the life of the process; used by the demo build and tests. */
class InMemoryAppearanceSettings(initial: Boolean? = null) : AppearanceSettings {
    private val state = MutableStateFlow(initial)
    override val darkMode: StateFlow<Boolean?> = state.asStateFlow()

    override fun setDarkMode(enabled: Boolean) {
        state.value = enabled
    }
}

/** Saves the choice in SharedPreferences so it is restored the next time the app opens. */
class SharedPreferencesAppearanceSettings(context: Context) : AppearanceSettings {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val state = MutableStateFlow(
        if (prefs.contains(KEY_DARK_MODE)) prefs.getBoolean(KEY_DARK_MODE, false) else null
    )
    override val darkMode: StateFlow<Boolean?> = state.asStateFlow()

    override fun setDarkMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_MODE, enabled).apply()
        state.value = enabled
    }

    private companion object {
        const val FILE = "appearance"
        const val KEY_DARK_MODE = "dark_mode"
    }
}
