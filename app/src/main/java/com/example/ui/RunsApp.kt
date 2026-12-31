package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import android.view.Window
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.assistant.RunsAssistantHelper
import com.example.data.local.ThemeMode
import com.example.guardian.RunsBrowserShieldService
import com.example.guardian.RunsDeviceAdminReceiver
import com.example.guardian.RunsSystemAlerts
import com.example.guardian.WinnersVisualShieldService
import com.example.ui.components.CoachChatSheet
import com.example.ui.components.HardenedChallengeDialog
import com.example.ui.components.LiquidGlassCapsuleBar
import com.example.ui.components.NavCapsuleItem
import com.example.ui.components.PinVerifyDialog
import com.example.ui.components.PrivacySummarySheet
import com.example.ui.components.RunsSymbols
import com.example.ui.components.SetPinDialog
import com.example.ui.components.TermsAndConditionsSheet
import com.example.ui.components.UpdateAvailableDialog
import com.example.ui.components.VisualShieldDisclosureDialog
import com.example.update.AppUpdateChecker
import com.example.ui.screens.HabitsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LandingPageDialog
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProgressScreen
import com.example.ui.screens.ProtectionScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MyApplicationTheme
import com.google.firebase.auth.FirebaseUser

private enum class RunsRoute(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "Início", RunsSymbols.HomeBold, RunsSymbols.Home),
    PROTECTION("protection", "Proteção", RunsSymbols.ShieldHexBold, RunsSymbols.ShieldHex),
    HABITS("habits", "Hábitos", RunsSymbols.HabitRingBold, RunsSymbols.HabitRing),
    PROGRESS("progress", "Progresso", RunsSymbols.ProgressBarsBold, RunsSymbols.ProgressBars),
    SETTINGS("settings", "Ajustes", RunsSymbols.SlidersBold, RunsSymbols.Sliders)
}

