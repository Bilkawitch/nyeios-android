package ru.nya.nyeios.data.update

import ru.nya.nyeios.data.AppLocale

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import okhttp3.OkHttpClient
import okhttp3.Request
import ru.nya.nyeios.BuildConfig
import ru.nya.nyeios.data.model.GithubAsset
import ru.nya.nyeios.data.model.GithubRelease
import ru.nya.nyeios.data.model.UpdateInfo
import ru.nya.nyeios.data.net.NetworkLogger
import java.util.concurrent.TimeUnit

data class VersionPart(val num: Int, val suffix: String) : Comparable<VersionPart> {
    override fun compareTo(other: VersionPart): Int {
        val c = num.compareTo(other.num)
        if (c != 0) return c
        return suffix.compareTo(other.suffix)
    }
}

data class AppVersion(val parts: List<VersionPart>) : Comparable<AppVersion> {
    override fun compareTo(other: AppVersion): Int {
        val maxLen = maxOf(parts.size, other.parts.size)
        for (i in 0 until maxLen) {
            val p1 = parts.getOrElse(i) { VersionPart(0, "") }
            val p2 = other.parts.getOrElse(i) { VersionPart(0, "") }
            val c = p1.compareTo(p2)
            if (c != 0) return c
        }
        return 0
    }

    companion object {
        fun parse(version: String): AppVersion {
            val clean = version.trim().trimStart('v', 'V')
            val segments = clean.split('.').map { seg ->
                val digits = seg.takeWhile { it.isDigit() }
                val suffix = seg.drop(digits.length)
                VersionPart(digits.toIntOrNull() ?: 0, suffix)
            }
            return AppVersion(segments)
        }
    }
}

data class GithubRateLimitState(
    val remaining: Int?,
    val resetTimeMs: Long?,
    val isLow: Boolean = remaining != null && remaining < 30
)

/**
 * Закэшированное обновление остаётся «висящим», только если оно новее
 * установленной версии; иначе (нет кэша / версия уже установлена) — null.
 */
fun pendingUpdateOrNull(cached: UpdateInfo?, localVersion: String): UpdateInfo? =
    cached?.takeIf { AppVersion.parse(it.version) > AppVersion.parse(localVersion) }

