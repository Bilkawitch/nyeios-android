package ru.nya.nyeios.data.repository

import android.content.Context
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import ru.nya.nyeios.data.model.PublicGroupInfo
import ru.nya.nyeios.data.model.PublicLesson
import ru.nya.nyeios.data.model.TeacherHistoryEntry
import ru.nya.nyeios.data.model.TeacherNameCanonicalizer
import ru.nya.nyeios.data.model.TeacherWeekIndex
import ru.nya.nyeios.data.parser.PublicScheduleParser
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class TeacherSweepState(
    val weekKey: String = "",
    val isRunning: Boolean = false,
    val doneGroups: Int = 0,
    val totalGroups: Int = 0,
    val failedGroups: Int = 0,
    val isComplete: Boolean = false,
    val error: String? = null
)

/**
 * Свип публичного расписания всех групп вуза (`gukolomna.ru/studentu/schedule/`)
 * в индекс недели для поиска преподавателя.
 *
 * Принципы:
 * - публичный сайт stateless: отдельный синглтон-клиент БЕЗ CookieJar (свои
 *   куки в параллельные запросы не ходят — иначе PHP-сессия сериализует их в 1 поток),
 *   клиент строится с нуля и не наследует интерцепторы ЭИОС;
 * - свип привязан только к неделе ([weekKey]): смена преподавателя/даты внутри
 *   недели его не отменяет и не перезапускает — отмена только при смене недели
 *   или явном [cancelCurrent];
 * - незавершённость хранится явно ([TeacherWeekIndex.fetchedGroupIds] /
 *   [TeacherWeekIndex.failedGroupIds]): оборванный свип при возобновлении
 *   докачивает только недостающие группы, а не принимается за полный кэш;
 * - персист батчами (каждые [PERSIST_EVERY_GROUPS] групп + финал/отмена),
 *   атомарно (temp + rename), вне Main.
 */
class TeacherScheduleRepository private constructor(private val context: Context) {

    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    private val _sweepState = MutableStateFlow(TeacherSweepState())
    val sweepState: StateFlow<TeacherSweepState> = _sweepState.asStateFlow()

    private val _weekIndex = MutableStateFlow<TeacherWeekIndex?>(null)
    val weekIndex: StateFlow<TeacherWeekIndex?> = _weekIndex.asStateFlow()

    @Volatile
    private var currentWeekKey: String? = null

    private var currentJob: Job? = null

    private val httpClient: OkHttpClient by lazy { buildStatelessClient() }

    fun requestWeek(
        weekStart: String,
        weekEnd: String,
        ownGroupName: String? = null,
        ownLessons: List<PublicLesson>? = null,
        teacherQuery: String? = null,
        forceRefresh: Boolean = false
    ) {
        val weekKey = "${weekStart}_$weekEnd"
        if (weekStart.isBlank() || weekEnd.isBlank()) return
        val alreadyRunning = currentJob?.isActive == true && currentWeekKey == weekKey
        if (currentWeekKey != weekKey) {
            currentJob?.cancel()
        }
        currentWeekKey = weekKey
        if (alreadyRunning && !forceRefresh) {
            if (ownGroupName != null && ownLessons != null) {
                scope.launch { seedOwnGroup(weekKey, ownGroupName, ownLessons) }
            }
            return
        }
        currentJob?.cancel()
        currentJob = scope.launch {
            try {
                resolveWeek(weekKey, weekStart, weekEnd, ownGroupName, ownLessons, teacherQuery, forceRefresh)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _sweepState.update { it.copy(isRunning = false, error = "network") }
            }
        }
    }

    /** Своя группа из кэша ЭИОС заменяется в индексе сразу, без сети (триггер — обновление расписания ЭИОС). */
    fun refreshOwnGroup(weekStart: String, weekEnd: String, ownGroupName: String, ownLessons: List<PublicLesson>) {
        val weekKey = "${weekStart}_$weekEnd"
        scope.launch { seedOwnGroup(weekKey, ownGroupName, ownLessons, persist = true) }
    }

    fun cancelCurrent() {
        currentJob?.cancel()
        currentJob = null
        _sweepState.update { it.copy(isRunning = false) }
    }

    // ---------------- свип ----------------

