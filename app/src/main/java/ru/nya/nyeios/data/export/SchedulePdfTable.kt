package ru.nya.nyeios.data.export

import ru.nya.nyeios.data.AppLocale
import ru.nya.nyeios.data.model.LessonItem
import ru.nya.nyeios.data.model.LessonType
import ru.nya.nyeios.data.model.WeekSchedule
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class SchedulePdfLesson(
    val subject: String,
    val details: String,
    val teacher: String
)

data class SchedulePdfDayColumn(
    val title: String,
    val date: String
)

data class SchedulePdfRow(
    val time: String,
    val cells: List<List<SchedulePdfLesson>>
)

data class SchedulePdfTable(
    val title: String,
    val subtitle: String,
    val timeHeader: String,
    val dayColumns: List<SchedulePdfDayColumn>,
    val rows: List<SchedulePdfRow>,
    val emptyText: String
)

/**
 * Чистая сборка данных человекочитаемой PDF-таблицы расписания на неделю.
 * Никаких Android-зависимостей — покрывается JVM-тестами.
 */
object SchedulePdfTableBuilder {

    private val TIME_REGEX = Regex("""(\d{1,2}):(\d{2})""")

    fun build(schedule: WeekSchedule): SchedulePdfTable {
        val dayColumns = schedule.days.map { day ->
            SchedulePdfDayColumn(
                title = localizedShortDay(day.dayName, day.dayTitle),
                date = day.dateString.trim()
            )
        }

        val timeSlots = schedule.days
            .flatMap { day -> day.lessons.map { it.time.trim() } }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedWith(compareBy<String>({ timeSortKey(it) }, { it }))

        val rows = timeSlots.map { time ->
            SchedulePdfRow(
                time = time,
                cells = schedule.days.map { day ->
                    day.lessons
                        .filter { it.time.trim() == time }
                        .map { it.toPdfLesson() }
                }
            )
        }

        val group = schedule.group?.trim().orEmpty()
        val dates = listOf(schedule.startDate.trim(), schedule.endDate.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" – ")
        val groupLabel = if (group.isEmpty()) null else AppLocale.pick("Группа: ", "Group: ") + group
        val subtitle = listOfNotNull(groupLabel, dates.takeIf { it.isNotEmpty() }).joinToString(" · ")

        return SchedulePdfTable(
            title = AppLocale.pick("Расписание занятий", "Class schedule"),
            subtitle = subtitle,
            timeHeader = AppLocale.pick("Время", "Time"),
            dayColumns = dayColumns,
            rows = rows,
            emptyText = AppLocale.pick("Пар нет", "No lessons")
        )
    }

    private fun timeSortKey(time: String): Int {
        val match = TIME_REGEX.find(time) ?: return Int.MAX_VALUE
        val hours = match.groupValues[1].toIntOrNull() ?: return Int.MAX_VALUE
        val minutes = match.groupValues[2].toIntOrNull() ?: return Int.MAX_VALUE
        return hours * 60 + minutes
    }

    private fun LessonItem.toPdfLesson(): SchedulePdfLesson {
        val subgroupText = subgroup.trim().takeIf { it.isNotEmpty() }
        val typeText = localizedLessonType(type).takeIf { it.isNotEmpty() }
        val roomText = room.trim().takeIf { it.isNotEmpty() }?.let { value ->
            AppLocale.pick("ауд. $value", "room $value")
        }
        return SchedulePdfLesson(
            subject = subject.trim(),
            details = listOfNotNull(subgroupText, typeText, roomText).joinToString(" · "),
            teacher = teacher.trim()
        )
    }

    private fun localizedLessonType(type: LessonType): String = when (type) {
        LessonType.LECTURE -> AppLocale.pick("Лекция", "Lecture")
        LessonType.SEMINAR -> AppLocale.pick("Семинар", "Seminar")
        LessonType.PRACTICE -> AppLocale.pick("Практика", "Practice")
        LessonType.LAB -> AppLocale.pick("Лабораторная", "Laboratory")
        LessonType.EXAM -> AppLocale.pick("Экзамен / Зачёт", "Exam / Credit test")
        LessonType.OTHER -> AppLocale.pick("Занятие", "Class")
    }

    private fun localizedShortDay(dayName: String, fallback: String): String {
        val key = dayName.trim().uppercase(Locale.ROOT)
        return when (key) {
            "ПН" -> AppLocale.pick("Пн", "Mon")
            "ВТ" -> AppLocale.pick("Вт", "Tue")
            "СР" -> AppLocale.pick("Ср", "Wed")
            "ЧТ" -> AppLocale.pick("Чт", "Thu")
            "ПТ" -> AppLocale.pick("Пт", "Fri")
            "СБ" -> AppLocale.pick("Сб", "Sat")
            "ВС" -> AppLocale.pick("Вс", "Sun")
            else -> dayName.trim().ifEmpty { fallback.trim() }
        }
    }
}

object SchedulePdfFileNames {
    private const val PREFIX = "nyeios-schedule"

    fun build(group: String?, nowMs: Long): String {
        val date = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(nowMs))
        val safeGroup = group
            ?.trim()
            .orEmpty()
            .replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
            .trim('_')
        return if (safeGroup.isEmpty()) {
            "$PREFIX-$date.pdf"
        } else {
            "$PREFIX-$safeGroup-$date.pdf"
        }
    }
}
