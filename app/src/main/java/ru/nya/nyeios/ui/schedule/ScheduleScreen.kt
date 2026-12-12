package ru.nya.nyeios.ui.schedule

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterCenterFocus
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import ru.nya.nyeios.data.changes.ChangesDiff
import ru.nya.nyeios.data.changes.ScheduleChanges
import ru.nya.nyeios.data.changes.WeekChanges
import ru.nya.nyeios.data.floormap.FloorMapRepository
import ru.nya.nyeios.ui.common.isAuthRelatedMessage
import ru.nya.nyeios.ui.common.localizeErrorMessage
import ru.nya.nyeios.ui.common.localizedLessonScopeLabel
import ru.nya.nyeios.ui.common.localizedLessonType
import ru.nya.nyeios.ui.theme.UiPreferencesManager
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.delay
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.nya.nyeios.R
import ru.nya.nyeios.data.model.AuthSession
import ru.nya.nyeios.data.model.DaySchedule
import ru.nya.nyeios.data.model.FlowWeekState
import ru.nya.nyeios.data.model.LessonItem
import ru.nya.nyeios.data.model.LessonType
import ru.nya.nyeios.data.model.ScheduleUiState
import ru.nya.nyeios.data.reminders.ReminderSchedulePolicy
import ru.nya.nyeios.data.reminders.RemindersRepository
import ru.nya.nyeios.ui.theme.ExamRed
import ru.nya.nyeios.ui.theme.ExamRedBg
import ru.nya.nyeios.ui.theme.LabAmber
import ru.nya.nyeios.ui.theme.LabAmberBg
import ru.nya.nyeios.ui.theme.LectureBlue
import ru.nya.nyeios.ui.theme.LectureBlueBg
import ru.nya.nyeios.ui.theme.LiveBadgeColor
import ru.nya.nyeios.ui.theme.LiveGlowBorder
import ru.nya.nyeios.ui.theme.ObsidianBg
import ru.nya.nyeios.ui.theme.ObsidianBorder
import ru.nya.nyeios.ui.theme.ObsidianBorderActive
import ru.nya.nyeios.ui.theme.ObsidianCard
import ru.nya.nyeios.ui.theme.ObsidianCardSelected
import ru.nya.nyeios.ui.theme.ObsidianSurface
import ru.nya.nyeios.ui.theme.OtherPurple
import ru.nya.nyeios.ui.theme.OtherPurpleBg
import ru.nya.nyeios.ui.theme.PracticeGreen
import ru.nya.nyeios.ui.theme.PracticeGreenBg
import ru.nya.nyeios.ui.theme.TextMuted
import ru.nya.nyeios.ui.theme.TextPrimary
import ru.nya.nyeios.ui.theme.TextSecondary
import ru.nya.nyeios.ui.floormap.FloorMapBottomSheet
import ru.nya.nyeios.data.notes.LessonNotesRepository
import ru.nya.nyeios.data.notes.hasVisibleContent
import ru.nya.nyeios.ui.notes.LessonNoteIconButton
import ru.nya.nyeios.ui.notes.editor.LessonNoteEditorScreen
import ru.nya.nyeios.ui.notes.reminder.RemindersListSheet
import ru.nya.nyeios.ui.notes.weekly.WeeklyHomeworkHost
import ru.nya.nyeios.ui.notes.preview.LessonNotePreviewSheet
import ru.nya.nyeios.ui.onboarding.OnboardingTargetId
import ru.nya.nyeios.ui.onboarding.onboardingTarget
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

