package ru.nya.nyeios.ui.teachersearch

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ru.nya.nyeios.data.changes.ChangesRepository
import ru.nya.nyeios.data.model.LessonType
import ru.nya.nyeios.data.model.PublicLesson
import ru.nya.nyeios.data.model.TeacherDayStatusResolver
import ru.nya.nyeios.data.model.TeacherEarlyStopPolicy
import ru.nya.nyeios.data.model.TeacherHistoryEntry
import ru.nya.nyeios.data.model.TeacherHistoryIndex
import ru.nya.nyeios.data.model.TeacherLessonOccurrence
import ru.nya.nyeios.data.model.TeacherOccurrenceIndex
import ru.nya.nyeios.data.model.TeacherSuggester
import ru.nya.nyeios.data.model.TeacherSuggestion
import ru.nya.nyeios.data.model.TeacherWeekIndex
import ru.nya.nyeios.data.model.WeekSchedule
import ru.nya.nyeios.data.notes.LessonNotesRepository
import ru.nya.nyeios.data.repository.TeacherScheduleRepository
import ru.nya.nyeios.data.repository.TeacherSweepState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

data class TeacherSearchUiState(
    val query: String = "",
    val date: LocalDate = TeacherSearchViewModel.todayMoscow(),
    val pinned: List<TeacherSuggestion> = emptyList(),
    val suggestions: List<TeacherSuggestion> = emptyList(),
    val results: List<TeacherLessonOccurrence> = emptyList(),
    val status: TeacherDayStatusResolver.Status? = null,
    val sweep: TeacherSweepState = TeacherSweepState(),
    val searched: Boolean = false,
    val fullCheck: Boolean = false,
    val stoppedEarly: Boolean = false,
    /** Ярусы 0+1 активного запроса (история + свой факультет): всего и уже проверено. */
    val priorityTotal: Int = 0,
    val priorityDoneGroups: Int = 0,
    /** Ярус 0 (точные исторические группы) добран полностью — условие ранней остановки. */
    val priorityComplete: Boolean = true,
    val ownFacultyExhausted: Boolean = false,
    val warningAcknowledged: Boolean = false
)

/**
 * Поиск преподавателя.
 *
 * Подсказки берутся только из истории своей группы (ЭИОС-кэш + снимки изменений):
 * отдельного справочника преподавателей приложение не хранит. Сам поиск идёт
 * по индексу недели публичного сайта, который докачивает [TeacherScheduleRepository];
 * своя группа подмешивается из ЭИОС-кэша мгновенно и без сети.
 */
class TeacherSearchViewModel(application: Application) : AndroidViewModel(application) {

    private val teacherRepository = TeacherScheduleRepository.getInstance(application)
    private val changesRepository = ChangesRepository.getInstance(application)
    private val notesRepository = LessonNotesRepository.getInstance(application)

    private val _state = MutableStateFlow(TeacherSearchUiState())
    val state: StateFlow<TeacherSearchUiState> = _state.asStateFlow()

    @Volatile
    private var cachedWeeks: List<WeekSchedule> = emptyList()

    @Volatile
    private var ownGroupName: String? = null

    /** Преподаватели своей группы из ЭИОС-кэша/снимков (источник «закреплённых»). */
    @Volatile
    private var historyEntries: List<TeacherHistoryEntry> = emptyList()

    /** Преподаватели из кэшей недельных индексов публичного сайта (другие группы/факультеты). */
    @Volatile
    private var cachedSweepEntries: List<TeacherHistoryEntry> = emptyList()

    @Volatile
    private var searchedWeekKey: String? = null

    // Пересчёт производного состояния (подсказки/результаты) — всегда фоном и
    // с дебаунсом: раньше onQueryChange синхронно на Main перестраивал pinned()
    // по всем кэшам свипов на каждый символ, и ввод вставал намертво.
    private val reloadMutex = Mutex()
    private var deriveJob: Job? = null

