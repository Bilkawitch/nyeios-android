package ru.nya.nyeios

import android.app.Application
import androidx.work.Configuration
import ru.nya.nyeios.data.autoupdate.AutoUpdateScheduler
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
 *   Парсинг kicked на IO из этого onCreate; чтения карт до готовности возвращают
 *   null/defaults и не блокируют первый кадр (см. FloorMapRepository).
 * - [Configuration.Provider]: WorkManager инициализируется on-demand при первом
 *   `getInstance` (инициализатор из манифеста вырезан) — БД WorkManager не платится на старте.
 * - [AutoUpdateScheduler.reconcileOnStartup]: сверка периодической работы автообновления
 *   с сохранёнными настройками на старте процесса (тоже асинхронно на IO) — иначе работу,
 *   отменённую извне (force-stop/OEM), нечем было бы восстановить; заодно дефолт «включено»
 *   срабатывает без открытия настроек, а явно выключенное пользователем значение
 *   уважается (планировщик отменяет работу).
 * - [AppUpdateScheduler]: фоновая проверка обновлений приложения раз в час; постановка
 *   идемпотентна (KEEP), поэтому безопасна при поднятии процесса любым путём.
 */
class NyEiosApp : Application(), Configuration.Provider {

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    override fun onCreate() {
        super.onCreate()
        LanguageManager.init(this)
        LanguageManager.applyProcessLocale()
        FloorMapRepository.kickInitializeAsync(this)
        AutoUpdateScheduler.reconcileOnStartup(this)
        AppUpdateScheduler.schedule(this)
    }
}
