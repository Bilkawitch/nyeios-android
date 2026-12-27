package ru.nya.nyeios.ui.share

import android.Manifest
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.zxing.common.BitMatrix
import ru.nya.nyeios.R
import ru.nya.nyeios.data.share.ImportedSchedule
import ru.nya.nyeios.data.share.QrCodec
import kotlinx.coroutines.delay
import ru.nya.nyeios.ui.theme.NierDark
import ru.nya.nyeios.ui.theme.NierPanel
import ru.nya.nyeios.ui.theme.RajdhaniFamily
import ru.nya.nyeios.ui.theme.nycCard

/**
 * Экран «Обмен по QR» внутри маршрута настроек (обе темы: YoRHa 0dp / NyC 15dp).
 * Header и системный Back маршрута остаются в SettingsScreen/NycSettingsScreen; здесь —
 * внутренние стадии сценария и собственный BackHandler для возврата между ними.
 */
@Composable
fun ShareQrScreen(
    modern: Boolean,
    onBackToMenu: () -> Unit,
    onScheduleImported: (useSnapshot: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val vm: ShareViewModel = viewModel()
    val state by vm.uiState.collectAsState()
    val context = LocalContext.current
    val t = shareTokens(modern)
    var viewingSchedule by remember { mutableStateOf<ImportedSchedule?>(null) }

    LaunchedEffect(Unit) { vm.onScreenOpened() }
    DisposableEffect(Unit) {
        onDispose { vm.onScreenClosed() }
    }
    LaunchedEffect(state.importOutcome) {
        val outcome = state.importOutcome ?: return@LaunchedEffect
        when {
            outcome.scheduleSavedAsSnapshot -> onScheduleImported(true)
            outcome.scheduleApplied > 0 -> onScheduleImported(false)
        }
    }

    BackHandler(enabled = true) {
        when (state.stage) {
            ShareStage.HOME, ShareStage.CONSENT -> onBackToMenu()
            ShareStage.SEND_QR -> vm.cancelShare()
            else -> vm.goHome()
        }
    }

    Box(modifier = modifier.fillMaxSize().background(t.bg)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (modern) 14.dp else 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (modern) 10.dp else 12.dp)
        ) {
            when (state.stage) {
                ShareStage.CONSENT -> ShareConsentContent(
                    t = t,
                    onAccept = vm::acceptConsent,
                    onDecline = onBackToMenu
                )
                ShareStage.HOME -> ShareHomeContent(
                    state = state,
                    t = t,
                    onOpenSend = vm::openSendSetup,
                    onOpenReceive = vm::openReceiver,
                    onViewSchedule = { viewingSchedule = it },
                    onDeleteSchedule = { vm.deleteImportedSchedule(it.fileName) }
                )
                ShareStage.SEND_SETUP -> ShareSendSetupContent(
                    state = state,
                    t = t,
                    onToggleSchedule = vm::toggleSelectSchedule,
                    onToggleHistory = vm::toggleSelectHistory,
                    onCreate = vm::createShare,
                    onBack = vm::goHome
                )
                ShareStage.SEND_QR -> ShareQrContent(
                    state = state,
                    t = t,
                    onCancel = vm::cancelShare,
                    onNewQr = vm::createShare,
                    onDone = vm::goHome,
                    onBack = vm::cancelShare,
                    onCopyCode = { code ->
                        copySensitiveCode(context, code)
                        Toast.makeText(context, context.getString(R.string.share_qr_copied), Toast.LENGTH_SHORT).show()
                    }
                )
                ShareStage.RECEIVE_SCAN -> ShareReceiveContent(
                    state = state,
                    t = t,
                    onManualChange = vm::onManualCodeChange,
                    onSubmitCode = { code -> vm.claimCode(code) },
                    onRetry = vm::retryScan,
                    onBack = vm::goHome
                )
                ShareStage.RECEIVE_PREVIEW -> SharePreviewContent(
                    state = state,
                    t = t,
                    onToggleSchedule = vm::toggleImportSchedule,
                    onToggleHistory = vm::toggleImportHistory,
                    onImport = vm::confirmImport,
                    onCancel = vm::goHome
                )
                ShareStage.RECEIVE_DONE -> ShareDoneContent(
                    state = state,
                    t = t,
                    onDone = vm::goHome
                )
            }
        }
    }

    viewingSchedule?.let { schedule ->
        ImportedScheduleDialog(
            schedule = schedule,
            t = t,
            onDismiss = { viewingSchedule = null }
        )
    }
}

