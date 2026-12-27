package ru.nya.nyeios.ui.share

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
import kotlinx.coroutines.withContext
import ru.nya.nyeios.BuildConfig
import ru.nya.nyeios.data.history.ScoreHistoryCodec
import ru.nya.nyeios.data.history.ScoreHistoryRepository
import ru.nya.nyeios.data.model.WeekSchedule
import ru.nya.nyeios.data.repository.EiosRepository
import ru.nya.nyeios.data.share.ImportedScheduleStore
import ru.nya.nyeios.data.share.OkHttpShareTransport
import ru.nya.nyeios.data.share.ScheduleShareCodec
import ru.nya.nyeios.data.share.ShareApiFailure
import ru.nya.nyeios.data.share.ShareApiResult
import ru.nya.nyeios.data.share.ShareClaimError
import ru.nya.nyeios.data.share.ShareClaimResult
import ru.nya.nyeios.data.share.ShareConsentStore
import ru.nya.nyeios.data.share.ShareCrypto
import ru.nya.nyeios.data.share.ShareDraft
import ru.nya.nyeios.data.share.ShareGroupPolicy
import ru.nya.nyeios.data.share.SharePackage
import ru.nya.nyeios.data.share.SharePayload
import ru.nya.nyeios.data.share.ShareProtocol
import ru.nya.nyeios.data.share.ShareRepository

/**
 * Состояние сценария «Обмен по QR» (отправитель/получатель).
 * Крипто/кодеки/транспорт вынесены в data/share и покрыты JVM-тестами; здесь —
 * оркестрация IO, опрос HEAD и импорт в существующие репозитории.
 */
class ShareViewModel(application: Application) : AndroidViewModel(application) {

    private val eiosRepository = EiosRepository.getInstance(application)
    private val historyRepository = ScoreHistoryRepository.getInstance(application)
    private val consentStore = ShareConsentStore.getInstance(application)
    private val importedStore = ImportedScheduleStore.getInstance(application)
    private val shareRepository = ShareRepository(OkHttpShareTransport(BuildConfig.SHARE_BASE_URL))

    private val _uiState = MutableStateFlow(
        ShareUiState(
            consentAccepted = consentStore.isAccepted(),
            stage = if (consentStore.isAccepted()) ShareStage.HOME else ShareStage.CONSENT
        )
    )
    val uiState: StateFlow<ShareUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null
    private var publishJob: Job? = null
    private var claimJob: Job? = null
    private var importJob: Job? = null
    private var availableWeeks: List<WeekSchedule> = emptyList()
    private var claimedPayload: SharePayload? = null

    /** Вызывается при входе на экран маршрута: сбрасывает временное состояние сессии. */
    fun onScreenOpened() {
        cancelActiveJobs()
        claimedPayload = null
        availableWeeks = emptyList()
        val accepted = consentStore.isAccepted()
        _uiState.update {
            it.copy(
                consentAccepted = accepted,
                stage = if (accepted) ShareStage.HOME else ShareStage.CONSENT,
                sendInfo = null,
                selectSchedule = true,
                selectHistory = true,
                isLoading = false,
                isSubmitting = false,
                error = null,
                draft = null,
                sendStatus = ShareSendStatus.IDLE,
                qrExpiresAtMs = 0L,
                manualCode = "",
                claimedPreview = null,
                importScheduleSelected = true,
                importHistorySelected = true,
                importOutcome = null
            )
        }
        refreshImportedSchedules()
    }

    /** Экран закрыт (ушли из настроек): прекращаем поллинг и отзываем активный blob. */
    fun onScreenClosed() {
        cancelActiveJobs()
        val state = _uiState.value
        val activeId = state.draft?.id?.takeIf { state.sendStatus == ShareSendStatus.WAITING }
        if (activeId != null) {
            viewModelScope.launch { shareRepository.cancel(activeId) }
        }
        _uiState.update {
            it.copy(draft = null, sendStatus = ShareSendStatus.IDLE, isSubmitting = false)
        }
    }

    fun acceptConsent() {
        consentStore.setAccepted(true)
        _uiState.update { it.copy(consentAccepted = true, stage = ShareStage.HOME, error = null) }
        refreshImportedSchedules()
    }

