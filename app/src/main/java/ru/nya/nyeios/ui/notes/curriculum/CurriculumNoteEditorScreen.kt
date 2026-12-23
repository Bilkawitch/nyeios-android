package ru.nya.nyeios.ui.notes.curriculum

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatClear
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import ru.nya.nyeios.R
import ru.nya.nyeios.data.model.CurriculumControlType
import ru.nya.nyeios.data.notes.CurriculumNote
import ru.nya.nyeios.data.notes.CurriculumNotesRepository
import ru.nya.nyeios.data.notes.LessonTag
import ru.nya.nyeios.ui.notes.common.LessonTagText
import ru.nya.nyeios.ui.notes.editor.rememberRichTextEditorState
import ru.nya.nyeios.ui.theme.NierBg
import ru.nya.nyeios.ui.theme.NierBorderLight
import ru.nya.nyeios.ui.theme.NierDark
import ru.nya.nyeios.ui.theme.NierDim
import ru.nya.nyeios.ui.theme.NierPanel
import ru.nya.nyeios.ui.theme.NierPanelAlt
import ru.nya.nyeios.ui.theme.NierSelectionText
import ru.nya.nyeios.ui.theme.NycCyan
import ru.nya.nyeios.ui.theme.NycMonoFamily
import ru.nya.nyeios.ui.theme.NycSansFamily
import ru.nya.nyeios.ui.theme.NycShapes
import ru.nya.nyeios.ui.theme.RajdhaniFamily
import ru.nya.nyeios.ui.theme.ShareTechMonoFamily
import ru.nya.nyeios.ui.theme.isNycModern
import ru.nya.nyeios.ui.theme.selectionAccent

/**
 * Полноэкранный редактор заметки к дисциплине БРС.
 *
 * Только форматированный текст: тулбар из 9 кнопок (жирный, курсив, подчёркивание,
 * выделение, маркированный и нумерованный списки, очистка стиля, отмена/повтор).
 * Без фотографий, напоминаний и общих заметок. Автосохранение происходит при
 * нажатии «Назад», «Готово», системной кнопке назад и при уходе с экрана.
 */
