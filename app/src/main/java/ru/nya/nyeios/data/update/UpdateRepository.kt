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

    private data class SourceCheck(
        val candidate: UpdateInfo?,
        val ok: Boolean
    )

    /**
     * Проверяет наличие нового релиза в двух источниках:
     * 1) предпочтительный — HTML-листинг APK у Gwestell (`/releases/`);
     * 2) запасной — GitHub Releases API.
     *
     * Политика выбора: побеждает более новая версия; при равенстве версий
     * выбирается Gwestell (changelog равной версии может быть взят из GitHub).
     * Ошибка одного источника не ломает проверку второго; если оба недоступны,
     * возвращается закэшированное обновление (если оно ещё новее установленного).
     *
     * Политика GitHub (ETag / Conditional Requests):
     * - При каждом запросе отправляется заголовок `If-None-Match` с сохраненным ETag последнего ответа.
     * - Если релизы на GitHub не менялись, сервер возвращает `HTTP 304 Not Modified`.
     *   Такой ответ **НЕ расходует квоту rate limit (60 запросов/час)**.
     * - Защита от спама: минимальный интервал [MIN_INTERVAL_MS] (15 сек).
     */
    fun checkForUpdate(forceCheck: Boolean = false): UpdateInfo? {
        val now = System.currentTimeMillis()
        val lastChecked = prefs.getLong(KEY_LAST_CHECKED, 0L)

        // При смене версии приложения сбрасываем закэшированное обновление
        val savedLocalVer = prefs.getString(KEY_LAST_LOCAL_VERSION, null)
        if (savedLocalVer != localVersion) {
            prefs.edit()
                .putString(KEY_LAST_LOCAL_VERSION, localVersion)
                .remove(KEY_CACHED_UPDATE_JSON)
                .remove(KEY_CACHED_GITHUB_JSON)
                .apply()
        }

        if (!forceCheck) {
            // Защита от дублирующих запросов при пересоздании активности:
            // сеть не дёргаем, но известное обновление не теряем.
            if (now - lastChecked < MIN_INTERVAL_MS) {
                return cachedPendingUpdate()
            }
        }

        val gwestell = fetchGwestell()
        val github = fetchGithub(now)
        val selected = selectUpdateCandidate(
            localVersion = localVersion,
            gwestell = gwestell.candidate,
            github = github.candidate
        )

        if (selected != null) {
            val resolvedInfo = if (
                selected.source == UpdateSource.GWESTELL &&
                selected.info.apkSize <= 0L
            ) {
                val size = fetchApkSize(selected.info.apkUrl)
                if (size > 0L) selected.info.copy(apkSize = size) else selected.info
            } else {
                selected.info
            }

            prefs.edit()
                .putLong(KEY_LAST_CHECKED, now)
                .putString(KEY_CACHED_UPDATE_JSON, gson.toJson(resolvedInfo))
                .apply()

            val sourceLabel = sourceLabel(selected.source)
            NetworkLogger.logInfo(
                tag = "UPDATE",
                message = AppLocale.pick(
                    "Доступно обновление ${resolvedInfo.version} (источник: $sourceLabel)",
                    "Update available: ${resolvedInfo.version} (source: $sourceLabel)"
                ),
                details = AppLocale.pick(
                    "Текущая: $localVersion, последняя: ${resolvedInfo.version}, источник: $sourceLabel",
                    "Current: $localVersion, latest: ${resolvedInfo.version}, source: $sourceLabel"
                )
            )
            return resolvedInfo
        }

        if (gwestell.ok && github.ok) {
            // Оба источника ответили и не предложили версию новее установленной.
            prefs.edit()
                .putLong(KEY_LAST_CHECKED, now)
                .remove(KEY_CACHED_UPDATE_JSON)
                .apply()
            val gwVersion = gwestell.candidate?.version ?: "-"
            val ghVersion = github.candidate?.version ?: "-"
            NetworkLogger.logInfo(
                tag = "UPDATE",
                message = AppLocale.pick("Обновлений нет", "No updates available"),
                details = AppLocale.pick(
                    "Текущая: $localVersion, Gwestell: $gwVersion, GitHub: $ghVersion",
                    "Current: $localVersion, Gwestell: $gwVersion, GitHub: $ghVersion"
                )
            )
            return null
        }

        // Один или оба источника недоступны — не теряем известное обновление.
        return cachedPendingUpdate()
    }

    /** Запрос и разбор HTML-листинга Gwestell; исключения не выбрасываются наружу. */
    private fun fetchGwestell(): SourceCheck {
        val url = GWESTELL_RELEASES_URL
        return try {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "text/html,application/xhtml+xml")
                .header("User-Agent", "NyEIOS-Android/$localVersion")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    NetworkLogger.logError(
                        tag = "UPDATE",
                        message = AppLocale.pick(
                            "Gwestell вернул HTTP ${response.code}",
                            "Gwestell returned HTTP ${response.code}"
                        ),
                        details = "URL: $url"
                    )
                    return SourceCheck(null, ok = false)
                }

                val body = response.body?.string()
                if (body == null) {
                    NetworkLogger.logError(
                        tag = "UPDATE",
                        message = AppLocale.pick(
                            "Gwestell вернул пустой список релизов",
                            "Gwestell returned an empty releases listing"
                        ),
                        details = "URL: $url"
                    )
                    return SourceCheck(null, ok = false)
                }

                val apks = GwestellReleasesFeed.parseListing(body, url)
                val latest = GwestellReleasesFeed.selectLatest(apks)
                if (latest == null) {
                    NetworkLogger.logInfo(
                        tag = "UPDATE",
                        message = AppLocale.pick(
                            "Gwestell: APK-файлы не найдены",
                            "Gwestell: no APK files found"
                        ),
                        details = AppLocale.pick(
                            "В листинге нет файлов NyEIOS-*.apk",
                            "Listing contains no NyEIOS-*.apk files"
                        )
                    )
                    return SourceCheck(null, ok = true)
                }

                val info = UpdateInfo(
                    version = latest.version,
                    changelog = "",
                    apkUrl = latest.url,
                    apkSize = 0L
                )
                NetworkLogger.logInfo(
                    tag = "UPDATE",
                    message = AppLocale.pick(
                        "Gwestell: последний APK ${latest.version}",
                        "Gwestell: latest APK ${latest.version}"
                    ),
                    details = "URL: ${latest.url}"
                )
                SourceCheck(info, ok = true)
            }
        } catch (e: Exception) {
            NetworkLogger.logError(
                tag = "UPDATE",
                message = AppLocale.pick(
                    "Ошибка проверки обновлений Gwestell",
                    "Gwestell update check failed"
                ),
                error = e
            )
            SourceCheck(null, ok = false)
        }
    }

    /** Запрос к GitHub Releases API с ETag/304 и rate-limit кэшем; исключения не выбрасываются. */
    private fun fetchGithub(now: Long): SourceCheck {
        val resetMs = prefs.getLong(KEY_RATELIMIT_RESET_MS, 0L)
        val remaining = prefs.getInt(KEY_RATELIMIT_REMAINING, 60)

        // Проверка лимита GitHub API: окно ещё не сбросилось и запросы исчерпаны.
        // Gwestell при этом всё равно проверяется отдельно.
        if (now < resetMs && remaining <= 1) {
            val minsLeft = maxOf(1, ((resetMs - now) / 60000).toInt())
            NetworkLogger.logInfo(
                tag = "UPDATE",
                message = AppLocale.pick(
                    "Лимит GitHub API (60/час) исчерпан",
                    "GitHub API rate limit (60/hour) exhausted"
                ),
                details = AppLocale.pick(
                    "Автопроверка GitHub отложена. Сброс лимита через ~$minsLeft мин.",
                    "Automatic GitHub check postponed. Rate limit resets in ~$minsLeft min."
                )
            )
            return SourceCheck(cachedGithubCandidate(), ok = false)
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

            client.newCall(requestBuilder.build()).execute().use { response ->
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
                    val remText = if (remHeader != null) {
                        AppLocale.pick(
                            " (осталось $remHeader/60 зап/ч)",
                            " ($remHeader/60 requests left per hour)"
                        )
                    } else ""
                    val cached = cachedGithubCandidate() ?: cachedPendingUpdate()
                    NetworkLogger.logInfo(
                        tag = "UPDATE",
                        message = AppLocale.pick(
                            "GitHub: релизы не изменились (HTTP 304 Not Modified$remText)",
                            "GitHub: releases unchanged (HTTP 304 Not Modified$remText)"
                        ),
                        details = if (cached != null) {
                            AppLocale.pick(
                                "ETag совпал. Доступна новая версия: ${cached.version} (установлена: $localVersion)",
                                "ETag matched. A new version is available: ${cached.version} (installed: $localVersion)"
                            )
                        } else {
                            AppLocale.pick(
                                "ETag совпал. Установлена актуальная версия: $localVersion",
                                "ETag matched. The installed version is up to date: $localVersion"
                            )
                        }
                    )
                    return SourceCheck(cached, ok = true)
                }

                // 2. Ошибка превышения лимита 403 Forbidden
                if (response.code == 403 && (remHeader == 0 || response.header("x-ratelimit-remaining") == "0")) {
                    val minsLeft = if (resetHeader != null) {
                        maxOf(1, ((resetHeader * 1000L - now) / 60000).toInt())
                    } else {
                        60
                    }
                    NetworkLogger.logError(
                        tag = "UPDATE",
                        message = AppLocale.pick(
                            "Лимит GitHub API (60/час) исчерпан (HTTP 403)",
                            "GitHub API rate limit (60/hour) exhausted (HTTP 403)"
                        ),
                        details = AppLocale.pick(
                            "Сброс лимита через ~$minsLeft мин.",
                            "Rate limit resets in ~$minsLeft min."
                        )
                    )
                    return SourceCheck(cachedGithubCandidate(), ok = false)
                }

                if (!response.isSuccessful) {
                    NetworkLogger.logError(
                        tag = "UPDATE",
                        message = AppLocale.pick(
                            "GitHub API вернул HTTP ${response.code}",
                            "GitHub API returned HTTP ${response.code}"
                        ),
                        details = "URL: $RELEASES_URL"
                    )
                    return SourceCheck(null, ok = false)
                }

                // 3. HTTP 200 OK — свежие данные релиза
                val body = response.body?.string()
                if (body == null) {
                    NetworkLogger.logError(
                        tag = "UPDATE",
                        message = AppLocale.pick(
                            "GitHub вернул пустой ответ",
                            "GitHub returned an empty response"
                        ),
                        details = "URL: $RELEASES_URL"
                    )
                    return SourceCheck(null, ok = false)
                }

                val newEtag = response.header("ETag")
                prefs.edit()
                    .apply {
                        if (!newEtag.isNullOrEmpty()) {
                            putString(KEY_LAST_ETAG, newEtag)
                        }
                    }
                    .apply()

                val dto = gson.fromJson(body, GithubReleaseDto::class.java)
                if (dto?.tagName == null) {
                    NetworkLogger.logError(
                        tag = "UPDATE",
                        message = AppLocale.pick(
                            "Не удалось разобрать ответ GitHub Releases",
                            "Failed to parse GitHub Releases response"
                        ),
                        details = "URL: $RELEASES_URL"
                    )
                    return SourceCheck(null, ok = false)
                }

                val release = GithubRelease(
                    tagName = dto.tagName,
                    body = dto.body.orEmpty(),
                    assets = dto.assets?.map {
                        GithubAsset(
                            name = it.name.orEmpty(),
                            browserDownloadUrl = it.browserDownloadUrl.orEmpty(),
                            size = it.size ?: 0L
                        )
                    } ?: emptyList()
                )

                val apkAsset = release.assets.firstOrNull {
                    it.name.startsWith("NyEIOS-") && it.name.endsWith(".apk")
                }
                if (apkAsset == null) {
                    NetworkLogger.logError(
                        tag = "UPDATE",
                        message = AppLocale.pick(
                            "В релизе GitHub нет APK-ассета",
                            "GitHub release has no APK asset"
                        ),
                        details = AppLocale.pick(
                            "Тег: ${release.tagName}",
                            "Tag: ${release.tagName}"
                        )
                    )
                    return SourceCheck(null, ok = false)
                }

                val releaseInfo = UpdateInfo(
                    version = release.tagName.trimStart('v', 'V'),
                    changelog = release.body.lines().take(3).joinToString("\n").trim(),
                    apkUrl = apkAsset.browserDownloadUrl,
                    apkSize = apkAsset.size
                )
                prefs.edit()
                    .putString(KEY_CACHED_GITHUB_JSON, gson.toJson(releaseInfo))
                    .apply()

                val remainingText = if (remHeader != null) {
                    AppLocale.pick(
                        " (осталось $remHeader/60 зап/ч)",
                        " ($remHeader/60 requests left per hour)"
                    )
                } else ""
                NetworkLogger.logInfo(
                    tag = "UPDATE",
                    message = AppLocale.pick(
                        "GitHub: последний релиз ${releaseInfo.version}$remainingText",
                        "GitHub: latest release ${releaseInfo.version}$remainingText"
                    ),
                    details = AppLocale.pick(
                        "Тег: ${release.tagName}",
                        "Tag: ${release.tagName}"
                    )
                )
                SourceCheck(releaseInfo, ok = true)
            }
        } catch (e: Exception) {
            NetworkLogger.logError(
                tag = "UPDATE",
                message = AppLocale.pick(
                    "Ошибка проверки обновлений GitHub",
                    "GitHub update check failed"
                ),
                error = e
            )
            SourceCheck(null, ok = false)
        }
    }

    /** Лёгкий HEAD-запрос для размера APK; при любой ошибке возвращает 0. */
    private fun fetchApkSize(url: String): Long {
        return try {
            val request = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", "NyEIOS-Android/$localVersion")
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    response.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L } ?: 0L
                } else {
                    0L
                }
            }
        } catch (_: Exception) {
            0L
        }
    }

    private fun sourceLabel(source: UpdateSource): String = when (source) {
        UpdateSource.GWESTELL -> "Gwestell"
        UpdateSource.GITHUB -> "GitHub"
    }

    private fun cachedGithubCandidate(): UpdateInfo? {
        val json = prefs.getString(KEY_CACHED_GITHUB_JSON, null)
        return json?.takeIf { it.isNotEmpty() }?.let {
            try {
                gson.fromJson(it, UpdateInfo::class.java)
            } catch (_: Exception) {
                null
            }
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
        private const val GWESTELL_RELEASES_URL = GwestellReleasesFeed.BASE_URL
        private const val KEY_LAST_CHECKED = "last_checked_at"
        private const val KEY_RATELIMIT_REMAINING = "ratelimit_remaining"
        private const val KEY_RATELIMIT_RESET_MS = "ratelimit_reset_ms"
        private const val KEY_LAST_ETAG = "last_etag"
        private const val KEY_LAST_LOCAL_VERSION = "last_local_version"
        private const val KEY_CACHED_UPDATE_JSON = "cached_update_json"
        private const val KEY_CACHED_GITHUB_JSON = "cached_github_update_json"
        private const val MIN_INTERVAL_MS = 15_000L // 15 seconds cooldown

        @Volatile private var INSTANCE: UpdateRepository? = null

        fun getInstance(context: Context): UpdateRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: UpdateRepository(context.applicationContext).also { INSTANCE = it }
            }
    }
}
