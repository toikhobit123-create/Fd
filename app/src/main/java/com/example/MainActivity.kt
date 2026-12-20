package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.AutomationMode
import com.example.data.model.AutomationScript
import com.example.data.model.StudioStatus
import com.example.service.FloatingOverlayService
import com.example.service.OverlayBridge
import com.example.service.PermissionUtils
import com.example.service.TapFlowAccessibilityService
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ScriptsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.state.MainTab
import com.example.ui.state.TapFlowViewModel
import com.example.ui.theme.TapFlowTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: TapFlowViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            TapFlowTheme(themeMode = settings.themeMode) {
                TapFlowAppRoot(
                    viewModel = viewModel,
                    onMoveToBackground = { moveTaskToBack(true) }
                )
            }
        }
    }
}

private data class NavDestination(
    val tab: MainTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val mainDestinations = listOf(
    NavDestination(
        tab = MainTab.HOME,
        label = "Trang chủ",
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_home"
    ),
    NavDestination(
        tab = MainTab.SCRIPTS,
        label = "Kịch bản",
        selectedIcon = Icons.Rounded.Bookmark,
        unselectedIcon = Icons.Outlined.BookmarkBorder,
        testTag = "nav_scripts"
    ),
    NavDestination(
        tab = MainTab.SETTINGS,
        label = "Cài đặt",
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_settings"
    )
)

@Composable
private fun TapFlowAppRoot(
    viewModel: TapFlowViewModel,
    onMoveToBackground: () -> Unit,
) {
    val context = LocalContext.current
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val scripts by viewModel.scripts.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedScriptFilter.collectAsStateWithLifecycle()
    val studioState by viewModel.studioState.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val isOverlayRunning by OverlayBridge.isOverlayRunning.collectAsStateWithLifecycle()
    val isAccConnected by TapFlowAccessibilityService.isConnected.collectAsStateWithLifecycle()

    var hasOverlayPermission by remember { mutableStateOf(PermissionUtils.hasOverlayPermission(context)) }
    var isAccessibilityEnabled by remember { mutableStateOf(PermissionUtils.isAccessibilityEnabled(context)) }

    // Keep live permission state updated whenever returning from Android Settings
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasOverlayPermission = PermissionUtils.hasOverlayPermission(context)
        isAccessibilityEnabled = PermissionUtils.isAccessibilityEnabled(context)
    }

    LaunchedEffect(isAccConnected) {
        isAccessibilityEnabled = isAccConnected || PermissionUtils.isAccessibilityEnabled(context)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Overlay runs regardless; notification is optional visibility */ }

    val startFloatingOverlay: (AutomationMode, AutomationScript?, Boolean) -> Unit = { mode, script, autoRec ->
        if (!PermissionUtils.hasOverlayPermission(context)) {
            PermissionUtils.openOverlaySettings(context)
        } else if (!PermissionUtils.isAccessibilityEnabled(context)) {
            viewModel.showToast("Vui lòng bật Dịch vụ Trợ năng cho TapFlow")
            PermissionUtils.openAccessibilitySettings(context)
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            FloatingOverlayService.start(
                context = context,
                mode = mode,
                script = script,
                autoRecord = autoRec
            )
            viewModel.showToast("Đã bật thanh nổi! Hãy chuyển sang ứng dụng bạn muốn auto click.")
            onMoveToBackground()
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars,
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            mainDestinations.forEach { dest ->
                                val selected = selectedTab == dest.tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(dest.tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            mainDestinations.forEach { dest ->
                                val selected = selectedTab == dest.tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(dest.tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        when (selectedTab) {
                            MainTab.HOME -> HomeScreen(
                                scripts = scripts,
                                stats = stats,
                                hasOverlayPermission = hasOverlayPermission,
                                isAccessibilityEnabled = isAccessibilityEnabled,
                                isOverlayRunning = isOverlayRunning,
                                onRequestOverlayPermission = {
                                    PermissionUtils.openOverlaySettings(context)
                                },
                                onRequestAccessibilityPermission = {
                                    PermissionUtils.openAccessibilitySettings(context)
                                },
                                onStartOverlayMode = { mode, autoRec ->
                                    startFloatingOverlay(mode, null, autoRec)
                                },
                                onStopOverlay = {
                                    FloatingOverlayService.stop(context)
                                },
                                onOpenInAppSandbox = { mode ->
                                    viewModel.openModeInStudio(mode, mode == AutomationMode.RECORD)
                                },
                                onRunScriptOverlay = { script ->
                                    startFloatingOverlay(script.mode, script, false)
                                },
                                onEditScript = { script ->
                                    viewModel.openScriptInStudio(script, false)
                                },
                                onViewAllScripts = {
                                    viewModel.selectTab(MainTab.SCRIPTS)
                                }
                            )

                            MainTab.SCRIPTS -> ScriptsScreen(
                                scripts = scripts,
                                selectedFilter = selectedFilter,
                                onSelectFilter = viewModel::selectScriptFilter,
                                onOpenScript = { script, autoStart ->
                                    if (autoStart) {
                                        startFloatingOverlay(script.mode, script, false)
                                    } else {
                                        viewModel.openScriptInStudio(script, false)
                                    }
                                },
                                onDuplicateScript = viewModel::duplicateScript,
                                onDeleteScript = viewModel::deleteScript,
                                onRenameScript = viewModel::renameScript,
                                onCreateRecord = {
                                    startFloatingOverlay(AutomationMode.RECORD, null, true)
                                }
                            )

                            MainTab.SETTINGS -> SettingsScreen(
                                settings = settings,
                                stats = stats,
                                onSetThemeMode = viewModel::setThemeMode,
                                onSetDefaultInterval = viewModel::setDefaultInterval,
                                onSetDefaultHold = viewModel::setDefaultHold,
                                onSetJitterDefault = viewModel::setJitterDefault,
                                onSetHaptic = viewModel::setHapticFeedback,
                                onSetShowCoords = viewModel::setShowCoordinates,
                                onSetCountdown = viewModel::setCountdownEnabled,
                                onResetStats = viewModel::resetStats
                            )
                        }
                    }
                }
            }
        }

        // Full-Screen Interactive In-App Sandbox / Script Editor Overlay
        AnimatedVisibility(
            visible = studioState.isOpen,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 12 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 12 })
        ) {
            StudioScreen(
                state = studioState,
                settings = settings,
                onClose = viewModel::closeStudio,
                onTogglePlayback = { tickHaptic ->
                    if (studioState.status == StudioStatus.PLAYING ||
                        studioState.status == StudioStatus.COUNTDOWN
                    ) {
                        viewModel.togglePlayback()
                    } else {
                        viewModel.startPlayback(onTickHaptic = tickHaptic)
                    }
                },
                onToggleRecording = viewModel::toggleRecording,
                onAddTap = viewModel::addTapStep,
                onAddSwipe = viewModel::addSwipeStep,
                onUpdateStepPosition = viewModel::updateStepPosition,
                onUpdateStepTiming = viewModel::updateStepTiming,
                onMoveStep = viewModel::moveStep,
                onDeleteStep = viewModel::deleteStep,
                onClearAllSteps = viewModel::clearAllSteps,
                onUpdateConfig = viewModel::updateStudioConfig,
                onApplyGlobalInterval = viewModel::applyGlobalIntervalToAll,
                onSelectStep = viewModel::selectStep,
                onSaveScript = viewModel::saveCurrentStudioScript,
                onSetBgMode = viewModel::setCanvasBackgroundMode,
                onResetPracticeScore = viewModel::resetPracticeScore,
                onToggleToolbarExpanded = viewModel::toggleToolbarExpanded,
                onToggleToolbarPosition = viewModel::toggleToolbarPosition,
                onRecordStart = viewModel::onRecordGestureStart,
                onRecordMove = viewModel::onRecordGestureMove,
                onRecordEnd = viewModel::onRecordGestureEnd,
                onManualPracticeTap = viewModel::onManualPracticeTap,
            )
        }
    }
}