    // Кэш кандидатов подсказок: статика (история + кэши свипов) пересчитывается
    // только при смене источников (sourcesVersion), живой индекс — только при
    // замене его объекта, на каждый символ ввода не пересчитывается ничего.
    private val candidatesLock = Any()
    private var sourcesVersion = 0L
    private var cachedStaticVersion = -1L
    private var cachedStaticCandidates: List<TeacherSuggestion> = emptyList()
    private var cachedLiveIndex: TeacherWeekIndex? = null
    private var cachedLiveCandidates: List<TeacherSuggestion> = emptyList()
    private var cachedMergedCandidates: List<TeacherSuggestion> = emptyList()
    private var cachedMergedStaticVersion = -1L
    private var cachedMergedLiveIndex: TeacherWeekIndex? = null

    init {
        viewModelScope.launch { reloadHistory() }
        viewModelScope.launch {
            teacherRepository.weekIndex.collect {
                // Ранняя остановка/пауза проверяются после публикации свежего
                // пересчёта (см. recomputeAsync), а не по устаревшим результатам.
                recomputeAsync()
            }
        }
        viewModelScope.launch {
            teacherRepository.groupHistory.collect {
                recomputeAsync()
            }
        }
        viewModelScope.launch {
            teacherRepository.sweepState.collect { sweep ->
                _state.update {
                    it.copy(
                        sweep = sweep,
                        ownFacultyExhausted = it.ownFacultyExhausted || sweep.pausedByPriority
                    )
                }
                checkOwnFacultyPause()
            }
        }
        viewModelScope.launch {
            changesRepository.scheduleVersion.collect { version ->
                if (version > 0) {
                    reloadHistory()
                    refreshOwnGroupForCurrentWeek()
                }
            }
        }
    }

    fun onQueryChange(query: String) {
        // Только само поле — мгновенно на Main. Подсказки и результаты
        // пересчитаются фоном в recomputeAsync (дебаунс + отмена устаревших).
        _state.update {
            it.copy(query = query, ownFacultyExhausted = false, warningAcknowledged = false)
        }
        recomputeAsync()
    }

    fun onSuggestionSelected(suggestion: TeacherSuggestion) {
        _state.update { it.copy(query = suggestion.displayName) }
        recomputeAsync()
        search()
    }

    fun onDateSelected(date: LocalDate) {
        _state.update { it.copy(date = date) }
        recomputeAsync()
        if (searchedWeekKey != null) {
            search()
        }
    }

    fun search(forceRefresh: Boolean = false) {
        if (_state.value.query.isBlank()) return
        _state.update {
            it.copy(
                searched = true, fullCheck = false, stoppedEarly = false,
                ownFacultyExhausted = false, warningAcknowledged = false
            )
        }
        launchRequest(forceRefresh)
    }

    /** Продолжить поиск по остальным факультетам после предупреждения (ранняя остановка при находке сохраняется). */
    fun continueAfterWarning() {
        if (_state.value.query.isBlank()) return
        _state.update {
            it.copy(
                searched = true, ownFacultyExhausted = false, warningAcknowledged = true
            )
        }
        launchRequest(forceRefresh = false)
    }

    // Пауза не может сработать посреди добора поднятого чужого факультета:
    // priorityDoneGroups считается только по fetched ∩ (ярус 0 + свой факультет),
    // поэтому пока свой факультет не проверен целиком, счётчик ниже порога —
    // к моменту паузы текст предупреждения честно описывает уже проверенное.
    private fun checkOwnFacultyPause() {
        val current = _state.value
        if (
            TeacherEarlyStopPolicy.shouldPauseAfterPriorityTiers(
                priorityDoneGroups = current.priorityDoneGroups,
                priorityTotal = current.priorityTotal,
                foundForSelectedDate = current.results.isNotEmpty(),
                fullCheck = current.fullCheck,
                warningAcknowledged = current.warningAcknowledged,
                sweepRunning = current.sweep.isRunning
            )
        ) {
            _state.update { it.copy(ownFacultyExhausted = true) }
            teacherRepository.cancelCurrent()
        }
    }

    /** Полная проверка недели: свип до конца, без ранней остановки по найденным парам. */
    fun fullCheck() {
        if (_state.value.query.isBlank()) return
        _state.update { it.copy(searched = true, fullCheck = true, stoppedEarly = false) }
        launchRequest(forceRefresh = false)
    }

