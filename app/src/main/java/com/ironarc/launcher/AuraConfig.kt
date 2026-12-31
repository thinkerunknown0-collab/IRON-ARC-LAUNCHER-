package com.ironarc.launcher

import android.content.Context
import android.graphics.Color
import org.json.JSONArray

enum class HeroTheme(
    val displayName: String,
    val primaryHex: String,
    val secondaryHex: String,
    val coreHex: String,
    val metalHex: String
) {
    DOOMSDAY("Avengers: Doomsday", "#39FF14", "#0E4D19", "#C8FFB8", "#262C30"),
    THOR("Thor: Stormbreaker", "#00E5FF", "#15386B", "#E0F7FF", "#5E6E7A"),
    SPIDERMAN("Spider-Man: Brand New Day", "#FF1744", "#0D2559", "#FF8A80", "#1E222B"),
    CAPTAIN("Captain America", "#2979FF", "#D50000", "#FFFFFF", "#37474F"),
    IRONMAN("Iron Man: Mark VI", "#00F0FF", "#FFAB00", "#E0FFFF", "#3E2723"),
    KUNG_FU_PANDA("Kung Fu Panda", "#FFD600", "#00C853", "#FFF9C4", "#2E2417");

    companion object {
        fun fromName(name: String?): HeroTheme {
            return values().firstOrNull { it.name == name } ?: DOOMSDAY
        }
    }
}

enum class GestureAction(val label: String) {
    APP_DRAWER("Open App Drawer"),
    SOLUTION_VOICE("Summon SOLUTION"),
    CONTROL_DECK("Open Control Deck"),
    FLASHLIGHT("Toggle Flashlight"),
    NEXT_THEME("Cycle Hero Theme"),
    LAUNCH_APP("Launch Custom App"),
    NONE("Do Nothing");

    companion object {
        fun fromName(name: String?, fallback: GestureAction): GestureAction {
            return values().firstOrNull { it.name == name } ?: fallback
        }
    }
}

class AuraConfig(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        "iron_arc_os_prefs",
        Context.MODE_PRIVATE
    )

    // --- THEME & COLOR ENGINE ---
    var currentTheme: HeroTheme
        get() = HeroTheme.fromName(prefs.getString("hero_theme", HeroTheme.DOOMSDAY.name))
        set(value) = prefs.edit().putString("hero_theme", value.name).apply()

    var useCustomColors: Boolean
        get() = prefs.getBoolean("use_custom_colors", false)
        set(value) = prefs.edit().putBoolean("use_custom_colors", value).apply()

    var customPrimaryColor: Int
        get() = prefs.getInt("custom_primary", Color.parseColor("#39FF14"))
        set(value) = prefs.edit().putInt("custom_primary", value).apply()

    var customSecondaryColor: Int
        get() = prefs.getInt("custom_secondary", Color.parseColor("#0E4D19"))
        set(value) = prefs.edit().putInt("custom_secondary", value).apply()

    var customCoreColor: Int
        get() = prefs.getInt("custom_core", Color.parseColor("#C8FFB8"))
        set(value) = prefs.edit().putInt("custom_core", value).apply()

    val primaryColor: Int
        get() = if (useCustomColors) customPrimaryColor else Color.parseColor(currentTheme.primaryHex)

    val secondaryColor: Int
        get() = if (useCustomColors) customSecondaryColor else Color.parseColor(currentTheme.secondaryHex)

    val coreColor: Int
        get() = if (useCustomColors) customCoreColor else Color.parseColor(currentTheme.coreHex)

    val metalColor: Int
        get() = Color.parseColor(currentTheme.metalHex)

    fun cycleNextTheme(): HeroTheme {
        val list = HeroTheme.values()
        val next = list[(currentTheme.ordinal + 1) % list.size]
        useCustomColors = false
        currentTheme = next
        return next
    }

    // --- PROGRAMMABLE CORE GESTURES ---
    var singleTapAction: GestureAction
        get() = GestureAction.fromName(prefs.getString("tap_single", null), GestureAction.APP_DRAWER)
        set(value) = prefs.edit().putString("tap_single", value.name).apply()

    var singleTapAppPkg: String
        get() = prefs.getString("tap_single_pkg", "") ?: ""
        set(value) = prefs.edit().putString("tap_single_pkg", value).apply()

    var doubleTapAction: GestureAction
        get() = GestureAction.fromName(prefs.getString("tap_double", null), GestureAction.SOLUTION_VOICE)
        set(value) = prefs.edit().putString("tap_double", value.name).apply()

    var doubleTapAppPkg: String
        get() = prefs.getString("tap_double_pkg", "") ?: ""
        set(value) = prefs.edit().putString("tap_double_pkg", value).apply()

    var longPressAction: GestureAction
        get() = GestureAction.fromName(prefs.getString("tap_long", null), GestureAction.CONTROL_DECK)
        set(value) = prefs.edit().putString("tap_long", value.name).apply()

    var longPressAppPkg: String
        get() = prefs.getString("tap_long_pkg", "") ?: ""
        set(value) = prefs.edit().putString("tap_long_pkg", value).apply()

    // --- SOLUTION AI & MEMORY VAULT ---
    var solutionApiKey: String
        get() = prefs.getString("solution_api_key", "") ?: ""
        set(value) = prefs.edit().putString("solution_api_key", value.trim()).apply()

    var handsFreeEnabled: Boolean
        get() = prefs.getBoolean("solution_hands_free", false)
        set(value) = prefs.edit().putBoolean("solution_hands_free", value).apply()

    fun getMemories(): MutableList<String> {
        val raw = prefs.getString("solution_memories", "[]") ?: "[]"
        val list = mutableListOf<String>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                list.add(arr.getString(i))
            }
        } catch (_: Exception) {}
        return list
    }

    fun addMemory(fact: String) {
        val clean = fact.trim()
        if (clean.isEmpty()) return
        val list = getMemories()
        if (!list.contains(clean)) {
            list.add(clean)
            saveMemories(list)
        }
    }

    fun removeMemory(index: Int) {
        val list = getMemories()
        if (index in list.indices) {
            list.removeAt(index)
            saveMemories(list)
        }
    }

    fun clearMemories() {
        saveMemories(emptyList())
    }

    private fun saveMemories(list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        prefs.edit().putString("solution_memories", arr.toString()).apply()
    }
}
