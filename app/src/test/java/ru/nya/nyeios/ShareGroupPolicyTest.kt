package ru.nya.nyeios

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nya.nyeios.data.history.ScoreHistoryCodec
import ru.nya.nyeios.data.model.DaySchedule
import ru.nya.nyeios.data.model.LessonItem
import ru.nya.nyeios.data.model.LessonType
import ru.nya.nyeios.data.model.WeekSchedule
import ru.nya.nyeios.data.share.ScheduleShareCodec
import ru.nya.nyeios.data.share.ShareGroupPolicy
import ru.nya.nyeios.data.share.SharePayload

/**
 * Политика проверки группы получателя: если на устройстве уже зарегистрирована
 * другая группа, приём данных отклоняется.
 */
class ShareGroupPolicyTest {

    private fun history(group: String) = ScoreHistoryCodec.ExportPayload(
        schema = ScoreHistoryCodec.SCHEMA_VERSION,
        app = ScoreHistoryCodec.APP_NAME,
        exportedAtMs = 1L,
        group = group,
        points = emptyList()
    )

    private fun schedule(group: String) = ScheduleShareCodec.ExportPayload(
        schema = ScheduleShareCodec.SCHEMA_VERSION,
        app = ScheduleShareCodec.APP_NAME,
        exportedAtMs = 1L,
        group = group,
        weeks = listOf(
            ScheduleShareCodec.fromWeek(
                WeekSchedule(
                    weekTitle = "W",
                    group = group,
                    startDate = "15.09.2026",
                    endDate = "20.09.2026",
                    offsetWeeks = 0,
                    days = listOf(
                        DaySchedule(
                            dayTitle = "Пн",
                            dayName = "Пн",
                            dateString = "15.09",
                            lessons = listOf(
                                LessonItem(
                                    time = "08:30 - 10:00",
                                    subject = "Математика",
                                    room = "301",
                                    teacher = "Иванов",
                                    type = LessonType.LECTURE
                                )
                            )
                        )
                    )
                ),
                group
            )
        )
    )

    private fun payload(scheduleGroup: String?, historyGroup: String?) = SharePayload(
        exportedAtMs = 1L,
        schedule = scheduleGroup?.let { schedule(it) },
        scoreHistory = historyGroup?.let { history(it) }
    )

    @Test
    fun senderGroupsCollectDistinctNonBlankGroups() {
        assertEquals(
            setOf("23АН-о-41"),
            ShareGroupPolicy.senderGroups(payload("23АН-о-41", "23АН-о-41"))
        )
        assertEquals(
            setOf("23АН-о-41"),
            ShareGroupPolicy.senderGroups(payload(" 23АН-о-41 ", null))
        )
        assertEquals(
            setOf("23АН-о-41"),
            ShareGroupPolicy.senderGroups(payload(null, "23АН-о-41"))
        )
        assertEquals(emptySet<String>(), ShareGroupPolicy.senderGroups(payload("  ", null)))
    }

    @Test
    fun sameGroupPassesEvenWithSpacesAndCase() {
        val p = payload("23АН-о-41", "23АН-о-41")
        assertFalse(ShareGroupPolicy.isMismatch(p, "23АН-о-41"))
        assertFalse(ShareGroupPolicy.isMismatch(p, " 23ан-о-41 "))
    }

    @Test
    fun differentRegisteredGroupIsRejected() {
        val p = payload("23АН-о-41", "23АН-о-41")
        assertTrue(ShareGroupPolicy.isMismatch(p, "22АН-о-41"))
        assertTrue(ShareGroupPolicy.isMismatch(payload(null, "23АН-о-41"), "22АН-о-41"))
        assertTrue(ShareGroupPolicy.isMismatch(payload("23АН-о-41", null), "22АН-о-41"))
    }

    @Test
    fun oneMismatchingPartRejectsWholePayload() {
        val p = payload("23АН-о-41", "22АН-о-41")
        assertTrue(ShareGroupPolicy.isMismatch(p, "23АН-о-41"))
        assertTrue(ShareGroupPolicy.isMismatch(p, "22АН-о-41"))
    }

    @Test
    fun unregisteredRecipientOrUnknownSenderGroupDoesNotBlock() {
        assertFalse(ShareGroupPolicy.isMismatch(payload("23АН-о-41", null), null))
        assertFalse(ShareGroupPolicy.isMismatch(payload("23АН-о-41", null), ""))
        assertFalse(ShareGroupPolicy.isMismatch(payload("23АН-о-41", null), "   "))
        assertFalse(ShareGroupPolicy.isMismatch(payload(null, null), "23АН-о-41"))
    }
}
