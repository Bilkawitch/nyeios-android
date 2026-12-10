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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.nya.nyeios.R
import ru.nya.nyeios.ui.language.AppLanguage
import ru.nya.nyeios.ui.language.LanguageManager
import ru.nya.nyeios.ui.language.LanguageTypewriterManager
import ru.nya.nyeios.ui.theme.NierBorderLight
import ru.nya.nyeios.ui.theme.NierDark
import ru.nya.nyeios.ui.theme.NierPanel
import ru.nya.nyeios.ui.theme.NycCyan
import ru.nya.nyeios.ui.theme.NierThemeMode
import ru.nya.nyeios.ui.theme.RajdhaniFamily
import ru.nya.nyeios.ui.theme.ThemeManager
import ru.nya.nyeios.ui.theme.UiPreferencesManager
import ru.nya.nyeios.ui.theme.applyThemeWithRestart
import ru.nya.nyeios.ui.theme.isNycModern

private enum class SettingsMenuAction(val labelRes: Int, val icon: ImageVector) {
    MAIN(R.string.settings_menu_main, Icons.Filled.Home),
    THEME(R.string.settings_menu_theme, Icons.Filled.Palette),
    LANGUAGE(R.string.settings_menu_language, Icons.Filled.Language),
    VERSION(R.string.settings_menu_version, Icons.Filled.Description),
    SCORE_HISTORY(R.string.settings_menu_score_history, Icons.Filled.History),
    TEACHER_SEARCH(R.string.teacher_search_title, Icons.Filled.Search)
}

/**
 * Шторка настроек: выезжает снизу поверх текущего таба по тапу «Настройки»
 * в нижнем баре. NyC — отдельно стоящие баблы, YoRHa — монолитные прямоугольники.
 * Тема/Язык открывают панель слева поверх шторки (без описаний опций).
 */
@Composable
fun SettingsMenuSheet(
    onDismiss: () -> Unit,
    onOpenRoute: (SettingsRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    var panel by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler {
        if (panel != null) panel = null else onDismiss()
    }

    fun onAction(action: SettingsMenuAction) {
        when (action) {
            SettingsMenuAction.MAIN -> onOpenRoute(SettingsRoute.MAIN)
            SettingsMenuAction.VERSION -> onOpenRoute(SettingsRoute.VERSION)
            SettingsMenuAction.SCORE_HISTORY -> onOpenRoute(SettingsRoute.SCORE_HISTORY)
            SettingsMenuAction.TEACHER_SEARCH -> onOpenRoute(SettingsRoute.TEACHER_SEARCH)
            SettingsMenuAction.THEME -> panel = "THEME"
            SettingsMenuAction.LANGUAGE -> panel = "LANGUAGE"
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.38f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (panel != null) panel = null else onDismiss()
                }
        )
        if (isNycModern) {
            NycSettingsMenuList(
                onAction = ::onAction,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        } else {
            LegacySettingsMenuList(
                onAction = ::onAction,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
        AnimatedVisibility(
            visible = panel != null,
            enter = slideInHorizontally(
                initialOffsetX = { -it },
                animationSpec = UiPreferencesManager.gated(tween(280, easing = FastOutSlowInEasing))
            ) + fadeIn(
                animationSpec = UiPreferencesManager.gated(tween(220, easing = FastOutSlowInEasing))
            )
        ) {
            panel?.let { kind ->
                SettingsOptionPanel(kind = kind, onClose = { panel = null })
            }
        }
    }
}

@Composable
private fun menuEntrance(index: Int): Boolean {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    return shown
}

@Composable
private fun NycSettingsMenuList(
    onAction: (SettingsMenuAction) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SettingsMenuAction.entries.forEachIndexed { index, action ->
            AnimatedVisibility(
                visible = menuEntrance(index),
                enter = slideInVertically(
                    initialOffsetY = { it / 3 },
                    animationSpec = UiPreferencesManager.gated(
                        tween(260, delayMillis = index * 35, easing = FastOutSlowInEasing)
                    )
                ) + fadeIn(
                    animationSpec = UiPreferencesManager.gated(
                        tween(200, delayMillis = index * 35, easing = FastOutSlowInEasing)
                    )
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.verticalGradient(colors = listOf(Color(0xFF182334), Color(0xFF101927)))
                        )
                        .border(1.dp, Color(150, 185, 235, alpha = 28), RoundedCornerShape(18.dp))
                        .clickable { onAction(action) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(NycCyan.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(action.icon, contentDescription = null, tint = NycCyan, modifier = Modifier.size(20.dp))
                    }
                    Text(
                        text = stringResource(action.labelRes),
                        color = Color(0xFFDBE4F0),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 14.dp).weight(1f)
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color(0xFF5B6A7E),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LegacySettingsMenuList(
    onAction: (SettingsMenuAction) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(NierDark))
        Column(modifier = Modifier.background(NierPanel)) {
            SettingsMenuAction.entries.forEachIndexed { index, action ->
                AnimatedVisibility(
                    visible = menuEntrance(index),
                    enter = slideInVertically(
                        initialOffsetY = { it / 4 },
                        animationSpec = UiPreferencesManager.gated(
                            tween(240, delayMillis = index * 30, easing = FastOutSlowInEasing)
                        )
                    ) + fadeIn(
                        animationSpec = UiPreferencesManager.gated(
                            tween(180, delayMillis = index * 30, easing = FastOutSlowInEasing)
                        )
                    )
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .clickable { onAction(action) }
                                .padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                action.icon,
                                contentDescription = null,
                                tint = NierDark,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = stringResource(action.labelRes).uppercase(),
                                color = NierDark,
                                fontFamily = RajdhaniFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                letterSpacing = 0.8.sp,
                                modifier = Modifier.padding(start = 14.dp)
                            )
                        }
                        if (index != SettingsMenuAction.entries.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(NierBorderLight)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsOptionPanel(kind: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val modern = isNycModern
    val panelBg = if (modern) Color(0xFF0D141F) else NierPanel
    val title = if (kind == "THEME") {
        stringResource(R.string.settings_menu_theme)
    } else {
        stringResource(R.string.settings_menu_language)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.25f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onClose() }
        )
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .fillMaxWidth(0.72f)
                .background(panelBg)
                .padding(horizontal = 18.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                color = if (modern) NycCyan else NierDark,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            if (kind == "THEME") {
                val currentTheme = ThemeManager.currentTheme
                NierThemeMode.entries.forEach { mode ->
                    val label = stringResource(
                        when (mode) {
                            NierThemeMode.REGULAR -> R.string.theme_regular_title
                            NierThemeMode.NIGHT -> R.string.theme_night_title
                            NierThemeMode.BLACK -> R.string.theme_black_title
                            NierThemeMode.RETRO -> R.string.theme_retro_title
                            NierThemeMode.NYC_MODERN -> R.string.theme_nyc_title
                        }
                    )
                    OptionRow(
                        label = label,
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
                            AppLanguage.SYSTEM -> R.string.language_system_title
                            AppLanguage.RU -> R.string.language_ru_title
                            AppLanguage.EN -> R.string.language_en_title
                        }
                    )
                    OptionRow(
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
}

@Composable
private fun OptionRow(
    label: String,
    selected: Boolean,
    modern: Boolean,
    onClick: () -> Unit
) {
    val accent = if (modern) NycCyan else NierDark
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (modern) Modifier.clip(RoundedCornerShape(12.dp)) else Modifier
            )
            .background(if (selected) accent.copy(alpha = 0.16f) else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = if (modern) Color(0xFFDBE4F0) else NierDark,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp))
        }
    }
}
