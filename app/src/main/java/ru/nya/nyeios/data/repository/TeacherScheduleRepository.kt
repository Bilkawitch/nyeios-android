package ru.nya.nyeios.data.repository

import android.content.Context
import com.google.gson.Gson
import com.google.gson.JsonParser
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
import okhttp3.Response
import ru.nya.nyeios.data.model.PublicGroupInfo
import ru.nya.nyeios.data.model.PublicLesson
import ru.nya.nyeios.data.model.TeacherGroupHistory
import ru.nya.nyeios.data.model.TeacherGroupMark
import ru.nya.nyeios.data.model.TeacherHistoryEntry
import ru.nya.nyeios.data.model.TeacherHistoryIndex
import ru.nya.nyeios.data.model.TeacherNameCanonicalizer
import ru.nya.nyeios.data.model.TeacherWeekIndex
import ru.nya.nyeios.data.net.NetworkLogger
import ru.nya.nyeios.data.parser.PublicScheduleParser
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.random.Random

data class TeacherSweepState(
    val weekKey: String = "",
    val isRunning: Boolean = false,
    val doneGroups: Int = 0,
    val totalGroups: Int = 0,
    val failedGroups: Int = 0,
    val isComplete: Boolean = false,
    /** Свип остановлен перед батчем по границе приоритетных ярусов (см. цикл свипа). */
    val pausedByPriority: Boolean = false,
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

    private val _groupHistory = MutableStateFlow(TeacherGroupHistory())
    val groupHistory: StateFlow<TeacherGroupHistory> = _groupHistory.asStateFlow()

    @Volatile
    private var currentWeekKey: String? = null

    // Актуальный запрос свипа: смена преподавателя/группы внутри недели не перезапускает
    // свип, но очередь пересортировывается под новые значения на следующем батче.
    @Volatile
    private var currentTeacherQuery: String? = null

    @Volatile
    private var currentOwnGroupName: String? = null

    // Пауза по приоритетным ярусам проверяется синхронно в цикле свипа до диспатча батча:
    // актуальные значения приходят с каждым requestWeek (явный поиск/продолжить/полный прогон).
    @Volatile
    private var currentPauseAfterPriority: Boolean = false

    @Volatile
    private var currentSelectedDayIndex: Int? = null

    private var currentJob: Job? = null

    private val httpClient: OkHttpClient by lazy { buildStatelessClient() }

    fun requestWeek(
        weekStart: String,
        weekEnd: String,
        ownGroupName: String? = null,
        ownLessons: List<PublicLesson>? = null,
        teacherQuery: String? = null,
        forceRefresh: Boolean = false,
        pauseAfterPriority: Boolean = false,
        selectedDayIndex: Int? = null
    ) {
        val weekKey = "${weekStart}_$weekEnd"
        if (weekStart.isBlank() || weekEnd.isBlank()) return
        if (teacherQuery != null) currentTeacherQuery = teacherQuery
        if (ownGroupName != null) currentOwnGroupName = ownGroupName
        currentPauseAfterPriority = pauseAfterPriority
        currentSelectedDayIndex = selectedDayIndex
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
        val groupsCache = loadGroupsFreshCache()
        val fetchedGroups = if (groupsCache == null) {
            fetchGroups()?.also { saveGroupsCache(it.groups, it.periods) }
        } else {
            null
        }
        val groups = groupsCache?.groups?.takeIf { it.isNotEmpty() }
            ?: fetchedGroups?.groups
            ?: index.groups.takeIf { it.isNotEmpty() }
        if (groups.isNullOrEmpty()) {
            _sweepState.value = TeacherSweepState(weekKey = weekKey, error = "groups_unavailable")
            return
        }
        var periods = fetchedGroups?.periods ?: groupsCache?.periods.orEmpty()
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
        // Тихая сверка потока могла уже скачать часть групп этой недели — не платим за них второй раз.
        if (!forceRefresh) {
            index = seedFromFlowCache(index, weekKey)
        }
        if (ownGroupName != null && ownLessons != null) {
            index = applyOwnLessons(index, ownGroupName, ownLessons)
        }
        emitIndex(index)

        // Персистентная история «преподаватель → группы»: грузится один раз на свип и
        // пополняется по ходу (батчами вместе с персистом индекса). Своя группа из ЭИОС
        // отмечается сразу — это ноль запросов, а пригодится следующим свипам.
        val historyWorking = loadHistory(groups, weekStart).toWorking()
        var historyDirty = false
        if (ownGroupName != null && ownLessons != null) {
            val ownCompound = index.groups.orEmpty().firstOrNull {
                canonicalGroupName(it.name) == canonicalGroupName(ownGroupName)
            }?.compoundKey
            if (ownCompound != null) {
                historyDirty = recordLessons(historyWorking, weekStart, ownCompound, ownLessons) || historyDirty
            }
        }

        // Список периодов — календарная сетка на год вперёд, а не признак публикации
        // данных. Используем только для дат за её горизонтом; и то — после одного
        // свежего GET мимо кэша групп (вдруг расписание только выложили).
        if (periods.isNotEmpty() && weekKey !in periods) {
            val fresh = fetchGroups()
            if (fresh != null) {
                periods = fresh.periods
                saveGroupsCache(fresh.groups, fresh.periods)
            } else {
                periods = emptyList()
            }
        }
        if (periods.isNotEmpty() && weekKey !in periods) {
            if (historyDirty) persistHistory(historyWorking)
            _sweepState.value = TeacherSweepState(
                weekKey = weekKey,
                doneGroups = index.fetchedGroupIds.size,
                totalGroups = groups.size,
                failedGroups = index.failedGroupIds.size,
                error = "period_unpublished"
            )
            return
        }

        if (isComplete(index) && isFresh(index.savedAt) && !forceRefresh) {
            if (historyDirty) persistHistory(historyWorking)
            _sweepState.value = TeacherSweepState(
                weekKey = weekKey, isRunning = false,
                doneGroups = index.fetchedGroupIds.size, totalGroups = groups.size,
                failedGroups = index.failedGroupIds.size, isComplete = true
            )
            return
        }

        val groupsById = groups.associateBy { it.compoundKey }
        // Очередь пересортировывается перед каждым батчем под актуальный запрос:
        // смена преподавателя внутри недели не перезапускает свип, но меняет порядок.
        var queue = orderGroups(
            groups = missingGroupIds(index).mapNotNull { groupsById[it] },
            ownGroupName = ownGroupName,
            teacherQuery = teacherQuery,
            lessonsByCompound = index.lessonsByCompound.orEmpty(),
            historyMarks = TeacherHistoryIndex.marksForQuery(
                TeacherGroupHistory(byTeacher = historyWorking), teacherQuery.orEmpty()
            )
        ).toMutableList()
        var sincePersist = 0
        _sweepState.value = TeacherSweepState(
            weekKey = weekKey, isRunning = true,
            doneGroups = index.fetchedGroupIds.size, totalGroups = groups.size,
            failedGroups = index.failedGroupIds.size
        )
        var sweepError: String? = null
        var sweepPaused = false
        val sweepStartedAt = System.currentTimeMillis()
        // Период доказан опубликованным, если в индексе уже есть пары (прошлый частичный
        // свип), если флаг сохранён в файле недели (полностью пустая каникулярная неделя
        // пар не оставляет) или если в этом свипе встретилась таблица/разрешённая группа.
        // Без этого признака NoTable трактуется как «период не опубликован», с ним — как
        // «мёртвая» группа.
        var periodProven = index.periodProven ||
            index.lessonsByCompound.orEmpty().values.any { it.isNotEmpty() }
        NetworkLogger.logInfo(
            "TEACHER-SWEEP",
            "Старт свипа недели $weekKey: групп всего ${groups.size}, в очереди ${queue.size}"
        )
        try {
            // Пейсинг стартов запросов вместо фиксированных пауз между батчами:
            // первые BURST_REQUESTS идут без задержки, дальше — адаптивный интервал.
            // Транзиентные ответы (429/5xx) попытки групп НЕ сжигают: свип прерывается
            // по числу подряд троттл-бачей/общему таймауту с сохранением частичного индекса.
            var intervalMs = MIN_INTERVAL_MS.toDouble()
            var requestCount = 0
            var nextStartMs = 0L
            var consecutiveTransientBatches = 0
            var noTableStreak = 0
            val noTableFaculties = mutableSetOf<String>()
            val retriedGroups = mutableSetOf<String>()
            val lastTransientBatch = mutableMapOf<String, Int>()
            var batchIndex = 0
            while (queue.isNotEmpty()) {
                if (currentWeekKey != weekKey) return
                if (System.currentTimeMillis() - sweepStartedAt > SWEEP_TIMEOUT_MS) {
                    sweepError = "throttled"
                    break
                }
                val marksNow = TeacherHistoryIndex.marksForQuery(
                    TeacherGroupHistory(byTeacher = historyWorking),
                    currentTeacherQuery.orEmpty()
                )
                // Пауза по приоритетным ярусам — синхронно до диспатча батча: если ярусы
                // уже были закрыты на старте, свип останавливается без единого запроса
                // вместо того чтобы сжечь пару батчей хвоста до асинхронной проверки во VM.
                if (currentPauseAfterPriority) {
                    val queryNow = currentTeacherQuery
                    val dayIndexNow = currentSelectedDayIndex
                    if (queryNow != null && dayIndexNow != null) {
                        val priorityIds = priorityGroupIds(groups, currentOwnGroupName, marksNow.keys)
                        val priorityCompleteNow =
                            priorityIds.isNotEmpty() && index.fetchedGroupIds.orEmpty().containsAll(priorityIds)
                        val foundOnDay = hasTeacherLessonOnDay(
                            index.lessonsByCompound.orEmpty(), queryNow, dayIndexNow
                        )
                        if (shouldPauseBeforeBatch(priorityCompleteNow, foundOnDay, pauseEnabled = true)) {
                            sweepPaused = true
                            break
                        }
                    }
                }
                queue = orderGroups(
                    groups = queue,
                    ownGroupName = currentOwnGroupName,
                    teacherQuery = currentTeacherQuery,
                    lessonsByCompound = index.lessonsByCompound.orEmpty(),
                    historyMarks = marksNow,
                    deprioritized = retriedGroups
                ).toMutableList()

                if (requestCount >= BURST_REQUESTS) {
                    val waitMs = nextStartMs - System.currentTimeMillis()
                    if (waitMs > 0) delay(waitMs)
                }
                val batch = pickBatch(queue, DEFAULT_CONCURRENCY, lastTransientBatch, batchIndex)
                queue.removeAll(batch.toSet())
                val batchStartMs = System.currentTimeMillis()
                requestCount += batch.size
                val results = supervisorScope {
                    batch.map { group -> async { group.compoundKey to fetchWeek(group, weekStart, weekEnd) } }.awaitAll()
                }
                var transientInBatch = false
                var successInBatch = false
                var retryAfterMs: Long? = null
                synchronized(lock) {
                    var current = _weekIndex.value ?: index
                    val fetched = current.fetchedGroupIds.toMutableSet()
                    val failed = current.failedGroupIds.toMutableSet()
                    val lessons = current.lessonsByCompound.toMutableMap()
                    for ((compound, result) in results) {
                        when (result) {
                            is FetchResult.Success -> {
                                successInBatch = true
                                periodProven = true
                                noTableStreak = 0
                                noTableFaculties.clear()
                                retriedGroups -= compound
                                fetched += compound
                                failed -= compound
                                if (result.lessons.isEmpty()) lessons.remove(compound)
                                else lessons[compound] = result.lessons
                                if (recordLessons(historyWorking, weekStart, compound, result.lessons)) {
                                    historyDirty = true
                                }
                            }

                            is FetchResult.EmptyConfirmed -> {
                                successInBatch = true
                                periodProven = true
                                noTableStreak = 0
                                noTableFaculties.clear()
                                retriedGroups -= compound
                                fetched += compound
                                failed -= compound
                                lessons.remove(compound)
                            }

                            is FetchResult.NoTable -> {
                                if (periodProven) {
                                    // Неделя уже доказана опубликованной: группа просто не привязана
                                    // к периоду в 1С («мёртвая») — пустая, а не маркер неопубликованности.
                                    // Живой кейс: возобновление свипа, где в очереди остались только
                                    // такие группы, раньше ложно падало в period_unpublished.
                                    successInBatch = true
                                    noTableStreak = 0
                                    noTableFaculties.clear()
                                    retriedGroups -= compound
                                    fetched += compound
                                    failed -= compound
                                    lessons.remove(compound)
                                } else {
                                    // Период ещё ничем не доказан: серия таких ответов = неделя
                                    // не опубликована. Группу НЕ помечаем скачанной, повторно
                                    // в этой сессии свипа не пробуем.
                                    noTableStreak++
                                    groupsById[compound]?.facultyUid?.let { noTableFaculties += it }
                                }
                            }

                            is FetchResult.TransientFailure -> {
                                transientInBatch = true
                                retriedGroups += compound
                                lastTransientBatch[compound] = batchIndex
                                val ra = result.retryAfterMs
                                if (ra != null) {
                                    retryAfterMs = maxOf(retryAfterMs ?: 0L, ra)
                                }
                                groupsById[compound]?.let { queue += it }
                            }

                            is FetchResult.Failure -> {
                                retriedGroups -= compound
                                failed += compound
                            }
                        }
                    }
                    current = current.copy(
                        fetchedGroupIds = fetched,
                        failedGroupIds = failed,
                        periodProven = current.periodProven || periodProven,
                        lessonsByCompound = lessons
                    )
                    index = current
                }
                nextStartMs = batchStartMs + intervalMs.toLong()
                batchIndex++
                if (transientInBatch) {
                    intervalMs = nextIntervalMs(intervalMs.toLong(), transientFailure = true).toDouble()
                    consecutiveTransientBatches =
                        if (successInBatch) 0 else consecutiveTransientBatches + 1
                } else {
                    intervalMs = nextIntervalMs(intervalMs.toLong(), transientFailure = false).toDouble()
                    consecutiveTransientBatches = 0
                }
                sincePersist += batch.size
                emitIndex(index)
                _sweepState.value = TeacherSweepState(
                    weekKey = weekKey, isRunning = true,
                    doneGroups = index.fetchedGroupIds.size, totalGroups = groups.size,
                    failedGroups = index.failedGroupIds.size
                )
                if (sincePersist >= PERSIST_EVERY_GROUPS) {
                    persist(index)
                    if (historyDirty) {
                        persistHistory(historyWorking)
                        historyDirty = false
                    }
                    sincePersist = 0
                }
                if (shouldAbortThrottle(consecutiveTransientBatches)) {
                    sweepError = "throttled"
                    break
                }
                if (shouldAbortNoTable(noTableStreak, noTableFaculties.size)) {
                    sweepError = "period_unpublished"
                    break
                }
                if (transientInBatch) {
                    // Cooldown после троттла: Retry-After сервера или текущий интервал,
                    // плюс джиттер — без него fallback-пауза детерминирована и бесполезна
                    // против оконных лимитов.
                    val cooldownMs = maxOf(retryAfterMs ?: 0L, intervalMs.toLong()) +
                        Random.nextLong(0, COOLDOWN_JITTER_MS + 1)
                    delay(cooldownMs)
                }
            }
        } finally {
            withContext(NonCancellable) {
                persist(index)
                if (historyDirty) persistHistory(historyWorking)
                if (currentWeekKey == weekKey) {
                    NetworkLogger.logInfo(
                        "TEACHER-SWEEP",
                        "Финиш свипа недели $weekKey за ${System.currentTimeMillis() - sweepStartedAt}мс: " +
                            "проверено ${index.fetchedGroupIds.size} из ${groups.size}, ошибка=$sweepError"
                    )
                    _sweepState.value = TeacherSweepState(
                        weekKey = weekKey, isRunning = false,
                        doneGroups = index.fetchedGroupIds.size, totalGroups = groups.size,
                        failedGroups = index.failedGroupIds.size,
                        isComplete = isComplete(index),
                        pausedByPriority = sweepPaused,
                        error = sweepError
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

        /**
         * Таблицы нет, но группа разрешилась (имя в заголовке): неделя опубликована,
         * пар у группы нет. Заодно доказывает опубликованность периода для свипа.
         */
        data object EmptyConfirmed : FetchResult

        /**
         * Таблицы нет и группа не разрешилась. ambiguous: либо период не опубликован
         * (тогда так ответят все группы), либо группа «мёртвая» — не привязана к периоду
         * в 1С и не разрешится никогда. Различает только уже доказанная опубликованность
         * периода в текущем свипе/индексе (см. periodProven в цикле свипа).
         */
        data object NoTable : FetchResult

        data class TransientFailure(val retryAfterMs: Long? = null) : FetchResult
        data object Failure : FetchResult
    }

    private data class GroupsFetch(val groups: List<PublicGroupInfo>, val periods: List<String>)

    private fun fetchGroups(): GroupsFetch? = runCatching {
        val request = Request.Builder().url(PUBLIC_SCHEDULE_URL).get().build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val html = response.body?.string().orEmpty()
            val groups = PublicScheduleParser.parseGroups(html)
            if (groups.isEmpty()) null else GroupsFetch(groups, PublicScheduleParser.parsePeriods(html))
        }
    }.getOrNull()

    private fun retryAfterMs(response: Response): Long? {
        val seconds = response.header("Retry-After")?.trim()?.toLongOrNull() ?: return null
        return (seconds * 1000).coerceIn(0, MAX_RETRY_AFTER_MS)
    }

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
                response.code == 429 || response.code >= 500 ->
                    FetchResult.TransientFailure(retryAfterMs(response))

                !response.isSuccessful -> FetchResult.Failure
                else -> when (val parsed = PublicScheduleParser.parseWeekResult(response.body?.string().orEmpty())) {
                    is PublicScheduleParser.WeekParseResult.Table -> FetchResult.Success(parsed.lessons)
                    PublicScheduleParser.WeekParseResult.EmptyConfirmed -> FetchResult.EmptyConfirmed
                    PublicScheduleParser.WeekParseResult.NoTable -> FetchResult.NoTable
                }
            }
        }
    }.getOrElse { e ->
        if (e is CancellationException) throw e
        FetchResult.TransientFailure()
    }

    // ---------------- кэш ----------------

    // periods nullable: Gson создаёт объект без конструктора, в старом кэше поля нет.
    private data class GroupsCache(
        val savedAt: Long = 0L,
        val groups: List<PublicGroupInfo> = emptyList(),
        val periods: List<String>? = null
    )

    private fun loadGroupsFreshCache(): GroupsCache? = runCatching {
        val file = groupsCacheFile()
        if (!file.exists()) return null
        val cache = gson.fromJson(file.readText(), GroupsCache::class.java) ?: return null
        if (!isFresh(cache.savedAt, System.currentTimeMillis(), GROUPS_CACHE_TTL_MS)) return null
        cache.groups.takeIf { it.isNotEmpty() }?.let { cache }
    }.getOrNull()

    private fun saveGroupsCache(groups: List<PublicGroupInfo>, periods: List<String>) {
        runCatching {
            groupsCacheFile().writeText(gson.toJson(GroupsCache(System.currentTimeMillis(), groups, periods)))
        }
    }

    // ---------------- история «преподаватель → группы» ----------------

    private fun historyFile(): File = File(context.cacheDir, "teacher_group_history.json")

    private fun TeacherGroupHistory.toWorking(): MutableMap<String, MutableMap<String, TeacherGroupMark>> =
        byTeacher.mapValuesTo(mutableMapOf()) { (_, groups) -> groups.toMutableMap() }

    private fun recordLessons(
        working: MutableMap<String, MutableMap<String, TeacherGroupMark>>,
        weekStart: String,
        compoundKey: String,
        lessons: List<PublicLesson>
    ): Boolean {
        val keys = lessons
            .flatMap { TeacherNameCanonicalizer.keys(it.teacherOrEmpty) }
            .distinct()
        if (keys.isEmpty()) return false
        TeacherHistoryIndex.record(working, weekStart, compoundKey, keys)
        return true
    }

    /**
     * Загрузить персистентную историю; первого раза файла нет — бутстрапим её из всех
     * накопленных недельных индексов и flow-кэшей (так существующие пользователи сразу
     * получают приоритетный ярус без новых свипов). Режется по окну давности.
     */
    private fun loadHistory(groups: List<PublicGroupInfo>, weekStart: String): TeacherGroupHistory {
        val loaded = runCatching {
            val file = historyFile()
            if (!file.exists()) return@runCatching null
            val history = gson.fromJson(file.readText(), TeacherGroupHistory::class.java) ?: return@runCatching null
            if (history.version != HISTORY_VERSION) null
            else TeacherGroupHistory(version = history.version, byTeacher = history.byTeacher ?: emptyMap())
        }.getOrNull()
        val base = loaded ?: bootstrapHistory(groups).also { persistHistory(it.toWorking()) }
        val cutoff = TeacherHistoryIndex.weekDate(weekStart)
            ?.minusWeeks(TeacherHistoryIndex.HISTORY_WINDOW_WEEKS)
            ?.let { TeacherHistoryIndex.formatWeek(it) }
        val pruned = if (cutoff != null) TeacherHistoryIndex.prune(base, cutoff) else base
        _groupHistory.value = pruned
        return pruned
    }

    private fun bootstrapHistory(groups: List<PublicGroupInfo>): TeacherGroupHistory {
        val working = mutableMapOf<String, MutableMap<String, TeacherGroupMark>>()
        context.cacheDir.listFiles { f ->
            f.name.startsWith("teacher_week_v2_") && f.name.endsWith(".json")
        }.orEmpty().forEach { file ->
            val index = runCatching { gson.fromJson(file.readText(), TeacherWeekIndex::class.java) }
                .getOrNull() ?: return@forEach
            if (index.version != CACHE_VERSION) return@forEach
            for ((compound, lessons) in index.lessonsByCompound.orEmpty()) {
                recordLessons(working, index.startDate.orEmpty(), compound, lessons.orEmpty())
            }
        }
        val byName = groups.associateBy { canonicalGroupName(it.name) }
        context.cacheDir.listFiles { f ->
            f.name.startsWith("public_schedule_flow_") && f.name.endsWith(".json")
        }.orEmpty().forEach { file ->
            val weekStart = file.name
                .removePrefix("public_schedule_flow_")
                .removeSuffix(".json")
                .substringBefore('_')
            val root = runCatching { JsonParser.parseString(file.readText()).asJsonObject }
                .getOrNull() ?: return@forEach
            val byGroup = runCatching { root.getAsJsonObject("lessonsByGroup") }.getOrNull() ?: return@forEach
            for ((name, arr) in byGroup.entrySet()) {
                val compound = byName[canonicalGroupName(name)]?.compoundKey ?: continue
                val lessons = runCatching { arr.asJsonArray }
                    .getOrNull()
                    ?.mapNotNull { el -> runCatching { gson.fromJson(el, PublicLesson::class.java) }.getOrNull() }
                    .orEmpty()
                recordLessons(working, weekStart, compound, lessons)
            }
        }
        return TeacherGroupHistory(version = HISTORY_VERSION, byTeacher = working)
    }

    private fun persistHistory(working: Map<String, Map<String, TeacherGroupMark>>) {
        runCatching {
            val snapshot = TeacherGroupHistory(
                version = HISTORY_VERSION,
                byTeacher = working.mapValues { (_, groups) -> groups.toMap() }
            )
            val dest = historyFile()
            val tmp = File(dest.parentFile, dest.name + ".tmp")
            tmp.writeText(gson.toJson(snapshot))
            if (!tmp.renameTo(dest)) {
                dest.delete()
                tmp.renameTo(dest)
            }
            _groupHistory.value = snapshot
        }
    }

    /** Подмешать в индекс недели группы, уже скачанные тихой flow-сверкой (свежие, та же неделя). */
    private fun seedFromFlowCache(index: TeacherWeekIndex, weekKey: String): TeacherWeekIndex {
        val file = File(context.cacheDir, "public_schedule_flow_$weekKey.json")
        if (!file.exists()) return index
        val root = runCatching { JsonParser.parseString(file.readText()).asJsonObject }.getOrNull() ?: return index
        val savedAt = runCatching { root.get("savedAt")?.asLong }.getOrNull() ?: 0L
        if (!isFresh(savedAt, System.currentTimeMillis(), WEEK_CACHE_TTL_MS)) return index
        val byGroup = runCatching { root.getAsJsonObject("lessonsByGroup") }.getOrNull() ?: return index
        val byName = index.groups.orEmpty().associateBy { canonicalGroupName(it.name) }
        val lessons = index.lessonsByCompound.toMutableMap()
        val fetched = index.fetchedGroupIds.toMutableSet()
        val failed = index.failedGroupIds.toMutableSet()
        for ((name, arr) in byGroup.entrySet()) {
            val compound = byName[canonicalGroupName(name)]?.compoundKey ?: continue
            if (lessons.containsKey(compound)) continue
            val parsed = runCatching { arr.asJsonArray }
                .getOrNull()
                ?.mapNotNull { el -> runCatching { gson.fromJson(el, PublicLesson::class.java) }.getOrNull() }
                .orEmpty()
            if (parsed.isEmpty()) lessons.remove(compound) else lessons[compound] = parsed
            fetched += compound
            failed -= compound
        }
        return index.copy(lessonsByCompound = lessons, fetchedGroupIds = fetched, failedGroupIds = failed)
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
        // нельзя; темп регулируется интервалом стартов, а не конкурентностью.
        const val DEFAULT_CONCURRENCY = 2
        private const val PERSIST_EVERY_GROUPS = 25

        // Адаптивный пейсинг: первые BURST_REQUESTS запросов без задержки (влезают
        // в бёрст token bucket), дальше интервал стартов растёт при троттлинге
        // и спадает после успешных батчей.
        const val BURST_REQUESTS = 12
        const val MIN_INTERVAL_MS = 600L
        const val MAX_INTERVAL_MS = 8_000L
        const val MAX_CONSECUTIVE_THROTTLE_BATCHES = 6
        const val NO_TABLE_ABORT_COUNT = 5

        /** Второй порог NoTable-абборта: серия подряд в пределах одного факультета (ярус своего факультета). */
        const val NO_TABLE_ABORT_SINGLE_FACULTY_COUNT = 8
        private const val MAX_RETRY_AFTER_MS = 60_000L
        private const val COOLDOWN_JITTER_MS = 500L
        private const val SWEEP_TIMEOUT_MS = 15L * 60 * 1000
        private const val HISTORY_VERSION = 1
        private const val GROUPS_CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000
        private const val WEEK_CACHE_TTL_MS = 6L * 60 * 60 * 1000
        private const val PUBLIC_SCHEDULE_URL = "https://gukolomna.ru/studentu/schedule/"

        private fun eduFormRank(group: PublicGroupInfo): Int {
            val name = group.eduFormName.trim().lowercase(Locale.ROOT)
            return when {
                // Порядок важен: «заочная» содержит подстроку «очная».
                name.contains("очно") -> 1
                name.contains("заочная") -> 2
                name.contains("очная") -> 0
                else -> 1
            }
        }

        /**
         * Порядок обхода: сначала точные группы из истории преподавателя
         * ([historyMarks]: сначала своего факультета, потом чужих; внутри —
         * точные совпадения раньше тёзок, свежие раньше старых), затем остальной
         * свой факультет и факультеты, где преподаватель уже найден в загруженной
         * части индекса: если на своём хитов ещё нет, а на чужом преподаватель уже
         * подтвердился (хоть в другой день), чужой факультет идёт раньше своего.
         * Дальше все остальные (очная форма раньше заочной, по имени группы).
         */
        fun orderGroups(
            groups: List<PublicGroupInfo>,
            ownGroupName: String?,
            teacherQuery: String?,
            lessonsByCompound: Map<String, List<PublicLesson>>,
            historyMarks: Map<String, TeacherHistoryIndex.Tier0Mark> = emptyMap(),
            deprioritized: Set<String> = emptySet()
        ): List<PublicGroupInfo> {
            fun canonicalName(value: String): String =
                value.trim().lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

            val ownFacultyUid = ownGroupName
                ?.let { name -> groups.firstOrNull { canonicalName(it.name) == canonicalName(name) } }
                ?.facultyUid
            val matchedFaculties = if (teacherQuery.isNullOrBlank()) {
                emptySet<String>()
            } else {
                val queryKeys = TeacherNameCanonicalizer.keys(teacherQuery)
                if (queryKeys.isEmpty()) {
                    emptySet()
                } else {
                    groups.filter { group ->
                        lessonsByCompound[group.compoundKey].orEmpty().any { lesson ->
                            TeacherNameCanonicalizer.matchesCanonicalKeys(
                                TeacherNameCanonicalizer.keys(lesson.teacherOrEmpty),
                                queryKeys
                            )
                        }
                    }.map { it.facultyUid }.toSet()
                }
            }
            val teacherFaculties = matchedFaculties.filter { it != ownFacultyUid }.toSet()
            val ownFacultyHasHit = ownFacultyUid != null && ownFacultyUid in matchedFaculties

            val tier0Ids = historyMarks.keys.intersect(groups.map { it.compoundKey }.toSet())
            // Преподаватель подтвердился на чужом факультете (хоть в другой день недели),
            // а на своём факультете хитов ещё нет: его факультет логичнее остатка своего.
            fun tier(group: PublicGroupInfo): Int = when {
                group.compoundKey in tier0Ids ->
                    if (ownFacultyUid != null && group.facultyUid == ownFacultyUid) 0 else 1

                ownFacultyUid != null && group.facultyUid == ownFacultyUid ->
                    if (ownFacultyHasHit) 2 else 3

                group.facultyUid in teacherFaculties ->
                    if (ownFacultyHasHit) 3 else 2

                else -> 4
            }
            return groups.sortedWith(
                compareBy<PublicGroupInfo> { tier(it) }
                    .thenBy { if (historyMarks[it.compoundKey]?.exact == true) 0 else 1 }
                    // Транзиентно упавшая группа теряет приоритет только внутри своего яруса:
                    // иначе ярус 0 не доберётся до конца свипа и ранняя остановка не сработает.
                    .thenBy { if (it.compoundKey in deprioritized) 1 else 0 }
                    .thenByDescending {
                        TeacherHistoryIndex.weekDate(historyMarks[it.compoundKey]?.lastSeenWeek)?.toEpochDay()
                            ?: Long.MIN_VALUE
                    }
                    .thenBy { eduFormRank(it) }
                    .thenBy { it.name }
            )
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

        /**
         * Адаптация интервала между стартами запросов: при троттлинге удваиваем
         * (кап [MAX_INTERVAL_MS]), после успешного батча плавно уменьшаем к полу
         * [MIN_INTERVAL_MS]. Конкурентность при этом постоянна — при латентности
         * ответа в секунды интервал всё равно работает только пока слоты свободны.
         */
        fun nextIntervalMs(currentMs: Long, transientFailure: Boolean): Long =
            if (transientFailure) (currentMs * 2).coerceAtMost(MAX_INTERVAL_MS)
            else (currentMs * 0.85).toLong().coerceAtLeast(MIN_INTERVAL_MS)

        /** Свип прерывается после стольких подряд троттл-бачей без единого успеха. */
        fun shouldAbortThrottle(consecutiveTransientBatches: Int): Boolean =
            consecutiveTransientBatches >= MAX_CONSECUTIVE_THROTTLE_BATCHES

        /**
         * Абборт по серии NoTable: либо серия по нескольким факультетам, либо длинная
         * серия в пределах одного (ярус своего факультета идёт одним факультетом —
         * без второго порога свип там сжёг бы все 9–32 запроса и встал на паузу,
         * так и не показав period_unpublished).
         */
        fun shouldAbortNoTable(streak: Int, distinctFaculties: Int): Boolean =
            streak >= NO_TABLE_ABORT_SINGLE_FACULTY_COUNT ||
                (streak >= NO_TABLE_ABORT_COUNT && distinctFaculties >= 3)

        /** Сколько батчей группа после транзиентного сбоя пропускается, если есть другие кандидаты. */
        const val TRANSIENT_COOLDOWN_BATCHES = 2

        /**
         * Выбор батча из упорядоченной очереди: транзиентно упавшие меньше
         * [TRANSIENT_COOLDOWN_BATCHES] батчей назад пропускаются при наличии альтернатив
         * (иначе единственная оставшаяся группа яруса 0 бьётся в ретрай на каждом батче
         * и быстро исчерпывает лимит троттл-абборта на коротком лаге сервера).
         */
        fun pickBatch(
            ordered: List<PublicGroupInfo>,
            batchSize: Int,
            lastTransientBatch: Map<String, Int>,
            batchIndex: Int
        ): List<PublicGroupInfo> {
            val ready = ordered.filter { group ->
                val last = lastTransientBatch[group.compoundKey]
                last == null || batchIndex - last >= TRANSIENT_COOLDOWN_BATCHES
            }
            val picked = ready.take(batchSize).toMutableList()
            if (picked.size < batchSize) {
                picked += ordered.filter { it !in picked }.take(batchSize - picked.size)
            }
            return picked
        }

        /** Группы приоритетных ярусов активного запроса: исторический ярус 0 + факультет своей группы. */
        fun priorityGroupIds(
            groups: List<PublicGroupInfo>,
            ownGroupName: String?,
            tier0Ids: Set<String>
        ): Set<String> {
            fun canonical(value: String): String =
                value.trim().lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

            val ownFacultyUid = ownGroupName
                ?.let { name -> groups.firstOrNull { canonical(it.name) == canonical(name) } }
                ?.facultyUid
            val ownIds = if (ownFacultyUid == null) {
                emptySet()
            } else {
                groups.filter { it.facultyUid == ownFacultyUid }.map { it.compoundKey }.toSet()
            }
            return tier0Ids.intersect(groups.map { it.compoundKey }.toSet()) + ownIds
        }

        fun hasTeacherLessonOnDay(
            lessonsByCompound: Map<String, List<PublicLesson>>,
            teacherQuery: String,
            dayIndex: Int
        ): Boolean {
            val queryKeys = TeacherNameCanonicalizer.keys(teacherQuery)
            if (queryKeys.isEmpty()) return false
            return lessonsByCompound.values.any { lessons ->
                lessons.any { lesson ->
                    lesson.dayIndex == dayIndex &&
                        TeacherNameCanonicalizer.matchesCanonicalKeys(
                            TeacherNameCanonicalizer.keys(lesson.teacherOrEmpty),
                            queryKeys
                        )
                }
            }
        }

        /** Пауза перед батчем: приоритетные ярусы закрыты, а пар на выбранный день всё равно нет. */
        fun shouldPauseBeforeBatch(
            priorityComplete: Boolean,
            foundForSelectedDate: Boolean,
            pauseEnabled: Boolean
        ): Boolean =
            pauseEnabled && priorityComplete && !foundForSelectedDate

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