// ---------- Stages ----------

@Composable
private fun ShareConsentContent(
    t: ShareTokens,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    ShareSectionHeader(t, stringResource(R.string.share_consent_title))
    ShareCard(t) {
        Text(
            text = stringResource(R.string.share_consent_body_1),
            color = t.text,
            fontFamily = t.bodyFont,
            fontSize = if (t.modern) 12.5.sp else 13.sp,
            lineHeight = 18.sp
        )
        Text(
            text = stringResource(R.string.share_consent_body_2),
            color = t.secondary,
            fontFamily = t.bodyFont,
            fontSize = if (t.modern) 12.sp else 12.5.sp,
            lineHeight = 17.sp
        )
        Text(
            text = stringResource(R.string.share_consent_body_3),
            color = t.muted,
            fontFamily = t.bodyFont,
            fontSize = 11.5.sp,
            lineHeight = 16.sp
        )
    }
    ShareButton(stringResource(R.string.share_consent_accept), t, primary = true, onClick = onAccept)
    ShareButton(stringResource(R.string.share_consent_decline), t, primary = false, onClick = onDecline)
}

@Composable
private fun ShareHomeContent(
    state: ShareUiState,
    t: ShareTokens,
    onOpenSend: () -> Unit,
    onOpenReceive: () -> Unit,
    onViewSchedule: (ImportedSchedule) -> Unit,
    onDeleteSchedule: (ImportedSchedule) -> Unit
) {
    ShareCard(t) {
        Text(
            text = stringResource(R.string.share_home_desc),
            color = t.secondary,
            fontFamily = t.bodyFont,
            fontSize = if (t.modern) 12.sp else 12.5.sp,
            lineHeight = 17.sp
        )
    }
    ShareButton(stringResource(R.string.share_action_send), t, primary = true, onClick = onOpenSend)
    ShareButton(stringResource(R.string.share_action_receive), t, primary = false, onClick = onOpenReceive)

    ShareSectionHeader(t, stringResource(R.string.share_home_imported_title))
    if (state.importedSchedules.isEmpty()) {
        ShareCard(t) {
            Text(
                text = stringResource(R.string.share_home_imported_empty),
                color = t.secondary,
                fontFamily = t.bodyFont,
                fontSize = 12.sp
            )
        }
    } else {
        ShareCard(t) {
            state.importedSchedules.forEach { schedule ->
                val group = schedule.payload.group.ifBlank { stringResource(R.string.share_group_unknown) }
                val start = schedule.payload.weeks.firstOrNull()?.startDate.orEmpty()
                val end = schedule.payload.weeks.lastOrNull()?.endDate.orEmpty()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(t.chipShape)
                        .clickable { onViewSchedule(schedule) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.share_imported_row_fmt, group, start, end),
                            color = t.text,
                            fontFamily = if (t.modern) t.bodyFont else t.titleFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (t.modern) 12.5.sp else 13.5.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val lessons = schedule.payload.weeks.sumOf { week ->
                            week.days.sumOf { it.lessons.size }
                        }
                        Text(
                            text = stringResource(R.string.share_viewer_lessons_fmt, lessons),
                            color = t.muted,
                            fontFamily = t.bodyFont,
                            fontSize = 11.sp
                        )
                    }
                    IconButton(onClick = { onDeleteSchedule(schedule) }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.share_imported_delete_cd),
                            tint = t.muted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareSendSetupContent(
    state: ShareUiState,
    t: ShareTokens,
    onToggleSchedule: () -> Unit,
    onToggleHistory: () -> Unit,
    onCreate: () -> Unit,
    onBack: () -> Unit
) {
    ShareSectionHeader(t, stringResource(R.string.share_send_title))
    if (state.isLoading) {
        ShareLoadingRow(t, stringResource(R.string.share_loading))
    } else {
        val info = state.sendInfo
        if (info != null) {
            val unknownGroup = stringResource(R.string.share_group_unknown)
            ShareCard(t) {
                val scheduleAvailable = info.scheduleWeeks.isNotEmpty()
                val scheduleDesc = if (scheduleAvailable) {
                    stringResource(
                        R.string.share_send_schedule_desc_fmt,
                        info.scheduleGroup.ifBlank { unknownGroup },
                        info.scheduleWeeks.size,
                        info.scheduleWeeks.sumOf { it.lessonCount }
                    )
                } else {
                    stringResource(R.string.share_send_schedule_unavailable)
                }
                ShareCheckRow(
                    title = stringResource(R.string.share_send_schedule),
                    desc = scheduleDesc,
                    checked = state.selectSchedule && scheduleAvailable,
                    enabled = scheduleAvailable && !state.isSubmitting,
                    t = t,
                    onToggle = onToggleSchedule
                )
                if (scheduleAvailable) {
                    Text(
                        text = info.scheduleWeeks.joinToString(" · ") { "${it.startDate}—${it.endDate}" },
                        color = t.muted,
                        fontFamily = t.monoFont,
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    )
                }
                Box(
                    modifier = Modifier.fillMaxWidth().height(1.dp)
                        .background(if (t.modern) t.border else NierDark.copy(alpha = 0.25f))
                )
                val historyAvailable = info.historyPoints > 0
                val historyDesc = if (historyAvailable) {
                    stringResource(
                        R.string.share_send_history_desc_fmt,
                        info.historyPoints,
                        info.historySubjects,
                        info.historyGroup.ifBlank { unknownGroup }
                    )
                } else {
                    stringResource(R.string.share_send_history_unavailable)
                }
                ShareCheckRow(
                    title = stringResource(R.string.share_send_history),
                    desc = historyDesc,
                    checked = state.selectHistory && historyAvailable,
                    enabled = historyAvailable && !state.isSubmitting,
                    t = t,
                    onToggle = onToggleHistory
                )
            }
        }
        state.error?.let { ShareErrorBlock(it, t, retryAfterSeconds = state.retryAfterSeconds) }
        val anySelected = (state.selectSchedule && (info?.scheduleWeeks?.isNotEmpty() == true)) ||
            (state.selectHistory && (info?.historyPoints ?: 0) > 0)
        ShareButton(
            text = if (state.isSubmitting) {
                stringResource(R.string.share_send_uploading)
            } else {
                stringResource(R.string.share_send_create_qr)
            },
            t = t,
            primary = true,
            enabled = !state.isSubmitting && anySelected,
            onClick = onCreate
        )
        ShareButton(
            text = stringResource(R.string.share_qr_back),
            t = t,
            primary = false,
            enabled = !state.isSubmitting,
            onClick = onBack
        )
    }
}

@Composable
private fun ShareQrContent(
    state: ShareUiState,
    t: ShareTokens,
    onCancel: () -> Unit,
    onNewQr: () -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit,
    onCopyCode: (String) -> Unit
) {
    val draft = state.draft
    if (draft == null) {
        ShareLoadingRow(t, stringResource(R.string.share_loading))
        return
    }
    val waiting = state.sendStatus == ShareSendStatus.WAITING
    val now = rememberNowWhile(waiting)
    val secondsLeft = ((state.qrExpiresAtMs - now) / 1000L).coerceAtLeast(0L)

    ShareSectionHeader(t, stringResource(R.string.share_qr_title))
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val qrShape = if (t.modern) RoundedCornerShape(16.dp) else RoundedCornerShape(0.dp)
        Box(
            modifier = Modifier
                .clip(qrShape)
                .background(Color.White)
                .padding(12.dp)
        ) {
            ShareQrImage(text = draft.qrUri, modifier = Modifier.size(210.dp))
        }
    }
    Text(
        text = stringResource(R.string.share_qr_hint),
        color = t.muted,
        fontFamily = t.bodyFont,
        fontSize = 11.5.sp,
        lineHeight = 16.sp
    )

    ShareCard(t) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (waiting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = t.accent
                )
            }
            val statusText = when (state.sendStatus) {
                ShareSendStatus.CLAIMED -> stringResource(R.string.share_qr_status_claimed)
                ShareSendStatus.EXPIRED -> stringResource(R.string.share_qr_status_expired)
                else -> stringResource(R.string.share_qr_status_waiting)
            }
            val statusColor = when (state.sendStatus) {
                ShareSendStatus.CLAIMED -> t.positive
                ShareSendStatus.EXPIRED -> t.danger
                else -> t.text
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = statusText,
                    color = statusColor,
                    fontFamily = if (t.modern) t.bodyFont else t.titleFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (t.modern) 13.sp else 14.sp
                )
                if (waiting) {
                    Text(
                        text = stringResource(R.string.share_qr_seconds_left_fmt, secondsLeft.toInt()),
                        color = t.muted,
                        fontFamily = t.monoFont,
                        fontSize = 10.5.sp
                    )
                }
            }
        }
    }

    state.error?.let { ShareErrorBlock(it, t, retryAfterSeconds = state.retryAfterSeconds) }

    when (state.sendStatus) {
        ShareSendStatus.WAITING -> {
            ShareButton(
                text = stringResource(R.string.share_qr_cancel),
                t = t,
                primary = false,
                enabled = !state.isSubmitting,
                onClick = onCancel
            )
        }
        ShareSendStatus.CLAIMED -> {
            ShareButton(
                text = stringResource(R.string.share_done_ok),
                t = t,
                primary = true,
                onClick = onDone
            )
        }
        ShareSendStatus.EXPIRED -> {
            ShareButton(
                text = if (state.isSubmitting) {
                    stringResource(R.string.share_send_uploading)
                } else {
                    stringResource(R.string.share_qr_new)
                },
                t = t,
                primary = true,
                enabled = !state.isSubmitting,
                onClick = onNewQr
            )
            ShareButton(
                text = stringResource(R.string.share_qr_back),
                t = t,
                primary = false,
                enabled = !state.isSubmitting,
                onClick = onBack
            )
        }
        ShareSendStatus.IDLE -> Unit
    }

    ShareCard(t) {
        ShareSectionHeaderInCard(t, stringResource(R.string.share_qr_manual_label))
        Text(
            text = draft.qrUri,
            color = t.secondary,
            fontFamily = t.monoFont,
            fontSize = 10.sp,
            lineHeight = 14.sp
        )
        ShareButton(
            text = stringResource(R.string.share_qr_copy),
            t = t,
            primary = false,
            onClick = { onCopyCode(draft.qrUri) }
        )
    }
}

