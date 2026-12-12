package ru.nya.nyeios

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nya.nyeios.data.model.PublicLesson
import ru.nya.nyeios.data.model.TeacherDayStatusResolver
import ru.nya.nyeios.data.model.TeacherLessonOccurrence
import ru.nya.nyeios.data.model.TeacherNameCanonicalizer
import ru.nya.nyeios.data.model.TeacherGroupHistory
import ru.nya.nyeios.data.model.TeacherHistoryIndex
import ru.nya.nyeios.data.model.TeacherHistoryEntry
import ru.nya.nyeios.data.model.TeacherOccurrenceIndex
import ru.nya.nyeios.data.model.TeacherEarlyStopPolicy
import ru.nya.nyeios.data.model.TeacherSuggester
import ru.nya.nyeios.data.model.PublicGroupInfo
import ru.nya.nyeios.data.model.TeacherWeekIndex
import ru.nya.nyeios.data.floormap.RoomQueryNormalizer
import java.time.LocalDate
import java.time.LocalTime

class TeacherSearchDomainTest {

    // ---------- TeacherNameCanonicalizer ----------

    @Test
    fun canonicalKeyUnifiesFullNameAndInitialsFormats() {
        val expected = "иванов|ии"
        assertEquals(expected, TeacherNameCanonicalizer.key("Иванов Иван Иванович"))
        assertEquals(expected, TeacherNameCanonicalizer.key("Иванов И.И."))
        assertEquals(expected, TeacherNameCanonicalizer.key("И.И. Иванов"))
        assertEquals(expected, TeacherNameCanonicalizer.key("доц. Иванов И.И."))
        assertEquals(expected, TeacherNameCanonicalizer.key("Иванов ИИ"))
    }

    @Test
    fun canonicalKeyStripsDepartmentHeadVariants() {
        val expected = "иванов|ии"
        assertEquals(expected, TeacherNameCanonicalizer.key("зав. каф. Иванов И.И."))
        assertEquals(expected, TeacherNameCanonicalizer.key("зав.каф. Иванов И.И."))
        assertEquals(expected, TeacherNameCanonicalizer.key("ст. преп. Иванов И.И."))
        assertEquals(expected, TeacherNameCanonicalizer.key("ст.преп. Иванов И.И."))
        assertEquals(expected, TeacherNameCanonicalizer.key("заведующий кафедры Иванов И.И."))
    }

    @Test
    fun canonicalKeyStripsDegreesBeforeSplittingAndNormalizesYo() {
        // "к.ф.н.," must NOT become a separate teacher after split by comma.
        assertEquals(
            listOf("ковалева|ас"),
            TeacherNameCanonicalizer.keys("к.ф.н., Ковалёва Анна Сергеевна")
        )
        assertEquals("ковалева|ас", TeacherNameCanonicalizer.key("Ковалева А.С."))
    }

    @Test
    fun canonicalKeysSplitMultipleTeachers() {
        assertEquals(
            listOf("иванов|ии", "петров|пп"),
            TeacherNameCanonicalizer.keys("Иванов И.И., Петров П.П.")
        )
        assertEquals(
            listOf("иванов|ии", "петров|пп"),
            TeacherNameCanonicalizer.keys("Иванов И.И.; Петров П.П.")
        )
    }

    @Test
    fun canonicalKeyKeepsHyphenatedSurnameAsSeparateWords() {
        val expected = "салтыкова щедрина|ме"
        assertEquals(expected, TeacherNameCanonicalizer.key("Салтыкова-Щедрина М.Е."))
        assertEquals(expected, TeacherNameCanonicalizer.key("Салтыкова-Щедрина Мария Евгеньевна"))
    }

    @Test
    fun multiTeacherKeyIsOrderIndependent() {
        assertEquals(
            TeacherNameCanonicalizer.multiKey("Иванов И.И., Петров П.П."),
            TeacherNameCanonicalizer.multiKey("Петров П.П., Иванов И.И.")
        )
    }

    @Test
    fun teacherMatchingBySurnameOnlyAndYo() {
        assertTrue(TeacherNameCanonicalizer.matches("Ковалёва Анна Сергеевна", "ковалева"))
        assertTrue(TeacherNameCanonicalizer.matches("Иванов И.И.", "Иванов Иван Иванович"))
    }

    // ---------- RoomQueryNormalizer ----------