@Composable
fun CurriculumNoteEditorScreen(
    termNum: Int,
    termTitle: String,
    subject: String,
    controlType: String,
    editorTitle: String,
    termBadgeText: String,
    onDismiss: () -> Unit,
    controlCategory: CurriculumControlType = CurriculumControlType.OTHER
) {
    val context = LocalContext.current
    val repository = remember { CurriculumNotesRepository.getInstance(context) }
    val noteKey = remember(termNum, subject, controlCategory) {
        repository.keyFor(termNum, subject, controlCategory)
    }
    // Предмет может смениться на лету: сохраняем только под исходным ключом.
    val launchedNoteKey = remember { noteKey }

    val existingNote = remember(noteKey) { repository.getNote(noteKey) }
    val initialRawText = remember(noteKey) { existingNote?.rawText ?: "" }
    var saved by remember(noteKey) { mutableStateOf(false) }

    val isModern = isNycModern
    val editorHighlightColor = if (isModern) {
        NycCyan.copy(alpha = 0.35f)
    } else {
        Color(0xFFEAB308).copy(alpha = 0.35f)
    }
    val editorState = rememberRichTextEditorState(
        initialRawText = initialRawText,
        highlightColor = editorHighlightColor,
        noteKey = noteKey
    )
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    fun saveCurrent() {
        if (saved) return
        if (noteKey != launchedNoteKey) return
        saved = true
        val note = CurriculumNote(
            key = launchedNoteKey,
            termNum = termNum,
            termTitle = termTitle,
            subject = subject,
            controlType = controlType,
            controlCategory = controlCategory,
            rawText = editorState.toRawHtml(),
            plainSnippet = editorState.toPlainSnippet(),
            updatedAt = System.currentTimeMillis()
        )
        if (!note.hasVisibleContent) {
            repository.deleteNote(launchedNoteKey)
        } else {
            repository.saveNote(note)
        }
    }

    val saveRef = rememberUpdatedState(newValue = { saveCurrent() })
    DisposableEffect(Unit) {
        onDispose { saveRef.value() }
    }
    BackHandler {
        if (imeVisible) {
            keyboardController?.hide()
        } else {
            saveCurrent()
            onDismiss()
        }
    }

    val bgCanvas = if (isModern) Color(0xFF080C14) else NierBg
    val panelBg = if (isModern) Color(0xFF131D2B) else NierPanel
    val cardBg = if (isModern) Color(0xFF131D2B) else NierPanelAlt
    val wellBg = if (isModern) Color(0xFF0C121B) else NierPanelAlt
    val textColor = if (isModern) Color(0xFFE2E8F0) else NierDark
    val mutedColor = if (isModern) Color(0xFF8899AC) else NierDim
    val accentColor = if (isModern) NycCyan else selectionAccent()
    val borderColor = if (isModern) Color(0xFF1F2E45) else NierBorderLight

    val headerShape = if (isModern) {
        RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
    } else {
        RoundedCornerShape(0.dp)
    }
    val cardShape = if (isModern) RoundedCornerShape(NycShapes.card) else RoundedCornerShape(0.dp)
    val wellShape = if (isModern) RoundedCornerShape(12.dp) else RoundedCornerShape(0.dp)
    val toolbarShape = if (isModern) RoundedCornerShape(12.dp) else RoundedCornerShape(0.dp)
    val doneShape = if (isModern) RoundedCornerShape(NycShapes.button) else RoundedCornerShape(0.dp)
    val badgeShape = if (isModern) RoundedCornerShape(6.dp) else RoundedCornerShape(0.dp)
    val titleFont = if (isModern) NycSansFamily else RajdhaniFamily
    val metaFont = if (isModern) NycMonoFamily else ShareTechMonoFamily
    val doneContentColor = if (isModern) Color(0xFF0F172A) else NierSelectionText

    val subjectTag = remember(subject) { LessonTag.fromSubject(subject) }

    Dialog(
        onDismissRequest = {
            saveCurrent()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgCanvas)
                .statusBarsPadding()
                .imePadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Шапка: Назад, заголовок редактора БРС и Готово.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(headerShape)
                        .background(panelBg, headerShape)
                        .border(1.dp, borderColor, headerShape)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = {
                                saveCurrent()
                                onDismiss()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                tint = textColor
                            )
                        }
                        Column(modifier = Modifier.padding(start = 4.dp, end = 8.dp)) {
                            Text(
                                text = editorTitle,
                                fontSize = 10.sp,
                                fontFamily = metaFont,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = if (isModern) 0.5.sp else 1.sp,
                                color = accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subject,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = titleFont,
                                color = textColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(doneShape)
                            .background(accentColor, doneShape)
                            .clickable(role = Role.Button) {
                                saveCurrent()
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = doneContentColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.notes_editor_done),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = titleFont,
                                color = doneContentColor,
                                letterSpacing = 1.sp
                            )
                        }
                    }
                }

                // Тулбар форматирования: 9 кнопок с тап-таргетами 48dp.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(if (isModern) 6.dp else 0.dp)
                        .clip(toolbarShape)
                        .background(panelBg, toolbarShape)
                        .border(width = 1.dp, color = borderColor, shape = toolbarShape)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CurriculumEditorToolbarButton(
                        icon = Icons.Default.FormatBold,
                        title = stringResource(R.string.notes_toolbar_bold),
                        isActive = editorState.isBoldSelected,
                        accentColor = accentColor,
                        textColor = textColor,
                        mutedColor = mutedColor
                    ) { editorState.toggleBold() }
                    CurriculumEditorToolbarButton(
                        icon = Icons.Default.FormatItalic,
                        title = stringResource(R.string.notes_toolbar_italic),
                        isActive = editorState.isItalicSelected,
                        accentColor = accentColor,
                        textColor = textColor,
                        mutedColor = mutedColor
                    ) { editorState.toggleItalic() }
                    CurriculumEditorToolbarButton(
                        icon = Icons.Default.FormatUnderlined,
                        title = stringResource(R.string.notes_toolbar_underline),
                        isActive = editorState.isUnderlineSelected,
                        accentColor = accentColor,
                        textColor = textColor,
                        mutedColor = mutedColor
                    ) { editorState.toggleUnderline() }
                    CurriculumEditorToolbarButton(
                        icon = Icons.Default.FormatColorFill,
                        title = stringResource(R.string.notes_toolbar_highlight),
                        isActive = editorState.isHighlightSelected,
                        accentColor = accentColor,
                        textColor = textColor,
                        mutedColor = mutedColor
                    ) { editorState.toggleHighlight() }
                    CurriculumToolbarDivider(borderColor)
                    CurriculumEditorToolbarButton(
                        icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                        title = stringResource(R.string.notes_toolbar_bullet),
                        isActive = false,
                        accentColor = accentColor,
                        textColor = textColor,
                        mutedColor = mutedColor
                    ) { editorState.toggleBulletList() }
                    CurriculumEditorToolbarButton(
                        icon = Icons.Default.FormatListNumbered,
                        title = stringResource(R.string.notes_toolbar_numbered),
                        isActive = false,
                        accentColor = accentColor,
                        textColor = textColor,
                        mutedColor = mutedColor
                    ) { editorState.toggleNumberedList() }
                    CurriculumEditorToolbarButton(
                        icon = Icons.Default.FormatClear,
                        title = stringResource(R.string.notes_toolbar_clear),
                        isActive = false,
                        accentColor = accentColor,
                        textColor = textColor,
                        mutedColor = mutedColor
                    ) { editorState.clearFormatting() }
                    CurriculumToolbarDivider(borderColor)
                    CurriculumEditorToolbarButton(
                        icon = Icons.AutoMirrored.Filled.Undo,
                        title = stringResource(R.string.notes_toolbar_undo),
                        isActive = false,
                        accentColor = accentColor,
                        textColor = textColor,
                        mutedColor = mutedColor,
                        enabled = editorState.canUndo
                    ) { editorState.undo() }
                    CurriculumEditorToolbarButton(
                        icon = Icons.AutoMirrored.Filled.Redo,
                        title = stringResource(R.string.notes_toolbar_redo),
                        isActive = false,
                        accentColor = accentColor,
                        textColor = textColor,
                        mutedColor = mutedColor,
                        enabled = editorState.canRedo
                    ) { editorState.redo() }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "text") {
                        BasicTextField(
                            value = editorState.textFieldValue,
                            onValueChange = { editorState.onValueChange(it) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 220.dp)
                                .clip(cardShape)
                                .background(cardBg, cardShape)
                                .border(1.dp, borderColor, cardShape)
                                .padding(14.dp)
                                .focusRequester(focusRequester),
                            textStyle = TextStyle(
                                color = textColor,
                                fontSize = 14.sp,
                                fontFamily = titleFont,
                                lineHeight = 20.sp
                            ),
                            cursorBrush = SolidColor(accentColor),
                            decorationBox = { inner ->
                                if (editorState.textFieldValue.text.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.notes_editor_placeholder),
                                        fontSize = 14.sp,
                                        fontFamily = titleFont,
                                        color = mutedColor.copy(alpha = 0.65f),
                                        lineHeight = 20.sp
                                    )
                                }
                                inner()
                            }
                        )
                    }

                    item(key = "meta") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(wellShape)
                                .background(wellBg, wellShape)
                                .border(1.dp, borderColor, wellShape)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (termBadgeText.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .clip(badgeShape)
                                        .background(accentColor.copy(alpha = if (isModern) 0.12f else 0.10f), badgeShape)
                                        .border(1.dp, accentColor.copy(alpha = 0.55f), badgeShape)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = termBadgeText,
                                        fontFamily = metaFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp,
                                        letterSpacing = if (isModern) 0.5.sp else 0.8.sp,
                                        color = accentColor
                                    )
                                }
                            }
                            Text(
                                text = subject,
                                fontFamily = titleFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = textColor
                            )
                            if (controlType.isNotBlank()) {
                                Text(
                                    text = controlType,
                                    fontFamily = metaFont,
                                    fontSize = 10.sp,
                                    color = mutedColor
                                )
                            }
                        }
                    }

                    if (subjectTag != null) {
                        item(key = "tag") {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(borderColor)
                                )
                                LessonTagText(
                                    tag = subjectTag,
                                    accentColor = accentColor,
                                    modifier = Modifier.fillMaxWidth(),
                                    fontSize = 10
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        delay(150)
        focusRequester.requestFocus()
    }
}

@Composable
private fun CurriculumToolbarDivider(color: Color) {
    Box(
        modifier = Modifier
            .height(20.dp)
            .width(1.dp)
            .background(color)
    )
}

@Composable
private fun CurriculumEditorToolbarButton(
    icon: ImageVector,
    title: String,
    isActive: Boolean,
    accentColor: Color,
    textColor: Color,
    mutedColor: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val isModern = isNycModern
    val btnShape = if (isModern) RoundedCornerShape(9.dp) else RoundedCornerShape(0.dp)
    val bg = if (isActive) accentColor.copy(alpha = 0.20f) else Color.Transparent
    val border = if (isActive) accentColor else Color.Transparent
    val tint = when {
        !enabled -> mutedColor.copy(alpha = 0.35f)
        isActive -> accentColor
        else -> textColor
    }

    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(btnShape)
            .background(bg, btnShape)
            .border(1.dp, border, btnShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}
