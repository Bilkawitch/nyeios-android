package ru.nya.nyeios.ui.curriculum

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Grade
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import ru.nya.nyeios.R
import ru.nya.nyeios.data.changes.CurriculumChanges
import ru.nya.nyeios.data.changes.ScoreChange
import ru.nya.nyeios.data.curriculum.UpcomingAssessment
import ru.nya.nyeios.data.curriculum.UpcomingAssessmentMatcher
import ru.nya.nyeios.data.model.WeekSchedule
import ru.nya.nyeios.data.notes.CurriculumNotesRepository
import ru.nya.nyeios.ui.common.localizeErrorMessage
import ru.nya.nyeios.ui.common.localizedUpcomingAssessmentText
import ru.nya.nyeios.ui.history.YoRhaScoreHistorySheet
import ru.nya.nyeios.ui.notes.LessonNoteIconButton
import ru.nya.nyeios.ui.notes.curriculum.CurriculumNoteEditorScreen
import ru.nya.nyeios.ui.notes.curriculum.CurriculumNotePreviewSheet
import ru.nya.nyeios.ui.onboarding.OnboardingTargetId
import ru.nya.nyeios.ui.onboarding.onboardingTarget
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.nya.nyeios.ui.theme.selectionAccent
import ru.nya.nyeios.data.model.CurriculumControlType
import ru.nya.nyeios.data.model.CurriculumSubject
import ru.nya.nyeios.data.model.CurriculumTerm
import ru.nya.nyeios.data.model.CurriculumUiState
import java.time.LocalDate
import ru.nya.nyeios.ui.theme.LabAmber
import ru.nya.nyeios.ui.theme.LabAmberBg
import ru.nya.nyeios.ui.theme.LectureBlue
import ru.nya.nyeios.ui.theme.LectureBlueBg
import ru.nya.nyeios.ui.theme.LiveBadgeColor
import ru.nya.nyeios.ui.theme.ObsidianCard
import ru.nya.nyeios.ui.theme.ObsidianSurface
import ru.nya.nyeios.ui.theme.OtherPurple
import ru.nya.nyeios.ui.theme.OtherPurpleBg
import ru.nya.nyeios.ui.theme.PracticeGreen
import ru.nya.nyeios.ui.theme.PracticeGreenBg
import ru.nya.nyeios.ui.theme.TextMuted
import ru.nya.nyeios.ui.theme.TextPrimary
import ru.nya.nyeios.ui.theme.TextSecondary
import ru.nya.nyeios.ui.theme.UiAnimatedVisibility
import ru.nya.nyeios.ui.theme.UiPreferencesManager

