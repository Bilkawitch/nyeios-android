package ru.nya.nyeios

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nya.nyeios.data.model.DaySchedule
import ru.nya.nyeios.data.model.LessonItem
import ru.nya.nyeios.data.model.LessonType
import ru.nya.nyeios.data.share.ImportedScheduleSelector
import ru.nya.nyeios.data.share.ScheduleShareCodec

/**
 * Выбор и подготовка импортированного снимка для отображения в окне расписания.
 */
class ImportedScheduleSelectorTest {

    private fun week(title: String, start: String, end: String, dayDate: String) =
        ScheduleShareCodec.SharedWeek(
            weekTitle = title,
            startDate = start,
            endDate = end,
            days = listOf(
                ScheduleShareCodec.SharedDay(
                    dayTitle = "День $dayDate",
                    dayName = "Пн",
                    dateString = dayDate,
                    lessons = listOf(
                        LessonItem(
                            time = "08:30 - 10:00",
                            lessonNumber = "1",
                            subject = "Математика",
                            room = "301",
                            teacher = "Иванов",
                            type = LessonType.LECTURE
                        )
                    )
                )
            )
        )

    private val payload = ScheduleShareCodec.ExportPayload(
        schema = ScheduleShareCodec.SCHEMA_VERSION,
        app = ScheduleShareCodec.APP_NAME,
        exportedAtMs = 1L,
        group = "23АН-о-41",
        weeks = listOf(
            week("Неделя 1", "21.12.2026", "27.12.2026", "27.12"),
            week("Неделя 2", "28.12.2026", "03.01.2027", "28.12")
        )
    )

    @Test
    fun picksWeekMatchingCurrentDates() {
        val week = ImportedScheduleSelector.toDisplayWeek(
            payload = payload,
            currentStartDate = "28.12.2026",
            currentEndDate = "03.01.2027",
            todayDayMonth = "28.12"
        )
        assertNotNull(week)
        assertEquals("Неделя 2", week!!.weekTitle)
        assertEquals("23АН-о-41", week.group)
        assertEquals(0, week.offsetWeeks)
        assertTrue(week.isCached)
        assertTrue(week.days.single().isToday)
    }

    @Test
    fun fallsBackToFirstWeekWhenCurrentDatesNotPresent() {
        val week = ImportedScheduleSelector.toDisplayWeek(
            payload = payload,
            currentStartDate = "04.01.2027",
            currentEndDate = "10.01.2027",
            todayDayMonth = "05.01"
        )
        assertNotNull(week)
        assertEquals("Неделя 1", week!!.weekTitle)
        assertFalse(week.days.single().isToday)
    }

    @Test
    fun cleanDateIsNormalizedAndTodayMarkerRespectsIt() {
        val week = ImportedScheduleSelector.toDisplayWeek(
            payload = payload,
            currentStartDate = "21.12.2026",
            currentEndDate = "27.12.2026",
            todayDayMonth = "27.12"
        )
        assertNotNull(week)
        assertEquals("27.12", week!!.days.single().dateString)
        assertTrue(week.days.single().isToday)
    }

    @Test
    fun returnsNullForEmptyWeeks() {
        assertNull(
            ImportedScheduleSelector.toDisplayWeek(
                payload = payload.copy(weeks = emptyList()),
                currentStartDate = "28.12.2026",
                currentEndDate = "03.01.2027",
                todayDayMonth = "28.12"
            )
        )
    }
}
