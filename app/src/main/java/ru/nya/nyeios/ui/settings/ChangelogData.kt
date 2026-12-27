package ru.nya.nyeios.ui.settings

import ru.nya.nyeios.data.AppLocale

data class ChangelogSection(
    val title: String,
    val items: List<String>
)

data class ChangelogVersion(
    val version: String,
    val releaseDate: String,
    val isLatest: Boolean = false,
    val sections: List<ChangelogSection>
)

object ChangelogHistory {
    val releases: List<ChangelogVersion>
        get() = listOf(
            ChangelogVersion(
                version = "0.5.2",
                releaseDate = "27.12.2026",
                isLatest = true,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("ОБМЕН ПО QR", "QR EXCHANGE"),
                        items = listOf(
                            AppLocale.pick(
                                "Добавил экспериментальную функцию обмена расписанием и баллами между пользователями NyEIOS",
                                "Added an experimental feature for exchanging schedules and scores between NyEIOS users"
                            )
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("РАСПИСАНИЕ", "SCHEDULE"),
                        items = listOf(
                            AppLocale.pick(
                                "Добавил экспорт расписания в PDF по кнопке",
                                "Added schedule export to PDF via a button"
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.5.1",
                releaseDate = "23.12.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("МОНИТОРИНГ ЭИОС", "EIOS MONITORING"),
                        items = listOf(
                            AppLocale.pick(
                                "Заменил источник данных о стабильности \"сервиса\", теперь быстрее",
                                "Replaced the service stability data source, now faster"
                            )
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("БРС", "CURRICULUM"),
                        items = listOf(
                            AppLocale.pick(
                                "Экран БРС теперь показывает, если у вас в ближайшее время зачет",
                                "The BRS screen now shows if you have an upcoming credit"
                            ),
                            AppLocale.pick(
                                "На экране БРС теперь можно добавлять заметки к зачетам",
                                "You can now add notes to credits on the BRS screen"
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.5.0",
                releaseDate = "13.12.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("АВТООБНОВЛЕНИЕ", "AUTO-UPDATE"),
                        items = listOf(
                            AppLocale.pick(
                                "Я забыл целый worktree 3 версии назад. Я вернул: фоновая проверка обновлений приложения раз в час с уведомлением, автообновление данных теперь включено по умолчанию (раз в 6 часов), а уже найденное обновление не теряется, если проверка временно недоступна.",
                                "I forgot a whole worktree from three versions ago. I brought it back: hourly background app-update checks with a notification, data auto-update now on by default (every 6 hours), and an already-found update is no longer lost when a check is temporarily unavailable."
                            )
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("УВЕДОМЛЕНИЯ", "NOTIFICATIONS"),
                        items = listOf(
                            AppLocale.pick(
                                "Если уведомления выключены, после входа под расписанием появляется плашка с кнопкой перехода в системные настройки уведомлений.",
                                "If notifications are off, a banner appears under the schedule after login with a button to open the system notification settings."
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.4.8",
                releaseDate = "12.12.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("ПОИСК ПРЕПОДАВАТЕЛЯ", "TEACHER SEARCH"),
                        items = listOf(
                            AppLocale.pick(
                                "Продолжаем полировать Поиск преподавателя. Теперь быстрее и аккуратнее.",
                                "Continuing to polish Teacher Search. Now faster and gentler."
                            ),
                            AppLocale.pick(
                                "При первом открытии поиска преподавателя теперь показывается предупреждение: функция читает большой объём данных с сайта вуза, поэтому возможны ограничения и баны по IP и учётной записи — использование на свой страх и риск.",
                                "Teacher Search now shows a warning on first open: the feature reads a large amount of data from the university site, so rate limits and IP/account bans are possible — use at your own risk."
                            )
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("АВТООБНОВЛЕНИЕ", "AUTO-UPDATE"),
                        items = listOf(
                            AppLocale.pick(
                                "Перенастроил поломанную в прошлых версиях систему авто-обновления с сайта. Теперь работает.",
                                "Retuned the site auto-update system that was broken in previous versions. It works now."
                            )
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("НАСТРОЙКИ", "SETTINGS"),
                        items = listOf(
                            AppLocale.pick(
                                "Парочка переименований в шторке настроек, для читаемости.",
                                "A couple of renames in the settings sheet, for readability."
                            ),
                            AppLocale.pick(
                                "Починил неработающие переключатели интерфейса в настройках.",
                                "Fixed the broken interface toggles in settings."
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.4.7",
                releaseDate = "11.12.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("ПРОИЗВОДИТЕЛЬНОСТЬ", "PERFORMANCE"),
                        items = listOf(
                            AppLocale.pick(
                                "Оптимизация интерфейса и подгрузок: холодный старт ускорился примерно в четыре раза, убраны подвисания первых кадров, а загрузка кэша, сессии и служебных данных больше не блокирует главный поток.",
                                "Interface and loading optimizations: cold start is roughly four times faster, first-frame hitches are gone, and cache, session and service data no longer block the main thread."
                            )
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("ИНТЕРФЕЙС", "INTERFACE"),
                        items = listOf(
                            AppLocale.pick(
                                "Чуть-чуть почище сделал сам интерфейс: повторное нажатие на «Настройки» теперь закрывает шторку настроек, фон шторки совпадает с общим фоном приложения, а все обводки в ней стали тоньше.",
                                "Tidied up the interface a bit: tapping “Settings” again now closes the settings sheet, the sheet background matches the app background, and all of its borders are thinner."
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.4.6",
                releaseDate = "11.12.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("ПОИСК ПРЕПОДАВАТЕЛЯ", "TEACHER SEARCH"),
                        items = listOf(
                            AppLocale.pick(
                                "Чуть оптимизировал поиск преподавателя.",
                                "Slightly optimized Teacher Search."
                            )
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("УВЕДОМЛЕНИЯ", "NOTIFICATIONS"),
                        items = listOf(
                            AppLocale.pick(
                                "Починил уведомления.",
                                "Fixed notifications."
                            )
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("РАСПИСАНИЕ", "SCHEDULE"),
                        items = listOf(
                            AppLocale.pick(
                                "Добавил трекер прогресса пары и перемены: внизу карточки пары — полоса прогресса, сколько времени прошло и сколько осталось; до начала пары идёт отсчёт, завершённая пара остаётся на 100%, а прогресс перерыва после его конца исчезает полностью.",
                                "Added a progress tracker for lessons and breaks: the bottom of a lesson card now shows a progress bar plus elapsed and remaining time; before a lesson it counts down to the start, a finished lesson stays at 100%, and a finished break's progress disappears completely."
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.4.5",
                releaseDate = "10.12.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("БРС", "GRADES"),
                        items = listOf(
                            AppLocale.pick(
                                "Добавил «целевой балл» в БРС. Зачёты — от 51 балла, предметы с оценкой и экзамены — 51 или 68; настраивается в Настройки → Главная → «Целевая оценка» (по умолчанию цель «4» — 68 баллов).",
                                "Added a “target score” to Grades. Pass/fail credits start at 51 points, graded subjects and exams are 51 or 68; configured in Settings → Main → “Target grade” (the default goal “4” means 68 points)."
                            )
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("ПОИСК ПРЕПОДАВАТЕЛЯ", "TEACHER SEARCH"),
                        items = listOf(
                            AppLocale.pick(
                                "Добавил функцию «Поиск преподавателя»: приложение парсит расписание всех групп и ищет, где и когда — сегодня или в выбранный день — пары у нужного преподавателя, с аудиторией и маршрутом на карте этажа.",
                                "Added Teacher Search: the app parses every group's schedule and finds where and when — today or on a chosen day — the teacher you need has lessons, with the room and a route on the floor map."
                            )
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("НАСТРОЙКИ", "SETTINGS"),
                        items = listOf(
                            AppLocale.pick(
                                "Обилие кнопок вынудило поменять интерфейс настроек: теперь по кнопке «Настройки» снизу выезжает список пунктов, тема и язык выбираются панелью слева, а история баллов и поиск преподавателя — там же.",
                                "The abundance of buttons forced a settings redesign: tapping “Settings” now slides up a list of items at the bottom, Theme and Language open a panel on the left, and score history and teacher search live there too."
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.4.4",
                releaseDate = "27.11.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("БРС", "GRADES"),
                        items = listOf(
                            AppLocale.pick(
                                "Кнопка «История» в шапке БРС: общий график баллов по всем предметам и японские свечи по каждому предмету с датами.",
                                "A “History” button in the BRS header: a shared score chart for all subjects and Japanese candlestick charts per subject with dates."
                            ),
                            AppLocale.pick(
                                "История баллов записывается автоматически при каждом обновлении БРС; экспорт и импорт — в Настройках → «Общем».",
                                "Grade history is recorded automatically on every grade refresh; export and import live in Settings → General."
                            )
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("ОБУЧЕНИЕ", "ONBOARDING"),
                        items = listOf(
                            AppLocale.pick(
                                "Дополнил обучалку: шаг про историю баллов и шаг про повторное прохождение. Пройдите её снова: Настройки → Общее → внизу страницы «Повторить обучение».",
                                "Extended the app tour with a score-history step and a step about replaying the tour. Replay it: Settings → General → “Replay app tour” at the bottom of the page."
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.4.3",
                releaseDate = "26.11.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("СОСТОЯНИЕ СЕРВИСА", "SERVICE STATUS"),
                        items = listOf(
                            AppLocale.pick(
                                "Добавил защиту на случай если мой сервак упадет и sttpage будет возвращать устаревшие данные. Теперь приложение такие данные просто будет благополучно игнорировать.",
                                "Added protection for the case when my server goes down and sttpage keeps returning stale data. The app now simply ignores such data."
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.4.2",
                releaseDate = "26.11.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("РАСПИСАНИЕ", "SCHEDULE"),
                        items = listOf(
                            AppLocale.pick(
                                "[экспериментально] Приложение показывает, что изменилось (если изменилось) после обновления расписания: метки на днях и парах, изменения баллов БРС и точки на вкладках. Метки исчезают после просмотра.",
                                "[experimental] The app now shows what has changed (if anything) since the schedule was refreshed: markers on days and lessons, grade changes and tab dots. Markers disappear once seen."
                            )
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("АВТООБНОВЛЕНИЕ", "AUTO-UPDATE"),
                        items = listOf(
                            AppLocale.pick(
                                "Долгое нажатие на кнопку обновления вызывает меню «Автообновления», где можно включить автоматическое обновление расписания и БРС в фоновом режиме и настроить уведомления.",
                                "Long-press the refresh button to open the Auto-update menu: enable background schedule and grade refresh and configure notifications."
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.4.1",
                releaseDate = "26.11.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("КАРТА КОРПУСА", "FLOOR MAP"),
                        items = listOf(
                            AppLocale.pick(
                                "Карта 4 этажа обновлена по новому плану: кабинеты 436, 438 и 440 сдвинуты, между 436 и 432 добавлен кабинет 434.",
                                "Updated the 4th floor map to the new plan: rooms 436, 438 and 440 shifted, and room 434 added between 436 and 432."
                            )
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("ПОД КАПОТОМ", "UNDER THE HOOD"),
                        items = listOf(
                            AppLocale.pick(
                                "Схемы этажей вынесены в отдельные файлы карты (JSON + PNG): теперь план этажа правится как данные, без изменений кода навигатора.",
                                "Floor plans moved to separate map files (JSON + PNG): a floor layout can now be edited as data, without touching navigation code."
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.4.0",
                releaseDate = "25.11.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("ОБУЧЕНИЕ", "ONBOARDING"),
                        items = listOf(
                            AppLocale.pick(
                                "Добавлено пошаговое знакомство с приложением при первом запуске (14 шагов по всем вкладкам с подсветкой элементов, стрелками и кнопкой пропуска), а также кнопка повтора обучения в Настройках.",
                                "Added a 14-step first-run walkthrough across all tabs with spotlight cutouts, arrows, and skip support, plus a replay option in Settings."
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.3.6",
                releaseDate = "25.11.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("КАРТА КОРПУСА", "FLOOR MAP"),
                        items = listOf(
                            AppLocale.pick(
                                "Исправлена карта 4 этажа: убран несуществующий кабинет 434, кабинеты 436, 438 и 440 смещены на правильные места.",
                                "Fixed the 4th floor map: removed non-existent room 434 and shifted rooms 436, 438, and 440 to their correct positions."
                            )
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("ОБЪЯВЛЕНИЕ", "ANNOUNCEMENT"),
                        items = listOf(
                            AppLocale.pick(
                                "Добавлена плашка с просьбой о помощи со схемами кабинетов для 1, 2 этажей и других корпусов.",
                                "Added a banner asking users for help with room layout schemes for floors 1, 2, and other buildings."
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.3.5",
                releaseDate = "18.11.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("НАПОМИНАНИЯ", "REMINDERS"),
                        items = listOf(
                            AppLocale.pick(
                                "Добавил «Напоминалки»: можно ставить себе напоминание на определённую дату и время по домашнему заданию. Ставится в заметках конкретной пары. Все напоминалки теперь видны на месте, где было воскресенье.",
                                "Added reminders: set a reminder for a specific date and time for homework. Created from the notes of a particular lesson. All reminders are now shown where Sunday used to be."
                            )
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("РАСПИСАНИЕ", "SCHEDULE"),
                        items = listOf(
                            AppLocale.pick(
                                "Теперь можно переключать дни недели свайпами влево и вправо.",
                                "Days can now be switched with left and right swipes."
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.3.4",
                releaseDate = "16.11.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("СОСТОЯНИЕ СЕРВИСА", "SERVICE STATUS"),
                        items = listOf(
                            AppLocale.pick(
                                "Теперь есть проверка доступности через Github даже вне локалки",
                                "Availability checks via GitHub now work even outside the local network"
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.3.3",
                releaseDate = "16.11.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("СОСТОЯНИЕ СЕРВИСА", "SERVICE STATUS"),
                        items = listOf(
                            AppLocale.pick(
                                "Добавил бета фичу которая тыкает мой сервер и, если мой сервер ответит, сообщает нынешнее состояние \"сервиса\" (работает - загружен - не работает) без проверок на устройстве. Пока что работает только в рамках локальной сети, кто знает - тот знает.",
                                "Added a beta feature that pings my server and, if my server responds, reports the current state of the \"service\" (working - overloaded - not working) without on-device checks. For now it works only within the local network; those who know, know."
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.3.2",
                releaseDate = "12.11.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("ЗАМЕТКИ И ДЗ", "NOTES & HOMEWORK"),
                        items = listOf(
                            AppLocale.pick(
                                "Поправил баг с вылетом, когда приложение в заметках встречает 2 одновременных параллельных пары в потоке и ломается на идентификаторах",
                                "Fixed a crash when the notes screen meets two parallel stream lessons and fails on duplicate identifiers"
                            )
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("РАСПИСАНИЕ", "SCHEDULE"),
                        items = listOf(
                            AppLocale.pick(
                                "КРАЙНЕ тестовая функция определения типа пары - пара группы, подгруппы, или потоковая.",
                                "HIGHLY experimental lesson type detection: group, subgroup or stream lesson."
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.3.1",
                releaseDate = "28.10.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("ЗАМЕТКИ И ДЗ", "NOTES & HOMEWORK"),
                        items = listOf(
                            AppLocale.pick(
                                "Вроде как поправил баг с самокопированием заметок.",
                                "Seems the note self-copying bug is fixed."
                            ),
                            AppLocale.pick(
                                "Теперь можно добавлять картинки к заметкам",
                                "You can now add images to notes"
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.3.0",
                releaseDate = "19.10.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("ЗАМЕТКИ И ДЗ", "NOTES & HOMEWORK"),
                        items = listOf(
                            AppLocale.pick(
                                "Добавил текстовый редактор заметок",
                                "Added rich-text editor for notes"
                            ),
                            AppLocale.pick(
                                "Добавил заметки для дз. Есть 2 типа:\n" +
                                    "• Кнопка в правом верхнем углу пары — открывает задания именно на эту пару (долгое нажатие — предпросмотр)\n" +
                                    "• Свайп снизу вверх по направляющим стрелкам — открывает общие записи на неделю, текущая неделя выделена цветом. Тап по паре в этом виде открывает редактор соответствующей пары",
                                "Added homework notes with 2 access modes:\n" +
                                    "• Button in top-right corner of lesson card opens per-lesson notes (long press opens quick preview)\n" +
                                    "• Swipe-up handle opens weekly notebook with current week highlighted. Tapping a lesson opens its editor"
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.2.9",
                releaseDate = "05.10.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("РАСПИСАНИЕ", "SCHEDULE"),
                        items = listOf(
                            AppLocale.pick(
                                "Исправлен глупый баг когда время начала пары читалось как номер пары, выдавая перлы по типу 12й пары за день",
                                "Fixed a bug where lesson start time was parsed as lesson number, causing incorrect lesson numbering"
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.2.8a",
                releaseDate = "30.09.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("РАСПИСАНИЕ", "SCHEDULE"),
                        items = listOf(
                            AppLocale.pick(
                                "Быстрый фикс парсера типа аудитории",
                                "Quick fix for classroom type parser"
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.2.8",
                releaseDate = "30.09.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("ИНТЕРФЕЙС", "INTERFACE"),
                        items = listOf(
                            AppLocale.pick(
                                "Теперь в темах семейства YoRHa нормальный bottombar",
                                "YoRHa family themes now have a proper bottom navigation bar"
                            ),
                            AppLocale.pick(
                                "В NyC теперь красивые экраны логина и все настройки",
                                "NyC now features beautiful login screens and completely redesigned settings"
                            ),
                            AppLocale.pick(
                                "Новый логотип ура",
                                "New app and theme logos"
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.2.7",
                releaseDate = "29.09.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("ИНТЕРФЕЙС", "INTERFACE"),
                        items = listOf(
                            AppLocale.pick(
                                "БОЛЬШЕ фиксов интерфейса богу фиксов интерфейса",
                                "MORE UI fixes to the god of UI fixes"
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.2.6a",
                releaseDate = "29.09.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("ИНТЕРФЕЙС", "INTERFACE"),
                        items = listOf(
                            AppLocale.pick(
                                "Некоторые остаточные багфиксы в интерфейсе",
                                "Some residual UI bug fixes"
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.2.6",
                releaseDate = "28.09.2026",
                isLatest = false,
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("РАСПИСАНИЕ", "SCHEDULE"),
                        items = listOf(
                            AppLocale.pick(
                                "Починил парсинг расписания сломанный в последнем обновлении",
                                "Fixed the schedule parsing that broke in the last update"
                            )
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("СЕТЕВЫЕ ЛОГИ", "NETWORK LOGS"),
                        items = listOf(
                            AppLocale.pick(
                                "В сетевых логах к ответам сервера добавил кнопку, которая копирует в буфер обмена сырой HTML ответ сервера, чтобы такие ошибки пасинга больше не повторялись",
                                "Added a button to the server responses in the network logs that copies the raw HTML of the server response to the clipboard, so parsing errors like that never happen again"
                            )
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("ЛОКАЛИЗАЦИЯ", "LOCALIZATION"),
                        items = listOf(
                            AppLocale.pick(
                                "Сделал английскую локализацию, прошерстив 70% кодовой базы. Потому что могу. И хочу.",
                                "Implemented English localization after going through 70% of the codebase. Because I can. And I want to."
                            )
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.2.5",
                releaseDate = "27.09.2026",
                sections = listOf(
                    ChangelogSection(                        title = AppLocale.pick("СЕТЕВАЯ ДИАГНОСТИКА", "NETWORK DIAGNOSTICS"),
                        items = listOf(
                            AppLocale.pick(
                                "Полировка диагностики сайта сервиса в настройках: проверка эндпоинтов теперь выполняется поочередно с индикацией очереди, живым таймером и понятным статусом.",
                                "Service-site diagnostics polished in Settings: endpoint checks now run one by one with queue indication, a live timer and a clear status."
                            ),
                            AppLocale.pick("Выпадающий журнал запроса (drop-out): по клику на любой эндпоинт открываются машинные сырые логи с заголовками, телом и кнопкой копирования.", "Drop-out request log: tapping any endpoint reveals raw machine logs with headers, body and a copy button."),
                            AppLocale.pick("Таймаут проверки эндпоинтов сокращен с 45 секунд до 15 секунд.", "Endpoint check timeout shortened from 45 seconds to 15 seconds.")
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("ВКЛАДКА ВЕРСИЙ", "VERSIONS TAB"),
                        items = listOf(
                            AppLocale.pick("Починены недостающие версии в истории изменений во вкладке версий.", "Missing versions restored in the change history of the versions tab.")
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.2.4",
                releaseDate = "27.09.2026",
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("ТЕМЫ ОФОРМЛЕНИЯ", "THEMES"),
                        items = listOf(
                            AppLocale.pick("Новая тема NyC-modern: заметное отклонение от основной эстетики YoRHa.", "New NyC-modern theme: a noticeable departure from the main YoRHa aesthetic."),
                            AppLocale.pick("Новая тема YoRHa Retro.", "New YoRHa Retro theme.")
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("СЕТЕВАЯ ДИАГНОСТИКА И СБОИ", "NETWORK DIAGNOSTICS AND FAILURES"),
                        items = listOf(
                            AppLocale.pick("Приложение умеет понимать, когда упал не интернет, а сайт сервиса, в связи с чем выводит понятное сообщение.", "The app can tell when the service website is down rather than your internet, and shows a clear message."),
                            AppLocale.pick("Так как сайт всегда отдает 200, логи теперь разделяют «нормальные» 200 и «ошибки» 200.", "Because the site always returns 200, logs now separate “normal” 200s from “error” 200s."),
                            AppLocale.pick("В настройках добавлена проверка доступности основных эндпоинтов (Расписание, Лента, БРС) с живым отсчетом, таймаутом 15с и раскрываемым журналом логов.", "Settings gained availability checks for the main endpoints (Schedule, Feed, BRS) with a live countdown, a 15 s timeout and an expandable log.")
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("РАСПИСАНИЕ ЗАНЯТИЙ", "CLASS SCHEDULE"),
                        items = listOf(
                            AppLocale.pick("Показывается количество пар за день, считается суммарное учебное время и длительность перемен между парами.", "The lesson count per day is shown, along with total study time and the length of breaks between lessons.")
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.2.3",
                releaseDate = "26.09.2026",
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("ШЛЮЗ АВТОРИЗАЦИИ И СЕТЕВАЯ ОПТИМИЗАЦИЯ", "AUTHORIZATION GATE AND NETWORK OPTIMIZATION"),
                        items = listOf(
                            AppLocale.pick("Состояние NotLoggedIn: при отсутствии авторизации сетевые вызовы к порталу ЭИОС полностью заблокированы для предотвращения спама ошибками.", "NotLoggedIn state: without authorization, network calls to the EIOS portal are fully blocked to prevent a flood of errors."),
                            AppLocale.pick("Полноэкранный барьер авторизации при первом запуске приложения до успешного входа (с доступом к шторке сетевых логов).", "Full-screen authorization gate on first launch until a successful sign-in (with access to the network log sheet)."),
                            AppLocale.pick("Блокировка кнопки профиля в шапке приложения в неавторизованном состоянии.", "The profile button in the app header is disabled while signed out.")
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("УНИФИКАЦИЯ ИНТЕРФЕЙСА (NIER: AUTOMATA / YORHA)", "UI UNIFICATION (NIER: AUTOMATA / YORHA)"),
                        items = listOf(
                            AppLocale.pick("Карточки ошибок и пустых состояний в «Живой ленте» и «БРС» приведены к строгому стилю тактических панелей NieR с тонкой 1dp обводкой.", "Error and empty-state cards in the Live Feed and BRS now follow the strict NieR tactical-panel style with a thin 1 dp outline."),
                            AppLocale.pick("Удалена нефункциональная кнопка принудительного обновления из шапки экрана «Настройки».", "Removed the non-functional force-refresh button from the Settings header.")
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("РАСПИСАНИЕ ЗАНЯТИЙ", "CLASS SCHEDULE"),
                        items = listOf(
                            AppLocale.pick("Постоянная синяя полоска-индикатор текущего дня недели («Сегодня») в верхней части селектора дней расписания.", "A persistent blue indicator bar for the current weekday (“Today”) above the schedule day selector.")
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("НАСТРОЙКИ // ЦЕНТР РЕЛИЗОВ", "SETTINGS // RELEASE CENTER"),
                        items = listOf(
                            AppLocale.pick("Новая вкладка «ВЕРСИЯ» в окне настроек с отображением статуса актуальности, ручной проверкой обновлений и историей изменений.", "New “VERSION” tab in Settings showing update status, manual update checks and the change history.")
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.2.2",
                releaseDate = "24.09.2026",
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("ИНДИКАЦИЯ СИНХРОНИЗАЦИИ", "SYNC INDICATION"),
                        items = listOf(
                            AppLocale.pick("3-позиционный треугольник статуса кэша: зеленый (<5 мин), янтарный (5–30 мин) и красный (>30 мин).", "Three-position cache status triangle: green (<5 min), amber (5–30 min) and red (>30 min)."),
                            AppLocale.pick("Мигающая инверсная квадратная анимация кнопки обновления при устаревании кэша (>30 мин).", "Blinking inverted square animation on the refresh button once the cache goes stale (>30 min).")
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("ГЕОМЕТРИЯ И ИКОНКИ YORHA", "YORHA GEOMETRY AND ICONS"),
                        items = listOf(
                            AppLocale.pick("Замена системных эмодзи в окне авторизации и диалогах на векторные Material-иконки.", "System emoji in the authorization screen and dialogs replaced with vector Material icons."),
                            AppLocale.pick("Строгие прямоугольные углы 0.dp для всех выпадающих шторок и полей ввода.", "Strict 0.dp square corners for all bottom sheets and input fields.")
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.2.1",
                releaseDate = "24.09.2026",
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("СЕТЕВАЯ ДИАГНОСТИКА", "NETWORK DIAGNOSTICS"),
                        items = listOf(
                            AppLocale.pick("Экран настроек с замером TCP RTT пинга до сервера eios.gukolomna.ru, времени последнего GET-запроса и определением WAN/LAN IP.", "Settings screen that measures TCP RTT ping to eios.gukolomna.ru, the time of the last GET request and WAN/LAN IP detection."),
                            AppLocale.pick("Отслеживание лимита GitHub API (60 запросов/час) с распознаванием VPN.", "GitHub API rate limit tracking (60 requests/hour) with VPN detection.")
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("ТЕМЫ ОФОРМЛЕНИЯ", "THEMES"),
                        items = listOf(
                            AppLocale.pick("Переключатель тем: YoRHa Regular (светлая), YoRHa Night (темная) и YoRHa Black (100% AMOLED).", "Theme switch: YoRHa Regular (light), YoRHa Night (dark) and YoRHa Black (100% AMOLED).")
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("РАСПИСАНИЕ", "SCHEDULE"),
                        items = listOf(
                            AppLocale.pick("Корректная обработка пустых недель расписания.", "Proper handling of empty schedule weeks.")
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.2.0",
                releaseDate = "24.09.2026",
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("РЕДИЗАЙН YORHA OS", "YORHA OS REDESIGN"),
                        items = listOf(
                            AppLocale.pick("Полная переработка UI в стиле NieR: Automata: тактические панели, шрифты Rajdhani и Share Tech Mono.", "Complete UI overhaul in the NieR: Automata style: tactical panels, Rajdhani and Share Tech Mono fonts."),
                            AppLocale.pick("Новые верхняя и нижняя панели, обновленные карточки занятий и ленты.", "New top and bottom bars, refreshed lesson and feed cards.")
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("INDOOR-НАВИГАЦИЯ", "INDOOR NAVIGATION"),
                        items = listOf(
                            AppLocale.pick("Векторная интерактивная карта 3 и 4 этажей главного корпуса с точной привязкой дверей.", "Vector interactive map of floors 3 and 4 of the main building with precise door anchoring."),
                            AppLocale.pick("Автоматическая межэтажная трассировка маршрутов с выбором ближайшей лестницы.", "Automatic cross-floor route tracing that picks the nearest staircase.")
                        )
                    ),
                    ChangelogSection(
                        title = AppLocale.pick("СИСТЕМА ОБНОВЛЕНИЙ", "UPDATE SYSTEM"),
                        items = listOf(
                            AppLocale.pick("Автоматическая очистка устаревших APK из локального хранилища устройства.", "Automatic cleanup of outdated APKs from the device's local storage.")
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.1.4a",
                releaseDate = "24.09.2026",
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("ОБНОВЛЕНИЯ И ВЕРСИОНИРОВАНИЕ", "UPDATES AND VERSIONING"),
                        items = listOf(
                            AppLocale.pick("Динамическое чтение версии приложения через PackageManager в Runtime.", "Runtime reading of the app version through PackageManager."),
                            AppLocale.pick("Условные запросы через HTTP 304 (ETag) для экономии лимитов GitHub API.", "Conditional requests over HTTP 304 (ETag) to save GitHub API quota.")
                        )
                    )
                )
            ),
            ChangelogVersion(
                version = "0.1.0",
                releaseDate = "21.09.2026",
                sections = listOf(
                    ChangelogSection(
                        title = AppLocale.pick("НАВИГАТОР ГЛАВНОГО КОРПУСА", "MAIN BUILDING NAVIGATOR"),
                        items = listOf(
                            AppLocale.pick("Первая версия поэтажной векторной схемы 4 этажа главного корпуса ГСГУ.", "First version of the vector floor plan for floor 4 of the GSGU main building."),
                            AppLocale.pick("Алгоритм построения пешеходного маршрута от кабинета к кабинету.", "Walking-route algorithm from room to room.")
                        )
                    )
                )
            )
        )
}
