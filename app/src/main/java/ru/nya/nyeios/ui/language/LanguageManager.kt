package ru.nya.nyeios.ui.language

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

enum class AppLanguage(val code: String, val titleResName: String, val nativeTitle: String) {
    SYSTEM("system", "language_system_title", "По умолчанию (система)"),
    RU("ru", "language_ru_title", "Русский"),
    EN("en", "language_en_title", "English")
}

object LanguageManager {
    // Стартовые флаги (язык/тема/UI/is_logged_in) живут в одном «горячем» файле:
    // одна загрузка с диска на холодном старте вместо нескольких awaitLoadedLocked().
    private const val PREFS_NAME = "nyeios_hot_prefs"
    private const val LEGACY_PREFS_NAME = "nyeios_language_prefs"
    private const val KEY_LANGUAGE = "selected_language"

    @Volatile
    private var initialized = false

    /** Device locale captured before the picker ever overrides [Locale.getDefault]. */
    private val deviceDefaultLocale: Locale = Locale.getDefault()

    var currentLanguage: AppLanguage by mutableStateOf(AppLanguage.SYSTEM)
        private set

    val effectiveLocale: Locale
        get() = localeFor(currentLanguage)

    fun init(context: Context) {
        // Идемпотентно: init зовётся из attachBaseContext, Application.onCreate и
        // MainActivity.onCreate — читаем prefs только в первый раз. Сам вызов из
        // attachBaseContext не убираем: он инициирует фоновую загрузку горячего
        // файла раньше всех остальных читателей.
        if (initialized) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_LANGUAGE)) {
            val legacy = context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
            val legacyValue = legacy.getString(KEY_LANGUAGE, null)
            if (legacyValue != null) {
                prefs.edit().putString(KEY_LANGUAGE, legacyValue).apply()
            }
        }
        val saved = prefs.getString(KEY_LANGUAGE, AppLanguage.SYSTEM.code)
        currentLanguage = resolvedLanguage(saved)
        initialized = true
    }

    /**
     * Отображение сохранённого кода языка в [AppLanguage]. Вынесено в чистую функцию,
     * чтобы правила разбора настройки покрывались JVM-тестом, а не только UI.
     */
    fun resolvedLanguage(savedCode: String?): AppLanguage =
        AppLanguage.entries.firstOrNull { it.code == savedCode } ?: AppLanguage.SYSTEM

    fun setLanguage(context: Context, language: AppLanguage) {
        currentLanguage = language
        // Switches happen in-place (no Activity restart), so the process locale must follow here:
        // data-layer copy resolved through AppLocale has no Activity context of its own.
        applyProcessLocale(language)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, language.code)
            .apply()
    }

    /** Aligns [Locale.getDefault] with the picker without touching stored preferences. */
    fun applyProcessLocale(language: AppLanguage = currentLanguage) {
        Locale.setDefault(localeFor(language))
    }

    fun applyLocaleContext(context: Context, language: AppLanguage = currentLanguage): Context {
        val targetLocale = localeFor(language)
        Locale.setDefault(targetLocale)
        val config = Configuration(context.resources.configuration)
        config.setLocale(targetLocale)
        config.setLayoutDirection(targetLocale)
        return context.createConfigurationContext(config)
    }

    private fun localeFor(language: AppLanguage): Locale = when (language) {
        AppLanguage.RU -> Locale("ru")
        AppLanguage.EN -> Locale("en")
        AppLanguage.SYSTEM -> deviceDefaultLocale
    }
}
