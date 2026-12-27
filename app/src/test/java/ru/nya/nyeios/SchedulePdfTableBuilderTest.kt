package ru.nya.nyeios

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ru.nya.nyeios.data.export.SchedulePdfFileNames
import ru.nya.nyeios.data.export.SchedulePdfTableBuilder
import ru.nya.nyeios.data.model.DaySchedule
import ru.nya.nyeios.data.model.LessonItem
import ru.nya.nyeios.data.model.LessonType
import ru.nya.nyeios.data.model.WeekSchedule
import java.util.Locale

/**
 * Построение человекочитаемой таблицы расписания для PDF: порядок временных слотов,
 * ячейки по дням, подписи и локализация.
 */
class SchedulePdfTableBuilderTest {

    private lateinit var previousLocale: Locale

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale("ru"))
    }

    @After
    fun tearDown() {
        Locale.setDefault(previousLocale)
    }

    private fun lesson(
        time: String,
        subject: String,
        room: String = "101",
        teacher: String = "Иванов И. И.",
        type: LessonType = LessonType.LECTURE,
        subgroup: String = ""
    ) = LessonItem(
        time = time,
        lessonNumber = "",
        subgroup = subgroup,
        subject = subject,
        room = room,
        teacher = teacher,
        type = type
    )

    private fun sampleSchedule() = WeekSchedule(
        weekTitle = "Неделя 1",
        group = "23АН-о-41",
        startDate = "21.12.2026",
        endDate = "27.12.2026",
        offsetWeeks = 0,
        days = listOf(
            DaySchedule(
                dayTitle = "Понедельник 21.12",
                dayName = "Пн",
                dateString = "21.12",
                lessons = listOf(
                    lesson("10:15 - 11:45", "Физика", room = "301", teacher = "Петров П. П.", type = LessonType.PRACTICE, subgroup = "1 подгруппа"),
                    lesson("08:30 - 10:00", "Математика")
                )
            ),
            DaySchedule(
                dayTitle = "Вторник 22.12",
                dayName = "Вт",
                dateString = "22.12",
                lessons = listOf(
                    lesson("10:15 - 11:45", "Химия", room = "202", teacher = "Сидоров С. С.", type = LessonType.LAB)
                )
            )
        )
    )

    @Test
    fun buildsSortedTimeRowsAndCells() {
        val table = SchedulePdfTableBuilder.build(sampleSchedule())

        assertEquals("Расписание занятий", table.title)
        assertEquals("Группа: 23АН-о-41 · 21.12.2026 – 27.12.2026", table.subtitle)
        assertEquals("Время", table.timeHeader)
        assertEquals(listOf("Пн", "Вт"), table.dayColumns.map { it.title })
        assertEquals(listOf("21.12", "22.12"), table.dayColumns.map { it.date })
        assertEquals(listOf("08:30 - 10:00", "10:15 - 11:45"), table.rows.map { it.time })

        val firstRow = table.rows[0]
        assertEquals(2, firstRow.cells.size)
        val math = firstRow.cells[0].single()
        assertEquals("Математика", math.subject)
        assertTrue(math.details.contains("Лекция"))
        assertTrue(math.details.contains("ауд. 101"))
        assertEquals("Иванов И. И.", math.teacher)
        assertTrue(firstRow.cells[1].isEmpty())

        val secondRow = table.rows[1]
        val physics = secondRow.cells[0].single()
        assertEquals("Физика", physics.subject)
        assertTrue(physics.details.contains("1 подгруппа"))
        assertTrue(physics.details.contains("Практика"))
        assertTrue(physics.details.contains("ауд. 301"))
        assertEquals("Петров П. П.", physics.teacher)
        val chem = secondRow.cells[1].single()
        assertEquals("Химия", chem.subject)
        assertTrue(chem.details.contains("Лабораторная"))
    }

    @Test
    fun emptyScheduleProducesNoRowsAndEmptyLabel() {
        val table = SchedulePdfTableBuilder.build(
            sampleSchedule().copy(days = emptyList())
        )
        assertTrue(table.rows.isEmpty())
        assertEquals(listOf<String>(), table.dayColumns.map { it.title })
        assertEquals("Пар нет", table.emptyText)
    }

    @Test
    fun englishLocaleLocalizesHeadingsTypesAndRooms() {
        Locale.setDefault(Locale("en"))
        val table = SchedulePdfTableBuilder.build(sampleSchedule())

        assertEquals("Class schedule", table.title)
        assertEquals("Group: 23АН-о-41 · 21.12.2026 – 27.12.2026", table.subtitle)
        assertEquals("Time", table.timeHeader)
        assertEquals(listOf("Mon", "Tue"), table.dayColumns.map { it.title })
        assertEquals("No lessons", table.emptyText)
        val math = table.rows[0].cells[0].single()
        assertTrue(math.details.contains("Lecture"))
        assertTrue(math.details.contains("room 101"))
        val physics = table.rows[1].cells[0].single()
        assertTrue(physics.details.contains("Practice"))
    }

    @Test
    fun blankGroupIsOmittedFromSubtitle() {
        val table = SchedulePdfTableBuilder.build(sampleSchedule().copy(group = " "))
        assertEquals("21.12.2026 – 27.12.2026", table.subtitle)
    }

    @Test
    fun duplicateTimeSlotsAcrossDaysCollapseIntoOneRow() {
        val schedule = sampleSchedule().let { s ->
            s.copy(
                days = listOf(
                    s.days[0].copy(
                        lessons = listOf(
                            lesson("08:30 - 10:00", "Математика"),
                            lesson("08:30 - 10:00", "Информатика", subgroup = "2 подгруппа")
                        )
                    )
                )
            )
        }
        val table = SchedulePdfTableBuilder.build(schedule)
        assertEquals(1, table.rows.size)
        assertEquals(listOf("Математика", "Информатика"), table.rows[0].cells[0].map { it.subject })
    }

    @Test
    fun fileNameSanitizesGroupAndHasPdfExtension() {
        assertEquals(
            "nyeios-schedule-23АН-о-41-20261227.pdf",
            SchedulePdfFileNames.build("23АН-о-41", 1_798_363_277_000L)
        )
        assertEquals(
            "nyeios-schedule-20261227.pdf",
            SchedulePdfFileNames.build("  ", 1_798_363_277_000L)
        )
        assertEquals(
            "nyeios-schedule-23_41-20261227.pdf",
            SchedulePdfFileNames.build("23/41", 1_798_363_277_000L)
        )
    }
}