    private suspend fun resolveWeek(
        weekKey: String,
        weekStart: String,
        weekEnd: String,
        ownGroupName: String?,
        ownLessons: List<PublicLesson>?,
        teacherQuery: String?,
        forceRefresh: Boolean
    ) {
        var index: TeacherWeekIndex = (if (forceRefresh) null else loadIndex(weekKey)) ?: TeacherWeekIndex()
        val groups = loadGroupsFresh() ?: fetchGroups()?.also { saveGroupsCache(it) }
            ?: index.groups.takeIf { it.isNotEmpty() }
        if (groups.isNullOrEmpty()) {
            _sweepState.value = TeacherSweepState(weekKey = weekKey, error = "groups_unavailable")
            return
        }
        index = index.copy(
            weekKey = weekKey,
            startDate = weekStart,
            endDate = weekEnd,
            groups = groups,
            fetchedGroupIds = index.fetchedGroupIds.orEmpty().intersect(groups.map { it.compoundKey }.toSet()),
            failedGroupIds = index.failedGroupIds.orEmpty().intersect(groups.map { it.compoundKey }.toSet())
        )
        if (forceRefresh) {
            index = index.copy(fetchedGroupIds = emptySet(), failedGroupIds = emptySet(), lessonsByCompound = emptyMap())
        }
        if (ownGroupName != null && ownLessons != null) {
            index = applyOwnLessons(index, ownGroupName, ownLessons)
        }
        emitIndex(index)
        if (isComplete(index) && isFresh(index.savedAt) && !forceRefresh) {
            _sweepState.value = TeacherSweepState(
                weekKey = weekKey, isRunning = false,
                doneGroups = index.fetchedGroupIds.size, totalGroups = groups.size,
                failedGroups = index.failedGroupIds.size, isComplete = true
            )
            return
        }

        val groupsById = groups.associateBy { it.compoundKey }
        // Порядок свипа: свой факультет → факультеты, где преподаватель уже
        // встречался в загруженной части индекса → остальные группы.
        val missing = orderGroups(
            groups = missingGroupIds(index).mapNotNull { groupsById[it] },
            ownGroupName = ownGroupName,
            teacherQuery = teacherQuery,
            lessonsByCompound = index.lessonsByCompound.orEmpty()
        ).toMutableList()
        val concurrency = AtomicInteger(DEFAULT_CONCURRENCY)
        var sincePersist = 0
        _sweepState.value = TeacherSweepState(
            weekKey = weekKey, isRunning = true,
            doneGroups = index.fetchedGroupIds.size, totalGroups = groups.size,
            failedGroups = index.failedGroupIds.size
        )
        try {
            // Очередь с перестановкой транзиентно упавших групп в конец:
            // живой гейт показал антифлуд 503 после ~27 быстрых POST — такие
            // группы нельзя просто помечать failed и бежать дальше, нужна пауза.
            val attempts = mutableMapOf<String, Int>()
            var consecutiveTransientBatches = 0
            while (missing.isNotEmpty()) {
                if (currentWeekKey != weekKey) return
                val batchSize = concurrency.get().coerceAtLeast(1)
                val batch = missing.take(batchSize)
                missing.removeAll(batch.toSet())
                val results = supervisorScope {
                    batch.map { group -> async { group.compoundKey to fetchWeek(group, weekStart, weekEnd) } }.awaitAll()
                }
                var transientInBatch = false
                synchronized(lock) {
                    var current = _weekIndex.value ?: index
                    val fetched = current.fetchedGroupIds.toMutableSet()
                    val failed = current.failedGroupIds.toMutableSet()
                    val lessons = current.lessonsByCompound.toMutableMap()
                    val groupsByIdLocal = groups.associateBy { it.compoundKey }
                    for ((compound, result) in results) {
                        when (result) {
                            is FetchResult.Success -> {
                                fetched += compound
                                failed -= compound
                                attempts.remove(compound)
                                if (result.lessons.isEmpty()) lessons.remove(compound)
                                else lessons[compound] = result.lessons
                            }

                            is FetchResult.TransientFailure -> {
                                transientInBatch = true
                                concurrency.updateAndGet { nextConcurrency(it, transientFailure = true) }
                                val attempt = (attempts[compound] ?: 0) + 1
                                attempts[compound] = attempt
                                if (shouldRetry(attempt)) {
                                    groupsByIdLocal[compound]?.let { missing += it }
                                } else {
                                    failed += compound
                                }
                            }

                            is FetchResult.Failure -> failed += compound
                        }
                    }
                    current = current.copy(
                        fetchedGroupIds = fetched,
                        failedGroupIds = failed,
                        lessonsByCompound = lessons
                    )
                    index = current
                }
                consecutiveTransientBatches =
                    if (transientInBatch) consecutiveTransientBatches + 1 else 0
                sincePersist += batch.size
                emitIndex(index)
                _sweepState.value = TeacherSweepState(
                    weekKey = weekKey, isRunning = true,
                    doneGroups = index.fetchedGroupIds.size, totalGroups = groups.size,
                    failedGroups = index.failedGroupIds.size
                )
                if (sincePersist >= PERSIST_EVERY_GROUPS) {
                    persist(index)
                    sincePersist = 0
                }
                delay(if (transientInBatch) transientBackoffMs(consecutiveTransientBatches) else BATCH_GAP_MS)
            }
        } finally {
            withContext(NonCancellable) {
                persist(index)
                if (currentWeekKey == weekKey) {
                    _sweepState.value = TeacherSweepState(
                        weekKey = weekKey, isRunning = false,
                        doneGroups = index.fetchedGroupIds.size, totalGroups = groups.size,
                        failedGroups = index.failedGroupIds.size,
                        isComplete = isComplete(index)
                    )
                }
            }
        }
        cleanupOldIndexes(keep = 8)
    }