data class ScheduleActiveNoteLesson(
    val dateString: String,
    val lessonNumber: String,
    val time: String,
    val subject: String,
    val teacher: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    uiState: ScheduleUiState,
    weekOffset: Int,
    selectedDayIndex: Int,
    onPrevWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onCurrentWeek: () -> Unit,
    onSelectDay: (Int) -> Unit,
    onRefresh: () -> Unit,
    onOpenLogin: () -> Unit,
    flowState: FlowWeekState? = null,
    changes: ScheduleChanges = ScheduleChanges(),
    modifier: Modifier = Modifier
) {
    var floorMapTargetRoom by rememberSaveable { mutableStateOf<String?>(null) }
    var floorMapFromRoom by rememberSaveable { mutableStateOf<String?>(null) }
    var activeNoteLesson by remember { mutableStateOf<ScheduleActiveNoteLesson?>(null) }
    var previewNoteLesson by remember { mutableStateOf<ScheduleActiveNoteLesson?>(null) }
    var isHomeworkSheetVisible by remember { mutableStateOf(false) }

    // Scroll position of the day list per (week, day). The weekly homework sheet fully
    // replaces the schedule content, so the state is kept outside the replaced subtree;
    // otherwise closing the sheet would jump the list back to the top.
    val dayListScrollStates = remember { mutableMapOf<Pair<Int, Int>, LazyListState>() }

    val context = LocalContext.current
    val notesRepo = remember { LessonNotesRepository.getInstance(context) }
    val notesMap by notesRepo.notesFlow.collectAsState()

    // Напоминания: ячейка-таймер на месте воскресенья открывает список.
    var isRemindersSheetVisible by remember { mutableStateOf(false) }
    val remindersRepo = remember { RemindersRepository.getInstance(context) }
    val reminders by remindersRepo.remindersFlow.collectAsState()
    val activeRemindersCount by produceState(initialValue = 0, key1 = reminders) {
        while (true) {
            value = ReminderSchedulePolicy
                .futureReminders(reminders, System.currentTimeMillis())
                .size
            delay(30_000L)
        }
    }

    Column(
        modifier = modifier.fillMaxSize()
    ) {
        val activeSchedule = (uiState as? ScheduleUiState.Success)?.schedule
        val daysList = activeSchedule?.days ?: emptyList()
        // Непрочитанные изменения именно той недели, что показана на экране.
        val weekChanges = remember(changes, activeSchedule?.startDate, activeSchedule?.endDate) {
            activeSchedule?.let { changes.forWeek(it.startDate, it.endDate) }
        }
        val selectableDayIndexes = remember(daysList) {
            DayRowCells.build(daysList)
                .filterIsInstance<DayRowCell.Day>()
                .map { it.originalIndex }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onboardingTarget(OnboardingTargetId.WEEK_AND_DAY)
        ) {
            // Week Navigator Bar
            WeekNavigator(
                weekOffset = weekOffset,
                uiState = uiState,
                onPrev = onPrevWeek,
                onNext = onNextWeek,
                onToday = onCurrentWeek
            )

            // Day Selector Tabs
            if (daysList.isNotEmpty()) {
                DaySelectorRow(
                    days = daysList,
                    selectedIndex = selectedDayIndex.coerceIn(0, (daysList.size - 1).coerceAtLeast(0)),
                    remindersCount = activeRemindersCount,
                    weekChanges = weekChanges,
                    onOpenReminders = {
                        isHomeworkSheetVisible = false
                        isRemindersSheetVisible = true
                    },
                    onSelectDay = { index ->
                        isRemindersSheetVisible = false
                        onSelectDay(index)
                    }
                )
            }
        }

        // Верхний отступ живёт только вместе с расписанием: при открытой
        // шторке ДЗ или списке напоминаний контент начинается сразу под
        // рядом дней недели.
        if (!isHomeworkSheetVisible && !isRemindersSheetVisible) {
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Main Content Area
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onboardingTarget(OnboardingTargetId.SCHEDULE_AREA)
        ) {
                if (isRemindersSheetVisible) {
                    // Список напоминаний занимает ту же область, что и шторка ДЗ.
                    RemindersListSheet(
                        onDismiss = { isRemindersSheetVisible = false },
                        applyWindowInsets = false
                    )
                } else {
                    // Шторка ДЗ на неделю: выезжает за пальцем по свайпу ручки вверх
                    // и полностью заменяет содержимое области в открытом состоянии.
                    WeeklyHomeworkHost(
                        currentSchedule = (uiState as? ScheduleUiState.Success)?.schedule,
                        isOpen = isHomeworkSheetVisible,
                        onOpenChange = { isHomeworkSheetVisible = it },
                        modifier = Modifier.fillMaxSize()
                    ) {
                    when (uiState) {
                    is ScheduleUiState.Loading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = ru.nya.nyeios.ui.theme.selectionAccent(),
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = stringResource(R.string.schedule_loading),
                                    fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = ru.nya.nyeios.ui.theme.NierDim,
                                    fontSize = 12.sp,
                                    letterSpacing = 1.sp
                                )
                            }
                        }
                    }

                    is ScheduleUiState.NotLoggedIn -> {
                        // Content is obscured by LoginFullscreenGate in MainActivity
                        Box(modifier = Modifier.fillMaxSize())
                    }

                    is ScheduleUiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, ru.nya.nyeios.ui.theme.NierBorder)
                                    .background(ru.nya.nyeios.ui.theme.NierPanelAlt)
                                    .padding(20.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(bottom = 16.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .background(ru.nya.nyeios.ui.theme.NierRed)
                                    )
                                    Text(
                                        text = stringResource(R.string.system_alert_caps),
                                        fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        letterSpacing = 1.sp,
                                        color = ru.nya.nyeios.ui.theme.NierRed
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .background(ru.nya.nyeios.ui.theme.NierRed.copy(alpha = 0.12f))
                                        .border(1.dp, ru.nya.nyeios.ui.theme.NierRed),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = ru.nya.nyeios.ui.theme.NierRed,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }

                                Spacer(Modifier.height(14.dp))

                                Text(
                                    text = localizeErrorMessage(uiState.message),
                                    color = ru.nya.nyeios.ui.theme.NierDark,
                                    fontSize = 13.sp,
                                    fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    lineHeight = 18.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp)
                                )

                                Spacer(Modifier.height(20.dp))

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .height(38.dp)
                                            .border(1.dp, ru.nya.nyeios.ui.theme.NierBorder)
                                            .background(ru.nya.nyeios.ui.theme.NierPanel)
                                            .clickable { onRefresh() }
                                            .padding(horizontal = 14.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stringResource(R.string.action_retry_caps),
                                            fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            letterSpacing = 1.sp,
                                            color = ru.nya.nyeios.ui.theme.NierDark
                                        )
                                    }

                                    val isAuthIssue = isAuthRelatedMessage(uiState.message)

                                    if (isAuthIssue) {
                                        Box(
                                            modifier = Modifier
                                                .height(38.dp)
                                                .border(1.dp, ru.nya.nyeios.ui.theme.NierSelection)
                                                .background(ru.nya.nyeios.ui.theme.NierSelection)
                                                .clickable { onOpenLogin() }
                                                .padding(horizontal = 14.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = stringResource(R.string.action_login_account),
                                                fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                letterSpacing = 1.sp,
                                                color = ru.nya.nyeios.ui.theme.NierSelectionText
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    is ScheduleUiState.Success -> {
                        val safeDayIndex = selectedDayIndex.coerceIn(0, (uiState.schedule.days.size - 1).coerceAtLeast(0))

                        AnimatedContent(
                            targetState = Pair(uiState.schedule.offsetWeeks, safeDayIndex),
                            transitionSpec = {
                                val isForward = if (targetState.first != initialState.first) {
                                    targetState.first > initialState.first
                                } else {
                                    targetState.second > initialState.second
                                }
                                val slideFraction = 0.28f
                                val animDuration = 240
                                if (isForward) {
                                    (slideInHorizontally(
                                        animationSpec = UiPreferencesManager.gated(tween(animDuration, easing = FastOutSlowInEasing)),
                                        initialOffsetX = { fullWidth -> (fullWidth * slideFraction).toInt() }
                                    ) + fadeIn(
                                        animationSpec = UiPreferencesManager.gated(tween(animDuration, easing = LinearEasing))
                                    )).togetherWith(
                                        slideOutHorizontally(
                                            animationSpec = UiPreferencesManager.gated(tween(animDuration, easing = FastOutSlowInEasing)),
                                            targetOffsetX = { fullWidth -> -(fullWidth * slideFraction).toInt() }
                                        ) + fadeOut(
                                            animationSpec = UiPreferencesManager.gated(tween((animDuration * 0.75f).toInt(), easing = LinearEasing))
                                        )
                                    )
                                } else {
                                    (slideInHorizontally(
                                        animationSpec = UiPreferencesManager.gated(tween(animDuration, easing = FastOutSlowInEasing)),
                                        initialOffsetX = { fullWidth -> -(fullWidth * slideFraction).toInt() }
                                    ) + fadeIn(
                                        animationSpec = UiPreferencesManager.gated(tween(animDuration, easing = LinearEasing))
                                    )).togetherWith(
                                        slideOutHorizontally(
                                            animationSpec = UiPreferencesManager.gated(tween(animDuration, easing = FastOutSlowInEasing)),
                                            targetOffsetX = { fullWidth -> (fullWidth * slideFraction).toInt() }
                                        ) + fadeOut(
                                            animationSpec = UiPreferencesManager.gated(tween((animDuration * 0.75f).toInt(), easing = LinearEasing))
                                        )
                                    )
                                }.using(SizeTransform(clip = false))
                            },
                            label = "day_schedule_transition",
                            modifier = Modifier
                                .fillMaxSize()
                                .daySwipeGesture(
                                    selectableIndexes = selectableDayIndexes,
                                    currentIndex = selectedDayIndex,
                                    onSelectDay = onSelectDay
                                )
                        ) { (week, dayIdx) ->
                            val currentDay = uiState.schedule.days.getOrNull(dayIdx)

                            if (currentDay == null || currentDay.lessons.isEmpty()) {
                                val allDaysEmpty = uiState.schedule.days.isNotEmpty() && uiState.schedule.days.all { it.lessons.isEmpty() }
                                // NieR Empty state slot
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, ru.nya.nyeios.ui.theme.NierBorderLight)
                                            .background(ru.nya.nyeios.ui.theme.NierPanelAlt.copy(alpha = 0.5f))
                                            .padding(vertical = 20.dp, horizontal = 16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = if (allDaysEmpty) stringResource(R.string.schedule_no_lessons_title) else stringResource(R.string.schedule_empty_day_banner),
                                                fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                letterSpacing = 1.sp,
                                                color = ru.nya.nyeios.ui.theme.NierDim
                                            )
                                            if (allDaysEmpty) {
                                                Text(
                                                    text = stringResource(R.string.schedule_no_lessons_desc),
                                                    fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                                                    fontWeight = FontWeight.Medium,
                                                    fontSize = 12.sp,
                                                    color = ru.nya.nyeios.ui.theme.NierDim.copy(alpha = 0.7f)
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                val todayDayMonth = remember {
                                    try {
                                        java.time.LocalDate.now(LessonTimeUtils.moscowZone).format(java.time.format.DateTimeFormatter.ofPattern("dd.MM"))
                                    } catch (e: Exception) {
                                        ""
                                    }
                                }
                                val isDayToday = currentDay.isToday || (
                                    uiState.schedule.offsetWeeks == 0 &&
                                    todayDayMonth.isNotEmpty() &&
                                    (currentDay.dateString.contains(todayDayMonth) || currentDay.dayTitle.contains(todayDayMonth))
                                )

                                val lessons = currentDay.lessons
                                val firstRoomIndex = remember(lessons) {
                                    lessons.indexOfFirst { it.room.isNotEmpty() }
                                }
                                val dayScrollKey = week to dayIdx
                                val dayListState = remember(dayScrollKey) {
                                    dayListScrollStates.getOrPut(dayScrollKey) { LazyListState() }
                                }
                                LazyColumn(
                                    state = dayListState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        top = UiPreferencesManager.listSpace(8.dp),
                                        end = 16.dp,
                                        // +44dp: последняя карточка должна уезжать из-под
                                        // плавающей плашки «Потяните…», а не обрезаться ею.
                                        bottom = UiPreferencesManager.listSpace(8.dp) + 44.dp
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(UiPreferencesManager.listSpace(8.dp))
                                ) {
                                    // Day summary header
                                    item {
                                        val dayNameUpper = localizedDayName(currentDay.dayTitle.substringBefore(' '))
                                        val lessonCountText = LessonTimeUtils.formatLessonCount(lessons.size)
                                        val timeRangeText = LessonTimeUtils.computeDayTimeRange(lessons)
                                        val summaryText = if (timeRangeText.isNotEmpty()) {
                                            "$dayNameUpper · $lessonCountText · $timeRangeText"
                                        } else {
                                            "$dayNameUpper · $lessonCountText"
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 2.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = summaryText,
                                                fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                                                fontSize = (9 + UiPreferencesManager.scheduleFontDeltaSp).sp,
                                                letterSpacing = 1.2.sp,
                                                color = ru.nya.nyeios.ui.theme.NierDim
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.FilterCenterFocus,
                                                    contentDescription = null,
                                                    tint = ru.nya.nyeios.ui.theme.NierDim,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                                Text(
                                                    text = if (uiState.schedule.isCached) stringResource(R.string.schedule_cache_badge) else stringResource(R.string.schedule_network_badge),
                                                    fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                                                    fontSize = 9.sp,
                                                    letterSpacing = 1.sp,
                                                    color = ru.nya.nyeios.ui.theme.NierDim
                                                )
                                            }
                                        }
                                    }

                                    itemsIndexed(lessons) { index, lesson ->
                                        if (index > 0) {
                                            val prevLesson = lessons[index - 1]
                                            ScheduleTransferItem(
                                                prevLesson = prevLesson,
                                                nextLesson = lesson,
                                                isToday = isDayToday
                                            )
                                        }

                                        val previousRoom = if (index > 0) {
                                            lessons.subList(0, index).lastOrNull { it.room.isNotBlank() }?.room
                                        } else {
                                            null
                                        }

                                        val cleanDate = currentDay.dateString.ifEmpty { (uiState as? ScheduleUiState.Success)?.schedule?.startDate.orEmpty() }
                                        val noteKey = remember(cleanDate, lesson.time, lesson.lessonNumber, lesson.subject) {
                                            notesRepo.buildKey(cleanDate, lesson.time, lesson.lessonNumber, lesson.subject)
                                        }
                                        val hasNote = notesMap[noteKey]?.hasVisibleContent == true

                                        LessonCard(
                                            lesson = lesson,
                                            scopeLabel = localizedLessonScopeLabel(
                                                lesson,
                                                uiState.schedule.group,
                                                dayIdx,
                                                flowState
                                            ),
                                            isToday = isDayToday,
                                            hasNote = hasNote,
                                            isNew = weekChanges?.isLessonMarked(
                                                dateString = currentDay.dateString,
                                                lessonNumber = ChangesDiff.normalizedLessonNumber(
                                                    lesson.lessonNumber,
                                                    lesson.time
                                                ),
                                                subgroup = lesson.subgroup
                                            ) == true,
                                            cardModifier = Modifier.onboardingTarget(OnboardingTargetId.LESSON_CARD, enabled = index == 0),
                                            noteButtonModifier = Modifier.onboardingTarget(OnboardingTargetId.LESSON_NOTE_BUTTON, enabled = index == 0),
                                            roomButtonModifier = Modifier.onboardingTarget(OnboardingTargetId.LESSON_ROOM_BUTTON, enabled = index == firstRoomIndex),
                                            onNoteClick = {
                                                activeNoteLesson = ScheduleActiveNoteLesson(
                                                    dateString = cleanDate,
                                                    lessonNumber = lesson.lessonNumber,
                                                    time = lesson.time,
                                                    subject = lesson.subject,
                                                    teacher = lesson.teacher
                                                )
                                            },
                                            onNoteLongClick = {
                                                previewNoteLesson = ScheduleActiveNoteLesson(
                                                    dateString = cleanDate,
                                                    lessonNumber = lesson.lessonNumber,
                                                    time = lesson.time,
                                                    subject = lesson.subject,
                                                    teacher = lesson.teacher
                                                )
                                            },
                                            onRoomClick = { room ->
                                                floorMapTargetRoom = room
                                                floorMapFromRoom = previousRoom
                                            }
                                        )
                                    }
                                    item {
                                        Spacer(modifier = Modifier.height(20.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                    }
                }
            }

        if (floorMapTargetRoom != null) {
            FloorMapBottomSheet(
                targetRoomQuery = floorMapTargetRoom!!,
                fromRoomQuery = floorMapFromRoom,
                onDismiss = {
                    floorMapTargetRoom = null
                    floorMapFromRoom = null
                }
            )
        }

        if (previewNoteLesson != null) {
            val noteLesson = previewNoteLesson!!
            LessonNotePreviewSheet(
                dateString = noteLesson.dateString,
                lessonNumber = noteLesson.lessonNumber,
                time = noteLesson.time,
                subject = noteLesson.subject,
                teacher = noteLesson.teacher,
                onDismiss = { previewNoteLesson = null },
                onEdit = {
                    val lessonToEdit = previewNoteLesson!!
                    previewNoteLesson = null
                    activeNoteLesson = lessonToEdit
                }
            )
        }

        if (activeNoteLesson != null) {
            val noteLesson = activeNoteLesson!!
            LessonNoteEditorScreen(
                dateString = noteLesson.dateString,
                lessonNumber = noteLesson.lessonNumber,
                time = noteLesson.time,
                subject = noteLesson.subject,
                teacher = noteLesson.teacher,
                onDismiss = { activeNoteLesson = null }
            )
        }
    }
}

@Composable
fun WeekNavigator(
    weekOffset: Int,
    uiState: ScheduleUiState,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit
) {
    val schedule = (uiState as? ScheduleUiState.Success)?.schedule
    val weekStr = stringResource(R.string.schedule_week_fmt, weekOffset)
    val dateSubtitle = if (schedule != null && schedule.startDate.isNotEmpty()) {
        "${schedule.startDate} – ${schedule.endDate} · $weekStr"
    } else {
        weekStr
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ru.nya.nyeios.ui.theme.NierPanel)
            .border(width = 1.dp, color = ru.nya.nyeios.ui.theme.NierBorderLight)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Prev button (square NieR button)
        Box(
            modifier = Modifier
                .size(28.dp)
                .background(ru.nya.nyeios.ui.theme.NierPanel)
                .border(1.dp, ru.nya.nyeios.ui.theme.NierDark)
                .clickable { onPrev() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "◀",
                fontSize = 11.sp,
                color = ru.nya.nyeios.ui.theme.NierDark,
                fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.clickable { onToday() }
        ) {
            Text(
                text = when (weekOffset) {
                    0 -> stringResource(R.string.schedule_current_week)
                    1 -> stringResource(R.string.schedule_next_week)
                    -1 -> stringResource(R.string.schedule_prev_week)
                    else -> stringResource(R.string.schedule_week_offset_fmt, weekOffset)
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                color = ru.nya.nyeios.ui.theme.NierDark,
                letterSpacing = 0.5.sp
            )
            Text(
                text = dateSubtitle,
                fontSize = 10.sp,
                fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                color = ru.nya.nyeios.ui.theme.NierDim
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Next button
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(ru.nya.nyeios.ui.theme.NierPanel)
                    .border(1.dp, ru.nya.nyeios.ui.theme.NierDark)
                    .clickable { onNext() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "▶",
                    fontSize = 11.sp,
                    color = ru.nya.nyeios.ui.theme.NierDark,
                    fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily
                )
            }
        }
    }
}

@Composable
fun localizedDayName(name: String): String {
    return when (name.trim().lowercase()) {
        "пн", "mon", "понедельник", "monday" -> stringResource(R.string.day_mon)
        "вт", "tue", "вторник", "tuesday" -> stringResource(R.string.day_tue)
        "ср", "wed", "среда", "wednesday" -> stringResource(R.string.day_wed)
        "чт", "thu", "четверг", "thursday" -> stringResource(R.string.day_thu)
        "пт", "fri", "пятница", "friday" -> stringResource(R.string.day_fri)
        "сб", "sat", "суббота", "saturday" -> stringResource(R.string.day_sat)
        "вс", "sun", "воскресенье", "sunday" -> stringResource(R.string.day_sun)
        else -> name.uppercase()
    }
}

@Composable
fun DaySelectorRow(
    days: List<DaySchedule>,
    selectedIndex: Int,
    remindersCount: Int = 0,
    weekChanges: WeekChanges? = null,
    onOpenReminders: () -> Unit = {},
    onSelectDay: (Int) -> Unit
) {
    if (days.isEmpty()) return

    // Воскресенье не содержит пар: его ячейка заменяется действием напоминаний
    // в той же позиции (1/7 ширины ряда). Индексы остальных дней сохраняются,
    // чтобы onSelectDay продолжал получать исходные индексы списка дней.
    val cells = remember(days) { DayRowCells.build(days) }
    if (cells.isEmpty()) return
    val safeSelectedIndex = selectedIndex.coerceIn(0, days.size - 1)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ru.nya.nyeios.ui.theme.NierPanel)
            .border(width = 1.dp, color = ru.nya.nyeios.ui.theme.NierDark)
    ) {
        cells.forEachIndexed { cellIndex, cell ->
            val showSeparator = cellIndex < cells.size - 1
            when (cell) {
                is DayRowCell.Day -> DayTab(
                    day = cell.day,
                    isSelected = cell.originalIndex == safeSelectedIndex,
                    isChanged = weekChanges?.isDayMarked(cell.day.dateString) == true,
                    showSeparator = showSeparator,
                    onClick = { onSelectDay(cell.originalIndex) }
                )

                DayRowCell.RemindersAction -> RemindersActionTab(
                    remindersCount = remindersCount,
                    showSeparator = showSeparator,
                    onClick = onOpenReminders
                )
            }
        }
    }
}

@Composable
private fun RowScope.DayTab(
    day: DaySchedule,
    isSelected: Boolean,
    isChanged: Boolean,
    showSeparator: Boolean,
    onClick: () -> Unit
) {
    val cleanDayDate = Regex("""(\d{1,2}\.\d{1,2})""").find(day.dateString.ifEmpty { day.dayTitle })?.value
        ?: day.dateString.take(5)
    val changesDescription = if (isChanged) stringResource(R.string.changes_day_cd) else null

    Box(
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp)
            .drawBehind {
                // Vertical separator between tabs
                if (showSeparator) {
                    drawLine(
                        color = ru.nya.nyeios.ui.theme.NierBorderLight,
                        start = Offset(size.width, 4f),
                        end = Offset(size.width, size.height - 4f),
                        strokeWidth = 1.dp.toPx()
                    )
                }
                // Active bottom indicator bar
                if (isSelected) {
                    drawRect(
                        color = ru.nya.nyeios.ui.theme.selectionAccent(),
                        topLeft = Offset(0f, size.height - 2.5.dp.toPx()),
                        size = androidx.compose.ui.geometry.Size(size.width, 2.5.dp.toPx())
                    )
                }
                // Today top indicator bar
                if (day.isToday) {
                    drawRect(
                        color = ru.nya.nyeios.ui.theme.selectionAccent(),
                        topLeft = Offset(0f, 0f),
                        size = androidx.compose.ui.geometry.Size(size.width, 2.5.dp.toPx())
                    )
                }
                // Unseen changes: a small square in the top-right corner. It lives in the
                // canvas so the tab metrics (text sizes, paddings) stay untouched.
                if (isChanged) {
                    val markerSize = 3.5.dp.toPx()
                    drawRect(
                        color = ru.nya.nyeios.ui.theme.NierGreen,
                        topLeft = Offset(size.width - markerSize - 4.dp.toPx(), 4.dp.toPx()),
                        size = androidx.compose.ui.geometry.Size(markerSize, markerSize)
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = localizedDayName(day.dayName),
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                fontSize = 11.sp,
                letterSpacing = 0.5.sp,
                color = if (isSelected) ru.nya.nyeios.ui.theme.NierDark else ru.nya.nyeios.ui.theme.NierDim
            )
            if (cleanDayDate.isNotEmpty()) {
                Text(
                    text = cleanDayDate,
                    fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                    fontSize = 9.sp,
                    color = if (isSelected) ru.nya.nyeios.ui.theme.NierBlue else ru.nya.nyeios.ui.theme.NierDim
                )
            }
        }
        // Semantics carrier for the canvas marker: a Canvas alone is invisible to TalkBack.
        if (changesDescription != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 4.dp)
                    .size(3.5.dp)
                    .clearAndSetSemantics { contentDescription = changesDescription }
            )
        }
    }
}

/**
 * Ячейка-таймер на месте воскресенья: открывает список напоминаний.
 * Бейдж показывает число будущих (ещё не сработавших) напоминаний.
 */
@Composable
private fun RowScope.RemindersActionTab(
    remindersCount: Int,
    showSeparator: Boolean,
    onClick: () -> Unit
) {
    val accent = ru.nya.nyeios.ui.theme.selectionAccent()
    val description = if (remindersCount > 0) {
        stringResource(R.string.reminders_day_cell_content_desc_count, remindersCount)
    } else {
        stringResource(R.string.reminders_day_cell_content_desc)
    }

    Box(
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .onboardingTarget(OnboardingTargetId.REMINDERS_CLOCK)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp)
            .drawBehind {
                if (showSeparator) {
                    drawLine(
                        color = ru.nya.nyeios.ui.theme.NierBorderLight,
                        start = Offset(size.width, 4f),
                        end = Offset(size.width, size.height - 4f),
                        strokeWidth = 1.dp.toPx()
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Иконка и счётчик стоят друг под другом, как «ПН / 16.11» в соседних
        // ячейках: бейдж поверх иконки перекрывал её и вылезал к краю ряда.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Timer,
                contentDescription = description,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            if (remindersCount > 0) {
                Text(
                    text = remindersCount.toString(),
                    fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = accent,
                    // Счётчик уже озвучен в contentDescription ячейки: не дублируем
                    // его в семантике отдельного текстового узла.
                    modifier = Modifier.clearAndSetSemantics { }
                )
            }
        }
    }
}

@Composable
fun ScheduleTransferItem(
    prevLesson: LessonItem,
    nextLesson: LessonItem,
    modifier: Modifier = Modifier,
    isToday: Boolean = false
) {
    val breakMinutes = remember(prevLesson.time, nextLesson.time) {
        LessonTimeUtils.computeBreakMinutes(prevLesson.time, nextLesson.time)
    } ?: 10L

    val mapReady by FloorMapRepository.initializedState.collectAsState()
    val routeInfo = remember(prevLesson.room, nextLesson.room, mapReady) {
        if (prevLesson.room.isNotBlank() && nextLesson.room.isNotBlank()) {
            val fromRoom = FloorMapRepository.findRoom(prevLesson.room)
            val toRoom = FloorMapRepository.findRoom(nextLesson.room)
            if (fromRoom != null && toRoom != null) {
                val route = FloorMapRepository.buildRoute(prevLesson.room, nextLesson.room)
                val distMeters = if (route != null) {
                    fun ptsDist(pts: List<Offset>): Float {
                        var d = 0f
                        for (i in 0 until pts.size - 1) {
                            val dx = pts[i + 1].x - pts[i].x
                            val dy = pts[i + 1].y - pts[i].y
                            d += kotlin.math.hypot(dx, dy)
                        }
                        return d
                    }
                    val px = if (route.isCrossFloor) {
                        ptsDist(route.fromFloorPoints) + ptsDist(route.toFloorPoints)
                    } else {
                        ptsDist(route.points)
                    }
                    (px * 0.11f).toInt().coerceAtLeast(10)
                } else null
                Triple(fromRoom.floor, toRoom.floor, distMeters)
            } else null
        } else null
    }

    val breakStr = stringResource(R.string.schedule_break_fmt, breakMinutes)
    val routeDetails = routeInfo?.let { (fromFloor, toFloor, distMeters) ->
        val floorStr = if (fromFloor == toFloor) {
            stringResource(R.string.schedule_floor_fmt, fromFloor)
        } else {
            stringResource(R.string.schedule_floor_transfer_fmt, fromFloor, toFloor)
        }
        if (distMeters != null) "$floorStr · ${stringResource(R.string.schedule_dist_fmt, distMeters)}" else floorStr
    }
    val transferText = if (routeDetails != null) {
        "$breakStr · $routeDetails"
    } else {
        breakStr
    }

    // Прогресс перерыва: виден только пока перерыв идёт, завершился — исчезает полностью.
    val breakProgress by produceState<LessonProgressInfo?>(
        initialValue = LessonTimeUtils.computeBreakProgress(prevLesson.time, nextLesson.time, isToday),
        key1 = prevLesson.time,
        key2 = nextLesson.time,
        key3 = isToday
    ) {
        value = LessonTimeUtils.computeBreakProgress(prevLesson.time, nextLesson.time, isToday)
        if (isToday) {
            while (true) {
                delay(1000L)
                value = LessonTimeUtils.computeBreakProgress(prevLesson.time, nextLesson.time, isToday)
            }
        }
    }
    val animatedBreakProgress by animateFloatAsState(
        targetValue = if (LessonTimeUtils.isBreakProgressVisible(breakProgress)) {
            breakProgress?.progress ?: 0f
        } else {
            0f
        },
        animationSpec = UiPreferencesManager.gated(tween(durationMillis = 500)),
        label = "break_progress"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp)
    ) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(18.dp)
                .background(ru.nya.nyeios.ui.theme.NierBorderLight)
        )
        Icon(
            imageVector = Icons.Default.Route,
            contentDescription = null,
            tint = ru.nya.nyeios.ui.theme.NierDim,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = transferText,
            fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
            fontSize = 9.sp,
            letterSpacing = 1.1.sp,
            color = ru.nya.nyeios.ui.theme.NierDim
        )
    }
    if (LessonTimeUtils.isBreakProgressVisible(breakProgress)) {
        val info = breakProgress
        val percent = ((info?.progress ?: 0f) * 100).roundToInt()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 30.dp, end = 8.dp, top = 3.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(ru.nya.nyeios.ui.theme.NierAmber.copy(alpha = 0.25f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedBreakProgress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(ru.nya.nyeios.ui.theme.NierAmber)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.lesson_progress_elapsed_fmt, info?.elapsedText.orEmpty()),
                    fontSize = 9.sp,
                    fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                    color = ru.nya.nyeios.ui.theme.NierDim
                )
                Text(
                    text = "$percent%",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                    color = ru.nya.nyeios.ui.theme.NierAmber
                )
                Text(
                    text = stringResource(R.string.lesson_progress_remaining_fmt, info?.remainingText.orEmpty()),
                    fontSize = 9.sp,
                    fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                    color = ru.nya.nyeios.ui.theme.NierDim
                )
            }
        }
    }
    }
}

