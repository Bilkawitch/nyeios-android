package ru.nya.nyeios

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nya.nyeios.data.model.PublicGroupInfo
import ru.nya.nyeios.data.model.PublicLesson
import ru.nya.nyeios.data.model.TeacherEarlyStopPolicy
import ru.nya.nyeios.data.model.TeacherWeekIndex
import ru.nya.nyeios.data.repository.TeacherScheduleRepository

class TeacherWeekIndexTest {

    private fun group(id: String) = PublicGroupInfo(name = "GR$id", compoundKey = id)

    @Test
    fun missingGroupsIsFetchedMinusAllRetryFailedOnes() {
        val index = TeacherWeekIndex(
            weekKey = "07.12.2026_13.12.2026",
            groups = listOf(group("a"), group("b"), group("c"), group("d")),
            fetchedGroupIds = setOf("a", "b"),
            failedGroupIds = setOf("c")
        )
        // "c" failed before — must be retried on resume, "d" never tried.
        assertEquals(listOf("c", "d"), TeacherScheduleRepository.missingGroupIds(index))
        assertFalse(TeacherScheduleRepository.isComplete(index))
    }

    @Test
    fun completeOnlyWhenEveryGroupFetched() {
        val index = TeacherWeekIndex(
            weekKey = "w",
            groups = listOf(group("a"), group("b")),
            fetchedGroupIds = setOf("a", "b")
        )
        assertTrue(TeacherScheduleRepository.isComplete(index))
        assertEquals(emptyList<String>(), TeacherScheduleRepository.missingGroupIds(index))
    }

    @Test
    fun emptyGroupFallsIntoFetchedNotLessons() {
        // A group whose week has no table is "fetched empty", not missing.
        val index = TeacherWeekIndex(
            weekKey = "w",
            groups = listOf(group("a")),
            fetchedGroupIds = setOf("a"),
            lessonsByCompound = emptyMap()
        )
        assertTrue(TeacherScheduleRepository.isComplete(index))
    }

    @Test
    fun pacingIntervalDoublesUnderThrottleAndDecaysAfterSuccess() {
        // Live gate: after ~27 rapid POSTs the public server ant-floods with
        // instant 503s — the sweep paces request starts instead of degrading
        // concurrency forever, and aborts after too many throttle batches.
        assertEquals(1_200L, TeacherScheduleRepository.nextIntervalMs(600, transientFailure = true))
        assertEquals(8_000L, TeacherScheduleRepository.nextIntervalMs(4_000, transientFailure = true))
        assertEquals(8_000L, TeacherScheduleRepository.nextIntervalMs(8_000, transientFailure = true))
        assertEquals(850L, TeacherScheduleRepository.nextIntervalMs(1_000, transientFailure = false))
        assertEquals(600L, TeacherScheduleRepository.nextIntervalMs(600, transientFailure = false))
        assertEquals(600L, TeacherScheduleRepository.nextIntervalMs(500, transientFailure = false))
        assertTrue(TeacherScheduleRepository.shouldAbortThrottle(6))
        assertFalse(TeacherScheduleRepository.shouldAbortThrottle(5))
        // Conservative default after the live gate.
        assertEquals(2, TeacherScheduleRepository.DEFAULT_CONCURRENCY)
    }

    @Test
    fun orderGroupsPrioritizesTeacherFacultiesWhenOwnFacultyHasNoHitYet() {
        fun grp(name: String, faculty: String) =
            PublicGroupInfo(name = name, compoundKey = name, facultyUid = faculty, facultyName = faculty)
        val groups = listOf(
            grp("Б1", "fac-b"), grp("А2", "fac-a"), grp("В1", "fac-c"), grp("А1", "fac-a")
        )
        // Teacher already confirmed in fac-c (any day), no hits on own fac-a yet:
        // his faculty goes before the own-faculty remainder.
        val cached = mapOf(
            "В1" to listOf(
                PublicLesson(dayIndex = 0, time = "08:30 - 10:00", subject = "S", room = "1", teacher = "Иванов Иван Иванович")
            )
        )
        val ordered = TeacherScheduleRepository.orderGroups(
            groups = groups,
            ownGroupName = "А1",
            teacherQuery = "Иванов И.И.",
            lessonsByCompound = cached
        )
        assertEquals(listOf("В1", "А1", "А2", "Б1"), ordered.map { it.compoundKey })
    }

    @Test
    fun orderGroupsKeepsOwnFacultyFirstWhenOwnFacultyAlreadyHasHit() {
        fun grp(name: String, faculty: String) =
            PublicGroupInfo(name = name, compoundKey = name, facultyUid = faculty, facultyName = faculty)
        val groups = listOf(
            grp("Б1", "fac-b"), grp("А2", "fac-a"), grp("В1", "fac-c"), grp("А1", "fac-a")
        )
        val lesson = PublicLesson(
            dayIndex = 0, time = "08:30 - 10:00", subject = "S", room = "1", teacher = "Иванов Иван Иванович"
        )
        val cached = mapOf("А2" to listOf(lesson), "В1" to listOf(lesson))
        val ordered = TeacherScheduleRepository.orderGroups(
            groups = groups,
            ownGroupName = "А1",
            teacherQuery = "Иванов И.И.",
            lessonsByCompound = cached
        )
        assertEquals(listOf("А1", "А2", "В1", "Б1"), ordered.map { it.compoundKey })
    }