    private fun applyOwnLessons(
        index: TeacherWeekIndex,
        ownGroupName: String,
        ownLessons: List<PublicLesson>
    ): TeacherWeekIndex {
        val own = index.groups.orEmpty().firstOrNull {
            canonicalGroupName(it.name) == canonicalGroupName(ownGroupName)
        } ?: return index
        val lessons = index.lessonsByCompound.toMutableMap()
        if (ownLessons.isEmpty()) lessons.remove(own.compoundKey) else lessons[own.compoundKey] = ownLessons
        return index.copy(
            lessonsByCompound = lessons,
            fetchedGroupIds = index.fetchedGroupIds.orEmpty() + own.compoundKey,
            failedGroupIds = index.failedGroupIds.orEmpty() - own.compoundKey
        )
    }

    private suspend fun seedOwnGroup(weekKey: String, ownGroupName: String, ownLessons: List<PublicLesson>, persist: Boolean = false) {
        // In-memory индекс уже подгружен свипом — правим его напрямую.
        val updated = synchronized(lock) {
            val current = _weekIndex.value?.takeIf { it.weekKey == weekKey } ?: return@synchronized null
            applyOwnLessons(current, ownGroupName, ownLessons).also { emitIndex(it) }
        } ?: return
        if (persist) withContext(Dispatchers.IO) { persist(updated) }
    }

    private fun emitIndex(index: TeacherWeekIndex) {
        _weekIndex.value = index
    }

    // ---------------- сеть (stateless) ----------------

    private sealed interface FetchResult {
        data class Success(val lessons: List<PublicLesson>) : FetchResult
        data object TransientFailure : FetchResult
        data object Failure : FetchResult
    }

