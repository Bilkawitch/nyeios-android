package ru.nya.nyeios.data.share

import android.content.Context
import java.io.File
import java.util.UUID

/** Импортированный снимок чужого расписания (гостевой режим, основной кэш не трогаем). */
data class ImportedSchedule(
    val fileName: String,
    val payload: ScheduleShareCodec.ExportPayload,
    val savedAtMs: Long
)

/**
 * Хранилище гостевых снимков расписания в filesDir/imported_schedules.
 * Имена файлов генерируются приложением (UUID), пользовательские поля в пути не участвуют.
 */
class ImportedScheduleStore private constructor(context: Context) {

    private val dir = File(context.applicationContext.filesDir, "imported_schedules")

    fun save(payload: ScheduleShareCodec.ExportPayload): Boolean {
        if (payload.weeks.isEmpty()) return false
        return try {
            if (!dir.exists() && !dir.mkdirs()) return false
            val file = File(dir, "schedule_${UUID.randomUUID()}.json")
            file.writeText(ScheduleShareCodec.encode(payload))
            true
        } catch (_: Exception) {
            false
        }
    }

    fun list(): List<ImportedSchedule> {
        return try {
            if (!dir.exists() || !dir.isDirectory) return emptyList()
            dir.listFiles { file -> file.isFile && file.name.endsWith(".json") }
                .orEmpty()
                .mapNotNull { file ->
                    val payload = runCatching {
                        ScheduleShareCodec.decode(file.readText())
                    }.getOrNull() ?: return@mapNotNull null
                    ImportedSchedule(
                        fileName = file.name,
                        payload = payload,
                        savedAtMs = file.lastModified()
                    )
                }
                .sortedByDescending { it.savedAtMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun delete(fileName: String): Boolean {
        if (fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) return false
        return try {
            File(dir, fileName).delete()
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        @Volatile
        private var instance: ImportedScheduleStore? = null

        fun getInstance(context: Context): ImportedScheduleStore =
            instance ?: synchronized(this) {
                instance ?: ImportedScheduleStore(context).also { instance = it }
            }
    }
}
