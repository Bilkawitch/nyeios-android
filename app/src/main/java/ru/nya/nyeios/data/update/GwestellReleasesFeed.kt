package ru.nya.nyeios.data.update

import ru.nya.nyeios.data.model.UpdateInfo
import java.net.URI
import java.net.URLDecoder

/**
 * APK-файл, найденный в листинге каталога релизов Gwestell.
 * [url] — абсолютная ссылка на скачивание, [version] — версия без префикса каталога.
 */
data class ReleaseApk(
    val fileName: String,
    val version: String,
    val url: String
)

/**
 * Парсер HTML-листинга nginx autoindex каталога релизов Gwestell.
 * Не зависит от Android и сетевых клиентов, чтобы покрываться JVM-тестами.
 */
object GwestellReleasesFeed {

    const val BASE_URL = "https://gwestell.mooo.com/releases/"

    private val ANCHOR_REGEX = Regex(
        """<a\b[^>]*?\bhref\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))[^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    // NyEIOS-0.5.0.apk, NyEIOS-0.5.1a.apk; отбрасывает latest.apk, *.apk.tmp, каталоги и прочее.
    private val APK_NAME_REGEX = Regex(
        """^NyEIOS-([0-9](?:[0-9A-Za-z._-]*[0-9A-Za-z])?)\.apk$"""
    )

    /**
     * Извлекает все уникальные ссылки на `NyEIOS-<version>.apk` из HTML-листинга.
     * Поддерживает относительные, абсолютные (`/releases/...`) и полные URL,
     * query/fragment, URL-кодирование и дубликаты.
     */
    fun parseListing(html: String, baseUrl: String = BASE_URL): List<ReleaseApk> {
        val result = LinkedHashMap<String, ReleaseApk>()

        for (match in ANCHOR_REGEX.findAll(html)) {
            val rawHref = (match.groupValues[1].ifEmpty { match.groupValues[2] })
                .ifEmpty { match.groupValues[3] }
                .trim()
            if (rawHref.isEmpty()) continue

            val href = decodeHtmlEntities(rawHref)
            val rawPath = href.substringBefore('#').substringBefore('?')
            if (rawPath.isEmpty() || rawPath.endsWith("/")) continue

            val decodedPath = urlDecode(rawPath)
            val fileName = decodedPath.substringAfterLast('/')
            if (fileName.isEmpty() || fileName == "." || fileName == "..") continue

            val versionMatch = APK_NAME_REGEX.matchEntire(fileName) ?: continue
            val version = versionMatch.groupValues[1]
            val resolvedUrl = resolveUrl(rawPath, baseUrl) ?: continue

            val key = fileName.lowercase()
            if (!result.containsKey(key)) {
                result[key] = ReleaseApk(
                    fileName = fileName,
                    version = version,
                    url = resolvedUrl
                )
            }
        }

        return result.values.toList()
    }

    /** Выбирает APK с максимальной версией по правилам [AppVersion]. */
    fun selectLatest(apks: List<ReleaseApk>): ReleaseApk? =
        apks.maxByOrNull { AppVersion.parse(it.version) }

    private fun resolveUrl(rawPath: String, baseUrl: String): String? {
        val normalizedBase = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        return try {
            val resolved = URI(normalizedBase).resolve(rawPath).toString()
            if (resolved.startsWith("http://", ignoreCase = true) ||
                resolved.startsWith("https://", ignoreCase = true)
            ) {
                resolved
            } else {
                null
            }
        } catch (_: Exception) {
            try {
                URI(normalizedBase).resolve(rawPath.replace(" ", "%20")).toString()
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun urlDecode(value: String): String = try {
        // В пути '+' — литеральный символ, а не пробел.
        URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
    } catch (_: Exception) {
        value
    }

    private fun decodeHtmlEntities(value: String): String = value
        .replace("&amp;", "&", ignoreCase = true)
        .replace("&quot;", "\"", ignoreCase = true)
        .replace("&#39;", "'")
        .replace("&#x27;", "'", ignoreCase = true)
        .replace("&lt;", "<", ignoreCase = true)
        .replace("&gt;", ">", ignoreCase = true)
}

enum class UpdateSource(val label: String) {
    GWESTELL("gwestell"),
    GITHUB("github")
}

data class SelectedUpdate(
    val source: UpdateSource,
    val info: UpdateInfo
)

/**
 * Выбирает лучшее предложение обновления из двух источников.
 *
 * Правила:
 * - рассматриваются только версии строго новее [localVersion];
 * - при равных версиях или если версия Gwestell выше — выбирается Gwestell
 *   (changelog равной версии из GitHub переносится, если у Gwestell он пуст);
 * - если версия GitHub строго выше (или Gwestell недоступен) — выбирается GitHub;
 * - если ни один источник не даёт более новой версии — null.
 */
fun selectUpdateCandidate(
    localVersion: String,
    gwestell: UpdateInfo?,
    github: UpdateInfo?
): SelectedUpdate? {
    val local = AppVersion.parse(localVersion)
    val g = gwestell?.takeIf { AppVersion.parse(it.version) > local }
    val gh = github?.takeIf { AppVersion.parse(it.version) > local }

    if (g == null && gh == null) return null
    if (g == null) return SelectedUpdate(UpdateSource.GITHUB, gh!!)
    if (gh == null) return SelectedUpdate(UpdateSource.GWESTELL, g)

    val gVersion = AppVersion.parse(g.version)
    val ghVersion = AppVersion.parse(gh.version)

    if (ghVersion > gVersion) {
        return SelectedUpdate(UpdateSource.GITHUB, gh)
    }

    val merged = if (ghVersion == gVersion && g.changelog.isBlank() && gh.changelog.isNotBlank()) {
        g.copy(changelog = gh.changelog)
    } else {
        g
    }
    return SelectedUpdate(UpdateSource.GWESTELL, merged)
}