    private fun launchRequest(forceRefresh: Boolean) {
        val current = _state.value
        viewModelScope.launch {
            if (cachedWeeks.isEmpty()) reloadHistory()
            val (monday, sunday) = weekRange(current.date)
            searchedWeekKey = weekKey(monday, sunday)
            val ownWeek = cachedWeeks.firstOrNull { it.startDate == formatDate(monday) }
            teacherRepository.requestWeek(
                weekStart = formatDate(monday),
                weekEnd = formatDate(sunday),
                ownGroupName = ownWeek?.group ?: ownGroupName,
                ownLessons = ownWeek?.let { toPublicLessons(it) },
                teacherQuery = current.query,
                forceRefresh = forceRefresh,
                // Пауза у репозитория активна, пока пользователь её не подтвердил и не идёт полный прогон.
                pauseAfterPriority = !current.fullCheck && !current.warningAcknowledged,
                selectedDayIndex = current.date.dayOfWeek.value - 1
            )
            // maybeStopEarly/checkOwnFacultyPause сработают после публикации
            // свежего пересчёта в recomputeAsync — по устаревшим results решать нельзя.
            recomputeAsync()
        }
    }

    private fun maybeStopEarly() {
        val current = _state.value
        if (
            TeacherEarlyStopPolicy.shouldStop(
                foundForSelectedDate = current.results.isNotEmpty(),
                priorityComplete = current.priorityComplete,
                fullCheck = current.fullCheck,
                sweepRunning = current.sweep.isRunning
            )
        ) {
            _state.update { it.copy(stoppedEarly = true) }
            teacherRepository.cancelCurrent()
        }
    }

    fun cancelSweep() {
        teacherRepository.cancelCurrent()
    }

    // ---------------- история / своя группа ----------------

    private data class ReloadedHistory(
        val entries: List<TeacherHistoryEntry>,
        val sweepEntries: List<TeacherHistoryEntry>,
        val pinned: List<TeacherSuggestion>
    )

    /**
     * Вся тяжёлая часть — вне Main: раньше после `withContext(IO)` для недель
     * остаток (снапшоты изменений из prefs+JSON под синхронизацией, построение
     * записей, pinned) выполнялся на Main вызывающего потока. Mutex сериализует
     * параллельные перезагрузки (init + scheduleVersion + первый search).
     */
    private suspend fun reloadHistory() {
        reloadMutex.withLock {
            val weeks = withContext(Dispatchers.IO) { notesRepository.loadAllCachedWeeks(null) }
            val loaded = withContext(Dispatchers.Default) {
                val entries = mutableListOf<TeacherHistoryEntry>()
                for (week in weeks) {
                    val monday = parseDate(week.startDate) ?: continue
                    week.days.forEachIndexed { dayIndex, day ->
                        val date = monday.plusDays(dayIndex.toLong())
                        for (lesson in day.lessons) {
                            if (lesson.teacher.isNotBlank()) {
                                entries += TeacherHistoryEntry(lesson.teacher, date)
                            }
                        }
                    }
                }
                for ((weekKey, lessons) in changesRepository.latestScheduleSnapshots()) {
                    val monday = parseDate(weekKey.substringBefore('_')) ?: continue
                    for (lesson in lessons) {
                        if (lesson.teacher.isBlank()) continue
                        val offset = DAY_OFFSETS[lesson.dayName.lowercase(Locale.ROOT)] ?: 0
                        entries += TeacherHistoryEntry(lesson.teacher, monday.plusDays(offset.toLong()))
                    }
                }
                ReloadedHistory(
                    entries = entries,
                    sweepEntries = teacherRepository.loadCachedTeacherEntries(),
                    pinned = TeacherSuggester.pinned(entries)
                )
            }
            cachedWeeks = weeks
            ownGroupName = weeks.firstNotNullOfOrNull { it.group?.takeIf { g -> g.isNotBlank() } }
            synchronized(candidatesLock) {
                historyEntries = loaded.entries
                cachedSweepEntries = loaded.sweepEntries
                sourcesVersion++
            }
            _state.update { it.copy(pinned = loaded.pinned) }
            recomputeAsync()
        }
    }

    private fun refreshOwnGroupForCurrentWeek() {
        val (monday, sunday) = weekRange(_state.value.date)
        val ownWeek = cachedWeeks.firstOrNull { it.startDate == formatDate(monday) } ?: return
        val group = ownWeek.group ?: ownGroupName ?: return
        teacherRepository.refreshOwnGroup(
            weekStart = formatDate(monday),
            weekEnd = formatDate(sunday),
            ownGroupName = group,
            ownLessons = toPublicLessons(ownWeek)
        )
    }

