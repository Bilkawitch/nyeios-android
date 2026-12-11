package ru.nya.nyeios

import android.app.Application
import ru.nya.nyeios.data.autoupdate.AutoUpdateScheduler
import ru.nya.nyeios.data.autoupdate.AutoUpdateSettingsStore
import ru.nya.nyeios.data.floormap.FloorMapRepository
import ru.nya.nyeios.data.update.AppUpdateScheduler
import ru.nya.nyeios.ui.language.LanguageManager

/**
 * Точка инициализации процесса приложения.
 *
 * - [LanguageManager]: уведомления о напоминаниях и восстановление будильников поднимают процесс
 *   без `Activity`, поэтому локаль нужно выставлять здесь, а не в `MainActivity`.
 * - [FloorMapRepository]: поэтажные карты читаются из asset-файлов `floor_<n>_map.json`
 *   (плюс PNG-подложка `floor_<n>`), поэтому правка плана больше не требует изменения кода.
 * - [AppUpdateScheduler]: фоновая проверка обновлений приложения раз в час; постановка
 *   идемпотентна (KEEP), поэтому безопасна при поднятии процесса любым путём.
 * - [AutoUpdateScheduler]: сверка периодической работы автообновления данных с сохранённым
 *   конфигом, чтобы дефолт «включено» срабатывал без открытия настроек; явно выключенное
 *   пользователем значение при этом уважается (планировщик отменяет работу).
 */
class NyEiosApp : Application() {

    override fun onCreate() {
        super.onCreate()
        LanguageManager.init(this)
        LanguageManager.applyProcessLocale()
        FloorMapRepository.initialize(this)
        AppUpdateScheduler.schedule(this)
        AutoUpdateScheduler.sync(this, AutoUpdateSettingsStore.getInstance(this).config.value)
    }
}