    @Test
    fun deprioritizedGroupLosesPriorityOnlyWithinItsTier() {
        fun grp(name: String, faculty: String) =
            PublicGroupInfo(name = name, compoundKey = name, facultyUid = faculty, facultyName = faculty)
        val groups = listOf(grp("А1", "fac-a"), grp("В1", "fac-c"), grp("В2", "fac-c"))
        val mark = ru.nya.nyeios.data.model.TeacherHistoryIndex.Tier0Mark(
            lastSeenWeek = "07.12.2026", exact = true
        )
        val ordered = TeacherScheduleRepository.orderGroups(
            groups = groups,
            ownGroupName = "А1",
            teacherQuery = "Иванов И.И.",
            lessonsByCompound = emptyMap(),
            historyMarks = mapOf("В1" to mark, "В2" to mark),
            deprioritized = setOf("В1")
        )
        // В1 транзиентно упал: внутри исторического яруса ушёл за В2, но не в хвост очереди.
        assertEquals(listOf("В2", "В1", "А1"), ordered.map { it.compoundKey })
    }

    @Test
    fun noTableAbortTriggersAcrossFacultiesOrSingleFacultyStreak() {
        assertFalse(TeacherScheduleRepository.shouldAbortNoTable(streak = 4, distinctFaculties = 5))
        assertTrue(TeacherScheduleRepository.shouldAbortNoTable(streak = 5, distinctFaculties = 3))
        assertFalse(TeacherScheduleRepository.shouldAbortNoTable(streak = 5, distinctFaculties = 1))
        assertTrue(TeacherScheduleRepository.shouldAbortNoTable(streak = 8, distinctFaculties = 1))
        // Чередование двух факультетов: streak считается суммарно по ответам, не по факультету.
        assertFalse(TeacherScheduleRepository.shouldAbortNoTable(streak = 7, distinctFaculties = 2))
        assertTrue(TeacherScheduleRepository.shouldAbortNoTable(streak = 12, distinctFaculties = 2))
    }

    @Test
    fun pickBatchSkipsRecentlyFailedGroupsWhenAlternativesExist() {
        fun grp(id: String) = PublicGroupInfo(name = id, compoundKey = id)
        val ordered = listOf(grp("a"), grp("b"), grp("c"))
        // a упала в батче 5: в батче 6 её пропускаем, в батче 7 cooldown истёк.
        assertEquals(
            listOf("b", "c"),
            TeacherScheduleRepository.pickBatch(ordered, 2, mapOf("a" to 5), batchIndex = 6).map { it.compoundKey }
        )
        assertEquals(
            listOf("a", "b"),
            TeacherScheduleRepository.pickBatch(ordered, 2, mapOf("a" to 5), batchIndex = 7).map { it.compoundKey }
        )
        // Альтернатив нет — группа берётся в батч сразу, иначе очередь встаёт.
        assertEquals(
            listOf("a"),
            TeacherScheduleRepository.pickBatch(listOf(grp("a")), 2, mapOf("a" to 5), batchIndex = 6)
                .map { it.compoundKey }
        )
    }

    @Test
    fun historicalGroupsComeBeforeOwnFacultyRemainder() {
        fun grp(name: String, faculty: String) =
            PublicGroupInfo(name = name, compoundKey = name, facultyUid = faculty, facultyName = faculty)
        val groups = listOf(
            grp("А1", "fac-a"), grp("А2", "fac-a"), grp("В1", "fac-c"), grp("Б1", "fac-b")
        )
        val marks = mapOf(
            "В1" to ru.nya.nyeios.data.model.TeacherHistoryIndex.Tier0Mark(
                lastSeenWeek = "07.12.2026", exact = true
            )
        )
        val ordered = TeacherScheduleRepository.orderGroups(
            groups = groups,
            ownGroupName = "А1",
            teacherQuery = "Иванов И.И.",
            lessonsByCompound = emptyMap(),
            historyMarks = marks
        )
        // Historical exact group first (even on another faculty), then own faculty, then rest.
        assertEquals(listOf("В1", "А1", "А2", "Б1"), ordered.map { it.compoundKey })
    }

