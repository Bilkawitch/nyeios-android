package ru.nya.nyeios.data.share

import ru.nya.nyeios.data.model.WeekSchedule

/**
 * Подготовка импортированного снимка расписания к показу в окне расписания:
 * выбирает неделю, совпадающую с текущей (или первую доступную), и пересчитывает
 * флаг «сегодня» по дате.
 */
object ImportedScheduleSelector {

    private val DATE_REGEX = Regex("""(\d{1,2}\.\d{1,2})""")

    fun toDisplayWeek(
        payload: ScheduleShareCodec.ExportPayload,
        currentStartDate: String,
        currentEndDate: String,
        todayDayMonth: String
    ): WeekSchedule? {
        val shared = payload.weeks.firstOrNull {
            it.startDate == currentStartDate && it.endDate == currentEndDate
        } ?: payload.weeks.firstOrNull() ?: return null

        val base = ScheduleShareCodec.toWeekSchedule(shared, payload.group, offsetWeeks = 0)
        val days = base.days.map { day ->
            val cleanDate = DATE_REGEX.find(day.dateString.ifEmpty { day.dayTitle })?.value
                ?: day.dateString
            day.copy(
                dateString = cleanDate,
                isToday = cleanDate == todayDayMonth
            )
        }
        return base.copy(days = days, isCached = true)
    }
}
