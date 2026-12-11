package ru.nya.nyeios.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ru.nya.nyeios.R

enum class NierThemeMode(
    val id: String,
    val title: String,
    val descResId: Int,
    val logoResId: Int
) {
    REGULAR(
        id = "regular",
        title = "YoRHa Regular",
        descResId = R.string.theme_desc_regular,
        logoResId = R.drawable.logo_yorha_regular
    ),
    NIGHT(
        id = "night",
        title = "YoRHa Night",
        descResId = R.string.theme_desc_night,
        logoResId = R.drawable.logo_yorha_night
    ),
    BLACK(
        id = "black",
        title = "YoRHa Black",
        descResId = R.string.theme_desc_black,
        logoResId = R.drawable.logo_yorha_black
    ),
    RETRO(
        id = "retro",
        title = "YoRHa Retro",
        descResId = R.string.theme_desc_retro,
        logoResId = R.drawable.logo_yorha_retro
    ),
    NYC_MODERN(
        id = "nyc_modern",
        title = "NyC-modern",
        descResId = R.string.theme_desc_nyc_modern,
        logoResId = R.drawable.logo_nyc_modern
    )
}

object ThemeManager {
    // Общий стартовый файл с LanguageManager/UiPreferencesManager (см. LanguageManager).
    private const val PREFS_NAME = "nyeios_hot_prefs"
    private const val LEGACY_PREFS_NAME = "nyeios_theme_prefs"
    private const val KEY_THEME = "selected_theme_mode"

    var currentTheme: NierThemeMode by mutableStateOf(NierThemeMode.REGULAR)
        private set

    fun init(context: Context) {
        UiPreferencesManager.init(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_THEME)) {
            val legacy = context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
            val legacyValue = legacy.getString(KEY_THEME, null)
            if (legacyValue != null) {
                prefs.edit().putString(KEY_THEME, legacyValue).apply()
            }
        }
        val saved = prefs.getString(KEY_THEME, NierThemeMode.REGULAR.id)
        currentTheme = when (saved) {
            NierThemeMode.NIGHT.id -> NierThemeMode.NIGHT
            NierThemeMode.BLACK.id -> NierThemeMode.BLACK
            NierThemeMode.RETRO.id -> NierThemeMode.RETRO
            NierThemeMode.NYC_MODERN.id -> NierThemeMode.NYC_MODERN
            else -> NierThemeMode.REGULAR
        }
    }

    fun setTheme(context: Context, mode: NierThemeMode) {
        currentTheme = mode
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME, mode.id)
            .apply()
    }
}
