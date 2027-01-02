package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LocalFlorist
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.BuildConfig
import com.example.R
import com.example.domain.model.UserRole
import com.example.feedback.FeedbackConfig
import com.example.feedback.FeedbackScreen
import com.example.feedback.FeedbackViewModel
import com.example.ui.components.FallingSnowOverlay
import com.example.ui.components.PetAccessory
import com.example.ui.components.PetCareBottomSheet
import com.example.ui.components.StartupGreetingOverlay
import com.example.ui.screens.AnalysisScreen
import com.example.ui.screens.CalendarScreen
import com.example.ui.screens.DayLogBottomSheet
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PartnerHomeScreen
import com.example.ui.screens.PartnerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.LocalLunaColors

object LunaRoutes {
    const val TODAY = "today"
    const val CALENDAR = "calendar"
    const val PARTNER = "partner"
    const val ANALYSIS = "analysis"
    const val SETTINGS = "settings"
    const val NOTIFICATIONS = "notifications"
    const val FEEDBACK = "feedback"
}

object PartnerRoutes {
    const val HOME = "partner_home"
    const val SETTINGS = "partner_settings"
    const val FEEDBACK = "partner_feedback"
}

private data class NavTabItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val MAIN_TABS = listOf(
    NavTabItem(
        route = LunaRoutes.TODAY,
        labelRes = R.string.nav_today,
        selectedIcon = Icons.Rounded.LocalFlorist,
        unselectedIcon = Icons.Outlined.LocalFlorist,
        testTag = "nav_tab_today",
    ),
    NavTabItem(
        route = LunaRoutes.CALENDAR,
        labelRes = R.string.nav_calendar,
        selectedIcon = Icons.Rounded.CalendarMonth,
        unselectedIcon = Icons.Outlined.CalendarMonth,
        testTag = "nav_tab_calendar",
    ),
    NavTabItem(
        route = LunaRoutes.PARTNER,
        labelRes = R.string.nav_partner,
        selectedIcon = Icons.Rounded.Favorite,
        unselectedIcon = Icons.Outlined.FavoriteBorder,
        testTag = "nav_tab_partner",
    ),
    NavTabItem(
        route = LunaRoutes.ANALYSIS,
        labelRes = R.string.nav_analysis,
        selectedIcon = Icons.Rounded.BarChart,
        unselectedIcon = Icons.Outlined.BarChart,
        testTag = "nav_tab_analysis",
    ),
)

