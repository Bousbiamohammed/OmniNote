package com.example.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** User choices from Settings > Custom bar and Dark mode. Compose state, so a change shows at once. Saved on the phone. */
object AppearancePrefs {
    const val THEME_SYSTEM = 0
    const val THEME_LIGHT = 1
    const val THEME_DARK = 2
    const val BAR_NOTCHED = 0
    const val BAR_CLASSIC = 1
    const val SEARCH_LIGHT = 0
    const val SEARCH_GLASS = 1
    const val SEARCH_GLOW = 2

    private const val FILE = "omninote_ui"
    private var appContext: Context? = null

    var themeMode by mutableIntStateOf(THEME_SYSTEM); private set
    var barStyle by mutableIntStateOf(BAR_NOTCHED); private set
    var searchStyle by mutableIntStateOf(SEARCH_LIGHT); private set
    var recentSearches by mutableStateOf(true); private set

    fun init(context: Context) {
        val c = context.applicationContext
        appContext = c
        val p = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        themeMode = p.getInt("theme_mode", THEME_SYSTEM)
        barStyle = p.getInt("bar_style", BAR_NOTCHED)
        searchStyle = p.getInt("search_style", SEARCH_LIGHT)
        recentSearches = p.getBoolean("recent_searches_on", true)
    }

    private fun edit(block: android.content.SharedPreferences.Editor.() -> Unit) {
        appContext?.getSharedPreferences(FILE, Context.MODE_PRIVATE)?.edit()?.apply(block)?.apply()
    }

    fun chooseThemeMode(v: Int) { themeMode = v; edit { putInt("theme_mode", v) } }
    fun chooseBarStyle(v: Int) { barStyle = v; edit { putInt("bar_style", v) } }
    fun chooseSearchStyle(v: Int) { searchStyle = v; edit { putInt("search_style", v) } }
    fun chooseRecentSearches(v: Boolean) { recentSearches = v; edit { putBoolean("recent_searches_on", v) } }
}
