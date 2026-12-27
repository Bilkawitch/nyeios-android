package ru.nya.nyeios.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.nya.nyeios.R
import ru.nya.nyeios.data.model.WeekSchedule
import ru.nya.nyeios.data.update.AppVersionProvider
import ru.nya.nyeios.ui.export.SchedulePdfExportResult
import ru.nya.nyeios.ui.export.isFailure
import ru.nya.nyeios.ui.export.rememberSchedulePdfExport
import ru.nya.nyeios.ui.export.schedulePdfExportResultText
import ru.nya.nyeios.ui.history.TransferResult
import ru.nya.nyeios.ui.history.isFailure
import ru.nya.nyeios.ui.history.rememberScoreHistoryTransfer
import ru.nya.nyeios.ui.history.transferResultText
import ru.nya.nyeios.ui.language.AppLanguage
import ru.nya.nyeios.ui.language.LanguageManager
import ru.nya.nyeios.ui.language.LanguageTypewriterManager
import ru.nya.nyeios.ui.theme.NierBorderLight
import ru.nya.nyeios.ui.theme.NierBlue
import ru.nya.nyeios.ui.theme.NierBg
import ru.nya.nyeios.ui.theme.NierDark
import ru.nya.nyeios.ui.theme.NierPanel
import ru.nya.nyeios.ui.theme.NierThemeMode
import ru.nya.nyeios.ui.theme.NycCyan
import ru.nya.nyeios.ui.theme.RajdhaniFamily
import ru.nya.nyeios.ui.theme.ThemeManager
import ru.nya.nyeios.ui.theme.UiPreferencesManager
import ru.nya.nyeios.ui.theme.applyThemeWithRestart
import ru.nya.nyeios.ui.theme.isNycModern
import ru.nya.nyeios.ui.theme.appRectShape

private enum class SettingsMenuAction(val labelRes: Int, val icon: ImageVector) {
    MAIN(R.string.settings_menu_main, Icons.Filled.Home),
    THEME(R.string.settings_menu_theme, Icons.Filled.Palette),
    LANGUAGE(R.string.settings_menu_language, Icons.Filled.Language),
    VERSION(R.string.settings_menu_version, Icons.Filled.Description),
    SCORE_HISTORY(R.string.settings_menu_score_history, Icons.Filled.History),
    SCHEDULE_EXPORT(R.string.settings_menu_schedule_export, Icons.Filled.PictureAsPdf),
    SHARE(R.string.settings_menu_share, Icons.Filled.QrCode2),
    TEACHER_SEARCH(R.string.teacher_search_title, Icons.Filled.PersonSearch)
}

/**
 * Шторка настроек: плавающая панель справа поверх текущего таба (тап по кнопке
 * «Настройки» в нижнем баре). Тема/Язык открывают панель опций слева от меню
 * (без описаний), выбранный пункт подсвечен и указывает на панель треугольником.
 */
