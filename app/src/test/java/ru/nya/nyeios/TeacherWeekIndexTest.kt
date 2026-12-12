package ru.nya.nyeios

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
    fun orderGroupsPrioritizesOwnFacultyThenTeacherFaculties() {
        fun grp(name: String, faculty: String) =
            PublicGroupInfo(name = name, compoundKey = name, facultyUid = faculty, facultyName = faculty)
        val groups = listOf(
            grp("Б1", "fac-b"), grp("А2", "fac-a"), grp("В1", "fac-c"), grp("А1", "fac-a")
        )
        // Teacher already seen in fac-c lessons of a previous partial sweep.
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
        // Own faculty (fac-a) first, then teacher's faculty (fac-c), then the rest.
        assertEquals(listOf("А1", "А2", "В1", "Б1"), ordered.map { it.compoundKey })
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
    fun freshnessUsesSavedAtAndTtl() {
        val ttl = 6L * 60 * 60 * 1000
        assertTrue(TeacherScheduleRepository.isFresh(savedAt = 1_000L, now = 1_000L + ttl - 1, ttlMs = ttl))
        assertFalse(TeacherScheduleRepository.isFresh(savedAt = 1_000L, now = 1_000L + ttl, ttlMs = ttl))
        assertFalse(TeacherScheduleRepository.isFresh(savedAt = 0L, now = 5_000L, ttlMs = ttl))
    }
}
