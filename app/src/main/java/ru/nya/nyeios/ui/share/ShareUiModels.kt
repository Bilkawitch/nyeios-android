package ru.nya.nyeios.ui.share

import ru.nya.nyeios.data.history.ScoreHistoryCodec
import ru.nya.nyeios.data.share.ImportedSchedule
import ru.nya.nyeios.data.share.ScheduleShareCodec
import ru.nya.nyeios.data.share.ShareDraft

enum class ShareStage {
    CONSENT,
    HOME,
    SEND_SETUP,
    SEND_QR,
    RECEIVE_SCAN,
    RECEIVE_PREVIEW,
    RECEIVE_DONE
}

enum class ShareSendStatus {
    IDLE,
    WAITING,
    CLAIMED,
    EXPIRED
}

enum class ShareError {
    NETWORK,
    RATE_LIMITED,
    OVERLOADED,
    SERVER,
    CONFLICT,
    TOO_LARGE,
    EMPTY_SELECTION,
    INVALID_CODE,
    NOT_FOUND,
    INTERRUPTED,
    CORRUPTED,
    UNSUPPORTED,
    GROUP_MISMATCH,
    UNKNOWN
}

data class ShareWeekSummary(
    val weekTitle: String,
    val startDate: String,
    val endDate: String,
    val lessonCount: Int
)

data class ShareSendInfo(
    val scheduleGroup: String = "",
    val scheduleWeeks: List<ShareWeekSummary> = emptyList(),
    val historyPoints: Int = 0,
    val historySubjects: Int = 0,
    val historyGroup: String = ""
)

data class ShareClaimPreview(
    val schedule: ScheduleShareCodec.ExportPayload?,
    val scoreHistory: ScoreHistoryCodec.ExportPayload?,
    val lessonCount: Int,
    val subjectCount: Int
)

data class ShareImportOutcome(
    val historyAdded: Int = 0,
    val historyDuplicates: Int = 0,
    val historyInvalid: Int = 0,
    val scheduleApplied: Int = 0,
    val scheduleSavedAsSnapshot: Boolean = false
)

data class ShareUiState(
    val consentAccepted: Boolean = false,
    val stage: ShareStage = ShareStage.CONSENT,
    val sendInfo: ShareSendInfo? = null,
    val selectSchedule: Boolean = true,
    val selectHistory: Boolean = true,
    val isLoading: Boolean = false,
    val isSubmitting: Boolean = false,
    val error: ShareError? = null,
    val retryAfterSeconds: Long? = null,
    val draft: ShareDraft? = null,
    val sendStatus: ShareSendStatus = ShareSendStatus.IDLE,
    val qrExpiresAtMs: Long = 0L,
    val manualCode: String = "",
    val claimedPreview: ShareClaimPreview? = null,
    val importScheduleSelected: Boolean = true,
    val importHistorySelected: Boolean = true,
    val importOutcome: ShareImportOutcome? = null,
    val scanAttempt: Int = 0,
    val importedSchedules: List<ImportedSchedule> = emptyList()
)