    @Test
    fun roomNormalizerExtractsMainBuildingRooms() {
        assertEquals("312", RoomQueryNormalizer.normalize("ауд. 312"))
        assertEquals("312а", RoomQueryNormalizer.normalize("312а"))
        assertEquals("401а", RoomQueryNormalizer.normalize("401-А"))
        assertEquals("312", RoomQueryNormalizer.normalize("312 (гл.)"))
        assertEquals("312", RoomQueryNormalizer.normalize("312 (гл. корпус)"))
        assertEquals("312", RoomQueryNormalizer.normalize("312 корпус 1"))
        assertEquals("421", RoomQueryNormalizer.normalize(" 421 "))
        // Latin 'a' homoglyph in suffix must become Cyrillic 'а'
        assertEquals("312а", RoomQueryNormalizer.normalize("312A"))
    }

    @Test
    fun roomNormalizerRejectsOtherBuildingsAndFacilities() {
        assertNull(RoomQueryNormalizer.normalize("312 (корп. 2)"))
        assertNull(RoomQueryNormalizer.normalize("312 корп.2"))
        assertNull(RoomQueryNormalizer.normalize("306 (спорт.)"))
        assertNull(RoomQueryNormalizer.normalize("ДОТ"))
        assertNull(RoomQueryNormalizer.normalize(""))
        assertNull(RoomQueryNormalizer.normalize(null))
    }

    // ---------- Gson backward compatibility ----------

    @Test
    fun oldPublicLessonJsonWithoutNewFieldsReadsSafely() {
        // Old cache files were written before teacher/type/subgroup existed.
        // Gson bypasses Kotlin defaults, so fields may be null at runtime —
        // safe accessors must yield empty strings instead of NPE.
        val oldJson = """{"dayIndex":0,"time":"08:30 - 10:00","subject":"Математика","room":"312"}"""
        val lesson = Gson().fromJson(oldJson, PublicLesson::class.java)
        assertEquals("", lesson.teacherOrEmpty)
        assertEquals("", lesson.typeOrEmpty)
        assertEquals("", lesson.subgroupOrEmpty)
        assertEquals("312", lesson.room)
    }

    // ---------- TeacherDayStatusResolver ----------

    private fun occ(time: String, room: String, subject: String = "Предмет") =
        TeacherLessonOccurrence(
            date = LocalDate.of(2026, 12, 10),
            dayIndex = 3,
            time = time,
            subject = subject,
            roomRaw = room,
            teacherDisplay = "Иванов И.И.",
            typeRaw = "Прак",
            groups = listOf("23АН-о-41")
        )

    @Test
    fun resolverNowLessonWithParallelSubgroupsInOneSlot() {
        val lessons = listOf(
            occ("08:30 - 10:00", "425"),
            occ("08:30 - 10:00", "426", subject = "Другой предмет")
        )
        val status = TeacherDayStatusResolver.resolve(lessons, LocalTime.of(9, 15))
        assertTrue(status is TeacherDayStatusResolver.Status.Now)
        assertEquals(2, (status as TeacherDayStatusResolver.Status.Now).lessons.size)
    }

    @Test
    fun resolverBreakBetweenLessons() {
        val lessons = listOf(
            occ("08:30 - 10:00", "425"),
            occ("10:10 - 11:40", "431")
        )
        val status = TeacherDayStatusResolver.resolve(lessons, LocalTime.of(10, 5))
        assertTrue(status is TeacherDayStatusResolver.Status.Break)
        val br = status as TeacherDayStatusResolver.Status.Break
        assertEquals("425", br.previous.first().roomRaw)
        assertEquals("431", br.next.first().roomRaw)
    }

    // ---------- TeacherSuggester ----------

    @Test
    fun pinnedTeachersDedupFormatsAndPreferFullDisplayName() {
        val entries = listOf(
            TeacherHistoryEntry("Иванова И.И.", LocalDate.of(2026, 12, 1)),
            TeacherHistoryEntry("Иванова Инна Игоревна", LocalDate.of(2026, 12, 8)),
            TeacherHistoryEntry("", LocalDate.of(2026, 12, 8)),
            TeacherHistoryEntry("Петров П.П.", LocalDate.of(2026, 11, 1))
        )
        val pinned = TeacherSuggester.pinned(entries)
        assertEquals(2, pinned.size)
        // Most recent first.
        assertEquals("Иванова Инна Игоревна", pinned[0].displayName)
        assertEquals("иванова|ии", pinned[0].canonicalKey)
        assertEquals(LocalDate.of(2026, 12, 8), pinned[0].lastSeen)
    }