@Composable
fun RunsApp(
    viewModel: RunsViewModel,
    currentUser: FirebaseUser? = null,
    isLocalMode: Boolean = false,
    assistTrigger: Int = 0,
    onSignOut: () -> Unit = {},
    onConnectGoogleAccount: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: RunsRoute.HOME.route

    val systemDark = isSystemInDarkTheme()
    val effectiveDark = when (state.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    var showCoachSheet by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var showPrivacySheet by remember { mutableStateOf(false) }
    var showTermsSheet by remember { mutableStateOf(false) }
    var showVisualShieldDisclosure by remember { mutableStateOf(false) }
    var habitsCreateTrigger by remember { mutableIntStateOf(0) }
    var expandPersistenceTrigger by remember { mutableIntStateOf(0) }
    var pendingPinAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var pendingHardenedAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    LaunchedEffect(assistTrigger) {
        if (assistTrigger > 0) {
            showCoachSheet = true
        }
    }

    LaunchedEffect(currentUser?.uid, isLocalMode) {
        if (currentUser != null) {
            viewModel.onUserAuthenticated(
                context = context,
                uid = currentUser.uid,
                displayName = currentUser.displayName,
                email = currentUser.email
            )
        } else if (isLocalMode) {
            viewModel.onLocalModeStarted(context)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.onVpnPermissionGranted(context)
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshSystemState()
    }

    val deviceAdminLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.refreshSystemState()
        when {
            RunsDeviceAdminReceiver.isActive(context) -> {
                viewModel.postToast("Winners ativado como Admin do dispositivo.")
            }
            result.resultCode == Activity.RESULT_CANCELED -> {
                viewModel.postToast("Ativação cancelada. Você pode permitir em Apps de administração do Android.")
            }
            else -> {
                viewModel.postToast("Não foi possível ativar. Abrindo configurações de administração.")
                RunsDeviceAdminReceiver.openDeviceAdminSettings(context)
            }
        }
    }

    val assistantRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshSystemState()
        if (RunsAssistantHelper.isDefaultAssistantHeld(context)) {
            viewModel.postToast("Winners definido como Assistente de IA principal.")
        } else {
            viewModel.postToast("Você pode escolher o Winners nas configurações de Assistente padrão.")
        }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            WinnersVisualShieldService.start(context, result.resultCode, data)
            viewModel.postToast("Escudo Visual IA iniciado.")
        } else {
            viewModel.postToast("Captura de ecrã cancelada. O Escudo Visual IA não foi iniciado.")
        }
    }

    fun requestStartVisualShield() {
        if (RunsBrowserShieldService.isAccessibilitySnapshotSupported()) {
            showVisualShieldDisclosure = true
            return
        }
        val mpm = context.getSystemService(MediaProjectionManager::class.java)
        if (mpm == null) {
            viewModel.postToast("Captura de ecrã indisponível neste dispositivo.")
            return
        }
        val launched = runCatching {
            mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
        }.isSuccess
        if (!launched) {
            viewModel.postToast("Não foi possível abrir o pedido de captura de ecrã.")
        }
    }

    fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.refreshSystemState()
        }
    }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToast()
    }

    fun guardWithPin(title: String, action: () -> Unit) {
        if (state.hasPin) pendingPinAction = title to action else action()
    }

    fun guardCriticalDisable(title: String, action: () -> Unit) {
        guardWithPin(title) {
            pendingHardenedAction = title to action
        }
    }

    fun requestToggleVpn() {
        if (state.isVpnActive) {
            guardCriticalDisable("Pausar proteção VPN") { viewModel.stopVpn(context) }
        } else {
            val prepareIntent = VpnService.prepare(context)
            if (prepareIntent != null) vpnPermissionLauncher.launch(prepareIntent)
            else viewModel.onVpnPermissionGranted(context)
        }
    }

    fun openUsageAccessSettings() {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun openOverlaySettings() {
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun openVpnSettings() {
        if (!RunsSystemAlerts.openVpnSettings(context)) {
            viewModel.postToast("Não foi possível abrir as configurações de VPN neste aparelho.")
        }
    }

    fun openBatterySettings() {
        if (!RunsSystemAlerts.openBatteryOptimizationSettings(context)) {
            viewModel.postToast("Não foi possível abrir as configurações de bateria neste aparelho.")
        }
    }

    fun openUpdateUrl(url: String) {
        if (!AppUpdateChecker.isSafeHttpsUrl(url)) {
            viewModel.postToast("Link de atualização inválido ou inseguro.")
            return
        }
        val opened = runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (!opened) {
            viewModel.postToast("Não foi possível abrir o navegador para baixar a atualização.")
        }
    }

    fun requestDeviceAdmin() {
        if (!RunsDeviceAdminReceiver.isActive(context)) {
            val launched = runCatching {
                deviceAdminLauncher.launch(RunsDeviceAdminReceiver.buildActivationIntent(context))
            }.isSuccess
            if (!launched) {
                val opened = RunsDeviceAdminReceiver.openDeviceAdminSettings(context)
                viewModel.postToast(
                    if (opened) {
                        "Ative o Winners manualmente em Apps de administração."
                    } else {
                        "Não foi possível abrir as configurações de administração neste aparelho."
                    }
                )
            }
        } else {
            guardCriticalDisable("Gerenciar Admin do dispositivo") {
                val opened = RunsDeviceAdminReceiver.openDeviceAdminSettings(context)
                if (!opened) {
                    viewModel.postToast("Não foi possível abrir a tela de Admin do dispositivo.")
                }
            }
        }
    }

    fun openBrowserShieldSettings() {
        val opened = RunsBrowserShieldService.openAccessibilitySettings(context)
        if (!opened) {
            viewModel.postToast("Abra Acessibilidade no Android e ative o Escudo de Navegador do Winners.")
        }
    }

    fun requestDefaultAssistant() {
        val roleIntent = RunsAssistantHelper.buildRequestAssistantRoleIntent(context)
        if (roleIntent != null) {
            val launched = runCatching { assistantRoleLauncher.launch(roleIntent) }.isSuccess
            if (launched) return
        }
        if (!RunsAssistantHelper.openAssistantSystemSettings(context)) {
            viewModel.postToast("Abra Configurações → Apps padrão → Assistente digital para escolher o Winners.")
        }
    }

    fun navigateTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(state.openUpdateConfigTrigger) {
        if (state.openUpdateConfigTrigger > 0 && currentRoute != RunsRoute.SETTINGS.route) {
            navigateTab(RunsRoute.SETTINGS.route)
        }
    }

    val capsuleItems = remember {
        RunsRoute.entries.map {
            NavCapsuleItem(it.route, it.label, it.selectedIcon, it.unselectedIcon)
        }
    }

    MyApplicationTheme(darkTheme = effectiveDark) {
        val view = LocalView.current
        val hasBlueTopHeader = currentRoute == RunsRoute.HOME.route || currentRoute == RunsRoute.PROGRESS.route
        if (!view.isInEditMode) {
            SideEffect {
                val window = (view.context as? Activity)?.window
                if (window != null) {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !effectiveDark && !(state.onboardingCompleted && hasBlueTopHeader)
                    controller.isAppearanceLightNavigationBars = !effectiveDark
                }
            }
        }
        if (!state.onboardingLoaded) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
        } else if (!state.onboardingCompleted) {
            OnboardingScreen(
                initialTags = state.selectedFocusTags,
                initialUserName = state.userName,
                initialMascotName = state.mascotName,
                initialDailyFocusMinutes = state.dailyFocusGoalMinutes,
                initialPrimaryDistraction = state.primaryDistraction,
                hasNotificationPermission = state.permissions.hasNotificationPermission,
                hasVpnActive = state.isVpnActive,
                hasUsageAccess = state.permissions.hasUsageAccess,
                onRequestNotifications = ::requestNotificationPermission,
                onRequestVpn = ::requestToggleVpn,
                onOpenUsageAccess = ::openUsageAccessSettings,
                onComplete = { tags, uName, mName, goalMin, distraction, bedStart, bedEnd, enableBed, diagnosis, chosenPreset ->
                    viewModel.completeOnboarding(
                        selectedTags = tags,
                        userName = uName,
                        mascotName = mName,
                        dailyFocusGoalMinutes = goalMin,
                        primaryDistraction = distraction,
                        bedtimeStartHour = bedStart,
                        bedtimeEndHour = bedEnd,
                        enableBedtime = enableBed,
                        createDailyFocusGoal = true,
                        diagnosisScore = diagnosis.score,
                        diagnosisLevel = diagnosis.level.name,
                        estimatedDailyHours = diagnosis.estimatedDailyHours,
                        protectionPreset = chosenPreset
                    )
                }
            )
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                val actionIcon = when (currentRoute) {
                    RunsRoute.HABITS.route -> RunsSymbols.PlusThin
                    RunsRoute.PROTECTION.route -> RunsSymbols.PulseWave
                    RunsRoute.SETTINGS.route -> RunsSymbols.SyncWaves
                    else -> RunsSymbols.BubbleLines
                }
                val actionDesc = when (currentRoute) {
                    RunsRoute.HABITS.route -> "Nova meta ou hábito"
                    RunsRoute.PROTECTION.route -> "Alternar proteção VPN"
                    RunsRoute.SETTINGS.route -> "Resumo do dia com IA"
                    else -> "Abrir Coach IA"
                }
                val onActionClick: () -> Unit = {
                    when (currentRoute) {
                        RunsRoute.HABITS.route -> habitsCreateTrigger++
                        RunsRoute.PROTECTION.route -> requestToggleVpn()
                        RunsRoute.SETTINGS.route -> {
                            showCoachSheet = true
                            viewModel.requestDailyCoachInsight()
                        }
                        else -> showCoachSheet = true
                    }
                }

                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .navigationBarsPadding()
                                .padding(bottom = if (useRail) 12.dp else 88.dp)
                        )
                    },
                    contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            if (useRail) {
                                NavigationRail(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.statusBarsPadding()
                                ) {
                                    Spacer(modifier = Modifier.height(16.dp))
                                    RunsRoute.entries.forEach { dest ->
                                        val selected = currentRoute == dest.route
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { navigateTab(dest.route) },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = dest.label
                                                )
                                            },
                                            label = { Text(dest.label, maxLines = 1) },
                                            modifier = Modifier.testTag("rail_${dest.route}")
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                NavHost(
                                    navController = navController,
                                    startDestination = RunsRoute.HOME.route,
                                    enterTransition = {
                                        fadeIn(animationSpec = tween(220)) +
                                            scaleIn(initialScale = 0.97f, animationSpec = tween(240))
                                    },
                                    exitTransition = {
                                        fadeOut(animationSpec = tween(150))
                                    },
                                    popEnterTransition = {
                                        fadeIn(animationSpec = tween(220)) +
                                            scaleIn(initialScale = 0.97f, animationSpec = tween(240))
                                    },
                                    popExitTransition = {
                                        fadeOut(animationSpec = tween(150))
                                    },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .widthIn(max = 720.dp)
                                ) {
                                    composable(RunsRoute.HOME.route) {
                                        HomeScreen(
                                            state = state,
                                            onInteractMascot = viewModel::interactWithMascot,
                                            onOpenCoach = { showCoachSheet = true },
                                            onRequestToggleVpn = ::requestToggleVpn,
                                            onStartQuickFocus = { viewModel.startFocusSession(25) },
                                            onCancelFocus = { viewModel.cancelFocusSession() },
                                            onToggleGoal = viewModel::toggleGoal,
                                            onNavigateToHabits = { navigateTab(RunsRoute.HABITS.route) },
                                            onNavigateToProtection = { navigateTab(RunsRoute.PROTECTION.route) },
                                            onApproveConfirmation = { item ->
                                                viewModel.rejectConfirmation(item)
                                            },
                                            onRejectConfirmation = viewModel::rejectConfirmation,
                                            onTriggerOneTapUpdate = {
                                                viewModel.triggerOneTapUpdate(context, ::openUpdateUrl)
                                            },
                                            onCancelApkDownload = viewModel::cancelApkDownload,
                                            onDismissUpdateBanner = viewModel::dismissHomeUpdateBanner
                                        )
                                    }
                                    composable(RunsRoute.PROTECTION.route) {
                                        ProtectionScreen(
                                            state = state,
                                            onRequestToggleVpn = ::requestToggleVpn,
                                            onAddDomain = { d, c -> viewModel.addDomain(context, d, c) },
                                            onToggleDomain = { d ->
                                                if (d.source == "sistema" && d.category == "adulto" && d.isEnabled) {
                                                    guardCriticalDisable("Desativar regra de proteção") { viewModel.toggleDomain(context, d) }
                                                } else {
                                                    viewModel.toggleDomain(context, d)
                                                }
                                            },
                                            onAddKeyword = { k -> viewModel.addKeyword(context, k) },
                                            onToggleKeyword = { k -> viewModel.toggleKeyword(context, k) },
                                            onSaveAppLimit = viewModel::saveAppLimit,
                                            onAddSchedule = viewModel::addSchedule,
                                            onToggleSchedule = viewModel::toggleSchedule,
                                            onDeleteSchedule = viewModel::deleteSchedule,
                                            onStartFocus = { min -> viewModel.startFocusSession(min) },
                                            onCancelFocus = { viewModel.cancelFocusSession() },
                                            onOpenUsageAccessSettings = ::openUsageAccessSettings,
                                            onOpenBrowserShieldSettings = ::openBrowserShieldSettings,
                                            onOpenPersistenceSettings = {
                                                expandPersistenceTrigger++
                                                navigateTab(RunsRoute.SETTINGS.route)
                                            },
                                            onStartVisualShield = ::requestStartVisualShield,
                                            onTogglePauseVisualShield = { viewModel.togglePauseVisualShield(context) },
                                            onStopVisualShield = {
                                                guardCriticalDisable("Parar Escudo Visual IA") {
                                                    viewModel.stopVisualShield(context)
                                                }
                                            },
                                            onSetVisualScanInterval = viewModel::setVisualScanIntervalSeconds,
                                            onTogglePinterestLinkBlock = { enabled ->
                                                if (!enabled) {
                                                    guardCriticalDisable("Desativar bloqueio de links no Pinterest") {
                                                        viewModel.setPinterestLinkBlockEnabled(false)
                                                    }
                                                } else {
                                                    viewModel.setPinterestLinkBlockEnabled(true)
                                                }
                                            },
                                            onToggleSettingsSelfProtect = { enabled ->
                                                if (!enabled) {
                                                    guardCriticalDisable("Desativar proteção dos Ajustes") {
                                                        viewModel.setSettingsSelfProtectEnabled(false)
                                                    }
                                                } else {
                                                    viewModel.setSettingsSelfProtectEnabled(true)
                                                }
                                            },
                                            onRequestTempSettingsUnlock = {
                                                guardWithPin("Desbloquear página do Winners nos Ajustes") {
                                                    viewModel.unlockSettingsTemporarily(5)
                                                }
                                            },
                                            onApplyPreset = { preset ->
                                                val isDowngradeFromBlindado =
                                                    state.protectionPreset == com.example.guardian.ProtectionPreset.BLINDADO &&
                                                        preset != com.example.guardian.ProtectionPreset.BLINDADO &&
                                                        (state.hasPin || state.settingsSelfProtectEnabled)
                                                if (isDowngradeFromBlindado) {
                                                    guardCriticalDisable("Reduzir proteção do modo Blindado para ${preset.labelPt}") {
                                                        viewModel.applyProtectionPreset(context, preset)
                                                    }
                                                } else {
                                                    viewModel.applyProtectionPreset(context, preset)
                                                    if (preset.requiresVpn && !state.isVpnActive) {
                                                        requestToggleVpn()
                                                    }
                                                }
                                            }
                                        )
                                    }
                                    composable(RunsRoute.HABITS.route) {
                                        HabitsScreen(
                                            state = state,
                                            openCreateTrigger = habitsCreateTrigger,
                                            onAddGoal = viewModel::addGoal,
                                            onToggleGoal = viewModel::toggleGoal,
                                            onDeleteGoal = viewModel::deleteGoal,
                                            onAddHabit = viewModel::addHabit,
                                            onCheckInHabit = viewModel::checkInHabit,
                                            onDeleteHabit = viewModel::deleteHabit
                                        )
                                    }
                                    composable(RunsRoute.PROGRESS.route) {
                                        ProgressScreen(
                                            state = state,
                                            onOpenUsageAccessSettings = ::openUsageAccessSettings
                                        )
                                    }
                                    composable(RunsRoute.SETTINGS.route) {
                                        SettingsScreen(
                                            state = state,
                                            expandPersistenceTrigger = expandPersistenceTrigger,
                                            onSetThemeMode = viewModel::setThemeMode,
                                            onToggleOverlay = { enabled ->
                                                when {
                                                    enabled && !state.permissions.hasOverlayPermission -> openOverlaySettings()
                                                    !enabled -> guardCriticalDisable("Desativar mascote flutuante") {
                                                        viewModel.setOverlayEnabled(context, false)
                                                    }
                                                    else -> viewModel.setOverlayEnabled(context, true)
                                                }
                                            },
                                            onOverlaySizeChange = { dp -> viewModel.setOverlaySize(context, dp) },
                                            onSetOverlayAutoHide = { enabled, seconds ->
                                                viewModel.setOverlayAutoHide(context, enabled, seconds)
                                            },
                                            onToggleAutoStartBoot = { enabled ->
                                                if (!enabled) {
                                                    guardCriticalDisable("Desativar início após reinício") {
                                                        viewModel.setAutoStartOnBoot(false)
                                                    }
                                                } else {
                                                    viewModel.setAutoStartOnBoot(true)
                                                }
                                            },
                                            onToggleRestoreOverlayBoot = { enabled ->
                                                if (!enabled) {
                                                    guardCriticalDisable("Desativar mascote ao reiniciar") {
                                                        viewModel.setRestoreOverlayOnBoot(false)
                                                    }
                                                } else {
                                                    viewModel.setRestoreOverlayOnBoot(true)
                                                }
                                            },
                                            onToggleBootNotify = { enabled ->
                                                if (!enabled) {
                                                    guardCriticalDisable("Desativar aviso de retomada") {
                                                        viewModel.setBootNotifyEnabled(false)
                                                    }
                                                } else {
                                                    viewModel.setBootNotifyEnabled(true)
                                                }
                                            },
                                            onToggleNotifications = viewModel::setNotificationsEnabled,
                                            onRequestSetPin = { showSetPinDialog = true },
                                            onRequestRemovePin = {
                                                guardCriticalDisable("Remover PIN de proteção") { viewModel.removePin() }
                                            },
                                            onOpenUsageAccessSettings = ::openUsageAccessSettings,
                                            onOpenBrowserShieldSettings = ::openBrowserShieldSettings,
                                            onRequestDefaultAssistant = ::requestDefaultAssistant,
                                            onOpenOverlaySettings = ::openOverlaySettings,
                                            onToggleProactiveMascot = viewModel::toggleProactiveMascot,
                                            onMuteMascotOneHour = viewModel::muteMascotOneHour,
                                            onClearMascotMute = viewModel::clearMascotMute,
                                            onOpenVpnSettings = ::openVpnSettings,
                                            onOpenBatterySettings = ::openBatterySettings,
                                            onRequestDeviceAdmin = ::requestDeviceAdmin,
                                            onToggleBackgroundProtection = { enabled ->
                                                if (!enabled) {
                                                    guardCriticalDisable("Desativar Proteção Winners 24h") {
                                                        viewModel.setBackgroundProtectionEnabled(context, false)
                                                    }
                                                } else {
                                                    viewModel.setBackgroundProtectionEnabled(context, true)
                                                }
                                            },
                                            onToggleSettingsSelfProtect = { enabled ->
                                                if (!enabled) {
                                                    guardCriticalDisable("Desativar proteção dos Ajustes") {
                                                        viewModel.setSettingsSelfProtectEnabled(false)
                                                    }
                                                } else {
                                                    viewModel.setSettingsSelfProtectEnabled(true)
                                                }
                                            },
                                            onRequestTempSettingsUnlock = {
                                                guardWithPin("Desbloquear página do Winners nos Ajustes") {
                                                    viewModel.unlockSettingsTemporarily(5)
                                                }
                                            },
                                            onToggleSleepScreenLock = { enabled ->
                                                if (!enabled) {
                                                    guardCriticalDisable("Desativar bloqueio no Modo Sono") {
                                                        viewModel.setSleepScreenLockEnabled(false)
                                                    }
                                                } else {
                                                    viewModel.setSleepScreenLockEnabled(true)
                                                }
                                            },
                                            onTriggerBedtimeLockNow = { viewModel.triggerBedtimeLockNow(context) },
                                            onSignOut = onSignOut,
                                            onConnectGoogleAccount = onConnectGoogleAccount,
                                            onToggleAutoCheckUpdates = viewModel::setAutoCheckUpdates,
                                            onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                                            onTriggerOneTapUpdate = {
                                                viewModel.triggerOneTapUpdate(context, ::openUpdateUrl)
                                            },
                                            onCancelApkDownload = viewModel::cancelApkDownload,
                                            onUpdateUserName = viewModel::updateUserName,
                                            onUpdateMascotName = viewModel::updateMascotName,
                                            onUpdateDailyFocusGoal = viewModel::updateDailyFocusGoalMinutes,
                                            onReopenOnboarding = viewModel::reopenOnboarding,
                                            onOpenPrivacySummary = { showPrivacySheet = true },
                                            onOpenTerms = { showTermsSheet = true },
                                            onAcceptTerms = viewModel::acceptCurrentTerms
                                        )
                                    }
                                }
                            }
                        }

                        // Barra Inferior Flutuante Liquid Glass + Botão Circular Separado + Fade de leitura
                        if (!useRail) {
                            val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                            val scrimBg = MaterialTheme.colorScheme.background
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(100.dp + navBottomInset)
                                    .background(
                                        Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0.0f to Color.Transparent,
                                                0.36f to scrimBg.copy(alpha = 0.86f),
                                                0.72f to scrimBg.copy(alpha = 0.98f),
                                                1.0f to scrimBg
                                            )
                                        )
                                    )
                            )
                            LiquidGlassCapsuleBar(
                                items = capsuleItems,
                                currentRoute = currentRoute,
                                onSelect = ::navigateTab,
                                actionIcon = actionIcon,
                                actionContentDescription = actionDesc,
                                onActionClick = onActionClick,
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                    }
                }

                if (showCoachSheet) {
                    CoachChatSheet(
                        messages = state.coachMessages,
                        isBusy = state.isCoachBusy,
                        streamingText = state.coachStreamingText,
                        errorMessage = state.coachError,
                        executedActions = state.executedCoachActions,
                        suggestedChips = state.coachSuggestedChips,
                        mascotName = state.mascotName,
                        onSendMessage = viewModel::sendMessageToCoach,
                        onRequestDailyInsight = viewModel::requestDailyCoachInsight,
                        onUndoAction = viewModel::undoCoachAction,
                        onDismissError = viewModel::clearCoachError,
                        onDismiss = { showCoachSheet = false }
                    )
                }

                if (showPrivacySheet) {
                    PrivacySummarySheet(onDismiss = { showPrivacySheet = false })
                }

                if (showTermsSheet) {
                    TermsAndConditionsSheet(
                        acceptedVersion = state.termsAcceptedVersion,
                        onAccept = viewModel::acceptCurrentTerms,
                        onDismiss = { showTermsSheet = false }
                    )
                }

                if (showVisualShieldDisclosure) {
                    VisualShieldDisclosureDialog(
                        isAccessibilityEnabled = state.permissions.isBrowserShieldEnabled,
                        intervalSeconds = state.visualScanIntervalSeconds,
                        onConfirm = {
                            showVisualShieldDisclosure = false
                            viewModel.startAccessibilityVisualShield(context)
                        },
                        onOpenAccessibilitySettings = {
                            showVisualShieldDisclosure = false
                            openBrowserShieldSettings()
                            viewModel.postToast("Ativa a Acessibilidade do Winners e depois toca em Ligar.")
                        },
                        onDismiss = { showVisualShieldDisclosure = false }
                    )
                }

                if (showSetPinDialog) {
                    SetPinDialog(
                        onSave = viewModel::setNewPin,
                        onDismiss = { showSetPinDialog = false }
                    )
                }

                val activeUpdate = state.availableUpdate
                if (state.showUpdateDialog && activeUpdate != null) {
                    UpdateAvailableDialog(
                        update = activeUpdate,
                        currentVersionName = state.currentVersionName,
                        onDownload = {
                            viewModel.triggerOneTapUpdate(context, ::openUpdateUrl)
                        },
                        onLater = viewModel::dismissUpdateDialog,
                        onIgnoreVersion = viewModel::ignoreAvailableUpdate
                    )
                }

                pendingPinAction?.let { (title, action) ->
                    PinVerifyDialog(
                        title = title,
                        description = "Digite seu PIN de proteção para autorizar esta alteração.",
                        onVerify = viewModel::verifyPin,
                        lockoutUntilMs = state.pinLockoutUntilMs,
                        onSuccess = {
                            pendingPinAction = null
                            action()
                        },
                        onDismiss = { pendingPinAction = null }
                    )
                }

                pendingHardenedAction?.let { (title, action) ->
                    HardenedChallengeDialog(
                        actionTitle = title,
                        onCompleted = {
                            pendingHardenedAction = null
                            action()
                        },
                        onDismiss = { pendingHardenedAction = null }
                    )
                }
            }
        }
    }
}
