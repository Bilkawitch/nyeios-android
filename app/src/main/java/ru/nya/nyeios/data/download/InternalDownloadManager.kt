package ru.nya.nyeios.data.download

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.Request
import ru.nya.nyeios.data.AppLocale
import ru.nya.nyeios.data.repository.EiosRepository
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class InternalDownloadManager private constructor(private val context: Context) {

    private val repository = EiosRepository.getInstance(context)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val gson = Gson()

    private val downloadDir: File by lazy {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.resolve("NyEIOS_Files")
            ?: File(context.filesDir, "downloads")
        if (!dir.exists()) dir.mkdirs()
        dir
    }

    private val metadataFile: File by lazy {
        File(context.filesDir, "download_registry.json")
    }

    private val _downloadStates = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val downloadStates: StateFlow<Map<String, DownloadState>> = _downloadStates.asStateFlow()

    private val _downloadedFiles = MutableStateFlow<List<DownloadedFile>>(emptyList())
    val downloadedFiles: StateFlow<List<DownloadedFile>> = _downloadedFiles.asStateFlow()

    private val activeCalls = ConcurrentHashMap<String, Call>()
    private val activeJobs = ConcurrentHashMap<String, Job>()

    init {
        // Реестр читается с диска — не в конструкторе на main (менеджер создаётся из FeedVM).
        scope.launch { loadSavedDownloads() }
    }

    fun sanitizeFileName(name: String): String {
        val sanitized = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        return sanitized.ifEmpty { "file_${System.currentTimeMillis()}" }
    }

    fun getMimeType(file: File): String {
        val ext = file.extension.lowercase()
        val mapped = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        if (!mapped.isNullOrEmpty()) return mapped

        return when (ext) {
            "pdf" -> "application/pdf"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "doc" -> "application/msword"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "xls" -> "application/vnd.ms-excel"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "ppt" -> "application/vnd.ms-powerpoint"
            "zip" -> "application/zip"
            "rar" -> "application/x-rar-compressed"
            "7z" -> "application/x-7z-compressed"
            "txt" -> "text/plain"
            "rtf" -> "application/rtf"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            else -> "application/octet-stream"
        }
    }

    fun formatFileSize(bytes: Long, locale: Locale = Locale.getDefault()): String = formatBytes(bytes, locale)

    fun getDownloadState(url: String, fileName: String? = null): DownloadState {
        val state = _downloadStates.value[url]
        if (state != null && state !is DownloadState.Idle) {
            return state
        }

        // Check if file exists on disk
        if (fileName != null) {
            val localFile = File(downloadDir, sanitizeFileName(fileName))
            if (localFile.exists() && localFile.length() > 0) {
                val completed = DownloadState.Completed(localFile, localFile.length())
                _downloadStates.update { it + (url to completed) }
                return completed
            }
        }

        return DownloadState.Idle
    }

    fun getFileForAttachment(url: String, fileName: String): File? {
        val downloaded = _downloadedFiles.value.firstOrNull { it.url == url }
        if (downloaded != null && downloaded.file.exists() && downloaded.file.length() > 0) {
            return downloaded.file
        }
        val fileByName = File(downloadDir, sanitizeFileName(fileName))
        if (fileByName.exists() && fileByName.length() > 0) {
            return fileByName
        }
        return null
    }

    fun downloadAttachment(url: String, fileName: String) {
        if (_downloadStates.value[url] is DownloadState.Downloading) {
            return
        }

        val cleanName = sanitizeFileName(fileName)
        val targetFile = File(downloadDir, cleanName)
        val tempFile = File(downloadDir, "${cleanName}.tmp")

        val job = scope.launch {
            _downloadStates.update {
                it + (url to DownloadState.Downloading(
                    progress = 0f,
                    bytesDownloaded = 0,
                    totalBytes = -1
                ))
            }

            try {
                if (tempFile.exists()) tempFile.delete()

                val cookies = repository.getActiveCookieString()
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("User-Agent", EiosRepository.BROWSER_USER_AGENT)

                if (cookies.isNotEmpty()) {
                    reqBuilder.header("Cookie", cookies)
                }

                val call = repository.okHttpClient.newCall(reqBuilder.build())
                activeCalls[url] = call

                val response = call.execute()
                if (!response.isSuccessful) {
                    throw Exception(
                        AppLocale.pick(
                            "Ошибка сервера при скачивании: HTTP ${response.code}",
                            "Server error while downloading: HTTP ${response.code}"
                        )
                    )
                }

                val finalUrl = response.request.url.toString()
                if (finalUrl.contains("login=yes") || response.header("X-Bitrix-Ajax-Status") == "Authorize") {
                    throw Exception(
                        AppLocale.pick(
                            "Для скачивания требуется авторизация в ЭИОС",
                            "EIOS authorization is required to download this file"
                        )
                    )
                }

                val body = response.body ?: throw Exception(
                    AppLocale.pick("Пустой ответ от сервера", "Empty response from the server")
                )
                val totalBytes = body.contentLength()

                var bytesRead = 0L
                var lastProgressUpdate = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(8192)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            bytesRead += read

                            val now = System.currentTimeMillis()
                            if (now - lastProgressUpdate > 120 || bytesRead == totalBytes) {
                                val progress = if (totalBytes > 0) bytesRead.toFloat() / totalBytes else -1f
                                _downloadStates.update {
                                    it + (url to DownloadState.Downloading(
                                        progress = progress,
                                        bytesDownloaded = bytesRead,
                                        totalBytes = totalBytes
                                    ))
                                }
                                lastProgressUpdate = now
                            }
                        }
                        output.flush()
                    }
                }

                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }

                val downloadedItem = DownloadedFile(
                    id = url,
                    name = cleanName,
                    url = url,
                    file = targetFile,
                    sizeBytes = targetFile.length(),
                    downloadedAt = System.currentTimeMillis(),
                    mimeType = getMimeType(targetFile)
                )

                addOrUpdateDownloadedRecord(downloadedItem)

                val completedState = DownloadState.Completed(targetFile, targetFile.length())
                _downloadStates.update { it + (url to completedState) }

            } catch (e: CancellationException) {
                if (tempFile.exists()) tempFile.delete()
                _downloadStates.update { it - url }
            } catch (e: Exception) {
                if (tempFile.exists()) tempFile.delete()
                val errorMsg = e.localizedMessage ?: e.message
                    ?: AppLocale.pick("Ошибка скачивания файла", "File download failed")
                _downloadStates.update { it + (url to DownloadState.Failed(errorMsg)) }
            } finally {
                activeCalls.remove(url)
                activeJobs.remove(url)
            }
        }

        activeJobs[url] = job
    }

    fun cancelDownload(url: String) {
        activeCalls[url]?.cancel()
        activeJobs[url]?.cancel()
        activeCalls.remove(url)
        activeJobs.remove(url)

        _downloadStates.update { it - url }
    }

    fun openDownloadedFile(context: Context, file: File): Result<Unit> {
        if (!file.exists() || file.length() == 0L) {
            return Result.failure(
                Exception(
                    AppLocale.pick(
                        "Файл не найден на диске. Попробуйте скачать его заново.",
                        "File is missing on disk. Try downloading it again."
                    )
                )
            )
        }

        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val mimeType = getMimeType(file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, AppLocale.pick("Открыть: ${file.name}", "Open: ${file.name}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            Result.success(Unit)
        } catch (e: ActivityNotFoundException) {
            Result.failure(
                Exception(
                    AppLocale.pick(
                        "Не найдено приложение для открытия файла .${file.extension}",
                        "No application found to open .${file.extension} files"
                    )
                )
            )
        } catch (e: Exception) {
            Result.failure(
                Exception(
                    AppLocale.pick(
                        "Ошибка при открытии файла: ${e.localizedMessage ?: e.message}",
                        "Failed to open the file: ${e.localizedMessage ?: e.message}"
                    )
                )
            )
        }
    }

    fun shareDownloadedFile(context: Context, file: File): Result<Unit> {
        if (!file.exists() || file.length() == 0L) {
            return Result.failure(
                Exception(AppLocale.pick("Файл не найден для отправки", "File to share was not found"))
            )
        }

        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val mimeType = getMimeType(file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, file.name)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, AppLocale.pick("Поделиться: ${file.name}", "Share: ${file.name}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(
                Exception(
                    AppLocale.pick(
                        "Не удалось отправить файл: ${e.localizedMessage ?: e.message}",
                        "Failed to share the file: ${e.localizedMessage ?: e.message}"
                    )
                )
            )
        }
    }

    fun saveToPublicDownloads(context: Context, file: File): Result<String> {
        if (!file.exists() || file.length() == 0L) {
            return Result.failure(Exception(AppLocale.pick("Исходный файл не найден", "Source file was not found")))
        }

        return try {
            val mimeType = getMimeType(file)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val uri = resolver.insert(collection, values)
                    ?: return Result.failure(
                        Exception(
                            AppLocale.pick(
                                "Не удалось создать запись в системных Загрузках",
                                "Failed to create an entry in the system Downloads"
                            )
                        )
                    )

                resolver.openOutputStream(uri)?.use { output ->
                    file.inputStream().use { input ->
                        input.copyTo(output)
                    }
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                Result.success(
                    AppLocale.pick(
                        "Файл сохранен в системную папку 'Загрузки'",
                        "File saved to the system Downloads folder"
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                val pubDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!pubDir.exists()) pubDir.mkdirs()
                val target = File(pubDir, file.name)
                file.copyTo(target, overwrite = true)
                Result.success(
                    AppLocale.pick(
                        "Файл сохранен в Загрузки: ${target.name}",
                        "File saved to Downloads: ${target.name}"
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(
                Exception(
                    AppLocale.pick(
                        "Не удалось сохранить в Загрузки: ${e.localizedMessage ?: e.message}",
                        "Failed to save to Downloads: ${e.localizedMessage ?: e.message}"
                    )
                )
            )
        }
    }

    fun deleteDownloadedFile(file: File) {
        scope.launch {
            if (file.exists()) {
                file.delete()
            }
            val currentList = _downloadedFiles.value.toMutableList()
            val removedItems = currentList.filter { it.file.absolutePath == file.absolutePath }
            currentList.removeAll { it.file.absolutePath == file.absolutePath }
            _downloadedFiles.value = currentList
            saveDownloadsMetadata(currentList)

            _downloadStates.update { states ->
                val newStates = states.toMutableMap()
                for (item in removedItems) {
                    newStates.remove(item.url)
                }
                newStates
            }
        }
    }

    fun clearAllDownloads() {
        scope.launch {
            activeCalls.values.forEach { it.cancel() }
            activeCalls.clear()
            activeJobs.values.forEach { it.cancel() }
            activeJobs.clear()

            downloadDir.listFiles()?.forEach {
                try {
                    it.delete()
                } catch (e: Exception) {
                    // Ignore delete failure
                }
            }

            _downloadedFiles.value = emptyList()
            _downloadStates.value = emptyMap()
            if (metadataFile.exists()) metadataFile.delete()
        }
    }

    private fun addOrUpdateDownloadedRecord(item: DownloadedFile) {
        val currentList = _downloadedFiles.value.toMutableList()
        currentList.removeAll { it.file.absolutePath == item.file.absolutePath || it.url == item.url }
        currentList.add(0, item)
        _downloadedFiles.value = currentList
        saveDownloadsMetadata(currentList)
    }

    private fun saveDownloadsMetadata(list: List<DownloadedFile>) {
        try {
            val records = list.map {
                DownloadRecordDto(
                    id = it.id,
                    name = it.name,
                    url = it.url,
                    filePath = it.file.absolutePath,
                    sizeBytes = it.sizeBytes,
                    downloadedAt = it.downloadedAt,
                    mimeType = it.mimeType
                )
            }
            metadataFile.writeText(gson.toJson(records))
        } catch (e: Exception) {
            // Ignore metadata write error
        }
    }

    private fun loadSavedDownloads() {
        scope.launch {
            val list = mutableListOf<DownloadedFile>()
            val type = object : TypeToken<List<DownloadRecordDto>>() {}.type

            if (metadataFile.exists()) {
                try {
                    val records: List<DownloadRecordDto>? = gson.fromJson(metadataFile.readText(), type)
                    records?.forEach { r ->
                        val f = File(r.filePath)
                        if (f.exists() && f.length() > 0) {
                            list.add(
                                DownloadedFile(
                                    id = r.id,
                                    name = r.name,
                                    url = r.url,
                                    file = f,
                                    sizeBytes = f.length(),
                                    downloadedAt = r.downloadedAt,
                                    mimeType = r.mimeType
                                )
                            )
                        }
                    }
                } catch (e: Exception) {
                    // Ignore corrupt metadata
                }
            }

            // Also check for existing unindexed files in downloadDir
            downloadDir.listFiles()?.forEach { diskFile ->
                if (!diskFile.name.endsWith(".tmp") && diskFile.isFile && diskFile.length() > 0) {
                    if (list.none { it.file.absolutePath == diskFile.absolutePath }) {
                        list.add(
                            DownloadedFile(
                                id = diskFile.name,
                                name = diskFile.name,
                                url = "",
                                file = diskFile,
                                sizeBytes = diskFile.length(),
                                downloadedAt = diskFile.lastModified(),
                                mimeType = getMimeType(diskFile)
                            )
                        )
                    }
                }
            }

            _downloadedFiles.value = list

            val stateUpdates = mutableMapOf<String, DownloadState>()
            for (item in list) {
                if (item.url.isNotEmpty()) {
                    stateUpdates[item.url] = DownloadState.Completed(item.file, item.sizeBytes)
                }
            }
            _downloadStates.value = stateUpdates

            // Automatically clean up old or already-installed APK files
            cleanOldApks()
        }
    }

    /**
     * Удаляет установочные APK-файлы обновлений, которые уже установлены (<= текущей версии)
     * или были запущены на установку.
     */
    fun cleanOldApks() {
        scope.launch {
            val currentVersionStr = ru.nya.nyeios.data.update.AppVersionProvider.getVersionName(context)
            val currentAppVersion = try {
                ru.nya.nyeios.data.update.AppVersion.parse(currentVersionStr)
            } catch (_: Exception) {
                null
            }

            val filesToDelete = mutableListOf<File>()

            // Check files in downloadDir
            downloadDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.endsWith(".apk", ignoreCase = true)) {
                    val fileName = file.name
                    val versionMatch = Regex("""NyEIOS-([0-9a-zA-Z._-]+)\.apk""", RegexOption.IGNORE_CASE).find(fileName)
                    if (versionMatch != null) {
                        val apkVersionStr = versionMatch.groupValues[1]
                        val apkVersion = try {
                            ru.nya.nyeios.data.update.AppVersion.parse(apkVersionStr)
                        } catch (_: Exception) {
                            null
                        }
                        if (currentAppVersion != null && apkVersion != null) {
                            // If apk version is older or EQUAL to current installed version, delete it!
                            if (apkVersion <= currentAppVersion) {
                                filesToDelete.add(file)
                            }
                        } else {
                            filesToDelete.add(file)
                        }
                    } else {
                        // Any other leftover apk file in app downloads directory
                        filesToDelete.add(file)
                    }
                }
            }

            // Also check SharedPreferences if an APK was scheduled for install
            val prefs = context.getSharedPreferences("nyeios_update_prefs", Context.MODE_PRIVATE)
            val pendingApk = prefs.getString("pending_install_apk_path", null)
            if (!pendingApk.isNullOrEmpty()) {
                val f = File(pendingApk)
                if (f.exists() && !filesToDelete.contains(f)) {
                    filesToDelete.add(f)
                }
                prefs.edit().remove("pending_install_apk_path").apply()
            }

            if (filesToDelete.isNotEmpty()) {
                filesToDelete.forEach { f ->
                    try {
                        f.delete()
                    } catch (_: Exception) {}
                }

                _downloadedFiles.update { list ->
                    list.filterNot { item -> filesToDelete.any { it.absolutePath == item.file.absolutePath } }
                }

                saveDownloadsMetadata(_downloadedFiles.value)
            }
        }
    }

    private data class DownloadRecordDto(
        val id: String,
        val name: String,
        val url: String,
        val filePath: String,
        val sizeBytes: Long,
        val downloadedAt: Long,
        val mimeType: String
    )

    companion object {
        @Volatile
        private var INSTANCE: InternalDownloadManager? = null

        fun getInstance(context: Context): InternalDownloadManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: InternalDownloadManager(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun sanitizeFileName(name: String): String {
            val sanitized = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
            return sanitized.ifEmpty { "file_${System.currentTimeMillis()}" }
        }

        fun formatFileSize(bytes: Long, locale: Locale = Locale.getDefault()): String = formatBytes(bytes, locale)

        private fun formatBytes(bytes: Long, locale: Locale): String {
            val isEnglish = locale.language.equals("en", ignoreCase = true)
            val bUnit = if (isEnglish) "B" else "Б"
            val kbUnit = if (isEnglish) "KB" else "КБ"
            val mbUnit = if (isEnglish) "MB" else "МБ"
            if (bytes <= 0) return "0 $bUnit"
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            return when {
                mb >= 1.0 -> String.format(Locale.US, "%.1f $mbUnit", mb)
                kb >= 1.0 -> String.format(Locale.US, "%.1f $kbUnit", kb)
                else -> "$bytes $bUnit"
            }
        }
    }
}