@Composable
fun CurriculumScreen(
    uiState: CurriculumUiState,
    onSelectTerm: (Int) -> Unit,
    onRefresh: () -> Unit,
    onOpenLogin: () -> Unit,
    changes: CurriculumChanges = CurriculumChanges(),
    weeklyGains: Map<Triple<Int, String, String>, Double> = emptyMap(),
    currentWeekSchedule: WeekSchedule? = null,
    modifier: Modifier = Modifier
) {
    var showHistory by rememberSaveable { mutableStateOf(false) }

    val context = LocalContext.current
    val notesRepository = remember { CurriculumNotesRepository.getInstance(context) }
    val notesMap by notesRepository.notesFlow.collectAsState()
    var activeNoteTarget by remember { mutableStateOf<YoRHaNoteTarget?>(null) }
    var previewNoteTarget by remember { mutableStateOf<YoRHaNoteTarget?>(null) }

    // Активный семестр нужен и для шапки, и для полноэкранной истории, поэтому
    // вычисляем его на уровне экрана, а не внутри ветки Success.
    val activeTermNum: Int? = (uiState as? CurriculumUiState.Success)?.let { success ->
        (success.terms.firstOrNull { it.termNum == success.selectedTermNum }
            ?: success.terms.firstOrNull())?.termNum
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onboardingTarget(OnboardingTargetId.CURRICULUM_AREA)
    ) {
        when (uiState) {
            is CurriculumUiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = LectureBlue)
                        Text(
                            text = stringResource(R.string.curriculum_loading),
                            color = TextMuted,
                            fontSize = 14.sp
                        )
                    }
                }
            }

            CurriculumUiState.NotLoggedIn -> {
                // Content is obscured by LoginFullscreenGate in MainActivity
                Box(modifier = Modifier.fillMaxSize())
            }

            is CurriculumUiState.Error -> {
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

            is CurriculumUiState.Success -> {
                if (uiState.terms.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(text = "🎓", fontSize = 40.sp)
                            Text(
                                text = stringResource(R.string.curriculum_empty_title),
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = TextPrimary
                            )
                            Text(
                                text = stringResource(R.string.curriculum_empty_desc),
                                color = TextMuted,
                                fontSize = 14.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                } else {
                    val activeTerm = uiState.terms.firstOrNull { it.termNum == uiState.selectedTermNum }
                        ?: uiState.terms.first()
                    val today = LocalDate.now()
                    val upcomingBySubject = remember(activeTerm, uiState.terms, currentWeekSchedule, today) {
                        UpcomingAssessmentMatcher.matchForTerm(activeTerm, uiState.terms, currentWeekSchedule)
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        // Semester selector tabs row
                        CurriculumTermsBar(
                            terms = uiState.terms,
                            selectedTermNum = activeTerm.termNum,
                            changes = changes,
                            onSelectTerm = onSelectTerm
                        )

                        // Statistics summary card
                        CurriculumStatsHeader(
                            term = activeTerm,
                            onOpenHistory = { showHistory = true }
                        )

                        // Subjects list
                        if (activeTerm.subjects.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.curriculum_empty_term),
                                    color = TextMuted,
                                    fontSize = 14.sp,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = UiPreferencesManager.listSpace(8.dp)),
                                verticalArrangement = Arrangement.spacedBy(UiPreferencesManager.listSpace(10.dp))
                            ) {
                                itemsIndexed(activeTerm.subjects) { index, subject ->
                                    val noteKey = notesRepository.keyFor(
                                        activeTerm.termNum,
                                        subject.subject,
                                        subject.controlCategory
                                    )
                                    CurriculumSubjectCard(
                                        subject = subject,
                                        termNum = activeTerm.termNum,
                                        weeklyGain = weeklyGains[Triple(activeTerm.termNum, subject.subject, subject.controlType)],
                                        scoreChanges = changes.forTerm(activeTerm.termNum)
                                            ?.forSubject(subject.subject, subject.controlType)
                                            .orEmpty(),
                                        upcomingAssessment = upcomingBySubject[Pair(subject.subject, subject.controlType)],
                                        hasNote = notesMap[noteKey]?.hasVisibleContent == true,
                                        onNoteClick = {
                                            activeNoteTarget = YoRHaNoteTarget(activeTerm.termNum, activeTerm.termTitle, subject)
                                        },
                                        onNoteLongClick = {
                                            previewNoteTarget = YoRHaNoteTarget(activeTerm.termNum, activeTerm.termTitle, subject)
                                        },
                                        modifier = Modifier.onboardingTarget(
                                            OnboardingTargetId.CURRICULUM_GRADES,
                                            enabled = index == 0
                                        )
                                    )
                                }
                                item {
                                    Spacer(modifier = Modifier.height(24.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Полноэкранная история баллов: оверлей поверх контента вкладки БРС.
        if (showHistory) {
            YoRhaScoreHistorySheet(
                onDismiss = { showHistory = false },
                initialTermNum = activeTermNum
            )
        }

        if (previewNoteTarget != null) {
            val target = previewNoteTarget!!
            CurriculumNotePreviewSheet(
                termNum = target.termNum,
                termTitle = target.termTitle,
                subject = target.subject.subject,
                controlType = target.subject.controlType,
                termBadgeText = stringResource(R.string.semester_fmt, target.termNum),
                onDismiss = { previewNoteTarget = null },
                onEdit = {
                    val toEdit = previewNoteTarget!!
                    previewNoteTarget = null
                    activeNoteTarget = toEdit
                },
                controlCategory = target.subject.controlCategory
            )
        }

        if (activeNoteTarget != null) {
            val target = activeNoteTarget!!
            CurriculumNoteEditorScreen(
                termNum = target.termNum,
                termTitle = target.termTitle,
                subject = target.subject.subject,
                controlType = target.subject.controlType,
                editorTitle = stringResource(R.string.curriculum_notes_editor_title),
                termBadgeText = stringResource(R.string.semester_fmt, target.termNum),
                onDismiss = { activeNoteTarget = null },
                controlCategory = target.subject.controlCategory
            )
        }
    }
}

private data class YoRHaNoteTarget(
    val termNum: Int,
    val termTitle: String,
    val subject: CurriculumSubject
)

@Composable
fun CurriculumTermsBar(
    terms: List<CurriculumTerm>,
    selectedTermNum: Int,
    changes: CurriculumChanges = CurriculumChanges(),
    onSelectTerm: (Int) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .background(ru.nya.nyeios.ui.theme.NierPanel)
            .border(1.dp, ru.nya.nyeios.ui.theme.NierBorderLight)
            .padding(vertical = 8.dp),
        contentPadding = PaddingValues(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(terms) { term ->
            val isSelected = term.termNum == selectedTermNum
            val hasChanges = changes.forTerm(term.termNum)?.hasChanges == true
            Box(
                modifier = Modifier
                    .background(if (isSelected) ru.nya.nyeios.ui.theme.NierBlue else ru.nya.nyeios.ui.theme.NierPanelAlt)
                    .border(
                        1.dp,
                        if (isSelected) ru.nya.nyeios.ui.theme.NierBlue else ru.nya.nyeios.ui.theme.NierBorder
                    )
                    .clickable { onSelectTerm(term.termNum) }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.semester_fmt, term.termNum),
                    color = if (isSelected) Color.White else ru.nya.nyeios.ui.theme.NierDim,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                    fontSize = 11.sp
                )
                // Непрочитанные изменения баллов в семестре: квадратный маркер в углу чипа.
                // Оверлей, поэтому размеры чипа и отступы ряда не меняются.
                if (hasChanges) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 2.dp, end = 2.dp)
                            .size(4.dp)
                            .background(ru.nya.nyeios.ui.theme.NierGreen)
                    )
                }
            }
        }
    }
}

