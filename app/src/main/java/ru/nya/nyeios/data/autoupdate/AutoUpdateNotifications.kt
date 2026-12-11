package ru.nya.nyeios.data.autoupdate

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import ru.nya.nyeios.MainActivity
import ru.nya.nyeios.R
import ru.nya.nyeios.data.AppLocale
import ru.nya.nyeios.data.changes.CurriculumChanges
import ru.nya.nyeios.data.changes.ScheduleChanges

/** Стадии цикла автообновления; используются для прогресс-нотификации. */
enum class AutoUpdateStage { START, SCHEDULE, NEXT_WEEK, CURRICULUM, COMPARE }

/**
 * Уведомления подсистемы автообновления.
 *
 * Канал `auto_updates` намеренно `IMPORTANCE_DEFAULT` (не HIGH): это не будильник.
 * Прогресс — детерминированная нотификация с тем же id, что используется для
 * `ForegroundInfo`; итог — сгруппированный пакет в стиле Mihon: сводное уведомление
 * «NyEIOS» ([setGroupSummary]) и под-уведомления по одному на каждое изменение.
 */
object AutoUpdateNotifications {

    const val CHANNEL_ID = "auto_updates"
    const val PROGRESS_NOTIFICATION_ID = 7301
    const val RESULT_NOTIFICATION_ID = 7302

    /** Ключ группы итогового пакета «сводка + под-уведомления на каждое изменение». */
    const val GROUP_KEY = "ru.nya.nyeios.autoupdate.changes"

    /** База id под-уведомлений: реальный id = база + индекс в пакете. */
    const val CHILD_NOTIFICATION_ID_BASE = 7400

    /** Верхняя граница числа под-уведомлений в пакете (остальное — счётчик в сводке). */
    const val MAX_CHILDREN = 15

    private const val PREFS_NAME = "nyeios_autoupdate_notif"
    private const val KEY_CHILD_IDS = "child_ids"
    private const val KEY_NOTIFIED_SIGNATURE = "notified_signature"

    /** Разложенный по полям прогресс: заголовок + текст стадии + процент. */
    data class Progress(val percent: Int, val stageText: String, val title: String)