@Composable
private fun ShareReceiveContent(
    state: ShareUiState,
    t: ShareTokens,
    onManualChange: (String) -> Unit,
    onSubmitCode: (String) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var cameraGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> cameraGranted = granted }

    ShareSectionHeader(t, stringResource(R.string.share_receive_title))
    Text(
        text = stringResource(R.string.share_receive_hint),
        color = t.secondary,
        fontFamily = t.bodyFont,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
    if (cameraGranted) {
        val shape = if (t.modern) RoundedCornerShape(15.dp) else RoundedCornerShape(0.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(256.dp)
                .clip(shape)
                .background(Color.Black)
                .border(1.dp, t.border, shape)
        ) {
            QrScanner(
                active = !state.isSubmitting && state.error == null,
                resetKey = state.scanAttempt,
                onScanned = { code -> onSubmitCode(code) },
                modifier = Modifier.fillMaxSize()
            )
        }
    } else {
        ShareCard(t) {
            Text(
                text = stringResource(R.string.share_receive_camera_needed),
                color = t.text,
                fontFamily = t.bodyFont,
                fontSize = 12.5.sp,
                lineHeight = 17.sp
            )
            ShareButton(
                text = stringResource(R.string.share_receive_grant_camera),
                t = t,
                primary = true,
                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }
            )
        }
    }

    if (state.isSubmitting) {
        ShareLoadingRow(t, stringResource(R.string.share_receive_fetching))
    }
    state.error?.let { error ->
        ShareErrorBlock(error, t, retryAfterSeconds = state.retryAfterSeconds)
        ShareButton(
            text = stringResource(R.string.share_receive_retry),
            t = t,
            primary = false,
            onClick = onRetry
        )
    }

    ShareCard(t) {
        ShareSectionHeaderInCard(t, stringResource(R.string.share_receive_manual_label))
        ShareCodeInput(
            value = state.manualCode,
            onValueChange = onManualChange,
            placeholder = stringResource(R.string.share_receive_manual_hint),
            t = t
        )
        ShareButton(
            text = stringResource(R.string.share_receive_fetch),
            t = t,
            primary = true,
            enabled = !state.isSubmitting && state.manualCode.isNotBlank(),
            onClick = { onSubmitCode(state.manualCode) }
        )
    }
    ShareButton(
        text = stringResource(R.string.share_qr_back),
        t = t,
        primary = false,
        enabled = !state.isSubmitting,
        onClick = onBack
    )
}