    private fun toPublicLessons(week: WeekSchedule): List<PublicLesson> =
        week.days.flatMapIndexed { dayIndex, day ->
            day.lessons.map { lesson ->
                PublicLesson(
                    dayIndex = dayIndex,
                    time = lesson.time,
                    subject = lesson.subject,
                    room = lesson.room,
                    teacher = lesson.teacher.ifBlank { null },
                    type = lesson.type.toPublicAbbreviation().ifBlank { null },
                    subgroup = lesson.subgroup.ifBlank { null }
                )
            }
        }

    private fun LessonType.toPublicAbbreviation(): String = when (this) {
        LessonType.LECTURE -> "Лекц"
        LessonType.SEMINAR -> "Сем"
        LessonType.PRACTICE -> "Прак"
        LessonType.LAB -> "Лаб"
        LessonType.EXAM -> "Экз"
        LessonType.OTHER -> ""
    }

    // ---------------- производное состояние ----------------

    private data class DerivedState(
        val suggestions: List<TeacherSuggestion>,
        val results: List<TeacherLessonOccurrence>,
        val status: TeacherDayStatusResolver.Status?,
        val priorityTotal: Int,
        val priorityDoneGroups: Int,
        val priorityComplete: Boolean
    )

    /**
     * Единственная точка пересчёта производного состояния. Работает фоном
     * (Dispatchers.Default), с дебаунсом: каждый новый вызов отменяет предыдущий,
     * устаревший результат не публикуется. Раньше это вызывалось синхронно
     * на каждый символ ввода — на Main, дважды за символ.
     */
    private fun recomputeAsync() {
        deriveJob?.cancel()
        deriveJob = viewModelScope.launch {
            delay(DERIVE_DEBOUNCE_MS)
            val snapshot = _state.value
            val derived = withContext(Dispatchers.Default) {
                computeDerived(snapshot)
            }
            if (!isActive) return@launch
            _state.update { current ->
                if (current.query != snapshot.query || current.date != snapshot.date) {
                    current
                } else {
                    current.copy(
                        suggestions = derived.suggestions,
                        results = derived.results,
                        status = derived.status,
                        priorityTotal = derived.priorityTotal,
                        priorityDoneGroups = derived.priorityDoneGroups,
                        priorityComplete = derived.priorityComplete
                    )
                }
            }
            if (_state.value.query == snapshot.query && _state.value.date == snapshot.date) {
                maybeStopEarly()
                checkOwnFacultyPause()
            }
        }
    }

    /** Чистый пересчёт по снимку состояния; вызывать только с фонового диспетчера. */
    private fun computeDerived(snapshot: TeacherSearchUiState): DerivedState {
        val (monday, sunday) = weekRange(snapshot.date)
        val key = weekKey(monday, sunday)
        val index = teacherRepository.weekIndex.value?.takeIf { it.weekKey == key }
        val ownGroup = index?.groups.orEmpty().firstOrNull {
            canonicalGroupName(it.name) == canonicalGroupName(ownGroupName.orEmpty())
        }
        val ownCompound = ownGroup?.compoundKey
        // Приоритетные ярусы активного запроса: исторический ярус 0 + свой факультет.
        // Та же формула, что и синхронная пауза в цикле свипа (priorityGroupIds).
        val tier0Ids = TeacherHistoryIndex.marksForQuery(
            teacherRepository.groupHistory.value, snapshot.query
        ).keys
        val priorityIds = TeacherScheduleRepository.priorityGroupIds(
            index?.groups.orEmpty(), ownGroupName, tier0Ids
        )
        val fetchedIds = index?.fetchedGroupIds.orEmpty()
        val priorityTotal = priorityIds.size
        val priorityDoneGroups = fetchedIds.count { it in priorityIds }
        val priorityComplete = TeacherHistoryIndex.tier0Complete(tier0Ids, fetchedIds)
        val results = if (index == null || snapshot.query.isBlank()) {
            emptyList()
        } else {
            TeacherOccurrenceIndex.build(index, snapshot.date, snapshot.query, ownCompound)
        }
        val isToday = snapshot.date == todayMoscow()
        val status = if (isToday && results.isNotEmpty()) {
            TeacherDayStatusResolver.resolve(results, LocalTime.now(moscowZone()))
        } else if (isToday && index != null && TeacherScheduleRepository.isComplete(index)) {
            // «Нет пар» — только по полной неделе: пока свип идёт или
            // остановлен рано, пустой результат ничего не доказывает.
            TeacherDayStatusResolver.Status.NoLessons
        } else {
            null
        }
        // Пустой запрос — только закреплённые своей группы. С запросом подсказки
        // расширяются преподавателями других групп из кэшей публичного свипа
        // и из живого индекса текущей недели (кэш кандидатов — allCandidates).
        val suggestions = if (snapshot.query.isBlank()) {
            snapshot.pinned
        } else {
            TeacherSuggester.suggest(snapshot.query, allCandidates(index)).take(MAX_SUGGESTIONS)
        }
        return DerivedState(suggestions, results, status, priorityTotal, priorityDoneGroups, priorityComplete)
    }