    @Test
    fun pinnedMultiTeacherEntryDisplaysOneNamePerSuggestion() {
        val entries = listOf(
            TeacherHistoryEntry("Иванов И.И., Петров П.П.", LocalDate.of(2026, 12, 8))
        )
        val pinned = TeacherSuggester.pinned(entries)
        assertEquals(2, pinned.size)
        assertEquals(setOf("Иванов И.И.", "Петров П.П."), pinned.map { it.displayName }.toSet())
    }

    @Test
    fun pinnedDegreePrefixSegmentIsNotDisplayedAsTeacher() {
        val entries = listOf(
            TeacherHistoryEntry("к.ф.н., Ковалёва Анна Сергеевна", LocalDate.of(2026, 12, 8))
        )
        val pinned = TeacherSuggester.pinned(entries)
        assertEquals(1, pinned.size)
        assertEquals("Ковалёва Анна Сергеевна", pinned[0].displayName)
    }

    @Test
    fun suggestionsMatchByPrefixTypoAndYo() {
        val candidates = TeacherSuggester.pinned(
            listOf(
                TeacherHistoryEntry("Ковалёва Анна Сергеевна", LocalDate.of(2026, 12, 1)),
                TeacherHistoryEntry("Иванов Иван Иванович", LocalDate.of(2026, 12, 1))
            )
        )
        assertEquals("ковалева|ас", TeacherSuggester.suggest("ковал", candidates).first().canonicalKey)
        assertEquals("ковалева|ас", TeacherSuggester.suggest("кавалева", candidates).first().canonicalKey)
        assertEquals(candidates, TeacherSuggester.suggest("", candidates))
    }

    @Test
    fun mergeSumsCountsTakesMaxDateAndFullerName() {
        val first = TeacherSuggester.pinned(
            listOf(
                TeacherHistoryEntry("Иванова И.И.", LocalDate.of(2026, 12, 1)),
                TeacherHistoryEntry("Иванова И.И.", LocalDate.of(2026, 12, 2))
            )
        )
        val second = TeacherSuggester.pinned(
            listOf(
                TeacherHistoryEntry("Иванова Инна Игоревна", LocalDate.of(2026, 12, 8)),
                TeacherHistoryEntry("Петров П.П.", LocalDate.of(2026, 11, 1))
            )
        )
        val merged = TeacherSuggester.merge(first, second)
        assertEquals(2, merged.size)
        // Самый свежий — первым (как в pinned).
        assertEquals("Иванова Инна Игоревна", merged[0].displayName)
        assertEquals("иванова|ии", merged[0].canonicalKey)
        assertEquals(3, merged[0].lessonCount)
        assertEquals(LocalDate.of(2026, 12, 8), merged[0].lastSeen)
        assertEquals("петров|пп", merged[1].canonicalKey)
        assertEquals(1, merged[1].lessonCount)
    }

    @Test
    fun mergeWithEmptySideReturnsOtherList() {
        val pinned = TeacherSuggester.pinned(
            listOf(TeacherHistoryEntry("Иванов Иван Иванович", LocalDate.of(2026, 12, 1)))
        )
        assertEquals(pinned, TeacherSuggester.merge(pinned, emptyList()))
        assertEquals(pinned, TeacherSuggester.merge(emptyList(), pinned))
    }

    // ---------- TeacherOccurrenceIndex ----------

    @Test
    fun occurrenceIndexDedupsStreamLessonsAcrossGroups() {
        val lesson = { teacher: String ->
            PublicLesson(dayIndex = 3, time = "08:30 - 10:00", subject = "Математика", room = "425", teacher = teacher, type = "Лекц")
        }
        val index = TeacherWeekIndex(
            weekKey = "07.12.2026_13.12.2026",
            groups = listOf(
                PublicGroupInfo(name = "23АН-о-41", compoundKey = "own"),
                PublicGroupInfo(name = "23АК-о-41", compoundKey = "other")
            ),
            lessonsByCompound = mapOf(
                "own" to listOf(lesson("Иванов И.И."), lesson("Петров П.П.")),
                "other" to listOf(lesson("Иванов Иван Иванович"))
            )
        )
        // 2026-12-10 is Thursday -> dayIndex 3.
        val occ = TeacherOccurrenceIndex.build(index, LocalDate.of(2026, 12, 10), "Иванов", ownCompoundKey = "own")
        assertEquals(1, occ.size)
        assertEquals(listOf("23АК-о-41", "23АН-о-41"), occ[0].groups)
        assertEquals("425", occ[0].roomRaw)
    }

