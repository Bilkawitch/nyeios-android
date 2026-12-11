package ru.nya.nyeios.ui.curriculum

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
import ru.nya.nyeios.BuildConfig
import ru.nya.nyeios.data.changes.ChangesRepository
import ru.nya.nyeios.data.history.ScoreHistoryRepository
import ru.nya.nyeios.data.model.CurriculumTerm
import ru.nya.nyeios.data.model.CurriculumUiState
import ru.nya.nyeios.data.repository.EiosRepository
import ru.nya.nyeios.ui.history.DebugHistoryFlags

class CurriculumViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = EiosRepository.getInstance(application.applicationContext)
    private val changesRepository = ChangesRepository.getInstance(application.applicationContext)
    private val historyRepository = ScoreHistoryRepository.getInstance(application.applicationContext)

    private val _uiState = MutableStateFlow<CurriculumUiState>(CurriculumUiState.Loading)
    val uiState: StateFlow<CurriculumUiState> = _uiState.asStateFlow()

    private val _selectedTermNum = MutableStateFlow<Int?>(null)
    val selectedTermNum: StateFlow<Int?> = _selectedTermNum.asStateFlow()

    private val _weeklyGains = MutableStateFlow<Map<Triple<Int, String, String>, Double>>(emptyMap())

    /** Средняя прибавка баллов в неделю по предметам (ключ: семестр, предмет, тип контроля). */
    val weeklyGains: StateFlow<Map<Triple<Int, String, String>, Double>> = _weeklyGains.asStateFlow()

    private fun refreshWeeklyGains() {
        viewModelScope.launch(Dispatchers.IO) {
            _weeklyGains.value = historyRepository.weeklyGains()
        }
    }

    private var curriculumJob: kotlinx.coroutines.Job? = null
    private var wasLoggedIn: Boolean = repository.authSession.value.isLoggedIn

    private val authSession = repository.authSession
        .stateIn(viewModelScope, SharingStarted.Eagerly, repository.authSession.value)

    init {
        if (BuildConfig.DEBUG && DebugHistoryFlags.fakeCurriculum) {
            // Debug-хук для эмулятора: показать БРС с синтетическими данными без авторизации.
            _selectedTermNum.value = 7
            _uiState.value = CurriculumUiState.Success(
                terms = DebugHistoryFlags.fakeTerms(),
                selectedTermNum = 7,
                isRefreshing = false
            )
        } else {
            loadCachedOnly()
        }

        // Импорт истории из шита двигает revision — прибавки пересчитываются тем же путём.
        viewModelScope.launch {
            historyRepository.revision.collect { refreshWeeklyGains() }
        }

        // React to auth state changes
        viewModelScope.launch {
            authSession.collect { session ->
                val isLoggedIn = session.isLoggedIn
                if (!isLoggedIn && wasLoggedIn) {
                    wasLoggedIn = false
                    curriculumJob?.cancel()
                    _uiState.value = CurriculumUiState.NotLoggedIn
                } else if (isLoggedIn && !wasLoggedIn) {
                    wasLoggedIn = true
                    // User just logged in — load from cache first, then let them refresh
                    loadCachedOnly()
                }
            }
        }
    }

    private fun loadCachedOnly() {
        if (!repository.authSession.value.isLoggedIn) {
            _uiState.value = CurriculumUiState.NotLoggedIn
            return
        }
        // Чтение и парсинг кэша — на IO: конструктор VM создаётся на main при первой композиции.
        viewModelScope.launch(Dispatchers.IO) {
            val cached = repository.getCachedCurriculum() ?: return@launch
            val chosenTermNum = cached.firstOrNull { it.isCurrent }?.termNum
                ?: cached.firstOrNull()?.termNum
                ?: 0
            _selectedTermNum.value = chosenTermNum
            _uiState.value = CurriculumUiState.Success(
                terms = cached,
                selectedTermNum = chosenTermNum,
                isRefreshing = false
            )
            // История пишется в SQLite в фоне: показ кэша не должен ждать диск.
            historyRepository.onCurriculumFetched(cached)
            _weeklyGains.value = historyRepository.weeklyGains()
        }
        // If no cache and logged in, stay in Loading — user will refresh
    }

    fun loadCurriculum(forceNetwork: Boolean = false) {
        if (!repository.isUserLoggedIn()) {
            _uiState.value = CurriculumUiState.NotLoggedIn
            return
        }
        curriculumJob?.cancel()
        curriculumJob = viewModelScope.launch {
            val currentTerms = (_uiState.value as? CurriculumUiState.Success)?.terms
            if (forceNetwork && currentTerms != null) {
                _uiState.value = CurriculumUiState.Success(
                    terms = currentTerms,
                    selectedTermNum = _selectedTermNum.value ?: currentTerms.firstOrNull()?.termNum ?: 0,
                    isRefreshing = true
                )
            } else if (!forceNetwork) {
                _uiState.value = CurriculumUiState.Loading
            }

            val result = repository.getCurriculum(forceNetwork)
            result.onSuccess { terms ->
                changesRepository.onCurriculumFetched(terms)

                val chosenTermNum = _selectedTermNum.value
                    ?: terms.firstOrNull { it.isCurrent }?.termNum
                    ?: terms.firstOrNull()?.termNum
                    ?: 0

                _selectedTermNum.value = chosenTermNum
                _uiState.value = CurriculumUiState.Success(
                    terms = terms,
                    selectedTermNum = chosenTermNum,
                    isRefreshing = false
                )
                // Снимок истории — только после обновления StateFlow и вне главного потока.
                viewModelScope.launch(Dispatchers.IO) {
                    historyRepository.onCurriculumFetched(terms)
                    _weeklyGains.value = historyRepository.weeklyGains()
                }
            }.onFailure { error ->
                _uiState.value = CurriculumUiState.Error(
                    message = error.localizedMessage ?: "Не удалось загрузить успеваемость",
                    cachedTerms = currentTerms
                )
            }
        }
    }

    fun selectTerm(termNum: Int) {
        _selectedTermNum.value = termNum
        val currentState = _uiState.value
        if (currentState is CurriculumUiState.Success) {
            _uiState.value = currentState.copy(selectedTermNum = termNum)
        }
    }

    fun refresh() {
        loadCurriculum(forceNetwork = true)
    }
}