@Composable
private fun SharePreviewContent(
    state: ShareUiState,
    t: ShareTokens,
    onToggleSchedule: () -> Unit,
    onToggleHistory: () -> Unit,
    onImport: () -> Unit,
    onCancel: () -> Unit
) {
    val preview = state.claimedPreview
    ShareSectionHeader(t, stringResource(R.string.share_preview_title))
    if (preview != null) {
        val unknownGroup = stringResource(R.string.share_group_unknown)
        if (preview.schedule != null) {
            ShareCard(t) {
                ShareCheckRow(
                    title = stringResource(R.string.share_send_schedule),
                    desc = stringResource(
                        R.string.share_preview_schedule_fmt,
                        preview.schedule.group.ifBlank { unknownGroup },
                        preview.schedule.weeks.size,
                        preview.lessonCount
                    ),
                    checked = state.importScheduleSelected,
                    enabled = !state.isSubmitting,
                    t = t,
                    onToggle = onToggleSchedule
                )
                Text(
                    text = preview.schedule.weeks.joinToString(" · ") { "${it.startDate}—${it.endDate}" },
                    color = t.muted,
                    fontFamily = t.monoFont,
                    fontSize = 10.sp
                )
            }
        }
        if (preview.scoreHistory != null) {
            ShareCard(t) {
                ShareCheckRow(
                    title = stringResource(R.string.share_send_history),
                    desc = stringResource(
                        R.string.share_preview_history_fmt,
                        preview.scoreHistory.points.size,
                        preview.subjectCount
                    ),
                    checked = state.importHistorySelected,
                    enabled = !state.isSubmitting,
                    t = t,
                    onToggle = onToggleHistory
                )
            }
        }
    }
    state.error?.let { ShareErrorBlock(it, t, retryAfterSeconds = state.retryAfterSeconds) }
    val canImport = !state.isSubmitting && (
        (state.importScheduleSelected && preview?.schedule != null) ||
            (state.importHistorySelected && preview?.scoreHistory != null)
        )
    ShareButton(
        text = if (state.isSubmitting) {
            stringResource(R.string.share_receive_fetching)
        } else {
            stringResource(R.string.share_preview_import)
        },
        t = t,
        primary = true,
        enabled = canImport,
        onClick = onImport
    )
    ShareButton(
        text = stringResource(R.string.share_consent_decline),
        t = t,
        primary = false,
        enabled = !state.isSubmitting,
        onClick = onCancel
    )
}