    private fun fetchGroups(): List<PublicGroupInfo>? = runCatching {
        val request = Request.Builder().url(PUBLIC_SCHEDULE_URL).get().build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            PublicScheduleParser.parseGroups(response.body?.string().orEmpty()).ifEmpty { null }
        }
    }.getOrNull()

    private fun fetchWeek(
        group: PublicGroupInfo,
        weekStart: String,
        weekEnd: String
    ): FetchResult = runCatching {
        val formBody = FormBody.Builder()
            .add("ScheduleFilterFaculty", group.facultyUid)
            .add("ScheduleFilterEduform", group.eduFormUid)
            .add("ScheduleFilterAcademicGroup", group.compoundKey)
            .add("ScheduleFilterPeriod", "${weekStart}_$weekEnd")
            .add("set_filter", "Показать")
            .build()
        val request = Request.Builder().url(PUBLIC_SCHEDULE_URL).post(formBody).build()
        httpClient.newCall(request).execute().use { response ->
            when {
                response.code == 429 || response.code >= 500 -> FetchResult.TransientFailure
                !response.isSuccessful -> FetchResult.Failure
                // Нет таблицы = группа скачана, пар на неделе нет (или период не опубликован).
                else -> FetchResult.Success(
                    PublicScheduleParser.parseWeek(response.body?.string().orEmpty()).orEmpty()
                )
            }
        }
    }.getOrElse { e ->
        if (e is CancellationException) throw e
        FetchResult.TransientFailure
    }

    // ---------------- кэш ----------------

    private data class GroupsCache(val savedAt: Long = 0L, val groups: List<PublicGroupInfo> = emptyList())

    private fun loadGroupsFresh(): List<PublicGroupInfo>? = runCatching {
        val file = groupsCacheFile()
        if (!file.exists()) return null
        val cache = gson.fromJson(file.readText(), GroupsCache::class.java) ?: return null
        if (!isFresh(cache.savedAt, System.currentTimeMillis(), GROUPS_CACHE_TTL_MS)) return null
        cache.groups.takeIf { it.isNotEmpty() }
    }.getOrNull()

    private fun saveGroupsCache(groups: List<PublicGroupInfo>) {
        runCatching {
            groupsCacheFile().writeText(gson.toJson(GroupsCache(System.currentTimeMillis(), groups)))
        }
    }

    /**
     * Преподаватели из уже скачанных недельных индексов (снимков расписания с
     * публичного сайта): выводятся из кэшей на лету, отдельного справочника нет.
     */
    suspend fun loadCachedTeacherEntries(): List<TeacherHistoryEntry> = withContext(Dispatchers.IO) {
        val formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.ROOT)
        val entries = mutableListOf<TeacherHistoryEntry>()
        val files = context.cacheDir.listFiles { f ->
            f.name.startsWith("teacher_week_v2_") && f.name.endsWith(".json")
        }.orEmpty()
        for (file in files) {
            val index = runCatching { gson.fromJson(file.readText(), TeacherWeekIndex::class.java) }
                .getOrNull() ?: continue
            if (index.version != CACHE_VERSION) continue
            val monday = runCatching { LocalDate.parse(index.startDate, formatter) }.getOrNull() ?: continue
            for (lessons in index.lessonsByCompound.orEmpty().values) {
                for (lesson in lessons.orEmpty()) {
                    val teacher = lesson.teacherOrEmpty
                    if (teacher.isNotBlank()) {
                        entries += TeacherHistoryEntry(teacher, monday.plusDays(lesson.dayIndex.toLong()))
                    }
                }
            }
        }
        entries
    }

    private fun loadIndex(weekKey: String): TeacherWeekIndex? = runCatching {
        val file = indexFile(weekKey)
        if (!file.exists()) return null
        val index = gson.fromJson(file.readText(), TeacherWeekIndex::class.java) ?: return null
        if (index.version != CACHE_VERSION || index.weekKey != weekKey) null else index
    }.getOrNull()

    private fun persist(index: TeacherWeekIndex) {
        runCatching {
            val snapshot = index.copy(savedAt = System.currentTimeMillis())
            val dest = indexFile(index.weekKey)
            val tmp = File(dest.parentFile, dest.name + ".tmp")
            tmp.writeText(gson.toJson(snapshot))
            if (!tmp.renameTo(dest)) {
                dest.delete()
                tmp.renameTo(dest)
            }
            emitIndex(snapshot)
        }
    }

    private fun cleanupOldIndexes(keep: Int) {
        runCatching {
            context.cacheDir.listFiles { f -> f.name.startsWith("teacher_week_v2_") }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(keep)
                ?.forEach { it.delete() }
        }
    }

    private fun groupsCacheFile(): File = File(context.cacheDir, "public_schedule_groups.json")
    private fun indexFile(weekKey: String): File = File(context.cacheDir, "teacher_week_v2_$weekKey.json")

    private fun canonicalGroupName(value: String): String =
        value.trim().lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

    companion object {
        const val CACHE_VERSION = 2

        // Живой гейт (полный проход по 247 группам): антифлуд сервера режет
        // серией мгновенных 503 после ~27 быстрых POST — стартовать выше ×2
        // нельзя, при транзиентных ошибках конкурентность падает до ×1.
        const val DEFAULT_CONCURRENCY = 2
        private const val MAX_TRANSIENT_ATTEMPTS = 3
        private const val PERSIST_EVERY_GROUPS = 25
        private const val BATCH_GAP_MS = 100L
        private const val GROUPS_CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000
        private const val WEEK_CACHE_TTL_MS = 6L * 60 * 60 * 1000
        private const val PUBLIC_SCHEDULE_URL = "https://gukolomna.ru/studentu/schedule/"

        /**
         * Порядок обхода групп: факультет своей группы первым, затем факультеты,
         * где преподаватель уже найден в загруженной части индекса (из прошлых
         * частичных свипов), затем все остальные. Внутри яруса — по имени группы.
         */
        fun orderGroups(
            groups: List<PublicGroupInfo>,
            ownGroupName: String?,
            teacherQuery: String?,
            lessonsByCompound: Map<String, List<PublicLesson>>
        ): List<PublicGroupInfo> {
            fun canonicalName(value: String): String =
                value.trim().lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

            val ownFacultyUid = ownGroupName
                ?.let { name -> groups.firstOrNull { canonicalName(it.name) == canonicalName(name) } }
                ?.facultyUid
            val teacherFaculties = if (teacherQuery.isNullOrBlank()) {
                emptySet()
            } else {
                val queryKeys = TeacherNameCanonicalizer.keys(teacherQuery)
                if (queryKeys.isEmpty()) {
                    emptySet()
                } else {
                    groups.filter { group ->
                        group.facultyUid != ownFacultyUid &&
                            lessonsByCompound[group.compoundKey].orEmpty().any { lesson ->
                                TeacherNameCanonicalizer.matchesCanonicalKeys(
                                    TeacherNameCanonicalizer.keys(lesson.teacherOrEmpty),
                                    queryKeys
                                )
                            }
                    }.map { it.facultyUid }.toSet()
                }
            }

            fun tier(group: PublicGroupInfo): Int = when {
                ownFacultyUid != null && group.facultyUid == ownFacultyUid -> 0
                group.facultyUid in teacherFaculties -> 1
                else -> 2
            }
            return groups.sortedWith(compareBy<PublicGroupInfo> { tier(it) }.thenBy { it.name })
        }

        fun missingGroupIds(index: TeacherWeekIndex): List<String> {
            val all = index.groups.orEmpty().map { it.compoundKey }
            val fetched = index.fetchedGroupIds.orEmpty()
            return all.filter { it !in fetched }
        }

        fun isComplete(index: TeacherWeekIndex): Boolean {
            val all = index.groups.orEmpty().map { it.compoundKey }
            return all.isNotEmpty() && index.fetchedGroupIds.orEmpty().containsAll(all)
        }

        fun nextConcurrency(current: Int, transientFailure: Boolean): Int =
            if (!transientFailure) current else (current - 1).coerceAtLeast(1)

        fun shouldRetry(attempt: Int): Boolean = attempt < MAX_TRANSIENT_ATTEMPTS

        /** Пауза после подряд идущих транзиентно упавших батчей: 5с → 10с → 20с → кап 30с. */
        fun transientBackoffMs(consecutiveTransientBatches: Int): Long = when {
            consecutiveTransientBatches <= 0 -> 0L
            consecutiveTransientBatches == 1 -> 5_000L
            consecutiveTransientBatches == 2 -> 10_000L
            consecutiveTransientBatches == 3 -> 20_000L
            else -> 30_000L
        }

        fun isFresh(savedAt: Long, now: Long, ttlMs: Long): Boolean =
            savedAt > 0 && now - savedAt < ttlMs

        private fun isFresh(savedAt: Long): Boolean =
            isFresh(savedAt, System.currentTimeMillis(), WEEK_CACHE_TTL_MS)

        /**
         * Отдельный stateless-клиент публичного сайта: строится с нуля
         * (не newBuilder от ЭИОС-клиента), CookieJar запрещён — куки в
         * параллельные запросы не ходят и PHP-сессия их не сериализует.
         */
        private fun buildStatelessClient(): OkHttpClient {
            val trustAll = arrayOf<javax.net.ssl.TrustManager>(
                object : javax.net.ssl.X509TrustManager {
                    override fun checkClientTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?) {}
                    override fun checkServerTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?) {}
                    override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = arrayOf()
                }
            )
            val sslContext = javax.net.ssl.SSLContext.getInstance("TLS")
            sslContext.init(null, trustAll, java.security.SecureRandom())
            return OkHttpClient.Builder()
                .cookieJar(CookieJar.NO_COOKIES)
                .protocols(listOf(Protocol.HTTP_1_1))
                .sslSocketFactory(sslContext.socketFactory, trustAll[0] as javax.net.ssl.X509TrustManager)
                .hostnameVerifier { _, _ -> true }
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .callTimeout(60, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    chain.proceed(
                        chain.request().newBuilder()
                            .header("User-Agent", EiosRepository.BROWSER_USER_AGENT)
                            .header("Accept-Language", "ru-RU,ru;q=0.9,en;q=0.8")
                            .removeHeader("Cookie")
                            .build()
                    )
                }
                .build()
        }

        @Volatile
        private var instance: TeacherScheduleRepository? = null

        fun getInstance(context: Context): TeacherScheduleRepository =
            instance ?: synchronized(this) {
                instance ?: TeacherScheduleRepository(context.applicationContext).also { instance = it }
            }
    }
}
