package ru.nya.nyeios.data.update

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
import ru.nya.nyeios.data.model.UpdateInfo
import ru.nya.nyeios.data.reminders.ReminderPermissions

/**
 * Уведомление о доступном обновлении приложения (фоновая проверка раз в час).
 * Канал `app_updates` намеренно `IMPORTANCE_DEFAULT`: это не срочное событие.
 * Один и тот же релиз уведомляется один раз: версия последнего показанного
 * уведомления хранится в тех же prefs, что и у [UpdateRepository].
 */
object AppUpdateNotifications {

    const val CHANNEL_ID = "app_updates"
    const val NOTIFICATION_ID = 7303

    private const val PREFS_NAME = "nyeios_update_prefs"
    private const val KEY_NOTIFIED_VERSION = "notified_update_version"

    /** Чистая часть дедупликации: уведомлять только если эту версию ещё не показывали. */
    fun shouldNotify(notifiedVersion: String?, remoteVersion: String): Boolean =
        notifiedVersion != remoteVersion

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            AppLocale.pick("Обновления приложения", "App updates"),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = AppLocale.pick(
                "Доступна новая версия NyEIOS",
                "A new NyEIOS version is available"
            )
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }

    /**
     * Показывает уведомление, если эту версию ещё не показывали.
     * Возвращает true, если уведомление реально поставлено; без разрешения
     * на уведомления версия не запоминается — покажет при следующем запуске воркера.
     */
    fun showIfNew(context: Context, info: UpdateInfo): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!shouldNotify(prefs.getString(KEY_NOTIFIED_VERSION, null), info.version)) return false
        if (!ReminderPermissions.notificationsEnabled(context)) return false
        ensureChannel(context)

        val text = info.changelog.ifBlank {
            AppLocale.pick(
                "Откройте приложение, чтобы установить новую версию",
                "Open the app to install the new version"
            )
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle(
                AppLocale.pick(
                    "Доступно обновление NyEIOS v${info.version}",
                    "NyEIOS update v${info.version} available"
                )
            )
            .setContentText(text.lines().firstOrNull().orEmpty())
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(contentIntent(context))
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            prefs.edit().putString(KEY_NOTIFIED_VERSION, info.version).apply()
            true
        } catch (_: Exception) {
            // Показ уведомления не должен ронять фоновую работу.
            false
        }
    }

    private fun contentIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}