    /** Процент/текст для стадии (чистая часть, без Android API). */
    fun progress(percent: Int, stage: AutoUpdateStage): Progress {
        val clamped = percent.coerceIn(0, 100)
        return Progress(
            percent = clamped,
            stageText = stageText(clamped, stage),
            title = AppLocale.pick("Обновление NyEIOS", "NyEIOS update")
        )
    }

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            AppLocale.pick("Автообновление", "Auto-update"),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = AppLocale.pick(
                "Прогресс и изменения при автообновлении",
                "Progress and changes during auto-update"
            )
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }

    /**
     * Собирает (но не показывает) детерминированную прогресс-нотификацию.
     * Возвращаемое значение подходит и для [NotificationManagerCompat.notify],
     * и для `ForegroundInfo` — notificationId общий: [PROGRESS_NOTIFICATION_ID].
     */
    fun progressNotification(
        context: Context,
        percent: Int,
        stage: AutoUpdateStage
    ): Notification {
        ensureChannel(context)
        val progress = progress(percent, stage)
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle(progress.title)
            .setContentText(progress.stageText)
            .setProgress(100, progress.percent, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentIntent(context, PROGRESS_NOTIFICATION_ID))
            .build()
    }

    /** Показать/обновить прогресс обычным способом (без foreground-service). */
    fun postProgress(context: Context, notification: Notification) {
        try {
            NotificationManagerCompat.from(context).notify(PROGRESS_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Разрешение отозвали между проверкой и показом.
        } catch (_: Exception) {
            // Показ уведомления не должен ронять фоновую работу.
        }
    }

    /**
     * Итоговый пакет: сводка «NyEIOS» (group summary) + по под-уведомлению на каждое
     * изменение (не больше [MAX_CHILDREN]). Прошлый пакет гасится по сохранённым id,
     * чтобы дети позапрошлого цикла не висели в шторке рядом с новыми.
     *
     * Дедупликация между циклами: если набор непросмотренных изменений не изменился
     * с прошлого показа (подпись совпала), пакет повторно не показывается — он уже
     * лежит в шторке. Подпись сбрасывается в [clearNotifiedSignature], когда
     * непросмотренных изменений не осталось.
     */
    fun showChanges(
        context: Context,
        schedule: ScheduleChanges,
        curriculum: CurriculumChanges
    ) {
        val specs = AutoUpdateNotificationText.childSpecs(schedule, curriculum)
        if (specs.isEmpty()) return
        val signature = AutoUpdateNotificationText.notifiedSignature(specs)
        if (signature == lastNotifiedSignature(context)) return
        ensureChannel(context)
        cancelPreviousChildren(context)

        val openIntent = contentIntent(context, RESULT_NOTIFICATION_ID)
        val summaryText = AutoUpdateNotificationText.groupSummaryText(schedule, curriculum)
        val summary = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle("NyEIOS")
            .setContentText(summaryText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summaryText))
            .setGroup(GROUP_KEY)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openIntent)
            .addAction(0, AppLocale.pick("Открыть", "Open"), openIntent)
            .build()

        val shown = specs.take(MAX_CHILDREN)
        val postedIds = ArrayList<Int>(shown.size)
        try {
            val manager = NotificationManagerCompat.from(context)
            manager.notify(RESULT_NOTIFICATION_ID, summary)
            shown.forEachIndexed { index, spec ->
                val childId = CHILD_NOTIFICATION_ID_BASE + index
                val child = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(iconFor(spec.kind))
                    .setContentTitle(spec.title)
                    .setContentText(spec.text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(spec.bigText))
                    .setGroup(GROUP_KEY)
                    .setAutoCancel(true)
                    .setCategory(NotificationCompat.CATEGORY_STATUS)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setContentIntent(contentIntent(context, childId))
                    .build()
                manager.notify(childId, child)
                postedIds += childId
            }
            saveChildIds(context, postedIds)
            saveNotifiedSignature(context, signature)
        } catch (_: SecurityException) {
            // Разрешение отозвали между проверкой и показом.
        } catch (_: Exception) {
            // Итоговое уведомление — не критично для цикла.
        }
    }

    private fun iconFor(kind: AutoUpdateNotificationText.ChangeChildKind): Int = when (kind) {
        AutoUpdateNotificationText.ChangeChildKind.ADDED -> R.drawable.ic_notif_added
        AutoUpdateNotificationText.ChangeChildKind.REMOVED -> R.drawable.ic_notif_removed
        AutoUpdateNotificationText.ChangeChildKind.MODIFIED -> R.drawable.ic_notif_modified
        AutoUpdateNotificationText.ChangeChildKind.SCORE -> R.drawable.ic_notif_score
    }

    private fun cancelPreviousChildren(context: Context) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val previous = prefs.getString(KEY_CHILD_IDS, null)
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull() }
                .orEmpty()
            if (previous.isEmpty()) return
            val manager = NotificationManagerCompat.from(context)
            previous.forEach { manager.cancel(it) }
            prefs.edit().remove(KEY_CHILD_IDS).apply()
        } catch (_: Exception) {
            // Чистка прошлого пакета не должна ломать показ нового.
        }
    }

    private fun saveChildIds(context: Context, ids: List<Int>) {
        try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CHILD_IDS, ids.joinToString(","))
                .apply()
        } catch (_: Exception) {
            // ignore
        }
    }

    private fun lastNotifiedSignature(context: Context): String? {
        return try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_NOTIFIED_SIGNATURE, null)
        } catch (_: Exception) {
            null
        }
    }

    private fun saveNotifiedSignature(context: Context, signature: String) {
        try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_NOTIFIED_SIGNATURE, signature)
                .apply()
        } catch (_: Exception) {
            // ignore
        }
    }

    /**
     * Забыть подпись показанного пакета: непросмотренных изменений больше нет,
     * поэтому тот же набор в будущем — новый повод показать уведомление.
     */
    fun clearNotifiedSignature(context: Context) {
        try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_NOTIFIED_SIGNATURE)
                .apply()
        } catch (_: Exception) {
            // ignore
        }
    }

    /** Убрать прогресс-нотификацию (и завершить foreground-режим). */
    fun cancelProgress(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(PROGRESS_NOTIFICATION_ID)
        } catch (_: Exception) {
            // ignore
        }
    }

    private fun stageText(percent: Int, stage: AutoUpdateStage): String = when (stage) {
        AutoUpdateStage.START -> AppLocale.pick("Подготовка… $percent%", "Preparing… $percent%")
        AutoUpdateStage.SCHEDULE -> AppLocale.pick("Расписание… $percent%", "Schedule… $percent%")
        AutoUpdateStage.NEXT_WEEK -> AppLocale.pick("Следующая неделя… $percent%", "Next week… $percent%")
        AutoUpdateStage.CURRICULUM -> AppLocale.pick("Успеваемость… $percent%", "Grades… $percent%")
        AutoUpdateStage.COMPARE -> AppLocale.pick("Сравнение изменений… $percent%", "Comparing changes… $percent%")
    }

    private fun contentIntent(context: Context, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}
