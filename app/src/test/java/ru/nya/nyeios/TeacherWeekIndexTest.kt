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
    fun concurrencyDegradesOnTransientFailuresOnly() {
        assertEquals(2, TeacherScheduleRepository.nextConcurrency(3, transientFailure = true))
        assertEquals(1, TeacherScheduleRepository.nextConcurrency(2, transientFailure = true))
        assertEquals(1, TeacherScheduleRepository.nextConcurrency(1, transientFailure = true))
        assertEquals(3, TeacherScheduleRepository.nextConcurrency(3, transientFailure = false))
    }

    @Test
    fun transientBackoffGrowsAndCaps() {
        // Live gate: after ~27 rapid POSTs the public server ant-floods with
        // instant 503s — the sweep must pause and retry, not mark everything failed.
        assertEquals(0L, TeacherScheduleRepository.transientBackoffMs(0))
        assertEquals(5_000L, TeacherScheduleRepository.transientBackoffMs(1))
        assertEquals(10_000L, TeacherScheduleRepository.transientBackoffMs(2))
        assertEquals(30_000L, TeacherScheduleRepository.transientBackoffMs(4))
        assertEquals(30_000L, TeacherScheduleRepository.transientBackoffMs(10))
        assertTrue(TeacherScheduleRepository.shouldRetry(attempt = 1))
        assertFalse(TeacherScheduleRepository.shouldRetry(attempt = 3))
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
    fun pauseAfterOwnFacultyOnlyWhenNothingFoundAndNotAcknowledged() {
        assertTrue(
            TeacherEarlyStopPolicy.shouldPauseAfterOwnFaculty(
                doneGroups = 22, ownFacultyTotal = 22, foundForSelectedDate = false,
                fullCheck = false, warningAcknowledged = false, sweepRunning = true
            )
        )
        assertFalse(
            TeacherEarlyStopPolicy.shouldPauseAfterOwnFaculty(
                doneGroups = 22, ownFacultyTotal = 22, foundForSelectedDate = true,
                fullCheck = false, warningAcknowledged = false, sweepRunning = true
            )
        )
        assertFalse(
            TeacherEarlyStopPolicy.shouldPauseAfterOwnFaculty(
                doneGroups = 22, ownFacultyTotal = 22, foundForSelectedDate = false,
                fullCheck = false, warningAcknowledged = true, sweepRunning = true
            )
        )
        assertFalse(
            TeacherEarlyStopPolicy.shouldPauseAfterOwnFaculty(
                doneGroups = 5, ownFacultyTotal = 22, foundForSelectedDate = false,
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