@Composable
private fun ShareDoneContent(
    state: ShareUiState,
    t: ShareTokens,
    onDone: () -> Unit
) {
    ShareSectionHeader(t, stringResource(R.string.share_done_title))
    val outcome = state.importOutcome
    ShareCard(t) {
        if (outcome == null || (
                outcome.historyAdded == 0 &&
                    outcome.historyDuplicates == 0 &&
                    outcome.historyInvalid == 0 &&
                    outcome.scheduleApplied == 0 &&
                    !outcome.scheduleSavedAsSnapshot
                )
        ) {
            Text(
                text = stringResource(R.string.share_done_nothing),
                color = t.muted,
                fontFamily = t.bodyFont,
                fontSize = 12.5.sp
            )
        } else {
            if (outcome.historyAdded > 0 || outcome.historyDuplicates > 0 || outcome.historyInvalid > 0) {
                Text(
                    text = stringResource(
                        R.string.share_done_history_fmt,
                        outcome.historyAdded,
                        outcome.historyDuplicates
                    ),
                    color = if (outcome.historyAdded > 0) t.positive else t.text,
                    fontFamily = t.bodyFont,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp
                )
            }
            if (outcome.scheduleApplied > 0) {
                Text(
                    text = stringResource(R.string.share_done_schedule_applied_fmt, outcome.scheduleApplied),
                    color = t.positive,
                    fontFamily = t.bodyFont,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp
                )
            }
            if (outcome.scheduleSavedAsSnapshot) {
                Text(
                    text = stringResource(R.string.share_done_schedule_snapshot),
                    color = t.text,
                    fontFamily = t.bodyFont,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp
                )
            }
        }
    }
    ShareButton(
        text = stringResource(R.string.share_done_ok),
        t = t,
        primary = true,
        onClick = onDone
    )
}

// ---------- Building blocks ----------

@Composable
private fun ShareSectionHeaderInCard(t: ShareTokens, title: String) {
    Text(
        text = title,
        color = t.muted,
        fontFamily = if (t.modern) t.monoFont else RajdhaniFamily,
        fontWeight = FontWeight.Bold,
        fontSize = if (t.modern) 8.5.sp else 10.5.sp,
        letterSpacing = if (t.modern) 1.4.sp else 0.8.sp
    )
}

@Composable
private fun ShareLoadingRow(t: ShareTokens, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(vertical = 4.dp)
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = t.accent
        )
        Text(
            text = text,
            color = t.secondary,
            fontFamily = t.bodyFont,
            fontSize = 12.5.sp
        )
    }
}

