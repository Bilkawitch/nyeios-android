package ru.nya.nyeios

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nya.nyeios.data.history.ScoreHistoryCodec
import ru.nya.nyeios.data.history.ScoreHistoryPoint
import ru.nya.nyeios.data.model.DaySchedule
import ru.nya.nyeios.data.model.LessonItem
import ru.nya.nyeios.data.model.LessonType
import ru.nya.nyeios.data.model.WeekSchedule
import ru.nya.nyeios.data.share.ScheduleShareCodec
import ru.nya.nyeios.data.share.SharePayload
import ru.nya.nyeios.data.share.SharePayloadCodec

/**
 * Внешний конверт передачи: версия/приложение, вложенные расписание и история баллов
 * в существующих wire-форматах.
 */
class SharePayloadCodecTest {

    private val schedulePayload = ScheduleShareCodec.ExportPayload(
        schema = ScheduleShareCodec.SCHEMA_VERSION,
        app = ScheduleShareCodec.APP_NAME,
        exportedAtMs = 1_800_000_000_000L,
        group = "23АН-о-41",
        weeks = listOf(
            ScheduleShareCodec.fromWeek(
                WeekSchedule(
                    weekTitle = "Неделя 1",
                    group = "23АН-о-41",
                    startDate = "15.09.2026",
                    endDate = "20.09.2026",
                    offsetWeeks = 0,
                    days = listOf(
                        DaySchedule(
                            dayTitle = "Понедельник 15.09",
                            dayName = "Пн",
                            dateString = "15.09",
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
                ),
                "23АН-о-41"
            )
        )
    )

    private val historyPayload = ScoreHistoryCodec.ExportPayload(
        schema = ScoreHistoryCodec.SCHEMA_VERSION,
        app = ScoreHistoryCodec.APP_NAME,
        exportedAtMs = 1_800_000_000_000L,
        group = "23АН-о-41",
        points = listOf(
            ScoreHistoryPoint(
                recordedAtMs = 1_700_000_000_000L,
                group = "23АН-о-41",
                termNum = 7,
                subject = "Математика",
                controlType = "Экзамен",
                scores = mapOf("currentScore" to "40", "finalRating" to "85")
            )
        )
    )

    @Test
    fun roundTripBothParts() {
        val original = SharePayload(
            exportedAtMs = 1_800_000_000_000L,
            schedule = schedulePayload,
            scoreHistory = historyPayload
        )
        val decoded = SharePayloadCodec.decode(SharePayloadCodec.encode(original))
        assertEquals(original, decoded)
    }

    @Test
    fun roundTripScheduleOnly() {
        val original = SharePayload(1_800_000_000_000L, schedulePayload, null)
        val decoded = SharePayloadCodec.decode(SharePayloadCodec.encode(original))
        assertEquals(original, decoded)
        assertNull(decoded!!.scoreHistory)
    }

    @Test
    fun roundTripHistoryOnly() {
        val original = SharePayload(1_800_000_000_000L, null, historyPayload)
        val decoded = SharePayloadCodec.decode(SharePayloadCodec.encode(original))
        assertEquals(original, decoded)
        assertNull(decoded!!.schedule)
    }

    @Test
    fun nestedWireFormatsMatchExistingCodecs() {
        val json = SharePayloadCodec.encode(
            SharePayload(1_800_000_000_000L, schedulePayload, historyPayload)
        )
        assertTrue(json.contains("\"schema\":1"))
        assertTrue(json.contains("\"app\":\"NyEIOS\""))
        assertTrue(json.contains("\"exportedAt\""))
        assertTrue(json.contains("\"schedule\""))
        assertTrue(json.contains("\"scoreHistory\""))
        assertTrue(json.contains("\"recordedAt\""))
        assertTrue(json.contains("\"termNum\""))
        assertTrue(json.contains("\"weeks\""))
        assertTrue(json.contains("\"lessons\""))
    }

    @Test
    fun decodeRejectsEmptyBrokenAndForeign() {
        assertNull(SharePayloadCodec.decode(""))
        assertNull(SharePayloadCodec.decode("not json"))
        assertNull(SharePayloadCodec.decode("[]"))
        assertNull(SharePayloadCodec.decode("""{"schema":2,"app":"NyEIOS","exportedAt":1,"scoreHistory":{}}"""))
        assertNull(SharePayloadCodec.decode("""{"schema":1,"app":"Other","exportedAt":1,"scoreHistory":{}}"""))
        assertNull(SharePayloadCodec.decode("""{"schema":1,"app":"NyEIOS","exportedAt":1}"""))
        assertNull(
            SharePayloadCodec.decode(
                """{"schema":1,"app":"NyEIOS","exportedAt":1,"scoreHistory":{"schema":1,"app":"NyEIOS","exportedAt":1,"points":[]},"schedule":{"schema":9}}"""
            )
        )
    }

    @Test
    fun decodeToleratesMissingExportedAt() {
        val json = """{"schema":1,"app":"NyEIOS","scoreHistory":{"schema":1,"app":"NyEIOS","exportedAt":1,"group":"G","points":[]}}"""
        val decoded = SharePayloadCodec.decode(json)
        assertNotNull(decoded)
        assertEquals(0L, decoded!!.exportedAtMs)
        assertNotNull(decoded.scoreHistory)
    }
}
