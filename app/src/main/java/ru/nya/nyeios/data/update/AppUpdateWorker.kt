package ru.nya.nyeios.data.update

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Фоновая проверка наличия обновления приложения раз в час.
 * Сама проверка — [UpdateRepository.checkForUpdate] без force: ETag/304
 * не расходует лимит GitHub API, а недоступность сети/лимита отдаёт кэш.
 * Одинаковый релиз повторно не уведомляется (дедупликация — в
 * [AppUpdateNotifications.showIfNew]).
 */
class AppUpdateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        return try {
            val info = withContext(Dispatchers.IO) {
                UpdateRepository.getInstance(context).checkForUpdate()
            }
            if (info == null) {
                Log.i(TAG, "no update")
            } else {
                val shown = AppUpdateNotifications.showIfNew(context, info)
                Log.i(TAG, "update ${info.version} available, notified=$shown")
            }
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "app update check failed", e)
            if (runAttemptCount < 1) Result.retry() else Result.success()
        }
    }

    private companion object {
        const val TAG = "NyEIOS-AppUpdate"
    }
}

/**
 * Планировщик часовой фоновой проверки. Политика KEEP: повторные вызовы
 * (каждый старт процесса) не сбрасывают уже поставленный таймер.
 */
object AppUpdateScheduler {

    const val UNIQUE_WORK_NAME = "nyeios_app_update_check"

    fun schedule(context: Context) {
        // На IO, как в AutoUpdateScheduler: первый getInstance открывает БД WorkManager,
        // и делать это на главном потоке в Application.onCreate — регрессия холодного старта.
        val appContext = context.applicationContext
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                val request = PeriodicWorkRequestBuilder<AppUpdateWorker>(1, TimeUnit.HOURS)
                    .setConstraints(
                        Constraints.Builder()
                            .setRequiredNetworkType(NetworkType.CONNECTED)
                            .build()
                    )
                    .addTag(UNIQUE_WORK_NAME)
                    .build()
                WorkManager.getInstance(appContext)
                    .enqueueUniquePeriodicWork(
                        UNIQUE_WORK_NAME,
                        ExistingPeriodicWorkPolicy.KEEP,
                        request
                    )
            } catch (_: Exception) {
                // WorkManager может быть недоступен (тесты/ограниченное устройство) —
                // холодный старт приложения всё равно проверит обновления сам.
            }
        }
    }
}