@Composable
fun SettingsMenuSheet(
    onDismiss: () -> Unit,
    onOpenRoute: (SettingsRoute) -> Unit,
    currentSchedule: WeekSchedule? = null,
    modifier: Modifier = Modifier
) {
    // Не saveable: повторное открытие шторки должно начинать без открытой панели.
    var panel by remember { mutableStateOf<String?>(null) }
    BackHandler {
        if (panel != null) panel = null else onDismiss()
    }

    fun onAction(action: SettingsMenuAction) {
        when (action) {
            SettingsMenuAction.MAIN -> onOpenRoute(SettingsRoute.MAIN)
            SettingsMenuAction.VERSION -> onOpenRoute(SettingsRoute.VERSION)
            SettingsMenuAction.SCORE_HISTORY -> panel = "SCORE"
            SettingsMenuAction.SCHEDULE_EXPORT -> panel = "SCHEDULE"
            SettingsMenuAction.SHARE -> onOpenRoute(SettingsRoute.SHARE)
            SettingsMenuAction.TEACHER_SEARCH -> onOpenRoute(SettingsRoute.TEACHER_SEARCH)
            SettingsMenuAction.THEME -> panel = "THEME"
            SettingsMenuAction.LANGUAGE -> panel = "LANGUAGE"
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Прозрачный слой закрытия: фон не затемняем, клик вне панелей закрывает.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (panel != null) panel = null else onDismiss()
                }
        )
        if (isNycModern) {
            NycSettingsMenuPanel(
                panel = panel,
                onAction = ::onAction,
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        } else {
            LegacySettingsMenuPanel(
                panel = panel,
                onAction = ::onAction,
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }
        AnimatedVisibility(
            visible = panel != null,
            modifier = Modifier.align(Alignment.TopStart),
            enter = slideInHorizontally(
                initialOffsetX = { -it / 2 },
                animationSpec = UiPreferencesManager.gated(tween(280, easing = FastOutSlowInEasing))
            ) + fadeIn(
                animationSpec = UiPreferencesManager.gated(tween(220, easing = FastOutSlowInEasing))
            )
        ) {
            panel?.let { kind ->
                val index = when (kind) {
                    "THEME" -> 1
                    "LANGUAGE" -> 2
                    "SCHEDULE" -> 5
                    else -> 4
                }
                val itemHeight = if (isNycModern) 62.dp else 56.dp
                val menuHeight = 52.dp + itemHeight * SettingsMenuAction.entries.size
                val menuTop = (maxHeight - menuHeight).coerceAtLeast(0.dp)
                val topPad = when (kind) {
                    "SCORE" -> (menuTop + 40.dp + itemHeight * index + itemHeight - 190.dp).coerceAtLeast(8.dp)
                    "SCHEDULE" -> (menuTop + 40.dp + itemHeight * index + itemHeight - 180.dp).coerceAtLeast(8.dp)
                    else -> (menuTop + 40.dp + itemHeight * index - 20.dp).coerceAtLeast(8.dp)
                }
                Box(
                    modifier = Modifier
                        .padding(start = 8.dp, top = topPad)
                        .heightIn(max = (maxHeight - topPad - 8.dp).coerceAtLeast(120.dp))
                ) {
                    SettingsOptionPanel(
                        kind = kind,
                        currentSchedule = currentSchedule,
                        onClose = { panel = null }
                    )
                }
            }
        }
    }
}

@Composable
private fun menuEntranceShown(): Boolean {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    return shown
}

@Composable
private fun MenuPanelHeader(modern: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Filled.Settings,
            contentDescription = null,
            tint = if (modern) Color(0xFF9FB2C8) else NierDark,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = stringResource(R.string.tab_settings),
            color = if (modern) Color(0xFFDBE4F0) else NierDark,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 9.dp)
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .height(1.dp)
            .background(if (modern) Color(150, 185, 235, alpha = 22) else NierBorderLight)
    )
}

