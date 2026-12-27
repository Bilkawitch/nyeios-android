package ru.nya.nyeios.ui.export

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.nya.nyeios.R
import ru.nya.nyeios.data.export.SchedulePdfFileNames
import ru.nya.nyeios.data.export.SchedulePdfRenderer
import ru.nya.nyeios.data.model.WeekSchedule
import ru.nya.nyeios.data.repository.EiosRepository
import ru.nya.nyeios.data.share.ImportedScheduleSelector
import ru.nya.nyeios.data.share.ImportedScheduleStore
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

sealed interface SchedulePdfExportResult {
    data class Exported(val fileName: String) : SchedulePdfExportResult
    data object Empty : SchedulePdfExportResult
    data object Failed : SchedulePdfExportResult
}

val SchedulePdfExportResult.isFailure: Boolean
    get() = this is SchedulePdfExportResult.Failed

class SchedulePdfExportHandles(
    val export: () -> Unit,
    val isBusy: Boolean
)

private data class PreparedSchedulePdf(
    val schedule: WeekSchedule,
    val fileName: String
)

/**
 * Экспорт расписания текущей недели в человекочитаемый PDF через SAF.
 * Источник: переданное из окна расписания значение; если его нет — кэш текущей
 * недели; если нет и кэша — последний импортированный снимок.
 */
@Composable
fun rememberSchedulePdfExport(
    schedule: WeekSchedule?,
    onResult: (SchedulePdfExportResult) -> Unit
): SchedulePdfExportHandles {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val eiosRepository = remember(context) { EiosRepository.getInstance(context) }
    val importedStore = remember(context) { ImportedScheduleStore.getInstance(context) }

    var isBusy by remember { mutableStateOf(false) }
    var pendingSchedule by remember { mutableStateOf<WeekSchedule?>(null) }
    var pendingFileName by remember { mutableStateOf("") }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri == null) {
            isBusy = false
            pendingSchedule = null
            return@rememberLauncherForActivityResult
        }
        val target = pendingSchedule
        val fileName = pendingFileName
        if (target == null) {
            isBusy = false
            onResult(SchedulePdfExportResult.Failed)
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val written = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = SchedulePdfRenderer.render(target)
                    val stream = runCatching {
                        context.contentResolver.openOutputStream(uri, "wt")
                    }.getOrNull()
                        ?: context.contentResolver.openOutputStream(uri)
                        ?: error("no output stream for pdf export uri")
                    stream.use { it.write(bytes) }
                }.isSuccess
            }
            isBusy = false
            pendingSchedule = null
            onResult(
                if (written) SchedulePdfExportResult.Exported(fileName) else SchedulePdfExportResult.Failed
            )
        }
    }

    fun beginExport() {
        if (isBusy) return
        isBusy = true
        scope.launch {
            val prepared = withContext(Dispatchers.IO) {
                runCatching {
                    val target = resolveCurrentSchedule(
                        provided = schedule,
                        eiosRepository = eiosRepository,
                        importedStore = importedStore
                    )
                    if (target == null) {
                        null
                    } else {
                        PreparedSchedulePdf(
                            schedule = target,
                            fileName = SchedulePdfFileNames.build(target.group, System.currentTimeMillis())
                        )
                    }
                }
            }
            prepared.onSuccess { plan ->
                if (plan == null) {
                    isBusy = false
                    onResult(SchedulePdfExportResult.Empty)
                } else {
                    pendingSchedule = plan.schedule
                    pendingFileName = plan.fileName
                    runCatching { launcher.launch(plan.fileName) }.onFailure {
                        isBusy = false
                        pendingSchedule = null
                        onResult(SchedulePdfExportResult.Failed)
                    }
                }
            }.onFailure {
                isBusy = false
                onResult(SchedulePdfExportResult.Failed)
            }
        }
    }

    return SchedulePdfExportHandles(export = ::beginExport, isBusy = isBusy)
}

private fun resolveCurrentSchedule(
    provided: WeekSchedule?,
    eiosRepository: EiosRepository,
    importedStore: ImportedScheduleStore
): WeekSchedule? {
    if (provided != null) return provided
    eiosRepository.getCachedSchedule(0)?.let { return it }
    val snapshot = importedStore.list().firstOrNull() ?: return null
    val (startDate, endDate) = eiosRepository.getWeekDates(0)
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

@Composable
fun schedulePdfExportResultText(result: SchedulePdfExportResult): String? = when (result) {
    is SchedulePdfExportResult.Exported ->
        stringResource(R.string.settings_schedule_export_done_fmt, result.fileName)
    SchedulePdfExportResult.Empty -> stringResource(R.string.settings_schedule_export_empty)
    SchedulePdfExportResult.Failed -> stringResource(R.string.settings_schedule_export_failed)
}
