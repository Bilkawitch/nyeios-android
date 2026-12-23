package ru.nya.nyeios.ui.notes.curriculum

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.nya.nyeios.R
import ru.nya.nyeios.data.model.CurriculumControlType
import ru.nya.nyeios.data.notes.CurriculumNotesRepository
import ru.nya.nyeios.ui.notes.common.LessonTagText
import ru.nya.nyeios.ui.notes.editor.RichTextFormatter
import ru.nya.nyeios.ui.theme.NierBorderLight
import ru.nya.nyeios.ui.theme.NierDark
import ru.nya.nyeios.ui.theme.NierDim
import ru.nya.nyeios.ui.theme.NierPanel
import ru.nya.nyeios.ui.theme.NierPanelAlt
import ru.nya.nyeios.ui.theme.NycCyan
import ru.nya.nyeios.ui.theme.NycMonoFamily
import ru.nya.nyeios.ui.theme.NycSansFamily
import ru.nya.nyeios.ui.theme.NycShapes
import ru.nya.nyeios.ui.theme.RajdhaniFamily
import ru.nya.nyeios.ui.theme.ShareTechMonoFamily
import ru.nya.nyeios.ui.theme.isNycModern
import ru.nya.nyeios.ui.theme.selectionAccent

/**
 * Всплывающее окно предпросмотра заметки к дисциплине БРС (долгое/обычное нажатие
 * на значок заметки в карточке предмета).
 *
 * Показывает отформатированный текст и метаданные предмета; кнопка «Открыть в
 * редакторе» не закрывает шторку сама — решение остаётся за вызывающим экраном.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurriculumNotePreviewSheet(
    termNum: Int,
    termTitle: String,
    subject: String,
    controlType: String,
    termBadgeText: String,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    controlCategory: CurriculumControlType = CurriculumControlType.OTHER
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val repository = remember { CurriculumNotesRepository.getInstance(context) }
    val notesMap by repository.notesFlow.collectAsState()

    val noteKey = remember(termNum, subject, controlCategory) {
        repository.keyFor(termNum, subject, controlCategory)
    }
    val note = notesMap[noteKey]
    val hasContent = note?.hasVisibleContent == true

    val isModern = isNycModern
    val sheetBg = if (isModern) Color(0xFF0E1622) else NierPanel
    val infoCardBg = if (isModern) Color(0xFF131D2B) else NierPanelAlt
    val noteBoxBg = if (isModern) Color(0xFF0C121B) else NierPanelAlt
    val textColor = if (isModern) Color(0xFFE2E8F0) else NierDark
    val mutedColor = if (isModern) Color(0xFF8899AC) else NierDim
    val accentColor = if (isModern) NycCyan else selectionAccent()
    val borderColor = if (isModern) Color(0xFF1F2E45) else NierBorderLight
    val buttonContentColor = if (isModern) Color(0xFF0A0F16) else NierPanel

    val sheetShape = if (isModern) {
        RoundedCornerShape(topStart = NycShapes.sheetTop, topEnd = NycShapes.sheetTop)
    } else {
        RoundedCornerShape(0.dp)
    }
    val infoCardShape = if (isModern) RoundedCornerShape(15.dp) else RoundedCornerShape(0.dp)
    val noteBoxShape = if (isModern) RoundedCornerShape(12.dp) else RoundedCornerShape(0.dp)
    val buttonShape = if (isModern) RoundedCornerShape(NycShapes.button) else RoundedCornerShape(0.dp)
    val badgeShape = if (isModern) RoundedCornerShape(6.dp) else RoundedCornerShape(0.dp)

    val titleFont = if (isModern) NycSansFamily else RajdhaniFamily
    val metaFont = if (isModern) NycMonoFamily else ShareTechMonoFamily

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        shape = sheetShape,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Заголовок шторки.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.NoteAlt,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.notes_preview_title),
                        fontFamily = titleFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        letterSpacing = if (isModern) 0.5.sp else 1.sp,
                        color = textColor
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = mutedColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Карточка предмета: семестр, дисциплина, тип контроля.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(infoCardShape)
                    .background(infoCardBg, infoCardShape)
                    .border(1.dp, borderColor, infoCardShape)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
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
                    if (controlType.isNotBlank()) {
                        Text(
                            text = controlType,
                            fontFamily = metaFont,
                            fontSize = 9.sp,
                            color = mutedColor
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

                if (termTitle.isNotBlank() && termTitle != termBadgeText) {
                    Text(
                        text = termTitle,
                        fontFamily = metaFont,
                        fontSize = 9.sp,
                        color = mutedColor
                    )
                }
            }

            // Отформатированный текст заметки либо пустое состояние.
            if (hasContent && note != null) {
                val rawText = note.rawText.orEmpty()
                if (rawText.isNotBlank()) {
                    val formatted = remember(rawText) {
                        RichTextFormatter.htmlToAnnotatedString(rawText)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp, max = 260.dp)
                            .clip(noteBoxShape)
                            .background(noteBoxBg, noteBoxShape)
                            .border(1.dp, borderColor, noteBoxShape)
                            .padding(12.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = formatted,
                            fontFamily = titleFont,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = textColor
                        )
                    }
                }
                note.subjectTag?.let { tag ->
                    LessonTagText(
                        tag = tag,
                        accentColor = accentColor,
                        modifier = Modifier.fillMaxWidth(),
                        fontSize = 10
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.notes_preview_empty),
                        fontFamily = metaFont,
                        fontSize = 11.sp,
                        color = mutedColor
                    )
                    Text(
                        text = stringResource(R.string.notes_preview_empty_hint),
                        fontFamily = metaFont,
                        fontSize = 9.sp,
                        color = mutedColor.copy(alpha = 0.7f)
                    )
                }
            }

            // Действие: открыть редактор. Вызывающий код читает своё состояние
            // внутри onEdit до его очистки, поэтому шторка сама не закрывается.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(buttonShape)
                    .background(accentColor, buttonShape)
                    .clickable(role = Role.Button) { onEdit() }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        tint = buttonContentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.notes_preview_edit_btn),
                        fontFamily = titleFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = if (isModern) 0.5.sp else 1.sp,
                        color = buttonContentColor
                    )
                }
            }
        }
    }
}
