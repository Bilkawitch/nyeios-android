package ru.nya.nyeios.data.parser

import org.jsoup.Jsoup
import ru.nya.nyeios.data.model.PublicGroupInfo
import ru.nya.nyeios.data.model.PublicLesson
import java.util.Locale

/**
 * Парсер публичного расписания вуза `gukolomna.ru/studentu/schedule`.
 *
 * Из HTML вытаскиваются список групп (id + факультет/форма обучения) и пары
 * выбранной группы: предмет, тип, подгруппа, преподаватель, аудитория.
 */
object PublicScheduleParser {

    private val AR_ELEMENTS = Regex(
        """arElements\(\s*(\{.*?\})\s*\);""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )

    private val GROUP_ENTRY = Regex(
        """'AcademicGroupCompoundKey':'(?<compound>[^']*)','AcademicGroupName':'(?<name>[^']*)'.*?""" +
            """'Faculty':\{'ReferenceName':'(?<faculty>[^']*)'.*?'ReferenceUID':'(?<facultyUid>[^']*)'.*?""" +
            """'EduForm':\{'ReferenceName':'(?<eduForm>[^']*)'.*?'ReferenceUID':'(?<eduFormUid>[^']*)'""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )

    private val DAY_INDEX = mapOf(
        "ПН" to 0, "ВТ" to 1, "СР" to 2, "ЧТ" to 3, "ПТ" to 4, "СБ" to 5, "ВС" to 6
    )

    private val PERIOD_VALUE = Regex("""value='(\d{2}\.\d{2}\.\d{4}_\d{2}\.\d{2}\.\d{4})'""")

    /**
     * Тристейт ответа недельного расписания: компонент либо рендерит таблицу
     * (пары могут быть пустыми — группа подтверждено пуста), либо не рендерит
     * ничего (период не опубликован / данных нет) — это не «пустая неделя»,
     * и помечать группу скачанной по такому ответу нельзя.
     */
    sealed interface WeekParseResult {
        data class Table(val lessons: List<PublicLesson>) : WeekParseResult
        data object NoTable : WeekParseResult
    }

    fun parseWeekResult(html: String): WeekParseResult =
        parseWeek(html)?.let { WeekParseResult.Table(it) } ?: WeekParseResult.NoTable

    /**
     * Список опубликованных периодов из `<select>` той же страницы: значения вида
     * `07.12.2026_13.12.2026`. Это календарная сетка на год вперёд, а не признак
     * наличия данных конкретной недели — использовать только как подсказку для
     * дат за горизонтом списка; основной страж неопубликованной недели — [NoTable].
     */
    fun parsePeriods(html: String): List<String> =
        PERIOD_VALUE.findAll(html).map { it.groupValues[1] }.distinct().toList()

    fun parseGroups(html: String): List<PublicGroupInfo> {
        val payload = AR_ELEMENTS.find(html)?.groupValues?.get(1) ?: return emptyList()
        return GROUP_ENTRY.findAll(payload).map { match ->
            PublicGroupInfo(
                name = match.groups["name"]?.value?.trim().orEmpty(),
                compoundKey = match.groups["compound"]?.value?.trim().orEmpty(),
                facultyName = match.groups["faculty"]?.value?.trim().orEmpty(),
                facultyUid = match.groups["facultyUid"]?.value?.trim().orEmpty(),
                eduFormName = match.groups["eduForm"]?.value?.trim().orEmpty(),
                eduFormUid = match.groups["eduFormUid"]?.value?.trim().orEmpty()
            )
        }.filter { it.name.isNotEmpty() && it.compoundKey.isNotEmpty() }.toList()
    }

    /**
     * @return список пар или null, если на странице нет таблицы расписания
     *   (например, период не входит в опубликованный список недель).
     */
    fun parseWeek(html: String): List<PublicLesson>? {
        val doc = Jsoup.parse(html)
        val table = doc.selectFirst("table.schedule-component") ?: return null
        val lessons = mutableListOf<PublicLesson>()
        var currentDay = -1

        for (row in table.select("tr")) {
            val cells = row.children().filter { it.tagName() == "td" }
            if (cells.size < 3) continue

            val dayText = cells[0].text().trim().uppercase(Locale.ROOT)
            if (dayText.isNotEmpty()) {
                currentDay = DAY_INDEX[dayText.take(2)] ?: -1
            }
            if (currentDay < 0) continue

            val time = cells[1].text().trim()
            if (time.isEmpty()) continue
            val cell = cells[2]
            val subject = cell.select("span.schedule-component-accent")
                .asSequence()
                .map { it.text().trim() }
                .firstOrNull { it.isNotEmpty() && !it.startsWith("(") }
                .orEmpty()
            val room = cell.selectFirst("b")?.text()?.trim().orEmpty()
            // Подгруппа бывает и <span>, и <div> — ищем по классу среди всех тегов.
            val accents = cell.select(".schedule-component-accent")
                .map { it.text().trim() }
            val subgroupAccent = accents.firstOrNull { it.startsWith("(") }.orEmpty()
            val subgroup = subgroupAccent.removePrefix("(").removeSuffix(")").trim()
            val (teacher, type) = extractTeacherAndType(cell.text(), subgroupAccent, subject, room)

            if (subject.isEmpty() && room.isEmpty()) continue
            lessons += PublicLesson(
                dayIndex = currentDay,
                time = time,
                subject = subject,
                room = room,
                teacher = teacher.ifEmpty { null },
                type = type.ifEmpty { null },
                subgroup = subgroup.ifEmpty { null }
            )
        }
        return lessons
    }

    // \b в Java-regex не работает с кириллицей — используем lookaround по буквам.
    private val TYPE_TOKEN = Regex(
        """(?<![A-Za-zА-Яа-яЁё])(Лекц|Лекция|Прак|Практика|Лаб|Лабораторная|Сем|Семинар|Экз|Зач[её]т|Контр)(?![A-Za-zА-Яа-яЁё])\.?""",
        RegexOption.IGNORE_CASE
    )
    private val ROOM_WORD = Regex(
        """(?<![A-Za-zА-Яа-яЁё])ауд\.?(?![A-Za-zА-Яа-яЁё])""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Ячейка в живом HTML: `(подгруппа N) Предмет, Лекц<br>ФИО преподавателя<br>ауд. <b>425</b>`.
     * После снятия подгруппы и предмета ищем токен типа; всё после него до слова
     * «ауд.» — преподаватель (сырой строкой, несколько ФИО не режем — это делает каноникализатор).
     */
    private fun extractTeacherAndType(
        cellText: String,
        subgroupAccent: String,
        subject: String,
        room: String
    ): Pair<String, String> {
        var rest = cellText.replace(Regex("""\s+"""), " ").trim()
        if (subgroupAccent.isNotEmpty()) rest = rest.replaceFirst(subgroupAccent, " ")
        if (subject.isNotEmpty()) rest = rest.replaceFirst(subject, " ")
        val typeMatch = TYPE_TOKEN.find(rest) ?: return "" to ""
        val type = typeMatch.value.trim().trimEnd('.')
        var teacher = rest.substring(typeMatch.range.last + 1)
        ROOM_WORD.find(teacher)?.let { teacher = teacher.substring(0, it.range.first) }
        teacher = teacher.trim().trim(',', '.', ' ', '-')
        if (room.isNotEmpty() && teacher.endsWith(room)) {
            teacher = teacher.removeSuffix(room).trim().trim(',', '.', ' ', '-')
        }
        return teacher to type
    }
}