@Composable
fun LunaAppRoot(
    uiState: LunaUiState,
    viewModel: LunaViewModel,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setAppInForeground(true)
                Lifecycle.Event.ON_RESUME -> viewModel.setAppInForeground(true)
                Lifecycle.Event.ON_STOP -> viewModel.setAppInForeground(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var splashFinished by rememberSaveable { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        if (uiState.isLoaded) {
            when {
                !uiState.preferences.isOnboarded -> {
                    Scaffold(
                        contentWindowInsets = WindowInsets.safeDrawing,
                    ) { innerPadding ->
                        OnboardingScreen(
                            onComplete = viewModel::completeOnboarding,
                            onCompleteWithHistory = { role, cycleLen, periodLen, lastStart, name, pairCode, past ->
                                viewModel.completeOnboarding(
                                    role = role,
                                    cycleLength = cycleLen,
                                    periodLength = periodLen,
                                    lastPeriodStartEpochDay = lastStart,
                                    ownerName = name,
                                    initialPairCode = pairCode,
                                    initialPastPeriods = past,
                                )
                            },
                            modifier = Modifier.padding(innerPadding),
                        )
                    }
                }
                uiState.preferences.userRole == UserRole.PARTNER -> {
                    PartnerAppShell(
                        uiState = uiState,
                        viewModel = viewModel,
                    )
                }
                else -> {
                    OwnerAppShell(
                        uiState = uiState,
                        viewModel = viewModel,
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            )
        }

        StartupGreetingOverlay(
            visible = !splashFinished,
            isLoaded = uiState.isLoaded,
            isHolidaySeason = uiState.isHolidaySeason,
            onFinished = { splashFinished = true },
        )
    }
}

@Composable
private fun OwnerAppShell(
    uiState: LunaUiState,
    viewModel: LunaViewModel,
) {

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: LunaRoutes.TODAY
    val isTopLevelRoute = MAIN_TABS.any { it.route == currentRoute }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    if (uiState.transient.isDayLogSheetOpen) {
        val targetDate = uiState.transient.dayLogTargetDate
        val targetLog = uiState.logsByEpochDay[targetDate.toEpochDay()]
        val isPeriodDay = targetLog?.isPeriodDay == true ||
            uiState.periods.any { targetDate.toEpochDay() in it.startEpochDay..it.endEpochDay }

        DayLogBottomSheet(
            targetDate = targetDate,
            initialLog = targetLog,
            initialIsPeriodDay = isPeriodDay,
            onDismiss = viewModel::closeDayLogSheet,
            onSave = { moods, symptoms, note, period, flow, water, sleep, temp, pain ->
                viewModel.saveDayLog(targetDate, moods, symptoms, note, period, flow, water, sleep, temp, pain)
            },
        )
    }

    if (uiState.transient.isPetCareSheetOpen) {
        PetCareBottomSheet(
            petName = uiState.preferences.petName,
            accessory = PetAccessory.fromCode(uiState.preferences.petAccessory),
            moods = uiState.todayLog?.moods.orEmpty(),
            isPeriodActive = uiState.summary.isPeriodActiveToday,
            onDismiss = viewModel::closePetCareSheet,
            onSavePetPrefs = { name, acc ->
                viewModel.updatePetPreferences(name, acc.code)
            },
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        val lunaColors = LocalLunaColors.current
        Scaffold(
            containerColor = if (currentRoute == LunaRoutes.TODAY) {
                lunaColors.topGradientStart
            } else {
                MaterialTheme.colorScheme.background
            },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail && isTopLevelRoute) {
                    LunaBottomNavWithCenterFab(
                        currentRoute = currentRoute,
                        onSelectTab = ::navigateToTab,
                        onCenterAddClick = { viewModel.openDayLogSheet() },
                    )
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail && isTopLevelRoute) {
                    LunaNavigationRail(
                        currentRoute = currentRoute,
                        onSelectTab = ::navigateToTab,
                        onCenterAddClick = { viewModel.openDayLogSheet() },
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = LunaRoutes.TODAY,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        composable(LunaRoutes.TODAY) {
                            TodayScreen(
                                uiState = uiState,
                                onOpenSettings = { navController.navigate(LunaRoutes.SETTINGS) },
                                onOpenNotifications = { navController.navigate(LunaRoutes.NOTIFICATIONS) },
                                onPeriodButtonClick = viewModel::onPeriodMainButtonClicked,
                                onConfirmPeriodAlert = viewModel::confirmPeriodStarted,
                                onDismissPeriodAlert = viewModel::dismissPeriodStartPrompt,
                                onOpenMoodLogger = { viewModel.openDayLogSheet() },
                                onOpenPartnerTab = { navigateToTab(LunaRoutes.PARTNER) },
                                onOpenPetCare = viewModel::openPetCareSheet,
                                onAdjustWater = viewModel::adjustTodayWater,
                            )
                        }
                        composable(LunaRoutes.CALENDAR) {
                            CalendarScreen(
                                uiState = uiState,
                                onSelectDate = viewModel::selectCalendarDay,
                                onChangeMonth = viewModel::changeCalendarMonth,
                                onJumpToday = viewModel::jumpCalendarToToday,
                                onTogglePeriodOnSelected = viewModel::togglePeriodOnSelectedDay,
                                onMarkPeriodStartOnSelected = viewModel::markPeriodStartOnSelectedDay,
                                onEditSelectedDayLog = { date -> viewModel.openDayLogSheet(date) },
                            )
                        }
                        composable(LunaRoutes.PARTNER) {
                            LaunchedEffect(Unit) {
                                viewModel.onPartnerScreenVisible()
                            }
                            PartnerScreen(
                                uiState = uiState,
                                onCreatePair = viewModel::createPairOnServer,
                                onJoinPair = viewModel::joinPairOnServer,
                                onSyncNow = viewModel::syncPartnerManually,
                                onDisconnectPair = viewModel::disconnectPair,
                                onSaveOwnerName = viewModel::saveOwnerName,
                                onUpdateSharing = viewModel::updatePartnerSharingSettings,
                                onSwitchRole = viewModel::updateUserRole,
                                onTogglePreview = viewModel::togglePartnerPreviewInOwnerMode,
                            )
                        }
                        composable(LunaRoutes.ANALYSIS) {
                            AnalysisScreen(
                                uiState = uiState,
                                onBuildReport = viewModel::buildShareableCycleReport,
                            )
                        }
                        composable(LunaRoutes.SETTINGS) {
                            SettingsScreen(
                                uiState = uiState,
                                onBack = {
                                    if (navController.previousBackStackEntry != null) {
                                        navController.popBackStack()
                                    }
                                },
                                onUpdateCycleSettings = viewModel::updateCycleSettings,
                                onUpdateTrackingMode = viewModel::updateTrackingMode,
                                onUpdateThemeMode = viewModel::updateThemeMode,
                                onSetSilentUpdates = viewModel::setSilentUpdatesEnabled,
                                onCheckUpdates = viewModel::checkUpdatesManually,
                                onDismissUpdate = viewModel::dismissAvailableUpdate,
                                onDownloadUpdate = viewModel::downloadAndInstallUpdate,
                                isPartnerMode = false,
                                onSwitchRole = viewModel::updateUserRole,
                                onOpenFeedback = { navController.navigate(LunaRoutes.FEEDBACK) },
                            )
                        }
                        composable(LunaRoutes.NOTIFICATIONS) {
                            NotificationsScreen(
                                uiState = uiState,
                                onBack = {
                                    if (navController.previousBackStackEntry != null) {
                                        navController.popBackStack()
                                    }
                                },
                                onUpdateNotifications = viewModel::updateNotificationSettings,
                                onSendTestNotification = viewModel::sendTestNotification,
                            )
                        }
                        composable(LunaRoutes.FEEDBACK) {
                            FeedbackRouteHost(
                                onBack = {
                                    if (navController.previousBackStackEntry != null) {
                                        navController.popBackStack()
                                    }
                                },
                            )
                        }
                    }
                    if (uiState.isHolidaySeason && isTopLevelRoute && currentRoute != LunaRoutes.TODAY) {
                        FallingSnowOverlay(modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

@Composable
private fun PartnerAppShell(
    uiState: LunaUiState,
    viewModel: LunaViewModel,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: PartnerRoutes.HOME
    val lunaColors = LocalLunaColors.current

    Scaffold(
        containerColor = if (currentRoute == PartnerRoutes.HOME) {
            lunaColors.topGradientStart
        } else {
            MaterialTheme.colorScheme.background
        },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = PartnerRoutes.HOME,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(PartnerRoutes.HOME) {
                LaunchedEffect(Unit) {
                    viewModel.onPartnerScreenVisible()
                }
                PartnerHomeScreen(
                    uiState = uiState,
                    onJoinPair = viewModel::joinPairOnServer,
                    onSyncNow = viewModel::syncPartnerManually,
                    onOpenSettings = { navController.navigate(PartnerRoutes.SETTINGS) },
                )
            }
            composable(PartnerRoutes.SETTINGS) {
                SettingsScreen(
                    uiState = uiState,
                    onBack = {
                        if (navController.previousBackStackEntry != null) {
                            navController.popBackStack()
                        }
                    },
                    onUpdateCycleSettings = viewModel::updateCycleSettings,
                    onUpdateThemeMode = viewModel::updateThemeMode,
                    onSetSilentUpdates = viewModel::setSilentUpdatesEnabled,
                    onCheckUpdates = viewModel::checkUpdatesManually,
                    onDismissUpdate = viewModel::dismissAvailableUpdate,
                    onDownloadUpdate = viewModel::downloadAndInstallUpdate,
                    isPartnerMode = true,
                    onDisconnectPair = viewModel::disconnectPair,
                    onSwitchRole = viewModel::updateUserRole,
                    onTogglePartnerAlerts = viewModel::updatePartnerAlertsEnabled,
                    onOpenFeedback = { navController.navigate(PartnerRoutes.FEEDBACK) },
                )
            }
            composable(PartnerRoutes.FEEDBACK) {
                FeedbackRouteHost(
                    onBack = {
                        if (navController.previousBackStackEntry != null) {
                            navController.popBackStack()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun FeedbackRouteHost(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val feedbackViewModel: FeedbackViewModel = viewModel(
        factory = FeedbackViewModel.Factory(
            context = context,
            config = FeedbackConfig(
                baseUrl = BuildConfig.FEEDBACK_BASE_URL,
                appId = BuildConfig.FEEDBACK_APP_ID,
                appVersion = BuildConfig.VERSION_NAME,
            ),
        )
    )
    FeedbackScreen(
        viewModel = feedbackViewModel,
        onBack = onBack,
    )
}

@Composable
private fun LunaBottomNavWithCenterFab(
    currentRoute: String,
    onSelectTab: (String) -> Unit,
    onCenterAddClick: () -> Unit,
) {
    val lunaColors = LocalLunaColors.current

    Surface(
        color = lunaColors.navBarBg,
        tonalElevation = 4.dp,
        shadowElevation = 10.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(74.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround,
            ) {
                BottomNavTabButton(
                    item = MAIN_TABS[0],
                    selected = currentRoute == MAIN_TABS[0].route,
                    onClick = { onSelectTab(MAIN_TABS[0].route) },
                    modifier = Modifier.weight(1f),
                )
                BottomNavTabButton(
                    item = MAIN_TABS[1],
                    selected = currentRoute == MAIN_TABS[1].route,
                    onClick = { onSelectTab(MAIN_TABS[1].route) },
                    modifier = Modifier.weight(1f),
                )

                // Центральная круглая розовая кнопка "+" (как на референсном скриншоте)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    FloatingActionButton(
                        onClick = onCenterAddClick,
                        shape = CircleShape,
                        containerColor = lunaColors.navFabPink,
                        contentColor = lunaColors.onBrightPeriodPink,
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                        modifier = Modifier
                            .size(56.dp)
                            .shadow(8.dp, CircleShape, ambientColor = lunaColors.navFabPink, spotColor = lunaColors.navFabPink)
                            .testTag("nav_center_add_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_quick_add),
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }

                BottomNavTabButton(
                    item = MAIN_TABS[2],
                    selected = currentRoute == MAIN_TABS[2].route,
                    onClick = { onSelectTab(MAIN_TABS[2].route) },
                    modifier = Modifier.weight(1f),
                )
                BottomNavTabButton(
                    item = MAIN_TABS[3],
                    selected = currentRoute == MAIN_TABS[3].route,
                    onClick = { onSelectTab(MAIN_TABS[3].route) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BottomNavTabButton(
    item: NavTabItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lunaColors = LocalLunaColors.current
    val label = stringResource(item.labelRes)

    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag(item.testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(32.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (selected) lunaColors.activePillBg else androidx.compose.ui.graphics.Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LunaNavigationRail(
    currentRoute: String,
    onSelectTab: (String) -> Unit,
    onCenterAddClick: () -> Unit,
) {
    val lunaColors = LocalLunaColors.current
    NavigationRail(
        containerColor = lunaColors.navBarBg,
        header = {
            FloatingActionButton(
                onClick = onCenterAddClick,
                shape = CircleShape,
                containerColor = lunaColors.brightPeriodPink,
                contentColor = lunaColors.onBrightPeriodPink,
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .size(52.dp)
                    .testTag("rail_add_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.cd_quick_add),
                )
            }
        },
    ) {
        MAIN_TABS.forEach { item ->
            val selected = currentRoute == item.route
            val label = stringResource(item.labelRes)
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(item.route) },
                icon = {
                    Icon(
                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = label,
                    )
                },
                label = { Text(label) },
                modifier = Modifier.testTag(item.testTag),
            )
        }
    }
}