    @Test
    fun fullTimeGroupsComeBeforeCorrespondenceInRestTier() {
        val groups = listOf(
            PublicGroupInfo(name = "А1", compoundKey = "a1", facultyUid = "fac-x", eduFormName = "Заочная"),
            PublicGroupInfo(name = "Б1", compoundKey = "b1", facultyUid = "fac-x", eduFormName = "Очная"),
            PublicGroupInfo(name = "В1", compoundKey = "v1", facultyUid = "fac-x", eduFormName = "Очно-заочная")
        )
        val ordered = TeacherScheduleRepository.orderGroups(
            groups = groups,
            ownGroupName = null,
            teacherQuery = "Иванов",
            lessonsByCompound = emptyMap()
        )
        assertEquals(listOf("b1", "v1", "a1"), ordered.map { it.compoundKey })
    }

    @Test
    fun pauseAfterPriorityTiersOnlyWhenNothingFoundAndNotAcknowledged() {
        assertTrue(
            TeacherEarlyStopPolicy.shouldPauseAfterPriorityTiers(
                priorityDoneGroups = 22, priorityTotal = 22, foundForSelectedDate = false,
                fullCheck = false, warningAcknowledged = false, sweepRunning = true
            )
        )
        assertFalse(
            TeacherEarlyStopPolicy.shouldPauseAfterPriorityTiers(
                priorityDoneGroups = 22, priorityTotal = 22, foundForSelectedDate = true,
                fullCheck = false, warningAcknowledged = false, sweepRunning = true
            )
        )
        assertFalse(
            TeacherEarlyStopPolicy.shouldPauseAfterPriorityTiers(
                priorityDoneGroups = 22, priorityTotal = 22, foundForSelectedDate = false,
                fullCheck = false, warningAcknowledged = true, sweepRunning = true
            )
        )
        assertFalse(
            TeacherEarlyStopPolicy.shouldPauseAfterPriorityTiers(
                priorityDoneGroups = 5, priorityTotal = 22, foundForSelectedDate = false,
                fullCheck = false, warningAcknowledged = false, sweepRunning = true
            )
        )
    }

    @Test
    fun priorityGroupIdsUnitesTier0AndOwnFaculty() {
        fun grp(name: String, faculty: String) =
            PublicGroupInfo(name = name, compoundKey = name, facultyUid = faculty, facultyName = faculty)
        val groups = listOf(grp("А1", "fac-a"), grp("А2", "fac-a"), grp("В1", "fac-c"))
        assertEquals(
            setOf("А1", "А2", "В1"),
            TeacherScheduleRepository.priorityGroupIds(groups, "А1", setOf("В1", "ZZ"))
        )
        assertEquals(
            setOf("В1"),
            TeacherScheduleRepository.priorityGroupIds(groups, null, setOf("В1"))
        )
        assertTrue(TeacherScheduleRepository.shouldPauseBeforeBatch(true, false, true))
        assertFalse(TeacherScheduleRepository.shouldPauseBeforeBatch(true, true, true))
        assertFalse(TeacherScheduleRepository.shouldPauseBeforeBatch(true, false, false))
        assertFalse(TeacherScheduleRepository.shouldPauseBeforeBatch(false, false, true))
    }

    @Test
    fun hasTeacherLessonOnDayMatchesCanonicalQuery() {
        val lessons = mapOf(
            "g1" to listOf(
                PublicLesson(dayIndex = 1, time = "08:30 - 10:00", subject = "S", room = "1", teacher = "Иванов И.И.")
            )
        )
        assertTrue(TeacherScheduleRepository.hasTeacherLessonOnDay(lessons, "Иванов Иван Иванович", 1))
        assertFalse(TeacherScheduleRepository.hasTeacherLessonOnDay(lessons, "Иванов И.И.", 0))
        assertFalse(TeacherScheduleRepository.hasTeacherLessonOnDay(lessons, "Петров П.П.", 1))
        assertFalse(TeacherScheduleRepository.hasTeacherLessonOnDay(lessons, "", 1))
    }

    @Test
    fun periodProvenDefaultsFalseInOldJsonAndRoundTrips() {
        val gson = Gson()
        val oldJson = """{"version":2,"weekKey":"w","groups":[],"fetchedGroupIds":[],"failedGroupIds":[],"lessonsByCompound":{}}"""
        assertFalse(gson.fromJson(oldJson, TeacherWeekIndex::class.java).periodProven)
        val proven = TeacherWeekIndex(weekKey = "w", periodProven = true)
        assertTrue(gson.fromJson(gson.toJson(proven), TeacherWeekIndex::class.java).periodProven)
    }

    @Test
    fun freshnessUsesSavedAtAndTtl() {
        val ttl = 6L * 60 * 60 * 1000
        assertTrue(TeacherScheduleRepository.isFresh(savedAt = 1_000L, now = 1_000L + ttl - 1, ttlMs = ttl))
        assertFalse(TeacherScheduleRepository.isFresh(savedAt = 1_000L, now = 1_000L + ttl, ttlMs = ttl))
        assertFalse(TeacherScheduleRepository.isFresh(savedAt = 0L, now = 5_000L, ttlMs = ttl))
    }
}