    @Test
    fun earlyStopOnlyWhenFoundInNormalModeWhileRunning() {
        assertTrue(
            TeacherEarlyStopPolicy.shouldStop(
                foundForSelectedDate = true, priorityComplete = true, fullCheck = false, sweepRunning = true
            )
        )
        // Сначала добираются все исторические группы — по первому хиту не останавливаемся.
        assertFalse(
            TeacherEarlyStopPolicy.shouldStop(
                foundForSelectedDate = true, priorityComplete = false, fullCheck = false, sweepRunning = true
            )
        )
        assertFalse(
            TeacherEarlyStopPolicy.shouldStop(
                foundForSelectedDate = true, priorityComplete = true, fullCheck = true, sweepRunning = true
            )
        )
        assertFalse(
            TeacherEarlyStopPolicy.shouldStop(
                foundForSelectedDate = false, priorityComplete = true, fullCheck = false, sweepRunning = true
            )
        )
        assertFalse(
            TeacherEarlyStopPolicy.shouldStop(
                foundForSelectedDate = true, priorityComplete = true, fullCheck = false, sweepRunning = false
            )
        )
    }

    // ---------- TeacherHistoryIndex ----------

    private fun historyOf(vararg records: Triple<String, String, String>): TeacherGroupHistory {
        val working = mutableMapOf<String, MutableMap<String, ru.nya.nyeios.data.model.TeacherGroupMark>>()
        for ((week, compound, teacherKey) in records) {
            TeacherHistoryIndex.record(working, week, compound, listOf(teacherKey))
        }
        return TeacherGroupHistory(byTeacher = working)
    }

    @Test
    fun historyMarksExactInitialsAndSurnameOnly() {
        val history = historyOf(
            Triple("30.11.2026", "g1", "иванов|ии"),
            Triple("30.11.2026", "g2", "иванов|пп"),
            Triple("30.11.2026", "g3", "петров|пп")
        )
        val exact = TeacherHistoryIndex.marksForQuery(history, "Иванов И.И.")
        assertEquals(setOf("g1"), exact.keys)
        assertTrue(exact.getValue("g1").exact)

        val surnameOnly = TeacherHistoryIndex.marksForQuery(history, "Иванов")
        assertEquals(setOf("g1", "g2"), surnameOnly.keys)
        assertFalse(surnameOnly.values.any { it.exact })
    }

    @Test
    fun historySurnameOnlyCapKeepsMostRecentGroups() {
        val records = (1..10).map { i ->
            Triple("%02d.11.2026".format(i), "g$i", "иванов|ии")
        }.toTypedArray()
        val marks = TeacherHistoryIndex.marksForQuery(historyOf(*records), "Иванов")
        assertEquals(TeacherHistoryIndex.SURNAME_ONLY_TIER0_CAP, marks.size)
        assertTrue(marks.containsKey("g10"))
        assertFalse(marks.containsKey("g1"))
        assertFalse(marks.containsKey("g2"))
    }

    @Test
    fun historyRecordCountsWeeksAndPruneDropsOldSemester() {
        val history = historyOf(
            Triple("07.12.2026", "g1", "иванов|ии"),
            Triple("07.12.2026", "g1", "иванов|ии"),
            Triple("14.12.2026", "g1", "иванов|ии"),
            Triple("01.09.2026", "g2", "иванов|ии")
        )
        val mark = history.byTeacher.getValue("иванов|ии").getValue("g1")
        assertEquals("14.12.2026", mark.lastSeenWeek)
        assertEquals(2, mark.seenWeeks)

        val pruned = TeacherHistoryIndex.prune(history, "14.09.2026")
        assertEquals(setOf("g1"), pruned.byTeacher.getValue("иванов|ии").keys)
    }

    @Test
    fun tier0CompleteRequiresAllHistoricalGroupsFetched() {
        assertTrue(TeacherHistoryIndex.tier0Complete(setOf("a", "b"), setOf("a", "b", "c")))
        assertFalse(TeacherHistoryIndex.tier0Complete(setOf("a", "b"), setOf("a")))
        assertTrue(TeacherHistoryIndex.tier0Complete(emptySet(), emptySet()))
    }

    @Test
    fun resolverBeforeFirstAndAfterLast() {
        val lessons = listOf(occ("08:30 - 10:00", "425"))
        assertTrue(
            TeacherDayStatusResolver.resolve(lessons, LocalTime.of(7, 0))
                is TeacherDayStatusResolver.Status.BeforeFirst
        )
        assertTrue(
            TeacherDayStatusResolver.resolve(lessons, LocalTime.of(18, 0))
                is TeacherDayStatusResolver.Status.AfterLast
        )
        assertTrue(
            TeacherDayStatusResolver.resolve(emptyList(), LocalTime.of(12, 0))
                is TeacherDayStatusResolver.Status.NoLessons
        )
    }
}