@Composable
fun CurriculumStatsHeader(
    term: CurriculumTerm,
    onOpenHistory: () -> Unit = {}
) {
    val totalSubjects = term.subjects.size
    val examsCount = term.subjects.count { it.controlCategory == CurriculumControlType.EXAM }
    val passedCount = totalSubjects - examsCount

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ru.nya.nyeios.ui.theme.NierPanel)
            .border(1.dp, ru.nya.nyeios.ui.theme.NierBorderLight)
            .padding(vertical = 6.dp, horizontal = 10.dp)
            // Кнопке истории нужна высота карточки, а карточкам — прежние пропорции:
            // IntrinsicSize.Min растягивает кнопку по фактической высоте строки, при
            // этом 44dp гарантируют минимальный тап-таргет даже на мелком шрифте.
            .heightIn(min = 44.dp)
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatCard(
            title = stringResource(R.string.curriculum_stat_subjects),
            count = totalSubjects.toString(),
            color = ru.nya.nyeios.ui.theme.NierDark,
            modifier = Modifier.weight(1f)
        )
        StatCard(
            title = stringResource(R.string.curriculum_stat_tests),
            count = passedCount.toString(),
            color = ru.nya.nyeios.ui.theme.NierGreen,
            modifier = Modifier.weight(1f)
        )
        StatCard(
            title = stringResource(R.string.curriculum_stat_exams),
            count = examsCount.toString(),
            color = ru.nya.nyeios.ui.theme.NierRed,
            modifier = Modifier.weight(1f)
        )
        HistoryButton(
            onClick = onOpenHistory,
            modifier = Modifier
                .width(52.dp)
                .fillMaxHeight()
        )
    }
}

/**
 * Кнопка «История» рядом со сводкой БРС: иконка + мелкая подпись, рамка 1dp и
 * 0dp скруглений (YoRHa). Всё содержимое озвучивается одной contentDescription,
 * чтобы TalkBack не читал иконку и подпись по отдельности.
 */
@Composable
private fun HistoryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val description = stringResource(R.string.curriculum_history_cd)

    Box(
        modifier = modifier
            .onboardingTarget(OnboardingTargetId.CURRICULUM_HISTORY)
            .background(ru.nya.nyeios.ui.theme.NierPanelAlt)
            .border(1.dp, ru.nya.nyeios.ui.theme.NierBorderLight)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.clearAndSetSemantics { contentDescription = description },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Timeline,
                contentDescription = null,
                tint = ru.nya.nyeios.ui.theme.NierDark,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(R.string.curriculum_history_button).uppercase(),
                fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 8.sp,
                letterSpacing = 0.3.sp,
                color = ru.nya.nyeios.ui.theme.NierDim,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StatCard(
    title: String,
    count: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = count,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                color = color
            )
            Text(
                text = title.uppercase(),
                fontSize = 8.sp,
                letterSpacing = 0.5.sp,
                fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                color = ru.nya.nyeios.ui.theme.NierDim
            )
        }
    }
}

