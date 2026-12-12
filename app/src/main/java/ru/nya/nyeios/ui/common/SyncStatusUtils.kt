package ru.nya.nyeios.ui.common

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class SyncState {
    FRESH,   // < 5 min: Green
    AGED,    // 5..30 min: Amber / Yellow
    STALE    // > 30 min: Red, triggers blinking refresh button
}

object SyncStatusUtils {
    const val FRESH_THRESHOLD_MS = 5 * 60 * 1000L
    const val STALE_THRESHOLD_MS = 30 * 60 * 1000L

    fun getSyncState(lastSyncTime: Long, currentTimeMs: Long = System.currentTimeMillis()): SyncState {
        if (lastSyncTime <= 0L) return SyncState.STALE
        val elapsed = maxOf(0L, currentTimeMs - lastSyncTime)
        return when {
            elapsed < FRESH_THRESHOLD_MS -> SyncState.FRESH
            elapsed <= STALE_THRESHOLD_MS -> SyncState.AGED
            else -> SyncState.STALE
        }
    }

    /**
     * Формат времени последнего обновления для верхнего индикатора:
     * сегодня — `HH:mm`, вчера — `вчера HH:mm`, раньше — `dd.MM HH:mm`.
     * При [showSeconds] добавляются секунды (`HH:mm:ss` / `dd.MM HH:mm:ss`).
     */
    fun formatSyncTime(
        timestamp: Long,
        showSeconds: Boolean,
        today: LocalDate = LocalDate.now(),
        locale: Locale = Locale.getDefault()
    ): String {
        if (timestamp <= 0L) return ""
        return try {
            val zoned = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault())
            val syncDate = zoned.toLocalDate()
            val timePattern = if (showSeconds) "HH:mm:ss" else "HH:mm"
            val timeStr = zoned.format(DateTimeFormatter.ofPattern(timePattern, locale))

            when {
                syncDate == today -> timeStr
                syncDate == today.minusDays(1) -> if (locale.language.equals("en", ignoreCase = true)) {
                    "yesterday $timeStr"
                } else {
                    "вчера $timeStr"
                }
                else -> zoned.format(
                    DateTimeFormatter.ofPattern(
                        if (showSeconds) "dd.MM HH:mm:ss" else "dd.MM HH:mm",
                        locale
                    )
                )
            }
        } catch (e: Exception) {
            ""
        }
    }
}