@Composable
private fun NycSettingsMenuPanel(
    panel: String?,
    onAction: (SettingsMenuAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val version = remember { "v" + AppVersionProvider.getVersionName(context) }
    val shown = menuEntranceShown()
    AnimatedVisibility(
        visible = shown,
        modifier = modifier,
        enter = slideInHorizontally(
            initialOffsetX = { it / 3 },
            animationSpec = UiPreferencesManager.gated(tween(280, easing = FastOutSlowInEasing))
        ) + fadeIn(animationSpec = UiPreferencesManager.gated(tween(220, easing = FastOutSlowInEasing)))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.52f)
                .clip(RoundedCornerShape(topStart = 18.dp))
                .background(Color(0xFF0C1320))
                .border(1.dp, Color(150, 185, 235, alpha = 30), RoundedCornerShape(topStart = 18.dp))
                .navigationBarsPadding()
                .padding(bottom = 10.dp)
        ) {
            MenuPanelHeader(modern = true)
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                SettingsMenuAction.entries.forEachIndexed { index, action ->
                    val isPanelItem = (action == SettingsMenuAction.THEME && panel == "THEME") ||
                        (action == SettingsMenuAction.LANGUAGE && panel == "LANGUAGE") ||
                        (action == SettingsMenuAction.SCORE_HISTORY && panel == "SCORE") ||
                        (action == SettingsMenuAction.SCHEDULE_EXPORT && panel == "SCHEDULE")
                    Box {
                        if (isPanelItem) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .offset(x = (-6).dp)
                                    .size(13.dp)
                                    .rotate(45f)
                                    .background(NycCyan)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isPanelItem) NycCyan.copy(alpha = 0.16f)
                                    else Color(0xFF131E2E)
                                )
                                .border(
                                    width = if (isPanelItem) 1.5.dp else 1.dp,
                                    color = if (isPanelItem) NycCyan else Color(150, 185, 235, alpha = 26),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { onAction(action) }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                action.icon,
                                contentDescription = null,
                                tint = if (isPanelItem) NycCyan else Color(0xFFAFC3DA),
                                modifier = Modifier.size(20.dp)
                            )
                            Column(
                                modifier = Modifier.padding(start = 10.dp).weight(1f)
                            ) {
                                Text(
                                    text = stringResource(action.labelRes),
                                    color = if (isPanelItem) NycCyan else Color(0xFFDBE4F0),
                                    fontSize = 14.5.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2
                                )
                                if (action == SettingsMenuAction.VERSION) {
                                    Text(
                                        text = version,
                                        color = Color(0xFF71859E),
                                        fontSize = 10.5.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = if (isPanelItem) NycCyan else Color(0xFF5B6A7E),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegacySettingsMenuPanel(
    panel: String?,
    onAction: (SettingsMenuAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val version = remember { "v" + AppVersionProvider.getVersionName(context) }
    val shown = menuEntranceShown()
    AnimatedVisibility(
        visible = shown,
        modifier = modifier,
        enter = slideInHorizontally(
            initialOffsetX = { it / 3 },
            animationSpec = UiPreferencesManager.gated(tween(280, easing = FastOutSlowInEasing))
        ) + fadeIn(animationSpec = UiPreferencesManager.gated(tween(220, easing = FastOutSlowInEasing)))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.52f)
                // YoRHa: фон шторки = общий фон приложения (NierBg, светлее), строки-кнопки — NierPanel.
                // Обводка 1.dp — как у плашки «Текущая неделя».
                .background(NierBg)
                .border(width = 1.dp, color = NierDark, shape = appRectShape())
                .navigationBarsPadding()
                .padding(bottom = 10.dp)
        ) {
            MenuPanelHeader(modern = false)
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsMenuAction.entries.forEach { action ->
                    val isPanelItem = (action == SettingsMenuAction.THEME && panel == "THEME") ||
                        (action == SettingsMenuAction.LANGUAGE && panel == "LANGUAGE") ||
                        (action == SettingsMenuAction.SCORE_HISTORY && panel == "SCORE") ||
                        (action == SettingsMenuAction.SCHEDULE_EXPORT && panel == "SCHEDULE")
                    Box {
                        if (isPanelItem) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .offset(x = (-6).dp)
                                    .size(13.dp)
                                    .rotate(45f)
                                    .background(NierBlue)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isPanelItem) NierBlue.copy(alpha = 0.18f) else NierPanel)
                                .border(
                                    width = if (isPanelItem) 1.5.dp else 1.dp,
                                    color = if (isPanelItem) NierBlue else NierDark,
                                    shape = appRectShape()
                                )
                                .clickable { onAction(action) }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                action.icon,
                                contentDescription = null,
                                tint = if (isPanelItem) NierBlue else NierDark,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(
                                modifier = Modifier.padding(start = 10.dp).weight(1f)
                            ) {
                                Text(
                                    text = stringResource(action.labelRes),
                                    color = if (isPanelItem) NierBlue else NierDark,
                                    fontFamily = RajdhaniFamily,
                                    fontSize = 14.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.4.sp,
                                    maxLines = 2
                                )
                                if (action == SettingsMenuAction.VERSION) {
                                    Text(
                                        text = version,
                                        color = NierDark.copy(alpha = 0.55f),
                                        fontSize = 10.5.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = if (isPanelItem) NierBlue else NierDark.copy(alpha = 0.6f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsOptionPanel(
    kind: String,
    currentSchedule: WeekSchedule?,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val modern = isNycModern
    val title = when (kind) {
        "THEME" -> stringResource(R.string.settings_menu_panel_theme)
        "SCORE" -> stringResource(R.string.settings_menu_score_history)
        "SCHEDULE" -> stringResource(R.string.settings_menu_schedule_export)
        else -> stringResource(R.string.settings_menu_panel_language)
    }
    var historyStatus by remember { mutableStateOf<TransferResult?>(null) }
    val historyTransfer = rememberScoreHistoryTransfer { historyStatus = it }
    var schedulePdfStatus by remember { mutableStateOf<SchedulePdfExportResult?>(null) }
    val schedulePdfExport = rememberSchedulePdfExport(currentSchedule) { schedulePdfStatus = it }
    val shape = if (modern) RoundedCornerShape(16.dp) else appRectShape()

    Column(
        modifier = Modifier
            .fillMaxWidth(0.46f)
            .verticalScroll(rememberScrollState())
            .clip(shape)
            .background(if (modern) Color(0xFF0C1320) else NierBg)
            .border(
                width = 1.dp,
                color = if (modern) Color(150, 185, 235, alpha = 34) else NierDark,
                shape = shape
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                color = if (modern) Color(0xFF9FB2C8) else NierDark.copy(alpha = 0.75f),
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
                    .background(if (modern) Color(150, 185, 235, alpha = 22) else NierBorderLight)
            )
        }
        if (kind == "SCORE") {
            Text(
                text = stringResource(R.string.settings_history_desc),
                color = if (modern) Color(0xFF8794A7) else NierDark.copy(alpha = 0.7f),
                fontSize = 12.5.sp,
                lineHeight = 16.sp
            )
            ScoreActionRow(
                icon = Icons.Filled.Download,
                label = stringResource(R.string.settings_history_export),
                enabled = !historyTransfer.isBusy,
                modern = modern,
                onClick = historyTransfer.export
            )
            ScoreActionRow(
                icon = Icons.Filled.Upload,
                label = stringResource(R.string.settings_history_import),
                enabled = !historyTransfer.isBusy,
                modern = modern,
                onClick = historyTransfer.import
            )
            val statusResult = historyStatus
            if (statusResult != null) {
                val statusText = transferResultText(statusResult)
                if (statusText != null) {
                    Text(
                        text = statusText,
                        color = if (statusResult.isFailure) Color(0xFFF26D6D) else if (modern) NycCyan else NierBlue,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        } else if (kind == "SCHEDULE") {
            Text(
                text = stringResource(R.string.settings_schedule_export_desc),
                color = if (modern) Color(0xFF8794A7) else NierDark.copy(alpha = 0.7f),
                fontSize = 12.5.sp,
                lineHeight = 16.sp
            )
            ScoreActionRow(
                icon = Icons.Filled.PictureAsPdf,
                label = stringResource(R.string.settings_schedule_export_action),
                enabled = !schedulePdfExport.isBusy,
                modern = modern,
                onClick = schedulePdfExport.export
            )
            val statusResult = schedulePdfStatus
            if (statusResult != null) {
                val statusText = schedulePdfExportResultText(statusResult)
                if (statusText != null) {
                    Text(
                        text = statusText,
                        color = if (statusResult.isFailure) Color(0xFFF26D6D) else if (modern) NycCyan else NierBlue,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        } else if (kind == "THEME") {
            val currentTheme = ThemeManager.currentTheme
            NierThemeMode.entries.forEach { mode ->
                OptionRadioRow(
                    label = mode.title,
                    selected = currentTheme == mode,
                    modern = modern,
                    onClick = {
                        if (mode == NierThemeMode.NYC_MODERN) {
                            ThemeManager.setTheme(context, mode)
                        } else {
                            applyThemeWithRestart(context, mode)
                        }
                        onClose()
                    }
                )
            }
        } else {
            val currentLanguage = LanguageManager.currentLanguage
            AppLanguage.entries.forEach { language ->
                val label = stringResource(
                    when (language) {
                        AppLanguage.SYSTEM -> R.string.settings_menu_lang_system
                        AppLanguage.RU -> R.string.language_ru_title
                        AppLanguage.EN -> R.string.language_en_title
                    }
                )
                OptionRadioRow(
                    label = label,
                    selected = currentLanguage == language,
                    modern = modern,
                    onClick = {
                        LanguageTypewriterManager.triggerLanguageChange(context, language)
                        onClose()
                    }
                )
            }
        }
    }
}

@Composable
private fun OptionRadioRow(
    label: String,
    selected: Boolean,
    modern: Boolean,
    onClick: () -> Unit
) {
    val accent = if (modern) NycCyan else NierBlue
    val shape = if (modern) RoundedCornerShape(12.dp) else appRectShape()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.16f) else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (selected) accent else if (modern) Color(150, 185, 235, alpha = 26) else NierDark.copy(alpha = 0.65f),
                shape = shape
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) accent else if (modern) Color(0xFF8FA3BC) else NierDark.copy(alpha = 0.7f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
            }
        }
        Text(
            text = label,
            color = if (modern) Color(0xFFDBE4F0) else NierDark,
            fontSize = 13.5.sp,
            lineHeight = 16.sp,
            maxLines = 1,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}

@Composable
private fun ScoreActionRow(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    modern: Boolean,
    onClick: () -> Unit
) {
    val accent = if (modern) NycCyan else NierBlue
    val shape = if (modern) RoundedCornerShape(12.dp) else appRectShape()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(
                width = 1.dp,
                color = if (modern) Color(150, 185, 235, alpha = 26) else NierDark.copy(alpha = 0.65f),
                shape = shape
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (enabled) accent else if (modern) Color(0xFF5B6A7E) else NierDark.copy(alpha = 0.4f),
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            color = if (enabled) (if (modern) Color(0xFFDBE4F0) else NierDark)
            else if (modern) Color(0xFF5B6A7E) else NierDark.copy(alpha = 0.4f),
            fontSize = 13.5.sp,
            lineHeight = 16.sp,
            maxLines = 1,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}