@Composable
fun CurriculumSubjectCard(
    subject: CurriculumSubject,
    /** Семестр, к которому относятся переданные [scoreChanges] (контекст карточки). */
    termNum: Int = 0,
    /** Непросмотренные изменения баллов предмета из diff-движка; пусто — блока нет. */
    scoreChanges: List<ScoreChange> = emptyList(),
    /** Средняя прибавка баллов в неделю по истории; null — данных мало, покажем прочерк. */
    weeklyGain: Double? = null,
    upcomingAssessment: UpcomingAssessment? = null,
    hasNote: Boolean = false,
    onNoteClick: () -> Unit = {},
    onNoteLongClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(false) }
    val isUpcoming = upcomingAssessment != null

    val (ctrlColor, ctrlBg) = when (subject.controlCategory) {
        CurriculumControlType.EXAM -> Pair(ru.nya.nyeios.ui.theme.NierRed, ru.nya.nyeios.ui.theme.NierRed.copy(alpha = 0.15f))
        CurriculumControlType.GRADED_TEST -> Pair(ru.nya.nyeios.ui.theme.NierAmber, ru.nya.nyeios.ui.theme.NierAmber.copy(alpha = 0.15f))
        CurriculumControlType.TEST -> Pair(ru.nya.nyeios.ui.theme.NierGreen, ru.nya.nyeios.ui.theme.NierGreen.copy(alpha = 0.15f))
        CurriculumControlType.COURSEWORK -> Pair(ru.nya.nyeios.ui.theme.NierPurple, ru.nya.nyeios.ui.theme.NierPurple.copy(alpha = 0.15f))
        CurriculumControlType.OTHER -> Pair(ru.nya.nyeios.ui.theme.NierBlue, ru.nya.nyeios.ui.theme.NierBlue.copy(alpha = 0.15f))
    }

    val gradeText = subject.grade.trim()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(ru.nya.nyeios.ui.theme.NierPanelAlt)
            .background(
                if (isUpcoming) ru.nya.nyeios.ui.theme.NierRed.copy(alpha = 0.09f) else Color.Transparent
            )
            .border(
                width = if (isUpcoming) 1.5.dp else 1.dp,
                color = if (isUpcoming) ru.nya.nyeios.ui.theme.NierRed else ru.nya.nyeios.ui.theme.NierBorderLight
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header Row: Control type badge, Subject name, Score and Arrow
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Control Type Badge
                Box(
                    modifier = Modifier
                        .background(ctrlBg)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = subject.controlType,
                        color = ctrlColor,
                        fontSize = 9.sp,
                        fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Subject Name
                Text(
                    text = subject.subject,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                    color = if (isUpcoming) ru.nya.nyeios.ui.theme.NierRed else ru.nya.nyeios.ui.theme.NierDark,
                    modifier = Modifier.weight(1f)
                )

                // Кнопка заметки к предмету: короткий тап — редактор, долгий — превью.
                LessonNoteIconButton(
                    hasNote = hasNote,
                    accentColor = selectionAccent(),
                    onClick = onNoteClick,
                    onLongClick = onNoteLongClick,
                    contentDescription = stringResource(R.string.curriculum_notes_button_cd),
                    touchSize = 44.dp,
                    boxSize = 24.dp
                )

                // Score / Grade display. Для зачёта/экзамена/диф. зачёта балл показывается
                // как «N\M»: нынешний балл по прежнему приоритету UI и нужный для
                // целевой оценки из настроек. Без балла N = 0 — цель видна с самого начала.
                val targetScore = ru.nya.nyeios.data.model.CurriculumScoreRules.targetScoreFor(
                    subject,
                    UiPreferencesManager.targetGrade
                )
                val scorePrimary = ru.nya.nyeios.data.model.CurriculumScoreRules.primaryScore(subject)
                    ?: if (targetScore != null) "0" else null

                val scorePointsStr = stringResource(R.string.curriculum_score_points)
                val scoreLabel = when {
                    targetScore != null -> "\\$targetScore"
                    subject.finalRating.isNotBlank() && subject.finalRating != "0" -> "/100"
                    subject.currentScore.isNotBlank() && subject.currentScore != "0" -> scorePointsStr
                    else -> ""
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (gradeText.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .background(ctrlColor.copy(alpha = 0.12f))
                                .border(0.5.dp, ctrlColor)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = gradeText,
                                color = ctrlColor,
                                fontSize = 9.sp,
                                fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (scorePrimary != null) {
                        // Целевой балл M («\51») на YoRHa-теме выделяем сильнее обычного
                        // суффикса: крупнее и акцентным синим вместо приглушённого.
                        val isTargetLabel = targetScore != null
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = scorePrimary,
                                color = ru.nya.nyeios.ui.theme.NierDark,
                                fontSize = if (isTargetLabel) 13.sp else 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily
                            )
                            if (scoreLabel.isNotEmpty()) {
                                Text(
                                    text = scoreLabel,
                                    color = if (isTargetLabel) ru.nya.nyeios.ui.theme.NierBlue else ru.nya.nyeios.ui.theme.NierDim,
                                    fontSize = if (isTargetLabel) 11.sp else 8.sp,
                                    fontWeight = if (isTargetLabel) FontWeight.Bold else FontWeight.Normal,
                                    fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
                                    modifier = Modifier.padding(bottom = if (isTargetLabel) 2.dp else 1.dp)
                                )
                            }
                        }
                    } else if (gradeText.isEmpty()) {
                        Text(
                            text = "—",
                            color = ru.nya.nyeios.ui.theme.NierDim,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily
                        )
                    }

                    Text(
                        text = if (isExpanded) "▲" else "▼",
                        color = ru.nya.nyeios.ui.theme.NierDim,
                        fontSize = 9.sp
                    )
                }
            }

            // Непросмотренные изменения баллов: компактная полоса «старое → новое» сразу
            // под строкой оценок. При пустом списке блок не рисуется и карточка выглядит
            // ровно как раньше.
            if (scoreChanges.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ru.nya.nyeios.ui.theme.NierPanel)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    scoreChanges.forEach { change ->
                        ScoreDeltaRow(change = change)
                    }
                }
            }

            // Expanded details block
            UiAnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ru.nya.nyeios.ui.theme.NierPanel)
                        .border(1.dp, ru.nya.nyeios.ui.theme.NierBorderLight)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (upcomingAssessment != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ru.nya.nyeios.ui.theme.NierRed.copy(alpha = 0.14f))
                                .border(1.dp, ru.nya.nyeios.ui.theme.NierRed)
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = localizedUpcomingAssessmentText(upcomingAssessment),
                                fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = ru.nya.nyeios.ui.theme.NierRed
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    BrsDetailRow(label = stringResource(R.string.curriculum_detail_current_score), value = subject.currentScore.ifEmpty { "0" })
                    if (subject.currentRating.isNotBlank()) {
                        BrsDetailRow(label = stringResource(R.string.curriculum_detail_current_rating), value = subject.currentRating)
                    }
                    if (subject.termRating.isNotBlank()) {
                        BrsDetailRow(label = stringResource(R.string.curriculum_detail_term_rating), value = subject.termRating)
                    }
                    BrsDetailRow(
                        label = stringResource(R.string.curriculum_weekly_gain_label),
                        value = weeklyGain?.let { ru.nya.nyeios.data.history.ScoreHistoryValues.formatWeeklyGain(it) } ?: "—"
                    )
                    BrsDetailRow(label = stringResource(R.string.curriculum_detail_exam_score), value = subject.examScore.ifEmpty { "0" })
                    BrsDetailRow(label = stringResource(R.string.curriculum_detail_final_rating), value = if (subject.finalRating.isNotBlank() && subject.finalRating != "0") subject.finalRating else "—", isHighlight = true)
                    if (gradeText.isNotEmpty()) {
                        BrsDetailRow(label = stringResource(R.string.curriculum_detail_final_grade), value = gradeText, isHighlight = true)
                    }
                }
            }
        }
    }
}


/**
 * Одна дельта БРС в стиле YoRHa: старое значение красным, стрелка, новое — зелёным.
 * Пустое значение показывается прочерком. Строка целиком озвучивается одной
 * contentDescription, чтобы TalkBack не читал цвета по отдельности.
 */
@Composable
private fun ScoreDeltaRow(change: ScoreChange) {
    val dash = stringResource(R.string.eios_health_value_dash)
    val oldText = change.oldValue.ifEmpty { dash }
    val newText = change.newValue.ifEmpty { dash }
    val description = stringResource(R.string.changes_score_delta_cd, oldText, newText)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = oldText,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
            color = ru.nya.nyeios.ui.theme.NierRed
        )
        Text(
            text = "→",
            fontSize = 11.sp,
            fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
            color = ru.nya.nyeios.ui.theme.NierDim
        )
        Text(
            text = newText,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily,
            color = ru.nya.nyeios.ui.theme.NierGreen
        )
    }
}

@Composable
fun BrsDetailRow(
    label: String,
    value: String,
    isHighlight: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = if (isHighlight) TextPrimary else TextMuted
        )
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = if (isHighlight) FontWeight.Bold else FontWeight.SemiBold,
            color = if (isHighlight) LectureBlue else TextPrimary
        )
    }
}
