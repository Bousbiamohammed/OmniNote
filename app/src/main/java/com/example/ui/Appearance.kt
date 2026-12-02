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

    const val ICON_OUTLINED = 0
    const val ICON_FILLED = 1
    const val ICON_ROUNDED = 2
    val DRAWER_IDS = listOf("home", "todo", "alarms", "graph", "daily", "archive", "language", "trash")
    val BAR_IDS = listOf("home", "create", "tasks", "graph", "alarms")

    private const val FILE = "omninote_ui"
    private var appContext: Context? = null

    var themeMode by mutableIntStateOf(THEME_SYSTEM); private set
    var barStyle by mutableIntStateOf(BAR_CLASSIC); private set
    var searchStyle by mutableIntStateOf(SEARCH_GLASS); private set
    var recentSearches by mutableStateOf(true); private set

    var fontSize by mutableIntStateOf(1); private set
    var iconStyle by mutableIntStateOf(ICON_OUTLINED); private set
    var drawerOrder by mutableStateOf(DRAWER_IDS); private set
    var drawerHidden by mutableStateOf<Set<String>>(emptySet()); private set
    var barOrder by mutableStateOf(BAR_IDS); private set
    var barHidden by mutableStateOf<Set<String>>(setOf("alarms")); private set

    /** Text scale: Small, Normal, Large, Extra large. */
    val fontFactor: Float
        get() = when (fontSize) { 0 -> 0.88f; 2 -> 1.15f; 3 -> 1.3f; else -> 1f }

    fun visibleDrawer(): List<String> = drawerOrder.filter { it !in drawerHidden }
    fun visibleBar(): List<String> = barOrder.filter { it !in barHidden }

    private fun loadOrder(p: android.content.SharedPreferences, key: String, all: List<String>): List<String> {
        val saved = (p.getString(key, null) ?: "").split(",").filter { it in all }.distinct()
        return saved + all.filter { it !in saved }
    }

    private fun loadSet(p: android.content.SharedPreferences, key: String, def: String): Set<String> =
        (p.getString(key, def) ?: def).split(",").filter { it.isNotEmpty() }.toSet()

    private fun saveMenus() = edit {
        putString("drawer_order", drawerOrder.joinToString(","))
        putString("drawer_hidden", drawerHidden.joinToString(","))
        putString("bar_order", barOrder.joinToString(","))
        putString("bar_hidden", barHidden.joinToString(","))
    }

    private fun swapped(l: List<String>, id: String, delta: Int): List<String> {
        val i = l.indexOf(id)
        val j = i + delta
        if (i < 0 || j < 0 || j >= l.size) return l
        val m = l.toMutableList()
        java.util.Collections.swap(m, i, j)
        return m
    }

    fun moveDrawerItem(id: String, delta: Int) { drawerOrder = swapped(drawerOrder, id, delta); saveMenus() }
    fun toggleDrawerItem(id: String) {
        drawerHidden = if (id in drawerHidden) drawerHidden - id else drawerHidden + id
        saveMenus()
    }
    fun moveBarItem(id: String, delta: Int) { barOrder = swapped(barOrder, id, delta); saveMenus() }
    /** The bottom bar keeps at least two items, so hiding the second-to-last one is refused. */
    fun toggleBarItem(id: String) {
        if (id in barHidden) {
            barHidden = barHidden - id
        } else {
            if (visibleBar().size <= 2) return
            barHidden = barHidden + id
        }
        saveMenus()
    }
    fun chooseFontSize(v: Int) { fontSize = v; edit { putInt("font_size", v) } }
    fun chooseIconStyle(v: Int) { iconStyle = v; edit { putInt("icon_style", v) } }

    fun init(context: Context) {
        val c = context.applicationContext
        appContext = c
        val p = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        themeMode = p.getInt("theme_mode", THEME_SYSTEM)
        barStyle = p.getInt("bar_style", BAR_CLASSIC)
        searchStyle = p.getInt("search_style", SEARCH_GLASS)
        recentSearches = p.getBoolean("recent_searches_on", true)
        fontSize = p.getInt("font_size", 1).coerceIn(0, 3)
        iconStyle = p.getInt("icon_style", ICON_OUTLINED).coerceIn(0, 2)
        drawerOrder = loadOrder(p, "drawer_order", DRAWER_IDS)
        drawerHidden = loadSet(p, "drawer_hidden", "")
        barOrder = loadOrder(p, "bar_order", BAR_IDS)
        barHidden = loadSet(p, "bar_hidden", "alarms")
    }

    private fun edit(block: android.content.SharedPreferences.Editor.() -> Unit) {
        appContext?.getSharedPreferences(FILE, Context.MODE_PRIVATE)?.edit()?.apply(block)?.apply()
    }

    /** Settings opens as a full-screen layer above the whole app, so a choice made inside it cannot close it. */
    var settingsOpen by mutableStateOf(false); private set
    var syncRequest by mutableStateOf(false); private set
    fun openSettings() { settingsOpen = true }
    fun closeSettings() { settingsOpen = false }
    fun requestSync() { settingsOpen = false; syncRequest = true }
    fun clearSyncRequest() { syncRequest = false }

    fun chooseThemeMode(v: Int) { themeMode = v; edit { putInt("theme_mode", v) } }
    fun chooseBarStyle(v: Int) { barStyle = v; edit { putInt("bar_style", v) } }
    fun chooseSearchStyle(v: Int) { searchStyle = v; edit { putInt("search_style", v) } }
    fun chooseRecentSearches(v: Boolean) { recentSearches = v; edit { putBoolean("recent_searches_on", v) } }
}