    /**
     * Кандидаты подсказок из всех источников, но с кэшем: статика
     * (история + кэшированные индексы свипов) канонизируется один раз на версию
     * источников, живой индекс — один раз на свой объект. На каждый символ
     * ввода здесь только чтение кэша и merge-сравнение ссылок.
     */
    private fun allCandidates(index: TeacherWeekIndex?): List<TeacherSuggestion> {
        synchronized(candidatesLock) {
            if (cachedStaticVersion != sourcesVersion) {
                cachedStaticCandidates = TeacherSuggester.pinned(historyEntries + cachedSweepEntries)
                cachedStaticVersion = sourcesVersion
            }
            if (cachedLiveIndex !== index) {
                cachedLiveCandidates = if (index == null) {
                    emptyList()
                } else {
                    TeacherSuggester.pinned(liveSweepEntries(index))
                }
                cachedLiveIndex = index
            }
            if (cachedMergedStaticVersion != cachedStaticVersion || cachedMergedLiveIndex !== index) {
                cachedMergedCandidates = TeacherSuggester.merge(cachedStaticCandidates, cachedLiveCandidates)
                cachedMergedStaticVersion = cachedStaticVersion
                cachedMergedLiveIndex = index
            }
            return cachedMergedCandidates
        }
    }

    private fun liveSweepEntries(index: TeacherWeekIndex): List<TeacherHistoryEntry> {
        val start = parseDate(index.startDate) ?: return emptyList()
        return index.lessonsByCompound.orEmpty().values.flatMap { lessons ->
            lessons.orEmpty().mapNotNull { lesson ->
                lesson.teacherOrEmpty.takeIf { it.isNotBlank() }?.let { teacher ->
                    TeacherHistoryEntry(teacher, start.plusDays(lesson.dayIndex.toLong()))
                }
            }
        }
    }

    companion object {
        private const val DERIVE_DEBOUNCE_MS = 120L
        private const val MAX_SUGGESTIONS = 30

        private val FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.ROOT)

        private val DAY_OFFSETS = mapOf(
            "понедельник" to 0, "вторник" to 1, "среда" to 2, "четверг" to 3,
            "пятница" to 4, "суббота" to 5, "воскресенье" to 6,
            "monday" to 0, "tuesday" to 1, "wednesday" to 2, "thursday" to 3,
            "friday" to 4, "saturday" to 5, "sunday" to 6
        )

        fun moscowZone(): ZoneId = try {
            ZoneId.of("Europe/Moscow")
        } catch (_: Exception) {
            ZoneId.systemDefault()
        }

        fun todayMoscow(): LocalDate = LocalDate.now(moscowZone())

        fun weekRange(date: LocalDate): Pair<LocalDate, LocalDate> {
            val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            return monday to monday.plusDays(6)
        }

        fun formatDate(date: LocalDate): String = date.format(FORMATTER)

        fun weekKey(monday: LocalDate, sunday: LocalDate): String =
            "${formatDate(monday)}_${formatDate(sunday)}"

        fun parseDate(value: String?): LocalDate? = try {
            value?.let { LocalDate.parse(it, FORMATTER) }
        } catch (_: Exception) {
            null
        }

        private fun canonicalGroupName(value: String): String =
            value.trim().lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
    }
}
