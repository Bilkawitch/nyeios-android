package ru.nya.nyeios

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import ru.nya.nyeios.ui.theme.appPillShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import ru.nya.nyeios.ui.language.LanguageManager
import ru.nya.nyeios.ui.language.LanguageTypewriterManager
import ru.nya.nyeios.ui.language.typewriterText
import ru.nya.nyeios.ui.theme.UiPreferencesManager
import ru.nya.nyeios.ui.theme.rememberUiInfiniteTransition
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import ru.nya.nyeios.data.changes.ChangesRepository
import ru.nya.nyeios.data.autoupdate.AutoUpdateRunner
import ru.nya.nyeios.data.reminders.ReminderPermissions
import ru.nya.nyeios.data.update.AppVersionProvider
import ru.nya.nyeios.ui.notifications.NotificationPermissionBanner
import ru.nya.nyeios.ui.notifications.shouldShowNotificationPermissionBanner
import ru.nya.nyeios.data.model.CurriculumUiState
import ru.nya.nyeios.data.model.FeedUiState
import ru.nya.nyeios.data.model.ScheduleUiState
import ru.nya.nyeios.ui.auth.LoginBottomSheet
import ru.nya.nyeios.ui.auth.NycLoginBottomSheet
import ru.nya.nyeios.ui.auth.NycLoginGate
import ru.nya.nyeios.ui.auth.LoginFullscreenGate
import ru.nya.nyeios.ui.autoupdate.AutoUpdateSheet
import ru.nya.nyeios.ui.autoupdate.NycAutoUpdateSheet
import ru.nya.nyeios.ui.history.NycScoreHistorySheet
import ru.nya.nyeios.ui.history.YoRhaScoreHistorySheet
import ru.nya.nyeios.ui.history.DebugHistoryFlags
import ru.nya.nyeios.ui.debug.NetworkLogsBottomSheet
import ru.nya.nyeios.ui.debug.NycLogsSheet
import ru.nya.nyeios.ui.eios.EiosHealthViewModel
import ru.nya.nyeios.ui.eios.EiosHealthWarningDialog
import ru.nya.nyeios.ui.curriculum.CurriculumScreen
import ru.nya.nyeios.ui.curriculum.NycCurriculumScreen
import ru.nya.nyeios.ui.curriculum.CurriculumViewModel
import ru.nya.nyeios.ui.feed.FeedScreen
import ru.nya.nyeios.ui.feed.NycFeedScreen
import ru.nya.nyeios.ui.feed.FeedViewModel
import ru.nya.nyeios.ui.common.NycBottomNav
import ru.nya.nyeios.ui.common.NycTopBar
import ru.nya.nyeios.ui.schedule.ScheduleScreen
import ru.nya.nyeios.ui.schedule.NycScheduleScreen
import ru.nya.nyeios.ui.schedule.ScheduleViewModel
import ru.nya.nyeios.ui.settings.SettingsScreen
import ru.nya.nyeios.ui.settings.NycSettingsScreen
import ru.nya.nyeios.ui.settings.SettingsMenuSheet
import ru.nya.nyeios.ui.settings.SettingsRoute
import ru.nya.nyeios.ui.settings.SettingsViewModel
import ru.nya.nyeios.ui.theme.LectureBlue
import ru.nya.nyeios.ui.theme.NyEIOSTheme
import ru.nya.nyeios.ui.theme.ObsidianBg
import ru.nya.nyeios.ui.theme.ObsidianBorder
import ru.nya.nyeios.ui.theme.ObsidianSurface
import ru.nya.nyeios.ui.theme.PracticeGreen
import ru.nya.nyeios.ui.theme.TextMuted
import ru.nya.nyeios.ui.theme.ExamRed
import ru.nya.nyeios.ui.theme.TextPrimary
import ru.nya.nyeios.ui.theme.TextSecondary
import ru.nya.nyeios.ui.onboarding.LocalOnboardingRegistry
import ru.nya.nyeios.ui.onboarding.OnboardingOverlay
import ru.nya.nyeios.ui.onboarding.OnboardingSteps
import ru.nya.nyeios.ui.onboarding.OnboardingTargetId
import ru.nya.nyeios.ui.onboarding.OnboardingTargetRegistry
import ru.nya.nyeios.ui.onboarding.OnboardingViewModel
import ru.nya.nyeios.ui.onboarding.onboardingTarget
import ru.nya.nyeios.ui.update.AnnouncementBanner
import ru.nya.nyeios.ui.update.AnnouncementViewModel
import ru.nya.nyeios.ui.update.UpdateBanner
import ru.nya.nyeios.ui.update.UpdateViewModel
import ru.nya.nyeios.data.model.UpdateUiState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        LanguageManager.init(newBase)
        val localized = LanguageManager.applyLocaleContext(newBase)
        super.attachBaseContext(localized)
    }

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ru.nya.nyeios.ui.theme.ThemeManager.init(this)
        LanguageManager.init(this)
        enableEdgeToEdge()
        maybeRunDebugAutoUpdate(intent)

        setContent {
            val currentLanguage = LanguageManager.currentLanguage
            val effectiveLocale = LanguageManager.effectiveLocale
            val baseConfig = LocalConfiguration.current
            val baseContext = LocalContext.current

            val localizedConfig = remember(currentLanguage, baseConfig) {
                Configuration(baseConfig).apply {
                    setLocale(effectiveLocale)
                    setLayoutDirection(effectiveLocale)
                }
            }
            val localizedContext = remember(currentLanguage, baseContext, localizedConfig) {
                baseContext.createConfigurationContext(localizedConfig)
            }

            val onboardingRegistry = remember { OnboardingTargetRegistry() }

            androidx.compose.runtime.CompositionLocalProvider(
                androidx.activity.compose.LocalActivityResultRegistryOwner provides this@MainActivity,
                LocalConfiguration provides localizedConfig,
                LocalContext provides localizedContext,
                LocalOnboardingRegistry provides onboardingRegistry
            ) {
                NyEIOSTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = ObsidianBg
                    ) {
                    val scheduleViewModel: ScheduleViewModel = viewModel()
                    val feedViewModel: FeedViewModel = viewModel()
                    val curriculumViewModel: CurriculumViewModel = viewModel()
                    val updateViewModel: UpdateViewModel = viewModel()
                    val announcementViewModel: AnnouncementViewModel = viewModel()
                    val onboardingViewModel: OnboardingViewModel = viewModel()
                    val settingsViewModel: SettingsViewModel = viewModel()
                    val eiosHealthViewModel: EiosHealthViewModel = viewModel()

                    val context = LocalContext.current

                    // «Что нового»: единый репозиторий изменений расписания/БРС.
                    val changesRepository = remember(context) { ChangesRepository.getInstance(context) }
                    val scheduleChanges by changesRepository.scheduleChanges.collectAsState()
                    val curriculumChanges by changesRepository.curriculumChanges.collectAsState()

                    val currentAppVersion = remember(context) { AppVersionProvider.getVersionName(context) }

                    val debugOpenShare = BuildConfig.DEBUG &&
                        intent?.getBooleanExtra("nyeios_debug_open_share", false) == true
                    var currentTab by rememberSaveable { mutableIntStateOf(if (debugOpenShare) 3 else 0) }

                    // Шторка настроек поверх текущего таба: таб 3 больше не открывается
                    // напрямую тапом по кнопке — вместо этого выезжает меню пунктов.
                    var settingsMenuOpen by rememberSaveable { mutableStateOf(false) }
                    var settingsRouteName by rememberSaveable {
                        mutableStateOf<String?>(
                            if (debugOpenShare) SettingsRoute.SHARE.name else null
                        )
                    }
                    var tabBeforeSettings by rememberSaveable { mutableIntStateOf(0) }
                    val settingsRoute = settingsRouteName?.let {
                        runCatching { SettingsRoute.valueOf(it) }.getOrNull()
                    }
                    val visualTab = if (settingsMenuOpen || settingsRoute != null) 3 else currentTab
                    fun restoreTabBeforeSettings() {
                        if (tabBeforeSettings != 3) currentTab = tabBeforeSettings
                    }
                    fun closeSettingsSheet() {
                        settingsMenuOpen = false
                        settingsRouteName = null
                        restoreTabBeforeSettings()
                    }
                    fun selectBottomTab(index: Int) {
                        if (index == 3) {
                            // Повторный тап по «Настройки» — тоггл: открытая шторка-меню
                            // закрывается, экран маршрута возвращается в меню, иначе меню открывается.
                            when {
                                settingsMenuOpen -> closeSettingsSheet()
                                settingsRoute != null -> {
                                    settingsRouteName = null
                                    settingsMenuOpen = true
                                }
                                else -> {
                                    if (currentTab != 3) tabBeforeSettings = currentTab
                                    settingsMenuOpen = true
                                }
                            }
                        } else {
                            settingsMenuOpen = false
                            settingsRouteName = null
                            currentTab = index
                        }
                    }

                    val scheduleUiState by scheduleViewModel.uiState.collectAsState()
                    val weekOffset by scheduleViewModel.weekOffset.collectAsState()
                    val selectedDayIndex by scheduleViewModel.selectedDayIndex.collectAsState()
                    val flowWeeks by scheduleViewModel.flowWeeks.collectAsState()
                    val currentWeekSchedule by scheduleViewModel.currentWeekSchedule.collectAsState()
                    val currentFlowState = (scheduleUiState as? ScheduleUiState.Success)?.schedule?.let { schedule ->
                        flowWeeks["${schedule.startDate}_${schedule.endDate}"]
                    }

                    val feedUiState by feedViewModel.uiState.collectAsState()
                    val feedSyncProgress by feedViewModel.feedSyncProgress.collectAsState()
                    val curriculumUiState by curriculumViewModel.uiState.collectAsState()
                    val curriculumWeeklyGains by curriculumViewModel.weeklyGains.collectAsState()
                    val settingsUiState by settingsViewModel.uiState.collectAsState()
                    val eiosHealthState by eiosHealthViewModel.uiState.collectAsState()

                    val authSession by scheduleViewModel.authSession.collectAsState()
                    val isLoginSheetVisible by scheduleViewModel.isLoginSheetVisible.collectAsState()
                    val isLoggingIn by scheduleViewModel.isLoggingIn.collectAsState()
                    val loginError by scheduleViewModel.loginError.collectAsState()
                    val lastSyncTime by scheduleViewModel.lastSyncTime.collectAsState()
                    var isNetworkLogsSheetVisible by rememberSaveable { mutableStateOf(false) }
                    // Плашка разрешения на уведомления: состояние перепроверяется на ON_RESUME
                    // (возврат из системных настроек), закрытие — только на эту сессию запуска.
                    var notificationsEnabled by remember {
                        mutableStateOf(ReminderPermissions.notificationsEnabled(context))
                    }
                    var notificationPermissionBannerDismissed by rememberSaveable { mutableStateOf(false) }
                    var showAutoUpdateSheet by rememberSaveable { mutableStateOf(false) }
        var showDebugHistory by rememberSaveable {
            mutableStateOf(
                BuildConfig.DEBUG &&
                    intent?.getBooleanExtra("nyeios_debug_open_history", false) == true
            )
        }
                    // Предыдущий таб: «увидено» помечается при уходе С таба, не при входе.
                    var previousTab by remember { mutableIntStateOf(currentTab) }

                    val updateUiState by updateViewModel.uiState.collectAsState()
                    val isAnnouncementVisible by announcementViewModel.isVisible.collectAsState()
                    val isOnboardingActive by onboardingViewModel.isActive.collectAsState()
                    val onboardingStepIndex by onboardingViewModel.currentStepIndex.collectAsState()
                    val hasPendingUpdate = updateUiState is UpdateUiState.Dismissed
                    val showNotificationPermissionBanner = shouldShowNotificationPermissionBanner(
                        isLoggedIn = authSession.isLoggedIn,
                        notificationsEnabled = notificationsEnabled,
                        dismissedThisSession = notificationPermissionBannerDismissed
                    ) && !isOnboardingActive
                    val isNycModern = ru.nya.nyeios.ui.theme.ThemeManager.currentTheme ==
                        ru.nya.nyeios.ui.theme.NierThemeMode.NYC_MODERN

                    // Точки на табах нижней навигации: «Расписание» — изменения текущей
                    // отображаемой недели, «БРС» — любые непросмотренные изменения баллов.
                    val scheduleBadge = (scheduleUiState as? ScheduleUiState.Success)
                        ?.schedule
                        ?.let { scheduleChanges.isWeekMarked(it.startDate, it.endDate) } == true
                    val curriculumBadge = curriculumChanges.hasChanges

                    LaunchedEffect(Unit) {
                        updateViewModel.checkForUpdate()
                    }

                    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                        notificationsEnabled = ReminderPermissions.notificationsEnabled(context)
                    }

                    LaunchedEffect(authSession.isLoggedIn, scheduleUiState) {
                        // Debug-хук для эмулятора: тур можно смотреть без авторизации
                        // (БРС и его шаги работают на синтетическом семестре).
                        val debugTutorial = BuildConfig.DEBUG && DebugHistoryFlags.fakeCurriculum
                        if (debugTutorial ||
                            (authSession.isLoggedIn && scheduleUiState !is ScheduleUiState.Loading)
                        ) {
                            onboardingViewModel.startIfFirstLaunch()
                        }
                    }

                    LaunchedEffect(isOnboardingActive, onboardingStepIndex) {
                        if (!isOnboardingActive) return@LaunchedEffect
                        val step = OnboardingSteps.getOrNull(onboardingStepIndex) ?: return@LaunchedEffect
                        if (currentTab != step.requiredTab) {
                            currentTab = step.requiredTab
                        }
                        if (step.stepNumber in 1..3) {
                            val days = (scheduleUiState as? ScheduleUiState.Success)?.schedule?.days.orEmpty()
                            val currentDay = days.getOrNull(selectedDayIndex)
                            if (currentDay == null || currentDay.lessons.isEmpty()) {
                                val firstNonEmpty = days.indexOfFirst { it.lessons.isNotEmpty() }
                                if (firstNonEmpty >= 0) {
                                    scheduleViewModel.selectDay(firstNonEmpty)
                                }
                            }
                        }
                    }

                    val isRefreshing = eiosHealthState.isProbing || when (currentTab) {
                        0 -> (scheduleUiState as? ScheduleUiState.Success)?.isRefreshing == true || scheduleUiState is ScheduleUiState.Loading
                        1 -> feedSyncProgress.isSyncing || (feedUiState as? FeedUiState.Success)?.isRefreshing == true || feedUiState is FeedUiState.Loading
                        2 -> (curriculumUiState as? CurriculumUiState.Success)?.isRefreshing == true || curriculumUiState is CurriculumUiState.Loading
                        else -> false
                    }

                    val currentTimeMs by produceState(initialValue = System.currentTimeMillis()) {
                        while (true) {
                            kotlinx.coroutines.delay(10_000L)
                            value = System.currentTimeMillis()
                        }
                    }

                    val syncState = ru.nya.nyeios.ui.common.SyncStatusUtils.getSyncState(lastSyncTime, currentTimeMs)
                    val isRefreshBlinking = syncState == ru.nya.nyeios.ui.common.SyncState.STALE && !isRefreshing

                    LaunchedEffect(currentTab, authSession.isLoggedIn) {
                        if (!authSession.isLoggedIn) return@LaunchedEffect
                        when (currentTab) {
                            1 -> if (feedUiState !is FeedUiState.Success) feedViewModel.loadFeed(forceNetwork = false)
                            2 -> {
                                if (curriculumUiState !is CurriculumUiState.Success) curriculumViewModel.loadCurriculum(forceNetwork = false)
                                scheduleViewModel.ensureCurrentWeekLoaded(forceNetwork = false)
                            }
                        }
                    }

                    // Пометка «увидено» при уходе С таба: расписание — отображаемая неделя,
                    // БРС — выбранный семестр. При первом входе на таб ничего не помечается.
                    LaunchedEffect(currentTab) {
                        val previous = previousTab
                        previousTab = currentTab
                        if (previous == currentTab) return@LaunchedEffect
                        when (previous) {
                            0 -> (scheduleUiState as? ScheduleUiState.Success)?.schedule?.let {
                                changesRepository.markWeekSeen(it.startDate, it.endDate)
                            }
                            2 -> (curriculumUiState as? CurriculumUiState.Success)?.let {
                                changesRepository.markTermSeen(it.selectedTermNum)
                            }
                        }
                    }

                    // Уход приложения в фон: помечаем то, что пользователь сейчас видит,
                    // чтобы бейджи не «залипали» навсегда.
                    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                        when (currentTab) {
                            0 -> (scheduleUiState as? ScheduleUiState.Success)?.schedule?.let {
                                changesRepository.markWeekSeen(it.startDate, it.endDate)
                            }
                            2 -> (curriculumUiState as? CurriculumUiState.Success)?.let {
                                changesRepository.markTermSeen(it.selectedTermNum)
                            }
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                    Scaffold(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Final)
                                        if (event.type == PointerEventType.Press) {
                                            if (LanguageTypewriterManager.isAnimating) {
                                                if (LanguageTypewriterManager.wasLanguageOptionClick) {
                                                    LanguageTypewriterManager.wasLanguageOptionClick = false
                                                } else {
                                                    LanguageTypewriterManager.skip()
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                        containerColor = ru.nya.nyeios.ui.theme.NierBg,
                        topBar = {
                            if (isNycModern) {
                                // Parallel NyC-modern chrome: same state, mockup rendering.
                                val rawNycTitle = when (currentTab) {
                                    0 -> stringResource(R.string.tab_schedule)
                                    1 -> stringResource(R.string.tab_feed)
                                    2 -> stringResource(R.string.tab_curriculum)
                                    3 -> stringResource(R.string.tab_settings)
                                    else -> "NyEIOS"
                                }
                                val nycTitle = typewriterText(rawNycTitle, order = 0.05f)
                                val showSeconds = UiPreferencesManager.showSecondsInSync
                                val nycBase = remember(lastSyncTime, showSeconds) {
                                    formatSyncTime(lastSyncTime, showSeconds)
                                }
                                val nycSyncLabel = stringResource(
                                    if (syncState == ru.nya.nyeios.ui.common.SyncState.STALE) {
                                        R.string.sync_last_update_stale_label
                                    } else {
                                        R.string.sync_last_update_label
                                    }
                                )
                                val nycPostsCount = if (currentTab == 1) {
                                    (feedUiState as? ru.nya.nyeios.data.model.FeedUiState.Success)?.posts?.size ?: 0
                                } else 0
                                val nycPostsSuffix = if (nycPostsCount > 0) {
                                    " | " + stringResource(R.string.nyc_posts_count_fmt, nycPostsCount)
                                } else ""
                                val nycFresh = remember(nycBase, nycPostsSuffix, nycSyncLabel) {
                                    if (nycBase.isEmpty()) "" else "$nycSyncLabel $nycBase$nycPostsSuffix"
                                }
                                val nycFreshColor = when (syncState) {
                                    ru.nya.nyeios.ui.common.SyncState.FRESH -> ru.nya.nyeios.ui.theme.NierGreen
                                    ru.nya.nyeios.ui.common.SyncState.AGED -> ru.nya.nyeios.ui.theme.NierAmber
                                    ru.nya.nyeios.ui.common.SyncState.STALE -> ru.nya.nyeios.ui.theme.NierRed
                                }
                                val nycGroup =
                                    (scheduleUiState as? ScheduleUiState.Success)?.schedule?.group
                                val nycDownloads =
                                    if (currentTab == 1) feedViewModel.downloadedFiles.collectAsState().value else emptyList()
                                val syncBusyToast = stringResource(R.string.sync_feed_in_progress_toast)
                                NycTopBar(
                                    title = nycTitle,
                                    freshText = nycFresh,
                                    freshColor = nycFreshColor,
                                    isSyncingFeed = feedSyncProgress.isSyncing,
                                    version = if (currentTab == 0) "v$currentAppVersion" else "",
                                    group = if (currentTab == 0) nycGroup else null,
                                    showDownloads = currentTab == 1,
                                    downloadCount = nycDownloads.size,
                                    onDownloads = { feedViewModel.showDownloadsSheet() },
                                    profileEnabled = authSession.isLoggedIn,
                                    isLoggedIn = authSession.isLoggedIn,
                                    onProfile = { scheduleViewModel.showLoginSheet() },
                                    showRefresh = currentTab != 3,
                                    isRefreshing = isRefreshing,
                                    isStale = syncState == ru.nya.nyeios.ui.common.SyncState.STALE,
                                    onRefresh = {
                                        if (feedSyncProgress.isSyncing) {
                                            android.widget.Toast.makeText(
                                                this@MainActivity,
                                                syncBusyToast,
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                            return@NycTopBar
                                        }
                                        eiosHealthViewModel.requestRefresh {
                                            when (currentTab) {
                                                0 -> scheduleViewModel.refresh()
                                                1 -> feedViewModel.requestSyncFeed()
                                                2 -> {
                                                    curriculumViewModel.refresh()
                                                    scheduleViewModel.ensureCurrentWeekLoaded(forceNetwork = true)
                                                }
                                            }
                                        }
                                    },
                                    onRefreshLongPress = { showAutoUpdateSheet = true },
                                    hasPendingUpdate = hasPendingUpdate,
                                    onLogoClick = {
                                        if (hasPendingUpdate) {
                                            updateViewModel.restoreBanner()
                                        } else {
                                            isNetworkLogsSheetVisible = true
                                        }
                                    }
                                )
                            } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(ru.nya.nyeios.ui.theme.NierBg)
                            ) {
                                // Status Bar Simulation / Dot Row
                                ru.nya.nyeios.ui.common.NierDotRow()

                                TopAppBar(
                                    colors = TopAppBarDefaults.topAppBarColors(
                                        containerColor = ru.nya.nyeios.ui.theme.NierBg
                                    ),
                                    modifier = Modifier.drawBehind {
                                        // Thick bottom border characteristic of NieR UI
                                        drawLine(
                                            color = ru.nya.nyeios.ui.theme.NierDark,
                                            start = Offset(0f, size.height),
                                            end = Offset(size.width, size.height),
                                            strokeWidth = 2.dp.toPx()
                                        )
                                    },
                                    title = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .clickable {
                                                    if (hasPendingUpdate) {
                                                        updateViewModel.restoreBanner()
                                                    } else {
                                                        isNetworkLogsSheetVisible = true
                                                    }
                                                }
                                                .padding(vertical = 2.dp)
                                        ) {
                                            // Square NieR Logo box
                                            val pulseTransition = rememberUiInfiniteTransition("update_pulse")
                                            val pulseAlpha = if (pulseTransition != null) {
                                                pulseTransition.animateFloat(
                                                    initialValue = 0.20f,
                                                    targetValue = 0.85f,
                                                    animationSpec = infiniteRepeatable(
                                                        animation = tween(1000, easing = FastOutSlowInEasing),
                                                        repeatMode = RepeatMode.Reverse
                                                    ),
                                                    label = "pulse_alpha"
                                                ).value
                                            } else 0.85f

                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .background(ru.nya.nyeios.ui.theme.NierDark)
                                                    .border(
                                                        width = 1.5.dp,
                                                        color = if (hasPendingUpdate) ru.nya.nyeios.ui.theme.NierRed else ru.nya.nyeios.ui.theme.NierDark
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Image(
                                                    painter = painterResource(ru.nya.nyeios.ui.theme.ThemeManager.currentTheme.logoResId),
                                                    contentDescription = "Logo",
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }

                                            Column {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    val rawClassicTitle = when (currentTab) {
                                                        0 -> "NyEIOS"
                                                        1 -> stringResource(R.string.feed_title)
                                                        2 -> stringResource(R.string.curriculum_title)
                                                        3 -> stringResource(R.string.tab_settings)
                                                        else -> "NyEIOS"
                                                    }
                                                    Text(
                                                        text = typewriterText(rawClassicTitle, order = 0.05f),
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 18.sp,
                                                        fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                                                        color = ru.nya.nyeios.ui.theme.NierDark,
                                                        letterSpacing = 0.5.sp
                                                    )

                                                    if (currentTab == 0) {
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(appPillShape())
                                                                .background(ru.nya.nyeios.ui.theme.NierDark.copy(alpha = 0.12f))
                                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                                        ) {
                                                            Text(
                                                                text = "v$currentAppVersion",
                                                                color = ru.nya.nyeios.ui.theme.NierDim,
                                                                fontSize = 9.sp,
                                                                fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                        val group = (scheduleUiState as? ScheduleUiState.Success)?.schedule?.group
                                                        if (group != null) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .clip(appPillShape())
                                                                    .background(ru.nya.nyeios.ui.theme.NierBlue.copy(alpha = 0.15f))
                                                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                                                            ) {
                                                                Text(
                                                                    text = group,
                                                                    color = ru.nya.nyeios.ui.theme.NierBlue,
                                                                    fontSize = 9.sp,
                                                                    fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                                                                    fontWeight = FontWeight.Bold
                                                                )
                                                            }
                                                        }
                                                    }
                                                }

                                                if (lastSyncTime > 0L) {
                                                    val showSeconds = UiPreferencesManager.showSecondsInSync
                                                    val syncText = remember(lastSyncTime, showSeconds) {
                                                        formatSyncTime(lastSyncTime, showSeconds)
                                                    }
                                                    if (syncText.isNotEmpty()) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                            modifier = Modifier.padding(top = 1.dp)
                                                        ) {
                                                            if (feedSyncProgress.isSyncing) {
                                                                CircularProgressIndicator(
                                                                    modifier = Modifier.size(9.dp),
                                                                    color = ru.nya.nyeios.ui.theme.NierGreen,
                                                                    strokeWidth = 1.5.dp
                                                                )
                                                                Text(
                                                                    text = stringResource(R.string.sync_feed_short),
                                                                    color = ru.nya.nyeios.ui.theme.NierGreen,
                                                                    fontSize = 9.sp,
                                                                    fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily
                                                                )
                                                            } else {
                                                                val triangleColor = when (syncState) {
                                                                    ru.nya.nyeios.ui.common.SyncState.FRESH -> ru.nya.nyeios.ui.theme.NierGreen
                                                                    ru.nya.nyeios.ui.common.SyncState.AGED -> ru.nya.nyeios.ui.theme.NierAmber
                                                                    ru.nya.nyeios.ui.common.SyncState.STALE -> ru.nya.nyeios.ui.theme.NierRed
                                                                }
                                                                val postsCount =
                                                                    if (currentTab == 1) {
                                                                        (feedUiState as? ru.nya.nyeios.data.model.FeedUiState.Success)?.posts?.size ?: 0
                                                                    } else 0
                                                                val syncLabel = stringResource(
                                                                    if (syncState == ru.nya.nyeios.ui.common.SyncState.STALE) {
                                                                        R.string.sync_last_update_stale_label
                                                                    } else {
                                                                        R.string.sync_last_update_label
                                                                    }
                                                                )
                                                                val postsSuffix = if (postsCount > 0) {
                                                                    " | " + stringResource(R.string.nyc_posts_count_fmt, postsCount)
                                                                } else ""
                                                                Text(
                                                                    text = buildAnnotatedString {
                                                                        withStyle(SpanStyle(color = triangleColor)) {
                                                                            append("▲ ")
                                                                        }
                                                                        withStyle(SpanStyle(color = ru.nya.nyeios.ui.theme.NierDim)) {
                                                                            append("$syncLabel $syncText")
                                                                            append(postsSuffix)
                                                                        }
                                                                    },
                                                                    fontSize = 9.sp,
                                                                    fontFamily = ru.nya.nyeios.ui.theme.ShareTechMonoFamily
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    actions = {
                                        // Downloads button (Feed tab)
                                        if (currentTab == 1) {
                                            val downloadedFiles by feedViewModel.downloadedFiles.collectAsState()
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clickable { feedViewModel.showDownloadsSheet() },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.FileDownload,
                                                    contentDescription = stringResource(R.string.cd_downloads),
                                                    tint = if (downloadedFiles.isNotEmpty()) ru.nya.nyeios.ui.theme.NierBlue else ru.nya.nyeios.ui.theme.NierDarkSecondary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                if (downloadedFiles.isNotEmpty()) {
                                                    Box(
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .padding(top = 4.dp, end = 2.dp)
                                                            .background(ru.nya.nyeios.ui.theme.NierBlue)
                                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                                    ) {
                                                        Text(
                                                            text = "${downloadedFiles.size}",
                                                            color = Color.White,
                                                            fontSize = 9.sp,
                                                            fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                                                            fontWeight = FontWeight.Bold,
                                                            lineHeight = 10.sp
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        // Profile button — disabled when not authenticated
                                        IconButton(
                                            onClick = { scheduleViewModel.showLoginSheet() },
                                            enabled = authSession.isLoggedIn
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AccountCircle,
                                                contentDescription = stringResource(R.string.cd_profile),
                                                tint = if (authSession.isLoggedIn) ru.nya.nyeios.ui.theme.NierGreen else ru.nya.nyeios.ui.theme.NierDarkSecondary
                                            )
                                        }

                                        // Refresh button — hidden on the settings tab
                                        if (currentTab != 3) {
                                        val syncBusyToast = stringResource(R.string.sync_feed_in_progress_toast)
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .onboardingTarget(OnboardingTargetId.REFRESH_BUTTON)
                                                .combinedClickable(
                                                    onClick = {
                                                        if (feedSyncProgress.isSyncing) {
                                                            android.widget.Toast.makeText(
                                                                this@MainActivity,
                                                                syncBusyToast,
                                                                android.widget.Toast.LENGTH_SHORT
                                                            ).show()
                                                        } else {
                                                            eiosHealthViewModel.requestRefresh {
                                                                when (currentTab) {
                                                                    0 -> scheduleViewModel.refresh()
                                                                    1 -> feedViewModel.requestSyncFeed()
                                                                    2 -> {
                                                                        curriculumViewModel.refresh()
                                                                        scheduleViewModel.ensureCurrentWeekLoaded(forceNetwork = true)
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    },
                                                    onLongClick = { showAutoUpdateSheet = true }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            val rotation = if (isRefreshing) {
                                                val infiniteTransition = rememberUiInfiniteTransition("spin")
                                                val rot = infiniteTransition?.animateFloat(
                                                    initialValue = 0f,
                                                    targetValue = 360f,
                                                    animationSpec = infiniteRepeatable(
                                                        animation = tween(1000),
                                                        repeatMode = RepeatMode.Restart
                                                    ),
                                                    label = "rotation"
                                                )?.value ?: 0f
                                                rot
                                            } else 0f

                                            val blinkPhase = if (isRefreshBlinking) {
                                                val infiniteTransition = rememberUiInfiniteTransition("refresh_blink")
                                                val phase = infiniteTransition?.animateFloat(
                                                    initialValue = 0f,
                                                    targetValue = 1f,
                                                    animationSpec = infiniteRepeatable(
                                                        animation = tween(1000, easing = androidx.compose.animation.core.LinearEasing),
                                                        repeatMode = RepeatMode.Restart
                                                    ),
                                                    label = "blink_phase"
                                                )?.value ?: 0f
                                                phase
                                            } else 0f

                                            val isPhaseDark = blinkPhase < 0.5f

                                            val themeMode = ru.nya.nyeios.ui.theme.ThemeManager.currentTheme
                                            val solidDark = when (themeMode) {
                                                ru.nya.nyeios.ui.theme.NierThemeMode.BLACK -> Color(0xFF1A1A18)
                                                ru.nya.nyeios.ui.theme.NierThemeMode.NIGHT -> Color(0xFF1E1A15)
                                                ru.nya.nyeios.ui.theme.NierThemeMode.REGULAR -> Color(0xFF3A342B)
                                                ru.nya.nyeios.ui.theme.NierThemeMode.RETRO -> Color(0xFF2E2C25)
                                                ru.nya.nyeios.ui.theme.NierThemeMode.NYC_MODERN -> Color(0xFF0A0F16)
                                            }
                                            val solidLight = when (themeMode) {
                                                ru.nya.nyeios.ui.theme.NierThemeMode.BLACK -> Color(0xFFCAC6A8)
                                                ru.nya.nyeios.ui.theme.NierThemeMode.NIGHT -> Color(0xFFCAC6A8)
                                                ru.nya.nyeios.ui.theme.NierThemeMode.REGULAR -> Color(0xFFEDEAD8)
                                                ru.nya.nyeios.ui.theme.NierThemeMode.RETRO -> Color(0xFFE7E4D0)
                                                ru.nya.nyeios.ui.theme.NierThemeMode.NYC_MODERN -> Color(0xFF4ADEDE)
                                            }
                                            val solidBorder = when (themeMode) {
                                                ru.nya.nyeios.ui.theme.NierThemeMode.BLACK -> Color(0xFFCAC6A8)
                                                ru.nya.nyeios.ui.theme.NierThemeMode.NIGHT -> Color(0xFFCAC6A8)
                                                ru.nya.nyeios.ui.theme.NierThemeMode.REGULAR -> Color(0xFF3A342B)
                                                ru.nya.nyeios.ui.theme.NierThemeMode.RETRO -> Color(0xFF4A4740)
                                                ru.nya.nyeios.ui.theme.NierThemeMode.NYC_MODERN -> Color(0xFF4ADEDE)
                                            }

                                            val squareBg = if (isRefreshBlinking) {
                                                if (isPhaseDark) solidDark else solidLight
                                            } else {
                                                Color.Transparent
                                            }

                                            val iconTint = if (isRefreshBlinking) {
                                                if (isPhaseDark) solidLight else solidDark
                                            } else if (isRefreshing) {
                                                ru.nya.nyeios.ui.theme.NierBlue
                                            } else {
                                                ru.nya.nyeios.ui.theme.NierDarkSecondary
                                            }

                                            val squareBorder = if (isRefreshBlinking) solidBorder else Color.Transparent

                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .background(squareBg)
                                                    .border(if (isRefreshBlinking) 1.dp else 0.dp, squareBorder),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Refresh,
                                                    contentDescription = stringResource(R.string.action_refresh),
                                                    tint = iconTint,
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .rotate(rotation)
                                                )
                                            }
                                        }
                                        } // end if (currentTab != 3)
                                    }
                                )
                            }
                            } // end legacy topBar Column
                        },
                        bottomBar = {
                            if (isNycModern) {
                                NycBottomNav(
                                    currentTab = visualTab,
                                    onSelect = { selectBottomTab(it) },
                                    scheduleBadge = scheduleBadge,
                                    curriculumBadge = curriculumBadge
                                )
                            } else {
                            val tabs = listOf(
                                Triple(0, Icons.Default.CalendarToday, stringResource(R.string.tab_schedule)),
                                Triple(1, Icons.Default.DynamicFeed, stringResource(R.string.tab_feed)),
                                Triple(2, Icons.Default.School, stringResource(R.string.tab_curriculum)),
                                Triple(3, Icons.Default.Settings, stringResource(R.string.tab_settings))
                            )
                            // Selection marker glides between the four destinations on tab change.
                            val navMarkerIndex by animateFloatAsState(
                                targetValue = visualTab.toFloat(),
                                animationSpec = UiPreferencesManager.gated(
                                    spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                ),
                                label = "bottom_nav_marker"
                            )
                            val navMarkerColor = ru.nya.nyeios.ui.theme.selectionAccent()
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(ru.nya.nyeios.ui.theme.NierPanel)
                                    .navigationBarsPadding()
                            ) {
                                // YoRHa bottom nav: fully custom sharp row. No Material3
                                // NavigationBar here — its selected indicator is a rounded
                                // pill and YoRHa forbids rounding. Selection is shown with
                                // angular > < brackets in the interface accent color plus
                                // the gliding top marker. Zero backgrounds, zero clips.
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .drawWithContent {
                                            // Thick top border of the NieR navigation bar.
                                            drawRect(
                                                color = ru.nya.nyeios.ui.theme.NierDark,
                                                topLeft = Offset(0f, 0f),
                                                size = androidx.compose.ui.geometry.Size(size.width, 2.dp.toPx())
                                            )
                                            drawContent()
                                            // Marker is positioned by the animated index, not the item.
                                            val itemWidth = size.width / tabs.size
                                            val barWidth = itemWidth * 0.45f
                                            drawRect(
                                                color = navMarkerColor,
                                                topLeft = Offset(
                                                    navMarkerIndex * itemWidth + (itemWidth - barWidth) / 2f,
                                                    0f
                                                ),
                                                size = androidx.compose.ui.geometry.Size(barWidth, 2.5.dp.toPx())
                                            )
                                        }
                                ) {
                                    tabs.forEach { (index, icon, title) ->
                                        val isSelected = visualTab == index
                                        val itemTint = if (isSelected) {
                                            ru.nya.nyeios.ui.theme.selectionAccent()
                                        } else {
                                            ru.nya.nyeios.ui.theme.NierDim
                                        }
                                        val tabTargetId = when (index) {
                                            1 -> OnboardingTargetId.TAB_FEED
                                            2 -> OnboardingTargetId.TAB_CURRICULUM
                                            3 -> OnboardingTargetId.TAB_SETTINGS
                                            else -> null
                                        }
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(62.dp)
                                                .then(
                                                    if (tabTargetId != null) Modifier.onboardingTarget(tabTargetId)
                                                    else Modifier
                                                )
                                                .selectable(
                                                    selected = isSelected,
                                                    onClick = { selectBottomTab(index) },
                                                    role = Role.Tab
                                                )
                                                .padding(top = 8.dp, bottom = 4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (isSelected) {
                                                    Text(
                                                        text = ">",
                                                        color = itemTint,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 16.sp,
                                                        fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                                                        modifier = Modifier.clearAndSetSemantics { }
                                                    )
                                                }
                                                // «Что нового»: квадратная зелёная точка в правом
                                                // верхнем углу иконки таба (без скруглений, YoRHa).
                                                val tabHasBadge = when (index) {
                                                    0 -> scheduleBadge
                                                    2 -> curriculumBadge
                                                    else -> false
                                                }
                                                val tabBadgeCd = when (index) {
                                                    0 -> stringResource(R.string.changes_bottom_nav_schedule_cd)
                                                    else -> stringResource(R.string.changes_bottom_nav_curriculum_cd)
                                                }
                                                Box(contentAlignment = Alignment.TopEnd) {
                                                    Icon(
                                                        imageVector = icon,
                                                        contentDescription = if (tabHasBadge) tabBadgeCd else null,
                                                        tint = itemTint,
                                                        modifier = Modifier.size(24.dp)
                                                    )
                                                    if (tabHasBadge) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(6.dp)
                                                                .background(ru.nya.nyeios.ui.theme.NierGreen)
                                                        )
                                                    }
                                                }
                                                if (isSelected) {
                                                    Text(
                                                        text = "<",
                                                        color = itemTint,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 16.sp,
                                                        fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                                                        modifier = Modifier.clearAndSetSemantics { }
                                                    )
                                                }
                                            }
                                            val animBottomTitle = typewriterText(
                                                text = title.uppercase(),
                                                order = 0.93f + (index * 0.02f)
                                            )
                                            Text(
                                                text = animBottomTitle,
                                                color = itemTint,
                                                fontSize = 10.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                                fontFamily = ru.nya.nyeios.ui.theme.RajdhaniFamily,
                                                letterSpacing = 0.5.sp
                                            )
                                        }
                                    }
                                }

                                ru.nya.nyeios.ui.common.NierDotRow()
                            }
                            } // end legacy bottomBar Column
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            ru.nya.nyeios.ui.common.NierBackground {
                                // Destinations swap instantly; the motion lives in the bottom-nav
                                // selection marker instead of a crossfade between screens.
                                Box(modifier = Modifier.fillMaxSize()) {
                                    when (currentTab) {
                                        0 -> if (isNycModern) {
                                            NycScheduleScreen(
                                                uiState = scheduleUiState,
                                                weekOffset = weekOffset,
                                                selectedDayIndex = selectedDayIndex,
                                                onPrevWeek = { scheduleViewModel.prevWeek() },
                                                onNextWeek = { scheduleViewModel.nextWeek() },
                                                onCurrentWeek = { scheduleViewModel.currentWeek() },
                                                onSelectDay = { scheduleViewModel.selectDay(it) },
                                                onRefresh = { eiosHealthViewModel.requestRefresh { scheduleViewModel.refresh() } },
                                                onOpenLogin = { scheduleViewModel.showLoginSheet() },
                                                changes = scheduleChanges,
                                                flowState = currentFlowState
                                            )
                                        } else {
                                            ScheduleScreen(
                                                uiState = scheduleUiState,
                                                weekOffset = weekOffset,
                                                selectedDayIndex = selectedDayIndex,
                                                onPrevWeek = { scheduleViewModel.prevWeek() },
                                                onNextWeek = { scheduleViewModel.nextWeek() },
                                                onCurrentWeek = { scheduleViewModel.currentWeek() },
                                                onSelectDay = { scheduleViewModel.selectDay(it) },
                                                onRefresh = { eiosHealthViewModel.requestRefresh { scheduleViewModel.refresh() } },
                                                onOpenLogin = { scheduleViewModel.showLoginSheet() },
                                                changes = scheduleChanges,
                                                flowState = currentFlowState
                                            )
                                        }
                                        1 -> if (isNycModern) {
                                            NycFeedScreen(
                                                uiState = feedUiState,
                                                feedViewModel = feedViewModel,
                                                onRefresh = { eiosHealthViewModel.requestRefresh { feedViewModel.refresh() } },
                                                onOpenLogin = { scheduleViewModel.showLoginSheet() },
                                                onRequestSync = {
                                                    eiosHealthViewModel.requestRefresh { feedViewModel.requestSyncFeed() }
                                                }
                                            )
                                        } else {
                                            FeedScreen(
                                                uiState = feedUiState,
                                                feedViewModel = feedViewModel,
                                                onRefresh = { eiosHealthViewModel.requestRefresh { feedViewModel.refresh() } },
                                                onOpenLogin = { scheduleViewModel.showLoginSheet() },
                                                onRequestSync = {
                                                    eiosHealthViewModel.requestRefresh { feedViewModel.requestSyncFeed() }
                                                }
                                            )
                                        }
                                        2 -> if (isNycModern) {
                                            NycCurriculumScreen(
                                                uiState = curriculumUiState,
                                                onSelectTerm = { curriculumViewModel.selectTerm(it) },
                                                onRefresh = {
                                                    eiosHealthViewModel.requestRefresh {
                                                        curriculumViewModel.refresh()
                                                        scheduleViewModel.ensureCurrentWeekLoaded(forceNetwork = true)
                                                    }
                                                },
                                                onOpenLogin = { scheduleViewModel.showLoginSheet() },
                                                changes = curriculumChanges,
                                                weeklyGains = curriculumWeeklyGains,
                                                currentWeekSchedule = currentWeekSchedule
                                            )
                                        } else {
                                            CurriculumScreen(
                                                uiState = curriculumUiState,
                                                onSelectTerm = { curriculumViewModel.selectTerm(it) },
                                                onRefresh = {
                                                    eiosHealthViewModel.requestRefresh {
                                                        curriculumViewModel.refresh()
                                                        scheduleViewModel.ensureCurrentWeekLoaded(forceNetwork = true)
                                                    }
                                                },
                                                onOpenLogin = { scheduleViewModel.showLoginSheet() },
                                                changes = curriculumChanges,
                                                weeklyGains = curriculumWeeklyGains,
                                                currentWeekSchedule = currentWeekSchedule
                                            )
                                        }
                                        3 -> if (isNycModern) {
                                            NycSettingsScreen(
                                                viewModel = settingsViewModel,
                                                updateViewModel = updateViewModel,
                                                onReplayOnboarding = {
                                                    currentTab = 0
                                                    onboardingViewModel.replay()
                                                },
                                                route = settingsRoute,
                                                onBackToMenu = {
                                                    settingsRouteName = null
                                                    restoreTabBeforeSettings()
                                                    settingsMenuOpen = true
                                                },
                                                onScheduleImported = { useSnapshot ->
                                                    scheduleViewModel.onScheduleImported(useSnapshot)
                                                }
                                            )
                                        } else {
                                            SettingsScreen(
                                                viewModel = settingsViewModel,
                                                updateViewModel = updateViewModel,
                                                onReplayOnboarding = {
                                                    currentTab = 0
                                                    onboardingViewModel.replay()
                                                },
                                                route = settingsRoute,
                                                onBackToMenu = {
                                                    settingsRouteName = null
                                                    restoreTabBeforeSettings()
                                                    settingsMenuOpen = true
                                                },
                                                onScheduleImported = { useSnapshot ->
                                                    scheduleViewModel.onScheduleImported(useSnapshot)
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            // Floating bottom banners (independent announcement & update banners)
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 8.dp)
                            ) {
                                AnnouncementBanner(
                                    visible = isAnnouncementVisible && !isOnboardingActive,
                                    onRemindLater = { announcementViewModel.remindLater() },
                                    onDismissForever = { announcementViewModel.dismissForever() }
                                )

                                UpdateBanner(
                                    state = updateUiState,
                                    viewModel = updateViewModel
                                )

                                NotificationPermissionBanner(
                                    visible = showNotificationPermissionBanner,
                                    onOpenNotificationSettings = {
                                        // Важно: контекст композиции — локализованная обёртка, не Activity;
                                        // startActivity с неё без NEW_TASK бросает исключение. Запускаем из Activity,
                                        // а если OEM не отдаст экран уведомлений — фолбэк на настройки приложения.
                                        val appDetails = Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.parse("package:$packageName")
                                        )
                                        val opened = runCatching {
                                            this@MainActivity.startActivity(
                                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                                            )
                                        }.isSuccess
                                        if (!opened) {
                                            runCatching { this@MainActivity.startActivity(appDetails) }
                                        }
                                    },
                                    onOpenAppSettings = {
                                        runCatching {
                                            this@MainActivity.startActivity(
                                                Intent(
                                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                    Uri.parse("package:$packageName")
                                                )
                                            )
                                        }
                                    },
                                    onDismiss = { notificationPermissionBannerDismissed = true }
                                )
                            }

                            // Шторка настроек поверх текущего контента (таб не меняется).
                            if (settingsMenuOpen && settingsRoute == null) {
                                SettingsMenuSheet(
                                    onDismiss = { closeSettingsSheet() },
                                    onOpenRoute = { route ->
                                        settingsRouteName = route.name
                                        settingsMenuOpen = false
                                        currentTab = 3
                                    },
                                    currentSchedule = currentWeekSchedule
                                        ?: (scheduleUiState as? ScheduleUiState.Success)?.schedule
                                )
                            }
                            // Назад из экрана назначения настроек — обратно в шторку-меню.
                            // Маршрут SHARE обрабатывает Back сам (внутренние стадии сценария).
                            androidx.activity.compose.BackHandler(
                                enabled = settingsRoute != null && settingsRoute != SettingsRoute.SHARE
                            ) {
                                settingsRouteName = null
                                restoreTabBeforeSettings()
                                settingsMenuOpen = true
                            }

                            // EIOS health gate — themed warning when the monitor says the portal
                            // is not in shape; the pending refresh waits for the user's decision.
                            eiosHealthState.warning?.let { warning ->
                                EiosHealthWarningDialog(
                                    isNyc = isNycModern,
                                    summary = warning,
                                    onCancel = { eiosHealthViewModel.cancel() },
                                    onProceed = { eiosHealthViewModel.proceed() }
                                )
                            }

                            // Fullscreen login gate — shown when user is not authenticated.
                            // Covers the entire content area (below TopAppBar, above BottomBar).
                            // NetworkLogsBottomSheet is still accessible via the title tap.
                            if (!authSession.isLoggedIn &&
                                !(BuildConfig.DEBUG && DebugHistoryFlags.fakeCurriculum)
                            ) {
                                if (isNycModern) {
                                    NycLoginGate(
                                        authSession = authSession,
                                        isLoggingIn = isLoggingIn,
                                        errorMessage = loginError,
                                        onLogin = { u, p ->
                                            scheduleViewModel.performLogin(u, p)
                                        }
                                    )
                                } else {
                                    LoginFullscreenGate(
                                        authSession = authSession,
                                        isLoggingIn = isLoggingIn,
                                        errorMessage = loginError,
                                        onLogin = { u, p ->
                                            scheduleViewModel.performLogin(u, p)
                                        }
                                    )
                                }
                            }

                            if (isLoginSheetVisible) {
                                if (isNycModern) {
                                    NycLoginBottomSheet(
                                        authSession = authSession,
                                        isLoggingIn = isLoggingIn,
                                        errorMessage = loginError,
                                        onLogin = { u, p ->
                                            scheduleViewModel.performLogin(u, p)
                                            feedViewModel.refresh()
                                            curriculumViewModel.refresh()
                                        },
                                        onLogout = {
                                            scheduleViewModel.logout()
                                            feedViewModel.refresh()
                                            curriculumViewModel.refresh()
                                        },
                                        onDismiss = { scheduleViewModel.hideLoginSheet() }
                                    )
                                } else {
                                    LoginBottomSheet(
                                        authSession = authSession,
                                        isLoggingIn = isLoggingIn,
                                        errorMessage = loginError,
                                        onLogin = { u, p ->
                                            scheduleViewModel.performLogin(u, p)
                                            feedViewModel.refresh()
                                            curriculumViewModel.refresh()
                                        },
                                        onLogout = {
                                            scheduleViewModel.logout()
                                            feedViewModel.refresh()
                                            curriculumViewModel.refresh()
                                        },
                                        onDismiss = { scheduleViewModel.hideLoginSheet() }
                                    )
                                }
                            }

                            if (isNetworkLogsSheetVisible) {
                                if (isNycModern) {
                                    NycLogsSheet(
                                        onDismiss = { isNetworkLogsSheetVisible = false },
                                        updateViewModel = updateViewModel
                                    )
                                } else {
                                    NetworkLogsBottomSheet(
                                        onDismiss = { isNetworkLogsSheetVisible = false },
                                        updateViewModel = updateViewModel
                                    )
                                }
                            }

                            // Попап автообновления — открывается долгим нажатием на refresh.
                            if (showAutoUpdateSheet) {
                                if (isNycModern) {
                                    NycAutoUpdateSheet(onDismiss = { showAutoUpdateSheet = false })
                                } else {
                                    AutoUpdateSheet(onDismiss = { showAutoUpdateSheet = false })
                                }
                            }

                            // Debug-хук: открыть историю баллов напрямую (эмулятор/устройство),
                            // чтобы проверять графики без входа в БРС.
                            if (BuildConfig.DEBUG && showDebugHistory) {
                                if (isNycModern) {
                                    NycScoreHistorySheet(onDismiss = { showDebugHistory = false })
                                } else {
                                    YoRhaScoreHistorySheet(onDismiss = { showDebugHistory = false })
                                }
                            }
                        }
                    }

                    OnboardingOverlay(
                        isActive = isOnboardingActive,
                        stepIndex = onboardingStepIndex,
                        registry = onboardingRegistry,
                        onNext = {
                            val isLast = onboardingStepIndex >= OnboardingSteps.lastIndex
                            onboardingViewModel.nextStep()
                            if (isLast) {
                                currentTab = 0
                            }
                        },
                        onPrev = { onboardingViewModel.prevStep() },
                        onSkip = {
                            onboardingViewModel.skip()
                            currentTab = 0
                        }
                    )
                    }
                }
            }
        }
    }
}

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        maybeRunDebugAutoUpdate(intent)
    }

    /**
     * Debug-хук для проверки автообновления на устройстве без ожидания WorkManager:
     * `adb shell am start -n ru.nya.nyeios/.MainActivity --ez nyeios_debug_autoupdate true`.
     * В release-сборке полностью выключен (BuildConfig.DEBUG).
     */
    private fun maybeRunDebugAutoUpdate(intent: Intent?) {
        if (!BuildConfig.DEBUG) return
        if (intent?.getBooleanExtra("nyeios_debug_fake_curriculum", false) == true) {
            DebugHistoryFlags.fakeCurriculum = true
        }
        if (intent?.getBooleanExtra("nyeios_debug_seed_history", false) == true) {
            lifecycleScope.launch(Dispatchers.IO) {
                val added = ru.nya.nyeios.data.history.DebugHistorySeeder.seedIfEmpty(
                    applicationContext
                )
                android.util.Log.i("NyEIOS-History", "debug seed hook added=$added")
            }
        }
        if (intent?.getBooleanExtra("nyeios_debug_export_schedule_pdf", false) == true) {
            lifecycleScope.launch(Dispatchers.IO) {
                val eios = ru.nya.nyeios.data.repository.EiosRepository.getInstance(applicationContext)
                val importedStore = ru.nya.nyeios.data.share.ImportedScheduleStore.getInstance(applicationContext)
                val schedule = eios.getCachedSchedule(0)
                    ?: importedStore.list().firstOrNull()?.let { snapshot ->
                        val (start, end) = eios.getWeekDates(0)
                        val zone = runCatching { java.time.ZoneId.of("Europe/Moscow") }
                            .getOrDefault(java.time.ZoneId.systemDefault())
                        val today = java.time.LocalDate.now(zone).format(
                            java.time.format.DateTimeFormatter.ofPattern(
                                "dd.MM",
                                java.util.Locale.getDefault()
                            )
                        )
                        ru.nya.nyeios.data.share.ImportedScheduleSelector.toDisplayWeek(
                            snapshot.payload, start, end, today
                        )
                    }
                if (schedule == null) {
                    android.util.Log.i("NyEIOS-Pdf", "debug export: no schedule")
                    return@launch
                }
                val result = runCatching {
                    val bytes = ru.nya.nyeios.data.export.SchedulePdfRenderer.render(schedule)
                    val file = java.io.File(filesDir, "debug_schedule.pdf")
                    file.writeBytes(bytes)
                    "${file.absolutePath} ${bytes.size}"
                }
                android.util.Log.i(
                    "NyEIOS-Pdf",
                    "debug export: ${result.getOrNull() ?: result.exceptionOrNull()}"
                )
            }
        }
        if (intent?.getBooleanExtra("nyeios_debug_autoupdate", false) != true) return
        lifecycleScope.launch(Dispatchers.IO) {
            val result = AutoUpdateRunner.run(applicationContext, withNotifications = true)
            android.util.Log.i(
                "NyEIOS-AutoUpdate",
                "debug manual run: ran=${result.ran} skip=${result.skippedReason} " +
                    "schedule=${result.scheduleChanges.totalChanges} scores=${result.curriculumChanges.totalChanges} " +
                    "error=${result.errorMessage}"
            )
        }
    }
}

private fun formatSyncTime(timestamp: Long, showSeconds: Boolean): String =
    ru.nya.nyeios.ui.common.SyncStatusUtils.formatSyncTime(timestamp, showSeconds)