    fun goHome() {
        cancelActiveJobs()
        claimedPayload = null
        _uiState.update {
            it.copy(
                stage = ShareStage.HOME,
                error = null,
                isSubmitting = false,
                draft = null,
                sendStatus = ShareSendStatus.IDLE,
                qrExpiresAtMs = 0L,
                manualCode = "",
                claimedPreview = null,
                importOutcome = null
            )
        }
        refreshImportedSchedules()
    }

    // ---------- Отправитель ----------

    fun openSendSetup() {
        publishJob?.cancel()
        publishJob = null
        _uiState.update {
            it.copy(
                stage = ShareStage.SEND_SETUP,
                error = null,
                isLoading = true,
                sendInfo = null,
                draft = null,
                sendStatus = ShareSendStatus.IDLE
            )
        }
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) {
                val weeks = listOfNotNull(
                    eiosRepository.getCachedSchedule(0),
                    eiosRepository.getCachedSchedule(1)
                ).distinctBy { it.startDate to it.endDate }
                availableWeeks = weeks
                val group = weeks.firstNotNullOfOrNull { it.group?.takeIf { g -> g.isNotBlank() } }.orEmpty()
                val summaries = weeks.map { week ->
                    ShareWeekSummary(
                        weekTitle = week.weekTitle,
                        startDate = week.startDate,
                        endDate = week.endDate,
                        lessonCount = week.days.sumOf { it.lessons.size }
                    )
                }
                val stats = historyRepository.stats()
                val historyGroup = historyRepository.exportPayload().group
                ShareSendInfo(
                    scheduleGroup = group,
                    scheduleWeeks = summaries,
                    historyPoints = stats.totalPoints,
                    historySubjects = stats.subjectsCount,
                    historyGroup = historyGroup
                )
            }
            _uiState.update { state ->
                val canSchedule = info.scheduleWeeks.isNotEmpty()
                val canHistory = info.historyPoints > 0
                state.copy(
                    isLoading = false,
                    sendInfo = info,
                    selectSchedule = canSchedule,
                    selectHistory = canHistory
                )
            }
        }
    }

    fun toggleSelectSchedule() {
        val state = _uiState.value
        if ((state.sendInfo?.scheduleWeeks?.isNotEmpty() == true)) {
            _uiState.update { it.copy(selectSchedule = !it.selectSchedule, error = null) }
        }
    }

    fun toggleSelectHistory() {
        val state = _uiState.value
        if ((state.sendInfo?.historyPoints ?: 0) > 0) {
            _uiState.update { it.copy(selectHistory = !it.selectHistory, error = null) }
        }
    }

    fun createShare() {
        val state = _uiState.value
        if (state.isSubmitting) return
        val wantSchedule = state.selectSchedule && (state.sendInfo?.scheduleWeeks?.isNotEmpty() == true)
        val wantHistory = state.selectHistory && (state.sendInfo?.historyPoints ?: 0) > 0
        if (!wantSchedule && !wantHistory) {
            _uiState.update { it.copy(error = ShareError.EMPTY_SELECTION, retryAfterSeconds = null) }
            return
        }
        pollingJob?.cancel()
        publishJob?.cancel()
        _uiState.update { it.copy(isSubmitting = true, error = null, retryAfterSeconds = null) }
        publishJob = viewModelScope.launch {
            val now = System.currentTimeMillis()
            val outcome = withContext(Dispatchers.IO) {
                try {
                    val schedulePayload = if (wantSchedule && availableWeeks.isNotEmpty()) {
                        val group = availableWeeks.firstNotNullOfOrNull {
                            it.group?.takeIf { g -> g.isNotBlank() }
                        }.orEmpty()
                        ScheduleShareCodec.ExportPayload(
                            schema = ScheduleShareCodec.SCHEMA_VERSION,
                            app = ScheduleShareCodec.APP_NAME,
                            exportedAtMs = now,
                            group = group,
                            weeks = availableWeeks.map { ScheduleShareCodec.fromWeek(it, group) }
                        )
                    } else null
                    val historyPayload = if (wantHistory && historyRepository.stats().totalPoints > 0) {
                        historyRepository.exportPayload(now)
                    } else null
                    if (schedulePayload == null && historyPayload == null) {
                        return@withContext PublishOutcome.Failed(ShareError.EMPTY_SELECTION)
                    }
                    val draft = SharePackage.createDraft(
                        SharePayload(
                            exportedAtMs = now,
                            schedule = schedulePayload,
                            scoreHistory = historyPayload
                        )
                    )
                    when (val published = shareRepository.publish(draft)) {
                        is ShareApiResult.Success -> PublishOutcome.Published(draft)
                        is ShareApiResult.Failure -> PublishOutcome.Failed(
                            mapApiFailure(published.kind),
                            published.retryAfterSeconds
                        )
                    }
                } catch (e: ShareCrypto.FormatException) {
                    val error = if (e.message.orEmpty().contains("too large")) {
                        ShareError.TOO_LARGE
                    } else {
                        ShareError.UNKNOWN
                    }
                    PublishOutcome.Failed(error)
                } catch (_: Exception) {
                    PublishOutcome.Failed(ShareError.UNKNOWN)
                }
            }
            when (outcome) {
                is PublishOutcome.Published -> {
                    val expiresAt = now + ShareProtocol.TTL_SECONDS * 1000L
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            error = null,
                            retryAfterSeconds = null,
                            stage = ShareStage.SEND_QR,
                            draft = outcome.draft,
                            sendStatus = ShareSendStatus.WAITING,
                            qrExpiresAtMs = expiresAt
                        )
                    }
                    startPolling(outcome.draft, expiresAt)
                }
                is PublishOutcome.Failed -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            error = outcome.error,
                            retryAfterSeconds = outcome.retryAfterSeconds
                        )
                    }
                }
            }
        }
    }

    private fun startPolling(draft: ShareDraft, expiresAtMs: Long) {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive) {
                delay(2_000L)
                val now = System.currentTimeMillis()
                if (now >= expiresAtMs) {
                    _uiState.update { it.copy(sendStatus = ShareSendStatus.EXPIRED) }
                    break
                }
                when (val result = shareRepository.checkExists(draft.id)) {
                    is ShareApiResult.Success -> {
                        if (!result.value) {
                            val remaining = expiresAtMs - now
                            _uiState.update {
                                it.copy(
                                    sendStatus = if (remaining > 4_000L) {
                                        ShareSendStatus.CLAIMED
                                    } else {
                                        ShareSendStatus.EXPIRED
                                    }
                                )
                            }
                            break
                        }
                    }
                    is ShareApiResult.Failure -> Unit // временная ошибка сети — продолжаем до TTL
                }
            }
        }
    }

    fun cancelShare() {
        pollingJob?.cancel()
        pollingJob = null
        publishJob?.cancel()
        publishJob = null
        val id = _uiState.value.draft?.id
        _uiState.update {
            it.copy(
                stage = ShareStage.SEND_SETUP,
                error = null,
                draft = null,
                sendStatus = ShareSendStatus.IDLE,
                qrExpiresAtMs = 0L
            )
        }
        if (id != null) {
            viewModelScope.launch { shareRepository.cancel(id) }
        }
    }

    // ---------- Получатель ----------

    fun openReceiver() {
        claimJob?.cancel()
        claimJob = null
        importJob?.cancel()
        importJob = null
        _uiState.update {
            it.copy(
                stage = ShareStage.RECEIVE_SCAN,
                error = null,
                isSubmitting = false,
                manualCode = "",
                claimedPreview = null,
                importOutcome = null,
                scanAttempt = it.scanAttempt + 1
            )
        }
    }

    fun onManualCodeChange(value: String) {
        _uiState.update { it.copy(manualCode = value) }
    }

    fun claimCode(raw: String) {
        val state = _uiState.value
        if (state.isSubmitting || state.stage != ShareStage.RECEIVE_SCAN) return
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(error = ShareError.INVALID_CODE, retryAfterSeconds = null) }
            return
        }
        _uiState.update { it.copy(isSubmitting = true, error = null, retryAfterSeconds = null) }
        claimJob?.cancel()
        claimJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                shareRepository.claim(trimmed, ownGroup = resolveOwnGroup())
            }
            when (result) {
                is ShareClaimResult.Success -> {
                    claimedPayload = result.payload
                    val preview = ShareClaimPreview(
                        schedule = result.payload.schedule,
                        scoreHistory = result.payload.scoreHistory,
                        lessonCount = result.payload.schedule?.weeks?.sumOf { week ->
                            week.days.sumOf { it.lessons.size }
                        } ?: 0,
                        subjectCount = result.payload.scoreHistory?.points
                            ?.map { it.subject to it.controlType }
                            ?.distinct()?.size ?: 0
                    )
                    availableWeeks = emptyList()
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            error = null,
                            retryAfterSeconds = null,
                            stage = ShareStage.RECEIVE_PREVIEW,
                            claimedPreview = preview,
                            importScheduleSelected = preview.schedule != null,
                            importHistorySelected = preview.scoreHistory != null
                        )
                    }
                }
                is ShareClaimResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            error = mapClaimError(result.error),
                            retryAfterSeconds = result.retryAfterSeconds
                        )
                    }
                }
            }
        }
    }

    fun retryScan() {
        _uiState.update {
            it.copy(
                error = null,
                retryAfterSeconds = null,
                isSubmitting = false,
                manualCode = "",
                scanAttempt = it.scanAttempt + 1
            )
        }
    }

    fun toggleImportSchedule() {
        val preview = _uiState.value.claimedPreview ?: return
        if (preview.schedule != null) {
            _uiState.update { it.copy(importScheduleSelected = !it.importScheduleSelected, error = null, retryAfterSeconds = null) }
        }
    }

    fun toggleImportHistory() {
        val preview = _uiState.value.claimedPreview ?: return
        if (preview.scoreHistory != null) {
            _uiState.update { it.copy(importHistorySelected = !it.importHistorySelected, error = null, retryAfterSeconds = null) }
        }
    }

    fun confirmImport() {
        val state = _uiState.value
        val payload = claimedPayload ?: return
        if (state.isSubmitting) return
        val schedulePayload = payload.schedule?.takeIf { state.importScheduleSelected }
        val historyPayload = payload.scoreHistory?.takeIf { state.importHistorySelected }
        if (schedulePayload == null && historyPayload == null) {
            _uiState.update { it.copy(error = ShareError.EMPTY_SELECTION, retryAfterSeconds = null) }
            return
        }
        _uiState.update { it.copy(isSubmitting = true, error = null, retryAfterSeconds = null) }
        importJob?.cancel()
        importJob = viewModelScope.launch {
            val imported = withContext(Dispatchers.IO) {
                // Защита в глубину: даже если превью уже открыто, при несовпадении группы не импортируем.
                if (ShareGroupPolicy.isMismatch(payload, resolveOwnGroup())) {
                    return@withContext null
                }
                var added = 0
                var duplicates = 0
                var invalid = 0
                if (historyPayload != null) {
                    val importResult = runCatching {
                        historyRepository.importJson(ScoreHistoryCodec.encode(historyPayload))
                    }.getOrNull()
                    if (importResult != null) {
                        added = importResult.added
                        duplicates = importResult.duplicates
                        invalid = importResult.invalid
                    }
                }
                var applied = 0
                var savedSnapshot = false
                if (schedulePayload != null) {
                    val converted = schedulePayload.weeks.map {
                        ScheduleShareCodec.toWeekSchedule(it, schedulePayload.group, 0)
                    }
                    val cachedGroup = eiosRepository.getCachedSchedule(0)?.group?.takeIf { it.isNotBlank() }
                        ?: eiosRepository.getCachedSchedule(1)?.group?.takeIf { it.isNotBlank() }
                    // Группа уже проверена ShareGroupPolicy при claim; если у получателя кэша ещё
                    // нет (чистое устройство, портал недоступен), применяем расписание по датам.
                    val groupAllowsApply = cachedGroup.isNullOrBlank() ||
                        cachedGroup.equals(schedulePayload.group, ignoreCase = true)
                    if (groupAllowsApply && converted.isNotEmpty()) {
                        val trustedDates = listOf(
                            eiosRepository.getWeekDates(0),
                            eiosRepository.getWeekDates(1)
                        )
                        val toApply = converted.filter { week ->
                            trustedDates.any { it.first == week.startDate && it.second == week.endDate }
                        }
                        applied = toApply.count { eiosRepository.saveSharedScheduleWeek(it) }
                    }
                    if (schedulePayload.weeks.isNotEmpty() && applied < schedulePayload.weeks.size) {
                        savedSnapshot = importedStore.save(schedulePayload)
                    }
                }
                ShareImportOutcome(
                    historyAdded = added,
                    historyDuplicates = duplicates,
                    historyInvalid = invalid,
                    scheduleApplied = applied,
                    scheduleSavedAsSnapshot = savedSnapshot
                ) to importedStore.list()
            }
            if (imported == null) {
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        error = ShareError.GROUP_MISMATCH,
                        retryAfterSeconds = null
                    )
                }
            } else {
                val (outcome, importedList) = imported
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        error = null,
                        stage = ShareStage.RECEIVE_DONE,
                        importOutcome = outcome,
                        importedSchedules = importedList
                    )
                }
            }
        }
    }

    // ---------- Гостевые снимки ----------

    fun refreshImportedSchedules() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { importedStore.list() }
            _uiState.update { it.copy(importedSchedules = list) }
        }
    }

    fun deleteImportedSchedule(fileName: String) {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                importedStore.delete(fileName)
                importedStore.list()
            }
            _uiState.update { it.copy(importedSchedules = list) }
        }
    }

    /**
     * Группа, в которой уже зарегистрировано устройство-получатель:
     * кэш расписания (текущая/следующая неделя), затем история баллов.
     */
    private fun resolveOwnGroup(): String {
        val cached = runCatching {
            eiosRepository.getCachedSchedule(0)?.group?.trim()?.takeIf { it.isNotEmpty() }
                ?: eiosRepository.getCachedSchedule(1)?.group?.trim()?.takeIf { it.isNotEmpty() }
        }.getOrNull()
        if (!cached.isNullOrEmpty()) return cached
        return runCatching {
            historyRepository.exportPayload().group.trim().takeIf { it.isNotEmpty() }
        }.getOrNull().orEmpty()
    }

    private fun cancelActiveJobs() {
        pollingJob?.cancel()
        pollingJob = null
        publishJob?.cancel()
        publishJob = null
        claimJob?.cancel()
        claimJob = null
        importJob?.cancel()
        importJob = null
    }

    private fun mapApiFailure(kind: ShareApiFailure): ShareError = when (kind) {
        ShareApiFailure.CONFLICT -> ShareError.CONFLICT
        ShareApiFailure.RATE_LIMITED -> ShareError.RATE_LIMITED
        ShareApiFailure.TOO_LARGE -> ShareError.TOO_LARGE
        ShareApiFailure.NETWORK -> ShareError.NETWORK
        ShareApiFailure.SERVER_UNAVAILABLE -> ShareError.OVERLOADED
        ShareApiFailure.INVALID_ID,
        ShareApiFailure.BAD_REQUEST,
        ShareApiFailure.NOT_FOUND,
        ShareApiFailure.UNSUPPORTED_TYPE,
        ShareApiFailure.UNEXPECTED -> ShareError.SERVER
    }

    private fun mapClaimError(error: ShareClaimError): ShareError = when (error) {
        ShareClaimError.INVALID_CODE -> ShareError.INVALID_CODE
        ShareClaimError.NOT_FOUND -> ShareError.NOT_FOUND
        ShareClaimError.INTERRUPTED -> ShareError.INTERRUPTED
        ShareClaimError.NETWORK -> ShareError.NETWORK
        ShareClaimError.RATE_LIMITED -> ShareError.RATE_LIMITED
        ShareClaimError.OVERLOADED -> ShareError.OVERLOADED
        ShareClaimError.SERVER_ERROR -> ShareError.SERVER
        ShareClaimError.CORRUPTED -> ShareError.CORRUPTED
        ShareClaimError.TOO_LARGE -> ShareError.TOO_LARGE
        ShareClaimError.UNSUPPORTED -> ShareError.UNSUPPORTED
        ShareClaimError.GROUP_MISMATCH -> ShareError.GROUP_MISMATCH
    }

    private sealed interface PublishOutcome {
        data class Published(val draft: ShareDraft) : PublishOutcome
        data class Failed(
            val error: ShareError,
            val retryAfterSeconds: Long? = null
        ) : PublishOutcome
    }
}
