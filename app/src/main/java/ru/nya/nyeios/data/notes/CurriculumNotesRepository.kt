package ru.nya.nyeios.data.notes

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ru.nya.nyeios.data.model.CurriculumControlType
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Хранилище заметок БРС в отдельном файле `curriculum_notes.json`.
 *
 * Не пересекается с заметками к парам (`lesson_notes.json`). Конструктор принимает
 * файл и диспетчер, поэтому репозиторий полностью тестируется на JVM без Android Context.
 */
class CurriculumNotesRepository internal constructor(
    private val storageFile: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val lock = Any()
    private val fileMutex = Mutex()
    private val notesMap = LinkedHashMap<String, CurriculumNote>()

    private val _notesFlow = MutableStateFlow<Map<String, CurriculumNote>>(emptyMap())
    val notesFlow: StateFlow<Map<String, CurriculumNote>> = _notesFlow.asStateFlow()

    init {
        loadFromDisk()
    }

    private fun loadFromDisk() {
        try {
            if (!storageFile.isFile) return
            val json = storageFile.readText(Charsets.UTF_8)
            if (json.isBlank()) return
            val type = object : TypeToken<List<CurriculumNote?>>() {}.type
            val parsed: List<CurriculumNote?>? = gson.fromJson(json, type)
            val loaded = parsed.orEmpty().filterNotNull()
            if (loaded.isEmpty()) return
            var migrated = false
            synchronized(lock) {
                loaded.forEach { raw ->
                    val normalized = raw.normalized()
                    val canonicalKey = CurriculumNoteKey.buildKey(
                        normalized.termNum,
                        normalized.subject,
                        normalized.controlCategory
                    )
                    if (normalized.key != canonicalKey) migrated = true
                    if (!normalized.hasVisibleContent) {
                        migrated = true
                        return@forEach
                    }
                    val stored = normalized.copy(key = canonicalKey)
                    notesMap[canonicalKey] = stored
                }
                _notesFlow.value = notesMap.toMap()
            }
            if (migrated) persistAsync()
        } catch (_: Exception) {
            // Битый файл не должен ронять приложение: просто начинаем с пустой карты.
        }
    }

    fun keyFor(
        termNum: Int,
        subject: String,
        controlCategory: CurriculumControlType
    ): String = CurriculumNoteKey.buildKey(termNum, subject, controlCategory)

    fun getNote(key: String): CurriculumNote? = synchronized(lock) {
        notesMap[key]
    }

    /**
     * Сохраняет заметку строго под ключом, выведенным из её собственных полей.
     * Пустой текст (включая HTML без реального содержимого) удаляет заметку.
     */
    fun saveNote(note: CurriculumNote) {
        val normalized = note.normalized()
        val canonicalKey = CurriculumNoteKey.buildKey(
            normalized.termNum,
            normalized.subject,
            normalized.controlCategory
        )
        val stored = normalized.copy(key = canonicalKey)

        if (!stored.hasVisibleContent) {
            synchronized(lock) {
                notesMap.remove(canonicalKey)
                removeStaleKeyIfSameEntityLocked(normalized, canonicalKey)
                _notesFlow.value = notesMap.toMap()
            }
            persistAsync()
            return
        }

        synchronized(lock) {
            removeStaleKeyIfSameEntityLocked(normalized, canonicalKey)
            notesMap[canonicalKey] = stored
            _notesFlow.value = notesMap.toMap()
        }
        persistAsync()
    }

    fun deleteNote(key: String) {
        val removed = synchronized(lock) {
            val existing = notesMap.remove(key)
            _notesFlow.value = notesMap.toMap()
            existing != null
        }
        if (removed) persistAsync()
    }

    private fun removeStaleKeyIfSameEntityLocked(
        normalized: CurriculumNote,
        canonicalKey: String
    ) {
        val staleKey = normalized.key
        if (staleKey.isBlank() || staleKey == canonicalKey) return
        val stale = notesMap[staleKey] ?: return
        val staleCanonical = CurriculumNoteKey.buildKey(
            stale.termNum,
            stale.subject,
            stale.controlCategory
        )
        if (staleCanonical == canonicalKey) {
            notesMap.remove(staleKey)
        }
    }

    private fun persistAsync() {
        scope.launch { persistSync() }
    }

    /**
     * Атомарно сбрасывает карту на диск через временный `.tmp`-файл.
     * Доступен тестам для детерминированной синхронизации.
     */
    suspend fun persistSync() = fileMutex.withLock {
        withContext(ioDispatcher) {
            val snapshot = synchronized(lock) { notesMap.values.toList() }
            var tempFile: File? = null
            try {
                storageFile.parentFile?.mkdirs()
                val temp = File(storageFile.parentFile, "${storageFile.name}.tmp")
                tempFile = temp
                val json = gson.toJson(snapshot)
                FileOutputStream(temp).use { fos ->
                    fos.write(json.toByteArray(Charsets.UTF_8))
                    fos.flush()
                    fos.fd.sync()
                }
                moveReplacing(temp, storageFile)
                tempFile = null
            } catch (_: Exception) {
                // Персистентность best-effort: память и StateFlow уже обновлены.
            } finally {
                tempFile?.delete()
            }
        }
    }

    private fun moveReplacing(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
            return
        } catch (_: Exception) {
            // Некоторые ФС (включая Windows) не поддерживают ATOMIC_MOVE — повторяем без него.
        }
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
        } catch (e: Exception) {
            if (!source.renameTo(target)) throw e
        }
    }

    companion object {
        const val FILE_NAME: String = "curriculum_notes.json"

        @Volatile
        private var instance: CurriculumNotesRepository? = null

        fun getInstance(context: Context): CurriculumNotesRepository {
            return instance ?: synchronized(this) {
                instance ?: CurriculumNotesRepository(
                    File(context.applicationContext.filesDir, FILE_NAME)
                ).also { instance = it }
            }
        }
    }
}
