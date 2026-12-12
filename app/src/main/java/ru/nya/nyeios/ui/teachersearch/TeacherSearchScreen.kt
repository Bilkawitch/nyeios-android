package ru.nya.nyeios.ui.teachersearch

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import android.content.Context
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.nya.nyeios.R
import ru.nya.nyeios.data.floormap.FloorMapRepository
import ru.nya.nyeios.data.floormap.RoomQueryNormalizer
import ru.nya.nyeios.data.model.TeacherDayStatusResolver
import ru.nya.nyeios.data.model.TeacherLessonOccurrence
import ru.nya.nyeios.ui.common.localizedStairsName
import ru.nya.nyeios.ui.floormap.SingleFloorInteractiveView
import ru.nya.nyeios.ui.notes.reminder.ReminderDialogTheme
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeacherSearchScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TeacherSearchViewModel = viewModel()
) {
    BackHandler { onBack() }

    val state by viewModel.state.collectAsState()
    // Подсказки — инлайн под полем, только пока поле в фокусе: никакого Popup,
    // чтобы не красть фокус у клавиатуры и не висеть поверх экрана без неё.
    var searchFieldFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showFullWarning by rememberSaveable { mutableStateOf(false) }
    // Первое открытие поиска с установки: предупреждение о нагрузке на сайт вуза.
    // Флаг в prefs ставится только по явному «Продолжить» после 10-секундного отсчёта;
    // «Уйти»/back/outside-tap ведут обратно на предыдущий экран, плашка всплывёт снова.
    val context = LocalContext.current
    var showFirstWarning by rememberSaveable {
        mutableStateOf(!teacherSearchWarningAcknowledged(context))
    }
    var continueCountdown by remember { mutableIntStateOf(FIRST_WARNING_COUNTDOWN_SECONDS) }
    LaunchedEffect(showFirstWarning) {
        if (showFirstWarning) {
            continueCountdown = FIRST_WARNING_COUNTDOWN_SECONDS
            while (continueCountdown > 0) {
                delay(1_000)
                continueCountdown--
            }
        }
    }
    val dateFormatter = remember {
        DateTimeFormatter.ofPattern("dd.MM.yyyy, EEE", Locale.getDefault())
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            }
            Text(
                text = stringResource(R.string.teacher_search_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = { value -> viewModel.onQueryChange(value) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focus -> searchFieldFocused = focus.isFocused },
                    label = { Text(stringResource(R.string.teacher_search_input_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onQueryChange("") }) {
                                Icon(Icons.Filled.Clear, contentDescription = null)
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            focusManager.clearFocus()
                            viewModel.search()
                        }
                    )
                )
                if (searchFieldFocused && state.suggestions.isNotEmpty()) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .heightIn(max = 260.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 4.dp)
                        ) {
                            if (state.query.isBlank()) {
                                Text(
                                    text = stringResource(R.string.teacher_search_pinned_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                            state.suggestions.forEach { suggestion ->
                                Text(
                                    text = suggestion.displayName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            focusManager.clearFocus()
                                            viewModel.onSuggestionSelected(suggestion)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (state.query.isBlank() && state.pinned.isEmpty()) {
                Text(
                    text = stringResource(R.string.teacher_search_empty_pinned),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.DateRange, contentDescription = null)
                Text(
                    text = "  " + state.date.format(dateFormatter),
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
            val (monday, sunday) = TeacherSearchViewModel.weekRange(state.date)
            Text(
                text = stringResource(
                    R.string.teacher_search_week_fmt,
                    TeacherSearchViewModel.formatDate(monday),
                    TeacherSearchViewModel.formatDate(sunday)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.search() },
                    enabled = state.query.isNotBlank() && !state.sweep.isRunning
                ) {
                    Text(stringResource(R.string.teacher_search_find))
                }
                OutlinedButton(
                    onClick = { viewModel.search(forceRefresh = true) },
                    enabled = state.query.isNotBlank() && !state.sweep.isRunning
                ) {
                    Text(stringResource(R.string.teacher_search_refresh))
                }
                if (state.sweep.isRunning) {
                    OutlinedButton(onClick = { viewModel.cancelSweep() }) {
                        Text(stringResource(R.string.teacher_search_stop))
                    }
                }
            }

            OutlinedButton(
                onClick = { showFullWarning = true },
                enabled = state.query.isNotBlank() && !state.sweep.isRunning,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.teacher_search_full_check))
            }

            if (state.ownFacultyExhausted && !state.sweep.isRunning) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.teacher_search_own_faculties_empty_warning),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedButton(onClick = { viewModel.continueAfterWarning() }) {
                            Text(stringResource(R.string.teacher_search_continue))
                        }
                    }
                }
            }

            if (state.results.isNotEmpty() && !state.sweep.isComplete && !state.sweep.isRunning &&
                state.sweep.totalGroups > 0
            ) {
                // Результат по неполной проверке: пары у непроверенных групп могли не попасть в список.
                Text(
                    text = stringResource(
                        R.string.teacher_search_partial_fmt,
                        state.sweep.doneGroups,
                        state.sweep.totalGroups
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (state.sweep.isRunning || state.sweep.totalGroups > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (state.sweep.totalGroups > 0) {
                        LinearProgressIndicator(
                            progress = {
                                if (state.sweep.totalGroups == 0) 0f
                                else state.sweep.doneGroups.toFloat() / state.sweep.totalGroups
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = stringResource(
                                R.string.teacher_search_progress_fmt,
                                state.sweep.doneGroups,
                                state.sweep.totalGroups
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (state.results.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.teacher_search_found_fmt, state.results.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            val sweepErrorText = when (state.sweep.error) {
                "period_unpublished" -> stringResource(R.string.teacher_search_error_period)
                "throttled" -> stringResource(R.string.teacher_search_error_throttled)
                null -> null
                else -> stringResource(R.string.teacher_search_error_network)
            }
            if (sweepErrorText != null) {
                Text(
                    text = sweepErrorText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (state.searched) {
                StatusBanner(state.status, state.results)
                if (state.results.isEmpty() && !state.sweep.isRunning) {
                    Text(
                        text = stringResource(R.string.teacher_search_no_results),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                state.results.forEach { occurrence ->
                    OccurrenceCard(occurrence)
                }
                TeacherMapSection(state)
            } else {
                Text(
                    text = stringResource(R.string.teacher_search_not_searched),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showFirstWarning) {
        AlertDialog(
            onDismissRequest = { onBack() },
            title = { Text(stringResource(R.string.teacher_search_title)) },
            text = { Text(stringResource(R.string.teacher_search_warning_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        markTeacherSearchWarningAcknowledged(context)
                        showFirstWarning = false
                    },
                    enabled = continueCountdown <= 0
                ) {
                    Text(
                        if (continueCountdown > 0) {
                            stringResource(R.string.teacher_search_warning_continue_countdown, continueCountdown)
                        } else {
                            stringResource(R.string.teacher_search_warning_continue)
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { onBack() }) {
                    Text(stringResource(R.string.teacher_search_warning_leave))
                }
            }
        )
    }

    if (showFullWarning) {
        AlertDialog(
            onDismissRequest = { showFullWarning = false },
            title = { Text(stringResource(R.string.teacher_search_full_title)) },
            text = { Text(stringResource(R.string.teacher_search_full_warning)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showFullWarning = false
                        viewModel.fullCheck()
                    }
                ) { Text(stringResource(R.string.teacher_search_full_check)) }
            },
            dismissButton = {
                TextButton(onClick = { showFullWarning = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = state.date
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
        )
        ReminderDialogTheme {
            DatePickerDialog(
                onDismissRequest = { showDatePicker = false },
                confirmButton = {
                    TextButton(
                        onClick = {
                            datePickerState.selectedDateMillis?.let { millis ->
                                viewModel.onDateSelected(
                                    Instant.ofEpochMilli(millis)
                                        .atZone(ZoneOffset.UTC)
                                        .toLocalDate()
                                )
                            }
                            showDatePicker = false
                        }
                    ) { Text(stringResource(R.string.teacher_search_find)) }
                },
                dismissButton = {
                    TextButton(onClick = { showDatePicker = false }) {
                        Text(stringResource(android.R.string.cancel))
                    }
                },
                shape = MaterialTheme.shapes.large,
                tonalElevation = 0.dp
            ) {
                DatePicker(state = datePickerState)
            }
        }
    }
}

private const val FIRST_WARNING_COUNTDOWN_SECONDS = 10
private const val FIRST_WARNING_PREFS = "teacher_search_warning"
private const val FIRST_WARNING_KEY = "acknowledged"

private fun teacherSearchWarningAcknowledged(context: Context): Boolean =
    context.getSharedPreferences(FIRST_WARNING_PREFS, Context.MODE_PRIVATE)
        .getBoolean(FIRST_WARNING_KEY, false)

private fun markTeacherSearchWarningAcknowledged(context: Context) {
    context.getSharedPreferences(FIRST_WARNING_PREFS, Context.MODE_PRIVATE)
        .edit().putBoolean(FIRST_WARNING_KEY, true).apply()
}

@Composable
private fun StatusBanner(status: TeacherDayStatusResolver.Status?, results: List<TeacherLessonOccurrence>) {
    val text = when (status) {
        is TeacherDayStatusResolver.Status.Now -> {
            val first = status.lessons.firstOrNull()
            if (first == null) null else if (first.roomRaw.isNotBlank()) {
                stringResource(R.string.teacher_search_status_now_fmt, first.subject, first.roomRaw)
            } else {
                stringResource(R.string.teacher_search_status_now_no_room_fmt, first.subject)
            }
        }

        is TeacherDayStatusResolver.Status.Break -> {
            val prevRoom = status.previous.firstOrNull()?.roomRaw.orEmpty()
            val next = status.next.firstOrNull()
            if (next != null && prevRoom.isNotBlank() && next.roomRaw.isNotBlank()) {
                stringResource(R.string.teacher_search_break_fmt, prevRoom, next.roomRaw)
            } else if (next != null) {
                stringResource(R.string.teacher_search_break_no_room_fmt, next.subject)
            } else {
                null
            }
        }

        is TeacherDayStatusResolver.Status.BeforeFirst -> {
            val next = status.next.firstOrNull()
            if (next == null) null else if (next.roomRaw.isNotBlank()) {
                stringResource(R.string.teacher_search_before_first_fmt, next.subject, next.roomRaw)
            } else {
                stringResource(R.string.teacher_search_before_first_no_room_fmt, next.subject)
            }
        }

        is TeacherDayStatusResolver.Status.AfterLast ->
            stringResource(R.string.teacher_search_after_last)

        TeacherDayStatusResolver.Status.NoLessons ->
            if (results.isEmpty()) stringResource(R.string.teacher_search_no_lessons_today) else null

        TeacherDayStatusResolver.Status.UnknownTime ->
            stringResource(R.string.teacher_search_unknown_time)

        null -> null
    }
    if (text != null) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
private fun OccurrenceCard(occurrence: TeacherLessonOccurrence) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = listOf(occurrence.time, occurrence.typeRaw)
                    .filter { it.isNotBlank() }
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold
            )
            Text(text = occurrence.subject, style = MaterialTheme.typography.bodyLarge)
            if (occurrence.roomRaw.isNotBlank()) {
                Text(
                    text = stringResource(R.string.teacher_search_room_fmt, occurrence.roomRaw),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (occurrence.groups.isNotEmpty()) {
                Text(
                    text = stringResource(
                        R.string.teacher_search_groups_fmt,
                        occurrence.groups.joinToString(", ")
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = stringResource(
                    if (occurrence.fromEios) R.string.teacher_search_source_eios
                    else R.string.teacher_search_source_public
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TeacherMapSection(state: TeacherSearchUiState) {
    val status = state.status
    val fromRaw: String?
    val destRaw: String?
    when (status) {
        is TeacherDayStatusResolver.Status.Break -> {
            fromRaw = status.previous.firstOrNull()?.roomRaw
            destRaw = status.next.firstOrNull()?.roomRaw
        }

        is TeacherDayStatusResolver.Status.Now -> {
            fromRaw = null
            destRaw = status.lessons.firstOrNull()?.roomRaw
        }

        is TeacherDayStatusResolver.Status.BeforeFirst -> {
            fromRaw = null
            destRaw = status.next.firstOrNull()?.roomRaw
        }

        else -> {
            fromRaw = null
            destRaw = state.results.firstOrNull()?.roomRaw
        }
    }
    if (destRaw.isNullOrBlank()) return

    val destQuery = remember(destRaw) { RoomQueryNormalizer.normalize(destRaw) }
    val destRoom = remember(destQuery) { destQuery?.let { FloorMapRepository.findRoom(it) } }
    if (destQuery == null || destRoom == null) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.teacher_search_room_not_on_map_fmt, destRaw),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(12.dp)
            )
        }
        return
    }

    val startQuery = remember(fromRaw) { fromRaw?.let { RoomQueryNormalizer.normalize(it) } }
    val startRoom = remember(startQuery) { startQuery?.let { FloorMapRepository.findRoom(it) } }
    val route = remember(startRoom, destRoom) {
        if (startRoom != null && startRoom.room != destRoom.room) {
            FloorMapRepository.buildRoute(startRoom.room, destRoom.room)
        } else {
            null
        }
    }
    val crossFloor = startRoom != null && startRoom.floor != destRoom.floor && route != null
    var selectedFloor by rememberSaveable(destRoom.floor, startRoom?.floor) {
        mutableIntStateOf(destRoom.floor)
    }
    if (selectedFloor != destRoom.floor && selectedFloor != startRoom?.floor) {
        selectedFloor = destRoom.floor
    }
    val stairsName = route?.transitionStairsName?.let { localizedStairsName(it) }.orEmpty()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.teacher_search_map_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        if (crossFloor) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { selectedFloor = startRoom.floor },
                    enabled = selectedFloor != startRoom.floor
                ) {
                    Text(
                        stringResource(
                            R.string.teacher_search_floor_step_from_fmt,
                            startRoom.floor,
                            stairsName
                        )
                    )
                }
                OutlinedButton(
                    onClick = { selectedFloor = destRoom.floor },
                    enabled = selectedFloor != destRoom.floor
                ) {
                    Text(
                        stringResource(
                            R.string.teacher_search_floor_step_to_fmt,
                            destRoom.floor,
                            stairsName
                        )
                    )
                }
            }
        }
        val floorToShow = if (crossFloor) selectedFloor else destRoom.floor
        SingleFloorInteractiveView(
            floor = floorToShow,
            startRoom = startRoom,
            destRoom = destRoom,
            route = route,
            onRoomSelected = {}
        )
    }
}
