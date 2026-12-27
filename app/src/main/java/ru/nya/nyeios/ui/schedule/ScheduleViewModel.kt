package ru.nya.nyeios.ui.schedule

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.nya.nyeios.data.changes.ChangesRepository
import ru.nya.nyeios.data.history.ScoreHistoryRepository
import ru.nya.nyeios.data.model.AuthSession
import ru.nya.nyeios.data.model.FlowWeekState
import ru.nya.nyeios.data.model.ScheduleUiState
import ru.nya.nyeios.data.model.WeekSchedule
import ru.nya.nyeios.data.repository.EiosRepository
import ru.nya.nyeios.data.repository.PublicScheduleFlowRepository
import ru.nya.nyeios.data.share.ImportedScheduleSelector
import ru.nya.nyeios.data.share.ImportedScheduleStore
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class ScheduleViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = EiosRepository.getInstance(application.applicationContext)
    private val flowRepository = PublicScheduleFlowRepository.getInstance(application.applicationContext)
    private val changesRepository = ChangesRepository.getInstance(application.applicationContext)
    private val historyRepository = ScoreHistoryRepository.getInstance(application.applicationContext)
    private val importedStore = ImportedScheduleStore.getInstance(application.applicationContext)

    private val _uiState = MutableStateFlow<ScheduleUiState>(ScheduleUiState.Loading)
    val uiState: StateFlow<ScheduleUiState> = _uiState.asStateFlow()

    /** Расписание текущей недели (offset 0) независимо от выбранной в UI недели. */
    private val _currentWeekSchedule = MutableStateFlow<WeekSchedule?>(null)
    val currentWeekSchedule: StateFlow<WeekSchedule?> = _currentWeekSchedule.asStateFlow()

    /** Тихо досчитанные уровни пар (поток/группа) по неделям. */
    val flowWeeks: StateFlow<Map<String, FlowWeekState>> = flowRepository.weekStates

    val lastSyncTime: StateFlow<Long> = repository.lastSyncTime

    private val _weekOffset = MutableStateFlow(0)
    val weekOffset: StateFlow<Int> = _weekOffset.asStateFlow()

    private val _selectedDayIndex = MutableStateFlow(getInitialDayIndex())
    val selectedDayIndex: StateFlow<Int> = _selectedDayIndex.asStateFlow()

    val authSession: StateFlow<AuthSession> = repository.authSession
        .stateIn(viewModelScope, SharingStarted.Eagerly, AuthSession())

    private val _isLoginSheetVisible = MutableStateFlow(false)
    val isLoginSheetVisible: StateFlow<Boolean> = _isLoginSheetVisible.asStateFlow()

    private val _isLoggingIn = MutableStateFlow(false)
    val isLoggingIn: StateFlow<Boolean> = _isLoggingIn.asStateFlow()

    private val _loginError = MutableStateFlow<String?>(null)
    val loginError: StateFlow<String?> = _loginError.asStateFlow()

    private var scheduleJob: kotlinx.coroutines.Job? = null
    private var wasLoggedIn: Boolean = repository.authSession.value.isLoggedIn
    private var showingImportedSchedule: Boolean = false

    init {
        if (repository.authSession.value.isLoggedIn) {
            loadSchedule(0, forceNetwork = false)
        } else {
            _uiState.value = ScheduleUiState.NotLoggedIn
        }

        // React to auth state changes
        viewModelScope.launch {
            authSession.collect { session ->
                val isLoggedIn = session.isLoggedIn
                if (isLoggedIn && !wasLoggedIn) {
                    wasLoggedIn = true
                    loadSchedule(0, forceNetwork = true)
                } else if (!isLoggedIn && wasLoggedIn) {
                    wasLoggedIn = false
                    scheduleJob?.cancel()
                    _uiState.value = ScheduleUiState.NotLoggedIn
                }
            }
        }
    }

    private fun getInitialDayIndex(): Int {
        val dayOfWeek = LocalDate.now().dayOfWeek.value // 1 (Mon) - 7 (Sun)
        return if (dayOfWeek in 1..6) dayOfWeek - 1 else 0
    }

    fun loadSchedule(offset: Int, forceNetwork: Boolean = false) {
        if (!authSession.value.isLoggedIn) {
            _uiState.value = ScheduleUiState.NotLoggedIn
            return
        }
        scheduleJob?.cancel()
        _weekOffset.value = offset
        scheduleJob = viewModelScope.launch {
            val currentSchedule = (_uiState.value as? ScheduleUiState.Success)?.schedule
            if (forceNetwork && currentSchedule != null) {
                _uiState.value = ScheduleUiState.Success(currentSchedule, isRefreshing = true)
            } else if (!forceNetwork) {
                _uiState.value = ScheduleUiState.Loading
            }

            val result = repository.getSchedule(offset, forceNetwork)
            result.onSuccess { schedule ->
                showingImportedSchedule = false
                if (offset == 0) {
                    _currentWeekSchedule.value = schedule
                    val todayIndex = schedule.days.indexOfFirst { it.isToday }
                    if (todayIndex >= 0) {
                        _selectedDayIndex.value = todayIndex
                    }
                }
                _uiState.value = ScheduleUiState.Success(schedule, isRefreshing = false)
                changesRepository.onScheduleFetched(schedule)
                // Группа из расписания используется при записи истории баллов БРС.
                historyRepository.rememberGroup(schedule.group)
                // Основное расписание уже показано; соседние группы досверяем тихо в фоне.
                flowRepository.requestWeek(
                    ownGroup = schedule.group,
                    weekStart = schedule.startDate,
                    weekEnd = schedule.endDate,
                    forceRefresh = forceNetwork
                )
            }.onFailure { error ->
                // Если собственного расписания нет (или показан импортированный снимок),
                // а портал недоступен — остаёмся на импортированном расписании.
                val fallback = if (currentSchedule == null || showingImportedSchedule) {
                    withContext(Dispatchers.IO) { loadImportedWeekForDisplay() }
                } else null
                if (fallback != null) {
                    applyImportedWeek(fallback)
                    return@launch
                }
                val cachedSchedule = currentSchedule
                _uiState.value = ScheduleUiState.Error(
                    message = error.localizedMessage ?: "Не удалось загрузить расписание",
                    cachedSchedule = cachedSchedule
                )
                cachedSchedule?.let { cached ->
                    flowRepository.requestWeek(cached.group, cached.startDate, cached.endDate)
                }
            }
        }
    }

    /**
     * Вызывается после импорта расписания через «Обмен по QR»: либо применить кэш
     * (useSnapshot = false), либо показать сохранённый гостевой снимок (true).
     */
    fun onScheduleImported(useSnapshot: Boolean) {
        if (!useSnapshot) {
            loadSchedule(0, forceNetwork = false)
            return
        }
        scheduleJob?.cancel()
        _weekOffset.value = 0
        scheduleJob = viewModelScope.launch {
            val week = withContext(Dispatchers.IO) { loadImportedWeekForDisplay() }
            if (week != null) {
                applyImportedWeek(week)
            } else {
                viewModelScope.launch { loadSchedule(0, forceNetwork = false) }
            }
        }
    }

    private fun loadImportedWeekForDisplay(): WeekSchedule? {
        val snapshot = importedStore.list().firstOrNull() ?: return null
        val (startDate, endDate) = repository.getWeekDates(0)
        val zone = runCatching { ZoneId.of("Europe/Moscow") }.getOrDefault(ZoneId.systemDefault())
        val todayDayMonth = LocalDate.now(zone)
            .format(DateTimeFormatter.ofPattern("dd.MM", Locale.getDefault()))
        return ImportedScheduleSelector.toDisplayWeek(
            payload = snapshot.payload,
            currentStartDate = startDate,
            currentEndDate = endDate,
            todayDayMonth = todayDayMonth
        )
    }

    private fun applyImportedWeek(week: WeekSchedule) {
        showingImportedSchedule = true
        _weekOffset.value = 0
        _currentWeekSchedule.value = week
        val todayIndex = week.days.indexOfFirst { it.isToday }
        if (todayIndex >= 0) {
            _selectedDayIndex.value = todayIndex
        }
        _uiState.value = ScheduleUiState.Success(week, isRefreshing = false)
        historyRepository.rememberGroup(week.group)
    }

    /**
     * Гарантирует наличие расписания текущей недели (offset 0) для БРС.
     * При !forceNetwork сначала читает кэш на IO; если кэша нет или запрошено
     * обновление (forceNetwork), фоново догружает неделю 0. Не меняет выбранную
     * пользователем неделю (_weekOffset) и состояние экрана расписания.
     */
    fun ensureCurrentWeekLoaded(forceNetwork: Boolean = false) {
        viewModelScope.launch {
            val cached = if (!forceNetwork) {
                withContext(Dispatchers.IO) {
                    repository.getCachedSchedule(0)
                }
            } else {
                null
            }
            if (cached != null) {
                _currentWeekSchedule.value = cached
                return@launch
            }
            val result = repository.getSchedule(0, forceNetwork = forceNetwork)
            result.onSuccess { schedule ->
                _currentWeekSchedule.value = schedule
                changesRepository.onScheduleFetched(schedule)
            }
        }
    }

    fun nextWeek() {
        val next = _weekOffset.value + 1
        loadSchedule(next)
    }

    fun prevWeek() {
        val prev = _weekOffset.value - 1
        loadSchedule(prev)
    }

    fun currentWeek() {
        _selectedDayIndex.value = getInitialDayIndex()
        loadSchedule(0)
    }

    fun refresh() {
        loadSchedule(_weekOffset.value, forceNetwork = true)
    }

    fun selectDay(index: Int) {
        _selectedDayIndex.value = index
    }

    fun showLoginSheet() {
        _loginError.value = null
        _isLoginSheetVisible.value = true
    }

    fun hideLoginSheet() {
        _isLoginSheetVisible.value = false
        _loginError.value = null
    }

    fun performLogin(username: String, pass: String) {
        if (username.isBlank() || pass.isBlank()) {
            _loginError.value = "Заполните логин и пароль"
            return
        }

        viewModelScope.launch {
            _isLoggingIn.value = true
            _loginError.value = null
            val result = repository.login(username.trim(), pass)
            _isLoggingIn.value = false

            result.onSuccess {
                hideLoginSheet()
                // Auth state change collector above will auto-trigger refresh
            }.onFailure { error ->
                _loginError.value = error.localizedMessage ?: "Ошибка авторизации"
            }
        }
    }

    fun logout() {
        repository.logout()
        changesRepository.reset()
        _currentWeekSchedule.value = null
        hideLoginSheet()
    }
}
