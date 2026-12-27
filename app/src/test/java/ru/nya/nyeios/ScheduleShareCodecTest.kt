package ru.nya.nyeios

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nya.nyeios.data.model.DaySchedule
import ru.nya.nyeios.data.model.LessonItem
import ru.nya.nyeios.data.model.LessonType
import ru.nya.nyeios.data.model.WeekSchedule
import ru.nya.nyeios.data.share.ScheduleShareCodec

/**
 * Кодек переносимого снимка расписания: schema/app, нормализация волатильных полей,
 * устойчивость к битым/чужим данным.
 */
class ScheduleShareCodecTest {

    private val gson = Gson()

    private fun sampleWeek() = WeekSchedule(
        weekTitle = "Неделя 1",
        group = "23АН-о-41",
        startDate = "15.09.2026",
        endDate = "20.09.2026",
        offsetWeeks = 2,
        isCached = true,
        days = listOf(
            DaySchedule(
                dayTitle = "Понедельник 15.09",
                dayName = "Пн",
                dateString = "15.09",
                isToday = true,
                lessons = listOf(
                    LessonItem(
                        time = "08:30 - 10:00",
                        lessonNumber = "1",
                        subgroup = "",
                        subject = "Математика",
                        room = "301",
                        teacher = "Иванов И. И.",
                        type = LessonType.LECTURE,
                        rawType = "лек"
                    ),
                    LessonItem(
                        time = "10:15 - 11:45",
                        lessonNumber = "2",
                        subgroup = "1 подгруппа",
                        subject = "Физика",
                        room = "ДО",
                        teacher = "Петров П. П.",
                        type = LessonType.LAB,
                        rawType = "лаб"
                    )
                )
            )
        )
    )

    private fun payload(
        weeks: List<ScheduleShareCodec.SharedWeek> = listOf(
            ScheduleShareCodec.fromWeek(sampleWeek(), "23АН-о-41")
        )
    ) = ScheduleShareCodec.ExportPayload(
        schema = ScheduleShareCodec.SCHEMA_VERSION,
        app = ScheduleShareCodec.APP_NAME,
        exportedAtMs = 1_800_000_000_000L,
        group = "23АН-о-41",
        weeks = weeks
    )

    @Test
    fun roundTripPreservesSchedule() {
        val original = payload()
        val decoded = ScheduleShareCodec.decode(ScheduleShareCodec.encode(original))
        assertEquals(original, decoded)
    }

    @Test
    fun fromWeekDropsVolatileFields() {
        val shared = ScheduleShareCodec.fromWeek(sampleWeek(), "23АН-о-41")
        val json = ScheduleShareCodec.encode(payload(listOf(shared)))

        assertFalse(json.contains("offsetWeeks"))
        assertFalse(json.contains("isCached"))
        assertFalse(json.contains("isToday"))
        assertTrue(json.contains("15.09"))
        assertTrue(json.contains("Математика"))
        assertTrue(json.contains("1 подгруппа"))
        assertTrue(json.contains("лек"))
    }

    @Test
    fun toWeekScheduleRestoresModelWithNormalizedFlags() {
        val shared = ScheduleShareCodec.fromWeek(sampleWeek(), "23АН-о-41")
        val week = ScheduleShareCodec.toWeekSchedule(shared, "23АН-о-41", offsetWeeks = 0)
        assertEquals("Неделя 1", week.weekTitle)
        assertEquals("23АН-о-41", week.group)
        assertEquals("15.09.2026", week.startDate)
        assertEquals(0, week.offsetWeeks)
        assertTrue(week.isCached)
        assertEquals(1, week.days.size)
        assertFalse(week.days.single().isToday)
        assertEquals(2, week.days.single().lessons.size)
        assertEquals(LessonType.LAB, week.days.single().lessons[1].type)
    }

    @Test
    fun unicodeAndNullableGroupSurvive() {
        val week = sampleWeek().copy(group = null)
        val shared = ScheduleShareCodec.fromWeek(week, null)
        val original = payload(listOf(shared)).copy(group = "")
        val decoded = ScheduleShareCodec.decode(ScheduleShareCodec.encode(original))
        assertNotNull(decoded)
        assertEquals("", decoded!!.group)
        assertEquals("Петров П. П.", decoded.weeks.single().days.single().lessons[1].teacher)
    }

    @Test
    fun decodeRejectsBrokenJsonAndForeignSchema() {
        assertNull(ScheduleShareCodec.decode(""))
        assertNull(ScheduleShareCodec.decode("not json"))
        assertNull(ScheduleShareCodec.decode("{}"))
        assertNull(ScheduleShareCodec.decode(gson.toJson(mapOf(
            "schema" to 2, "app" to ScheduleShareCodec.APP_NAME, "exportedAt" to 1L,
            "group" to "G", "weeks" to listOf<Any>()
        ))))
        assertNull(ScheduleShareCodec.decode(gson.toJson(mapOf(
            "schema" to 1, "app" to "OtherApp", "exportedAt" to 1L,
            "group" to "G", "weeks" to listOf<Any>()
        ))))
    }

    @Test
    fun decodeRejectsEmptyWeeks() {
        val json = gson.toJson(mapOf(
            "schema" to ScheduleShareCodec.SCHEMA_VERSION,
            "app" to ScheduleShareCodec.APP_NAME,
            "exportedAt" to 5L,
            "group" to "G",
            "weeks" to emptyList<Any>()
        ))
        assertNull(ScheduleShareCodec.decode(json))
    }

    @Test
    fun decodeToleratesMissingOptionalFields() {
        val json = """
            {"schema":1,"app":"NyEIOS","exportedAt":7,"group":"G",
             "weeks":[{"weekTitle":"W","startDate":"15.09.2026","endDate":"20.09.2026",
               "days":[{"dayTitle":"Пн 15.09","dayName":"Пн","dateString":"15.09",
                 "lessons":[{"time":"08:30 - 10:00","subject":"Математика","room":"301",
                   "teacher":"Иванов","type":"LECTURE"}]}]}]}
        """.trimIndent()

        val decoded = ScheduleShareCodec.decode(json)
        assertNotNull(decoded)
        val lesson = decoded!!.weeks.single().days.single().lessons.single()
        assertEquals("", lesson.lessonNumber)
        assertEquals("", lesson.subgroup)
        assertEquals("", lesson.rawType)
        assertEquals(LessonType.LECTURE, lesson.type)
        assertEquals(7L, decoded.exportedAtMs)
    }
}