@Composable
fun LessonCard(
    lesson: LessonItem,
    isToday: Boolean,
    scopeLabel: String? = null,
    hasNote: Boolean = false,
    isNew: Boolean = false,
    cardModifier: Modifier = Modifier,
    noteButtonModifier: Modifier = Modifier,
    roomButtonModifier: Modifier = Modifier,
    onNoteClick: () -> Unit = {},
    onNoteLongClick: () -> Unit = {},
    onRoomClick: (String) -> Unit = {}
) {
    val fontDelta = UiPreferencesManager.scheduleFontDeltaSp
    val borderWidth = UiPreferencesManager.borderWidth

    val progressInfo by produceState<LessonProgressInfo?>(
        initialValue = LessonTimeUtils.computeLessonProgress(lesson.time, isToday),
        key1 = lesson.time,
        key2 = isToday
    ) {
        while (true) {
            value = LessonTimeUtils.computeLessonProgress(lesson.time, isToday)
            delay(1000L)
        }
    }

    val isOngoing = progressInfo?.isOngoing == true
    val isFinished = progressInfo?.isFinished == true

    val animatedProgress by animateFloatAsState(
        targetValue = progressInfo?.progress ?: 0f,
        animationSpec = UiPreferencesManager.gated(tween(durationMillis = 500)),
        label = "lesson_progress"
    )

    val dotColor = when (lesson.type) {
        LessonType.LECTURE -> ru.nya.nyeios.ui.theme.NierBlue
        LessonType.SEMINAR, LessonType.PRACTICE -> ru.nya.nyeios.ui.theme.NierGreen
        LessonType.LAB -> ru.nya.nyeios.ui.theme.NierAmber
        LessonType.EXAM -> ru.nya.nyeios.ui.theme.NierRed
        LessonType.OTHER -> ru.nya.nyeios.ui.theme.NierPurple
    }

    // Split time into slot or bounds
    val timeParts = lesson.time.split("-").map { it.trim() }
    val startTime = timeParts.getOrNull(0) ?: lesson.time
    val endTime = timeParts.getOrNull(1) ?: ""

    Box(
        modifier = cardModifier
            .fillMaxWidth()
            .background(ru.nya.nyeios.ui.theme.NierPanelAlt)
            .border(
                width = if (isOngoing) (borderWidth + 0.5.dp) else borderWidth,
                color = UiPreferencesManager.borderColor(
                    if (isOngoing) ru.nya.nyeios.ui.theme.NierGreen else ru.nya.nyeios.ui.theme.NierBorderLight
                )
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Column: Time & Slot Info with right divider
                Box(
                    modifier = Modifier
                        .width(66.dp)
                        .drawBehind {
                            drawLine(
                                color = ru.nya.nyeios.ui.theme.NierBorderLight,
                                start = Offset(size.width, 0f),
                                end = Offset(size.width, size.height),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = startTime,
                            fontSize = (11 + fontDelta).sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                            color = ru.nya.nyeios.ui.theme.NierDark
                        )
                        if (endTime.isNotEmpty()) {
                            Text(
                                text = "–",
                                fontSize = 8.sp,
                                fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                                color = ru.nya.nyeios.ui.theme.NierDim
                            )
                            Text(
                                text = endTime,
                                fontSize = (10 + fontDelta).sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                                color = ru.nya.nyeios.ui.theme.NierDark
                            )
                        }
                        val displayLessonNumber = if (lesson.lessonNumber.isNotEmpty() && lesson.lessonNumber.toIntOrNull() in 1..8 && !lesson.lessonNumber.startsWith("0")) {
                            lesson.lessonNumber
                        } else {
                            ru.nya.nyeios.data.parser.ScheduleParser.inferLessonNumber(lesson.time)
                        }
                        if (displayLessonNumber.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.lesson_pair_fmt, displayLessonNumber),
                                fontSize = 8.sp,
                                fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                                color = ru.nya.nyeios.ui.theme.NierDim,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }

                // Right Column: Lesson Details
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Type Row + Live Badge
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(dotColor)
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = localizedLessonType(lesson.type).uppercase(),
                                    fontSize = (9 + fontDelta).sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                                    color = Color.White,
                                    letterSpacing = 0.8.sp
                                )
                            }
                            if (!scopeLabel.isNullOrEmpty()) {
                                Text(
                                    text = "· $scopeLabel",
                                    fontSize = 9.sp,
                                    fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                                    color = ru.nya.nyeios.ui.theme.NierDim
                                )
                            }
                            if (isFinished) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = ru.nya.nyeios.ui.theme.NierGreen,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isOngoing) {
                                Row(
                                    modifier = Modifier
                                        .background(ru.nya.nyeios.ui.theme.NierGreen.copy(alpha = 0.18f))
                                        .border(1.dp, ru.nya.nyeios.ui.theme.NierGreen)
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(4.dp)
                                            .clip(CircleShape)
                                            .background(ru.nya.nyeios.ui.theme.NierGreen)
                                    )
                                    Text(
                                        text = stringResource(R.string.lesson_now_badge),
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                                        color = ru.nya.nyeios.ui.theme.NierGreen,
                                        letterSpacing = 0.5.sp
                                    )
                                }
                            }

                            // Кнопка заметки к паре (Скриншот 1)
                            LessonNoteIconButton(
                                hasNote = hasNote,
                                modifier = noteButtonModifier,
                                onClick = onNoteClick,
                                onLongClick = onNoteLongClick
                            )
                        }
                    }

                    // Subject Name
                    Text(
                        text = lesson.subject,
                        fontSize = (12 + fontDelta).sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                        color = ru.nya.nyeios.ui.theme.NierDark,
                        lineHeight = (16 + fontDelta).sp
                    )

                    // Meta: Teacher & Room Badge
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = lesson.teacher.ifEmpty { stringResource(R.string.lesson_no_teacher) },
                            fontSize = (10 + fontDelta).sp,
                            fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                            color = ru.nya.nyeios.ui.theme.NierDim,
                            modifier = Modifier.weight(1f, fill = false),
                            maxLines = 1
                        )

                        if (lesson.room.isNotEmpty()) {
                            val isDotRoom = lesson.room.contains("ДО", ignoreCase = true) ||
                                    lesson.room.contains("ДОТ", ignoreCase = true) ||
                                    lesson.room.contains("ЭОР", ignoreCase = true)

                            val mapReady by FloorMapRepository.initializedState.collectAsState()
                            val roomObj = remember(lesson.room, mapReady) { FloorMapRepository.findRoom(lesson.room) }
                            val floorChar = stringResource(R.string.map_floor_label).take(1)
                            val roomBadgeText = if (roomObj != null && !isDotRoom) {
                                "${lesson.room} / ${roomObj.floor}$floorChar"
                            } else {
                                lesson.room
                            }

                            Box(
                                modifier = roomButtonModifier
                                    .background(if (isDotRoom) ru.nya.nyeios.ui.theme.NierHighlight else ru.nya.nyeios.ui.theme.NierDark)
                                    .clickable { onRoomClick(lesson.room) }
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LocationOn,
                                        contentDescription = null,
                                        tint = ru.nya.nyeios.ui.theme.NierBlue,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = roomBadgeText,
                                        fontSize = (10 + fontDelta).sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                                        color = ru.nya.nyeios.ui.theme.NierSelectionText
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom progress: будущая пара сегодня — 0% и «до начала: …», идущая — живой
            // процент, завершённая — полные 100%. Не сегодняшние пары прогресс не показывают.
            if (LessonTimeUtils.isLessonProgressVisible(progressInfo)) {
                val info = progressInfo
                val percent = ((info?.progress ?: animatedProgress) * 100).roundToInt()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.lesson_progress_elapsed_fmt, info?.elapsedText.orEmpty()),
                        fontSize = 9.5.sp,
                        fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                        color = ru.nya.nyeios.ui.theme.selectionAccent()
                    )
                    Text(
                        text = "$percent%",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                        color = ru.nya.nyeios.ui.theme.selectionAccent()
                    )
                    Text(
                        text = when {
                            info?.isFinished == true -> stringResource(R.string.lesson_finished)
                            // У будущей пары remainingText уже готовый: «До начала: …».
                            info?.isUpcoming == true -> info.remainingText
                            else -> stringResource(R.string.lesson_progress_remaining_fmt, info?.remainingText.orEmpty())
                        },
                        fontSize = 9.5.sp,
                        fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                        color = ru.nya.nyeios.ui.theme.selectionAccent()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, bottom = 6.dp)
                        .height(4.dp)
                        .background(ru.nya.nyeios.ui.theme.NierGreen.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedProgress.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(ru.nya.nyeios.ui.theme.NierGreen)
                    )
                }
            }
        }

        // «НОВОЕ»: маркер нерассмотренной пары. Оверлей поверх карточки, поэтому
        // вёрстка, высота и существующие бейджи/анимации не меняются.
        if (isNew) {
            val badgeDescription = stringResource(R.string.changes_lesson_cd)
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .background(ru.nya.nyeios.ui.theme.NierGreen.copy(alpha = 0.16f))
                    .border(1.dp, ru.nya.nyeios.ui.theme.NierGreen)
                    .clearAndSetSemantics { contentDescription = badgeDescription }
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .background(ru.nya.nyeios.ui.theme.NierGreen)
                )
                Text(
                    text = stringResource(R.string.changes_new_lesson_badge),
                    fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    letterSpacing = 0.8.sp,
                    color = ru.nya.nyeios.ui.theme.NierGreen
                )
            }
        }
    }
}