class UpdateRepository private constructor(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("nyeios_update_prefs", Context.MODE_PRIVATE)

    private val localVersion: String
        get() = AppVersionProvider.getVersionName(context)

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()

    /**
     * Проверяет наличие нового релиза на GitHub.
     * Возвращает [UpdateInfo] если версия новее текущей, иначе null.
     *
     * Политика проверки и кэширования (ETag / Conditional Requests):
     * - При каждом запросе отправляется заголовок `If-None-Match` с сохраненным ETag последнего ответа.
     * - Если релизы на GitHub не менялись, сервер возвращает `HTTP 304 Not Modified`.
     *   Такой ответ **НЕ расходует квоту rate limit (60 запросов/час)**.
     * - Проверка выполняется при каждом холодном старте приложения.
     * - Защита от спама: минимальный интервал [MIN_INTERVAL_MS] (15 сек).
     * - Если проверка недоступна (интервал, лимит API, ошибка сети), возвращается
     *   закэшированное обновление, пока оно новее установленной версии, — иначе
     *   известный апдейт молча терялся до ручной проверки.
     */
    fun checkForUpdate(forceCheck: Boolean = false): UpdateInfo? {
        val now = System.currentTimeMillis()
        val lastChecked = prefs.getLong(KEY_LAST_CHECKED, 0L)
        val resetMs = prefs.getLong(KEY_RATELIMIT_RESET_MS, 0L)
        val remaining = prefs.getInt(KEY_RATELIMIT_REMAINING, 60)

        // При смене версии приложения сбрасываем закэшированное обновление
        val savedLocalVer = prefs.getString(KEY_LAST_LOCAL_VERSION, null)
        if (savedLocalVer != localVersion) {
            prefs.edit()
                .putString(KEY_LAST_LOCAL_VERSION, localVersion)
                .remove(KEY_CACHED_UPDATE_JSON)
                .apply()
        }

        if (!forceCheck) {
            // Защита от дублирующих запросов при пересоздании активности:
            // сеть не дёргаем, но известное обновление не теряем.
            if (now - lastChecked < MIN_INTERVAL_MS) {
                return cachedPendingUpdate()
            }

            // Проверка лимита GitHub API: если окно ещё не сбросилось и запросы исчерпаны
            if (now < resetMs && remaining <= 1) {
                val minsLeft = maxOf(1, ((resetMs - now) / 60000).toInt())
                NetworkLogger.logInfo(
                    tag = "UPDATE",
                    message = AppLocale.pick("Лимит GitHub API (60/час) исчерпан", "GitHub API rate limit (60/hour) exhausted"),
                    details = AppLocale.pick("Автопроверка отложена. Сброс лимита через ~$minsLeft мин.", "Automatic check postponed. Rate limit resets in ~$minsLeft min.")
                )
                return cachedPendingUpdate()
            }
        }

        return try {
            val savedEtag = prefs.getString(KEY_LAST_ETAG, null)
            val requestBuilder = Request.Builder()
                .url(RELEASES_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "NyEIOS-Android/$localVersion")

            // Условный запрос (Conditional Request) через ETag
            if (!savedEtag.isNullOrEmpty()) {
                requestBuilder.header("If-None-Match", savedEtag)
            }

            val request = requestBuilder.build()

            client.newCall(request).execute().use { response ->
                val remHeader = response.header("x-ratelimit-remaining")?.toIntOrNull()
                val resetHeader = response.header("x-ratelimit-reset")?.toLongOrNull()

                if (remHeader != null && resetHeader != null) {
                    prefs.edit()
                        .putInt(KEY_RATELIMIT_REMAINING, remHeader)
                        .putLong(KEY_RATELIMIT_RESET_MS, resetHeader * 1000L)
                        .apply()
                }

                // 1. Условный ответ 304 Not Modified — квота rate limit НЕ расходуется
                if (response.code == 304) {
                    prefs.edit().putLong(KEY_LAST_CHECKED, now).apply()
                    val remText = if (remHeader != null) AppLocale.pick(" (осталось $remHeader/60 зап/ч)", " ($remHeader/60 requests left per hour)") else ""

                    // Ранее найденное обновление из кэша (если ещё актуально)
                    val pendingUpdate = cachedPendingUpdate()

                    if (pendingUpdate != null) {
                        NetworkLogger.logInfo(
                            tag = "UPDATE",
                            message = AppLocale.pick("Релизы не изменились (HTTP 304 Not Modified$remText)", "Releases unchanged (HTTP 304 Not Modified$remText)"),
                            details = AppLocale.pick("ETag совпал. Доступна новая версия: ${pendingUpdate.version} (установлена: $localVersion)", "ETag matched. A new version is available: ${pendingUpdate.version} (installed: $localVersion)")
                        )
                        return pendingUpdate
                    } else {
                        NetworkLogger.logInfo(
                            tag = "UPDATE",
                            message = AppLocale.pick("Релизы не изменились (HTTP 304 Not Modified$remText)", "Releases unchanged (HTTP 304 Not Modified$remText)"),
                            details = AppLocale.pick("ETag совпал. Установлена актуальная версия: $localVersion", "ETag matched. The installed version is up to date: $localVersion")
                        )
                        return null
                    }
                }

                // 2. Ошибка превышения лимита 403 Forbidden
                if (response.code == 403 && (remHeader == 0 || response.header("x-ratelimit-remaining") == "0")) {
                    val minsLeft = if (resetHeader != null) maxOf(1, ((resetHeader * 1000L - now) / 60000).toInt()) else 60
                    NetworkLogger.logError(
                        tag = "UPDATE",
                        message = AppLocale.pick("Лимит GitHub API (60/час) исчерпан (HTTP 403)", "GitHub API rate limit (60/hour) exhausted (HTTP 403)"),
                        details = AppLocale.pick("Сброс лимита через ~$minsLeft мин.", "Rate limit resets in ~$minsLeft min.")
                    )
                    return cachedPendingUpdate()
                }

                if (!response.isSuccessful) {
                    NetworkLogger.logError(
                        tag = "UPDATE",
                        message = AppLocale.pick("GitHub API вернул HTTP ${response.code}", "GitHub API returned HTTP ${response.code}"),
                        details = "URL: $RELEASES_URL"
                    )
                    return cachedPendingUpdate()
                }

                // 3. HTTP 200 OK — свежие данные релиза
                val body = response.body?.string() ?: return cachedPendingUpdate()
                val newEtag = response.header("ETag")
                prefs.edit()
                    .putLong(KEY_LAST_CHECKED, now)
                    .apply {
                        if (!newEtag.isNullOrEmpty()) {
                            putString(KEY_LAST_ETAG, newEtag)
                        }
                    }
                    .apply()

                val dto = gson.fromJson(body, GithubReleaseDto::class.java) ?: return cachedPendingUpdate()
                val release = GithubRelease(
                    tagName = dto.tagName ?: return cachedPendingUpdate(),
                    body = dto.body.orEmpty(),
                    assets = dto.assets?.map {
                        GithubAsset(
                            name = it.name.orEmpty(),
                            browserDownloadUrl = it.browserDownloadUrl.orEmpty(),
                            size = it.size ?: 0L
                        )
                    } ?: emptyList()
                )

                if (!isNewer(release.tagName, localVersion)) {
                    prefs.edit().remove(KEY_CACHED_UPDATE_JSON).apply()
                    val remainingText = if (remHeader != null) AppLocale.pick(" (осталось $remHeader/60 зап/ч)", " ($remHeader/60 requests left per hour)") else ""
                    NetworkLogger.logInfo(
                        tag = "UPDATE",
                        message = AppLocale.pick("Обновлений нет$remainingText", "No updates available$remainingText"),
                        details = AppLocale.pick("Текущая: $localVersion, последняя: ${release.tagName}", "Current: $localVersion, latest: ${release.tagName}")
                    )
                    return null
                }

                val apkAsset = release.assets.firstOrNull {
                    it.name.startsWith("NyEIOS-") && it.name.endsWith(".apk")
                } ?: return cachedPendingUpdate()

                val updateInfo = UpdateInfo(
                    version = release.tagName.trimStart('v', 'V'),
                    changelog = release.body.lines().take(3).joinToString("\n").trim(),
                    apkUrl = apkAsset.browserDownloadUrl,
                    apkSize = apkAsset.size
                )

                // Сохраняем в кэш найденное обновление для обслуживания последующих 304 ответов
                prefs.edit().putString(KEY_CACHED_UPDATE_JSON, gson.toJson(updateInfo)).apply()

                val remText = if (remHeader != null) AppLocale.pick(" (осталось $remHeader/60 зап/ч)", " ($remHeader/60 requests left per hour)") else ""
                NetworkLogger.logInfo(
                    tag = "UPDATE",
                    message = AppLocale.pick("Доступно обновление ${updateInfo.version}$remText", "Update available: ${updateInfo.version}$remText"),
                    details = AppLocale.pick("Текущая: $localVersion, последняя: ${release.tagName}", "Current: $localVersion, latest: ${release.tagName}")
                )

                updateInfo
            }
        } catch (e: Exception) {
            NetworkLogger.logError(
                tag = "UPDATE",
                message = AppLocale.pick("Ошибка при проверке обновлений", "Failed to check for updates"),
                error = e
            )
            // Сеть могла отсутствовать при холодном старте — не теряем известное обновление.
            cachedPendingUpdate()
        }
    }

    /**
     * Закэшированное ранее найденное обновление, если оно всё ещё новее
     * установленной версии; протухший кэш при этом удаляется.
     */
    private fun cachedPendingUpdate(): UpdateInfo? {
        val json = prefs.getString(KEY_CACHED_UPDATE_JSON, null)
        val cached = json?.takeIf { it.isNotEmpty() }?.let {
            try {
                gson.fromJson(it, UpdateInfo::class.java)
            } catch (_: Exception) {
                null
            }
        }
        val pending = pendingUpdateOrNull(cached, localVersion)
        if (cached != null && pending == null) {
            prefs.edit().remove(KEY_CACHED_UPDATE_JSON).apply()
        }
        return pending
    }

    /**
     * Возвращает сохраненную информацию о лимитах GitHub API (с последнего реального запроса).
     * Не выполняет никаких сетевых запросов.
     */
    fun getSavedRateLimit(): GithubRateLimitState {
        if (!prefs.contains(KEY_RATELIMIT_REMAINING)) {
            return GithubRateLimitState(remaining = null, resetTimeMs = null, isLow = false)
        }
        val rem = prefs.getInt(KEY_RATELIMIT_REMAINING, 60)
        val reset = prefs.getLong(KEY_RATELIMIT_RESET_MS, 0L)
        return GithubRateLimitState(
            remaining = rem,
            resetTimeMs = if (reset > 0) reset else null,
            isLow = rem < 30
        )
    }

    /**
     * Сравнивает версии с поддержкой семантического версионирования и буквенных суффиксов
     * (например: 0.1.2a > 0.1.2, 0.1.2b > 0.1.2a, 0.1.3 > 0.1.2a).
     * Возвращает true если [remote] новее [local].
     */
    fun isNewer(remote: String, local: String): Boolean {
        return AppVersion.parse(remote) > AppVersion.parse(local)
    }

    // ── DTO ──────────────────────────────────────────────────────────────────

    private data class GithubReleaseDto(
        @SerializedName("tag_name") val tagName: String?,
        @SerializedName("body") val body: String?,
        @SerializedName("assets") val assets: List<GithubAssetDto>?
    )

    private data class GithubAssetDto(
        @SerializedName("name") val name: String?,
        @SerializedName("browser_download_url") val browserDownloadUrl: String?,
        @SerializedName("size") val size: Long?
    )

    companion object {
        private const val RELEASES_URL =
            "https://api.github.com/repos/Bilkawitch/nyeios-android/releases/latest"
        private const val KEY_LAST_CHECKED = "last_checked_at"
        private const val KEY_RATELIMIT_REMAINING = "ratelimit_remaining"
        private const val KEY_RATELIMIT_RESET_MS = "ratelimit_reset_ms"
        private const val KEY_LAST_ETAG = "last_etag"
        private const val KEY_LAST_LOCAL_VERSION = "last_local_version"
        private const val KEY_CACHED_UPDATE_JSON = "cached_update_json"
        private const val MIN_INTERVAL_MS = 15_000L // 15 seconds cooldown

        @Volatile private var INSTANCE: UpdateRepository? = null

        fun getInstance(context: Context): UpdateRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: UpdateRepository(context.applicationContext).also { INSTANCE = it }
            }
    }
}