@Composable
private fun ShareCodeInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    t: ShareTokens
) {
    val shape = t.chipShape
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (t.modern) Color(0xFF0A0F16) else NierPanel)
            .border(1.dp, t.border, shape)
            .padding(horizontal = 12.dp, vertical = 13.dp)
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = t.muted,
                fontFamily = t.monoFont,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                color = t.text,
                fontFamily = t.monoFont,
                fontSize = 12.sp,
                lineHeight = 16.sp
            ),
            cursorBrush = SolidColor(t.accent),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ShareQrImage(text: String, modifier: Modifier = Modifier) {
    val bitmap = remember(text) {
        bitMatrixToBitmap(QrCodec.encodeToBitMatrix(text, 720))
    }
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = stringResource(R.string.share_qr_cd),
        contentScale = ContentScale.Fit,
        modifier = modifier
    )
}

private fun bitMatrixToBitmap(matrix: BitMatrix): Bitmap {
    val width = matrix.width
    val height = matrix.height
    val pixels = IntArray(width * height)
    for (y in 0 until height) {
        val offset = y * width
        for (x in 0 until width) {
            pixels[offset + x] = if (matrix[x, y]) {
                android.graphics.Color.BLACK
            } else {
                android.graphics.Color.WHITE
            }
        }
    }
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
}

@Composable
private fun rememberNowWhile(active: Boolean, intervalMs: Long = 500L): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active) {
        if (active) {
            while (true) {
                now = System.currentTimeMillis()
                delay(intervalMs)
            }
        }
    }
    return now
}

private fun copySensitiveCode(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    val clip = ClipData.newPlainText("NyEIOS share code", text)
    clip.description.extras = PersistableBundle().apply {
        putBoolean(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ClipDescription.EXTRA_IS_SENSITIVE
            } else {
                "android.content.extra.IS_SENSITIVE"
            },
            true
        )
    }
    clipboard.setPrimaryClip(clip)
}

@Composable
private fun ImportedScheduleDialog(
    schedule: ImportedSchedule,
    t: ShareTokens,
    onDismiss: () -> Unit
) {
    val shape = if (t.modern) RoundedCornerShape(16.dp) else RoundedCornerShape(0.dp)
    val cardModifier = if (t.modern) {
        Modifier.fillMaxWidth().nycCard(16.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .background(t.bg)
            .border(1.dp, NierDark, shape)
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .heightIn(max = 640.dp)
                .then(cardModifier)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val group = schedule.payload.group.ifBlank { stringResource(R.string.share_group_unknown) }
                Text(
                    text = stringResource(R.string.share_viewer_title_fmt, group),
                    color = t.text,
                    fontFamily = if (t.modern) t.titleFont else RajdhaniFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (t.modern) 15.sp else 16.sp,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.share_viewer_close),
                        tint = t.muted
                    )
                }
            }
            schedule.payload.weeks.forEach { week ->
                ShareSectionHeaderInCard(
                    t,
                    "${week.weekTitle} · ${week.startDate} — ${week.endDate}"
                )
                week.days.forEach { day ->
                    Text(
                        text = day.dayTitle,
                        color = t.accent,
                        fontFamily = t.monoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    if (day.lessons.isEmpty()) {
                        Text(
                            text = stringResource(R.string.share_viewer_empty),
                            color = t.muted,
                            fontFamily = t.bodyFont,
                            fontSize = 11.sp
                        )
                    } else {
                        day.lessons.forEach { lesson ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(t.chipShape)
                                    .background(if (t.modern) Color(0xFF0A0F16) else NierPanel)
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = lesson.subject,
                                    color = t.text,
                                    fontFamily = if (t.modern) t.bodyFont else t.titleFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp
                                )
                                Text(
                                    text = stringResource(
                                        R.string.share_viewer_lesson_meta_fmt,
                                        lesson.time,
                                        lesson.room.ifBlank { "—" }
                                    ),
                                    color = t.muted,
                                    fontFamily = t.monoFont,
                                    fontSize = 10.sp
                                )
                                if (lesson.teacher.isNotBlank()) {
                                    Text(
                                        text = lesson.teacher,
                                        color = t.secondary,
                                        fontFamily = t.bodyFont,
                                        fontSize = 10.5.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            ShareButton(
                text = stringResource(R.string.share_viewer_close),
                t = t,
                primary = false,
                onClick = onDismiss
            )
        }
    }
}
