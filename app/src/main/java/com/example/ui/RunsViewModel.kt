package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.RunsApplication
import com.example.assistant.RunsAssistantHelper
import com.example.data.cloud.RunsCloudRepository
import com.example.data.local.*
import com.example.guardian.InstalledAppInfo
import com.example.guardian.PinSecurityManager
import com.example.guardian.RunsBrowserShieldService
import com.example.guardian.RunsCoachBackgroundService
import com.example.guardian.RunsDeviceAdminReceiver
import com.example.guardian.RunsSystemAlerts
import com.example.guardian.RunsVpnService
import com.example.guardian.UsageStatsHelper
import com.example.mascot.FloatingMascotOverlayService
import com.example.mascot.MascotEmotion
import com.example.mascot.MascotExpression
import com.example.mascot.MascotStateMachine
import com.example.mascot.MascotVisualStyle
import com.example.mcp.LocalMcpHttpServer
import com.example.mcp.McpResult
import com.example.update.ApkDownloadResult
import com.example.update.ApkLaunchResult
import com.example.update.ApkUpdateInstaller
import com.example.update.AppUpdateChecker
import com.example.update.AppUpdateInfo
import com.example.update.UpdateCheckResult
import com.example.update.UpdateInstallStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import okhttp3.Call
import org.json.JSONObject
import java.io.File
import java.util.Calendar

data class SystemPermissionsState(
    val hasUsageAccess: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val isDeviceAdminActive: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val isIgnoringBatteryOptimizations: Boolean = false,
    val isBrowserShieldEnabled: Boolean = false,
    val isAssistantRoleAvailable: Boolean = false,
    val isDefaultAssistantHeld: Boolean = false
)

sealed class UpdateDownloadState {
    data object Idle : UpdateDownloadState()
    data class Downloading(
        val versionName: String,
        val progressPercent: Int?,
        val downloadedMb: Float,
        val totalMb: Float?
    ) : UpdateDownloadState()
    data class ReadyToInstall(
        val versionName: String,
        val filePath: String
    ) : UpdateDownloadState()
    data class AwaitingInstallPermission(
        val versionName: String,
        val filePath: String
    ) : UpdateDownloadState()
    data class Error(val message: String) : UpdateDownloadState()
}

data class RunsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val darkTheme: Boolean = true,
    val onboardingLoaded: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val selectedFocusTags: Set<String> = emptySet(),
    val userName: String = "",
    val mascotName: String = "Runs",
    val dailyFocusGoalMinutes: Int = 60,
    val primaryDistraction: String = "",
    val isVpnActive: Boolean = false,
    val vpnDesiredActive: Boolean = false,
    val autoStartOnBoot: Boolean = true,
    val restoreOverlayOnBoot: Boolean = true,
    val bootNotifyEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val blockAdultEnabled: Boolean = true,
    val hasPin: Boolean = false,
    val failedPinAttempts: Int = 0,
    val updateSourceUrl: String = "",
    val defaultUpdateRepo: String = BuildConfig.DEFAULT_UPDATE_REPO,
    val effectiveUpdateSource: String = BuildConfig.DEFAULT_UPDATE_REPO,
    val autoCheckUpdates: Boolean = true,
    val dismissedUpdateVersion: String = "",
    val updateBannerDismissedVersion: String = "",
    val lastUpdateCheckMs: Long = 0L,
    val isCheckingUpdate: Boolean = false,
    val availableUpdate: AppUpdateInfo? = null,
    val showUpdateDialog: Boolean = false,
    val downloadState: UpdateDownloadState = UpdateDownloadState.Idle,
    val updateStatusMessage: String? = null,
    val openUpdateConfigTrigger: Int = 0,
    val currentVersionName: String = BuildConfig.VERSION_NAME,
    val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    val focusEndEpochMs: Long = 0L,
    val focusRemainingSeconds: Long = 0L,
    val focusDurationMin: Int = 25,
    val focusLabel: String = "Foco profundo",
    val overlayEnabled: Boolean = false,
    val overlaySizeDp: Int = 68,
    val overlayAutoHideEnabled: Boolean = true,
    val overlayAutoHideSeconds: Int = 8,
    val mascotEmotion: MascotEmotion = MascotEmotion.FELIZ,
    val mascotVisualStyle: MascotVisualStyle = MascotVisualStyle.AURA_GLASS,
    val mascotExpression: MascotExpression = MascotExpression.NONE,
    val mascotExpressionSeq: Int = 0,
    val mascotBubble: String = "Estou aqui com você. Pronto para proteger seu foco hoje.",
    val showArmsAndLegs: Boolean = true,
    val domains: List<BlockedDomainEntity> = emptyList(),
    val keywords: List<BlockedKeywordEntity> = emptyList(),
    val appLimits: List<AppLimitEntity> = emptyList(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val schedules: List<ScreenScheduleEntity> = emptyList(),
    val recentEvents: List<UsageEventEntity> = emptyList(),
    val goals: List<GoalEntity> = emptyList(),
    val habits: List<HabitEntity> = emptyList(),
    val achievements: List<AchievementEntity> = emptyList(),
    val coachConnection: CoachConnectionEntity = CoachConnectionEntity(),
    val coachPermissions: List<CoachPermissionEntity> = emptyList(),
    val coachMessages: List<CoachMessageEntity> = emptyList(),
    val pendingConfirmations: List<PendingConfirmationEntity> = emptyList(),
    val auditLogs: List<McpAuditLogEntity> = emptyList(),
    val mcpTokenConfigured: Boolean = false,
    val isMcpBusy: Boolean = false,
    val accountEmail: String = "",
    val isLocalMode: Boolean = false,
    val mcpEndpointUrl: String = LocalMcpHttpServer.LOCAL_ENDPOINT_URL,
    val mcpBridgeId: String = "",
    val mcpBridgeSecret: String = "",
    val mcpBridgeLink: String = "",
    val mcpJsonConfig: String = "",
    val mcpServer24hEnabled: Boolean = true,
    val mcpService24hRunning: Boolean = false,
    val sleepScreenLockEnabled: Boolean = true,
    val permissions: SystemPermissionsState = SystemPermissionsState(),
    val blockedTodayCount: Int = 0,
    val focusMinutesToday: Int = 0,
    val weeklyBlocks: List<Int> = List(7) { 0 },
    val weeklyFocusMin: List<Int> = List(7) { 0 },
    val prevWeeklyBlocks: List<Int> = List(7) { 0 },
    val prevWeeklyFocusMin: List<Int> = List(7) { 0 },
    val weeklyFocusSessions: List<Int> = List(7) { 0 },
    val totalFocusPrevWeek: Int = 0,
    val totalBlocksPrevWeek: Int = 0,
    val toastMessage: String? = null
)

class RunsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as RunsApplication
    private val repo = app.repository
    private val prefs = app.preferences
    private val mcpClient = app.mcpClient
    private val dispatcher = app.coachToolDispatcher

    private val _toastMessage = MutableStateFlow<String?>(null)
    private val _focusRemainingSeconds = MutableStateFlow(0L)
    private val _isMcpBusy = MutableStateFlow(false)
    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val _permissions = MutableStateFlow(SystemPermissionsState())

    private val _uiState = MutableStateFlow(RunsUiState())
    val uiState: StateFlow<RunsUiState> = _uiState.asStateFlow()

    private var refreshSystemJob: Job? = null
    private var downloadApkJob: Job? = null
    private var activeDownloadCall: Call? = null
    private var autoUpdateChecked = false
    private var lastSyncedUid: String? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repo.ensureSeeded()
            prefs.ensureMcpBridgeCredentials()
        }
        observeAllSources()
        refreshSystemState()
        startFocusTicker()
    }

    private fun observeAllSources() {
        // Grupo 1: Tema + Onboarding + Perfil
        viewModelScope.launch {
            combine(
                prefs.themeMode,
                prefs.onboardingCompleted,
                prefs.selectedFocusTags
            ) { mode, done, tags ->
                Triple(mode, done, tags)
            }.collect { (mode, done, tags) ->
                _uiState.update {
                    it.copy(
                        themeMode = mode,
                        darkTheme = mode != ThemeMode.LIGHT,
                        onboardingLoaded = true,
                        onboardingCompleted = done,
                        selectedFocusTags = tags
                    )
                }
            }
        }

        viewModelScope.launch {
            combine(
                prefs.userName,
                prefs.mascotName,
                prefs.dailyFocusGoalMinutes,
                prefs.primaryDistraction
            ) { uName, mName, goalMin, distraction ->
                Quad(uName, mName, goalMin, distraction)
            }.collect { (uName, mName, goalMin, distraction) ->
                _uiState.update {
                    it.copy(
                        userName = uName,
                        mascotName = mName,
                        dailyFocusGoalMinutes = goalMin,
                        primaryDistraction = distraction
                    )
                }
            }
        }

        viewModelScope.launch {
            combine(
                RunsVpnService.isRunning,
                prefs.vpnDesiredActive,
                prefs.autoStartOnBoot,
                prefs.notificationsEnabled
            ) { vpnRun, vpnDes, boot, notif ->
                listOf(vpnRun, vpnDes, boot, notif)
            }.collect { vals ->
                _uiState.update {
                    it.copy(
                        isVpnActive = vals[0],
                        vpnDesiredActive = vals[1],
                        autoStartOnBoot = vals[2],
                        notificationsEnabled = vals[3]
                    )
                }
            }
        }

        viewModelScope.launch {
            combine(
                prefs.blockAdultEnabled,
                prefs.hasPin,
                prefs.failedPinAttempts,
                prefs.overlayEnabled,
                prefs.overlaySizeDp
            ) { adult, hasPin, fails, overlay, size ->
                Triple(adult to hasPin, fails, overlay to size)
            }.collect { (pair1, fails, pair2) ->
                _uiState.update {
                    it.copy(
                        blockAdultEnabled = pair1.first,
                        hasPin = pair1.second,
                        failedPinAttempts = fails,
                        overlayEnabled = pair2.first,
                        overlaySizeDp = pair2.second
                    )
                }
            }
        }

        viewModelScope.launch {
            combine(
                prefs.mascotVisualStyle,
                prefs.overlayAutoHideEnabled,
                prefs.overlayAutoHideSeconds
            ) { styleKey, autoHide, hideSec ->
                Triple(MascotVisualStyle.fromKey(styleKey), autoHide, hideSec)
            }.collect { (style, autoHide, hideSec) ->
                _uiState.update {
                    it.copy(
                        mascotVisualStyle = style,
                        overlayAutoHideEnabled = autoHide,
                        overlayAutoHideSeconds = hideSec
                    )
                }
            }
        }

        viewModelScope.launch {
            combine(
                prefs.restoreOverlayOnBoot,
                prefs.bootNotifyEnabled,
                prefs.updateSourceUrl,
                prefs.autoCheckUpdates,
                prefs.dismissedUpdateVersion
            ) { restoreOv, bootNotify, updUrl, autoChk, dismissed ->
                PersistenceUpdateTuple(restoreOv, bootNotify, updUrl, autoChk, dismissed)
            }.collect { tuple ->
                val effectiveSource = BuildConfig.DEFAULT_UPDATE_REPO
                _uiState.update {
                    it.copy(
                        restoreOverlayOnBoot = tuple.restoreOverlayOnBoot,
                        bootNotifyEnabled = tuple.bootNotifyEnabled,
                        updateSourceUrl = tuple.updateSourceUrl,
                        effectiveUpdateSource = effectiveSource,
                        autoCheckUpdates = tuple.autoCheckUpdates,
                        dismissedUpdateVersion = tuple.dismissedUpdateVersion
                    )
                }
                if (!autoUpdateChecked && tuple.autoCheckUpdates && effectiveSource.isNotBlank()) {
                    autoUpdateChecked = true
                    val last = prefs.lastUpdateCheckMs.first()
                    val sixHoursMs = 6L * 60L * 60L * 1000L
                    if (System.currentTimeMillis() - last > sixHoursMs) {
                        checkForUpdates(manual = false)
                    }
                }
            }
        }

        viewModelScope.launch {
            prefs.lastUpdateCheckMs.collect { ts ->
                _uiState.update { it.copy(lastUpdateCheckMs = ts) }
            }
        }

        viewModelScope.launch {
            ApkUpdateInstaller.installStatus.collect { status ->
                when (status) {
                    UpdateInstallStatus.Succeeded -> {
                        ApkUpdateInstaller.resetInstallStatus()
                        _uiState.update {
                            it.copy(
                                downloadState = UpdateDownloadState.Idle,
                                updateStatusMessage = "Atualização instalada com sucesso!"
                            )
                        }
                        showToast("Atualização instalada com sucesso!")
                    }
                    UpdateInstallStatus.Cancelled -> {
                        ApkUpdateInstaller.resetInstallStatus()
                        _uiState.update {
                            it.copy(updateStatusMessage = "Instalação cancelada. Toque em Instalar para tentar novamente.")
                        }
                        showToast("Instalação cancelada.")
                    }
                    is UpdateInstallStatus.Failed -> {
                        ApkUpdateInstaller.resetInstallStatus()
                        _uiState.update {
                            it.copy(
                                downloadState = UpdateDownloadState.Error(status.message),
                                updateStatusMessage = status.message
                            )
                        }
                        showToast(status.message)
                    }
                    else -> Unit
                }
            }
        }

        viewModelScope.launch {
            combine(
                prefs.focusEndEpochMs,
                prefs.focusDurationMin,
                prefs.focusLabel,
                _focusRemainingSeconds
            ) { endMs, dur, label, rem ->
                Quad(endMs, dur, label, rem)
            }.collect { (endMs, dur, label, rem) ->
                _uiState.update {
                    it.copy(
                        focusEndEpochMs = endMs,
                        focusDurationMin = dur,
                        focusLabel = label,
                        focusRemainingSeconds = rem
                    )
                }
            }
        }

        viewModelScope.launch {
            repo.mascotProfile.collect { profile ->
                if (profile != null) {
                    _uiState.update {
                        it.copy(
                            mascotEmotion = MascotEmotion.fromKey(profile.emotion),
                            mascotBubble = profile.statusBubble,
                            showArmsAndLegs = profile.showArmsAndLegs
                        )
                    }
                }
            }
        }

        viewModelScope.launch {
            repo.domains.collect { list -> _uiState.update { it.copy(domains = list) } }
        }
        viewModelScope.launch {
            repo.keywords.collect { list -> _uiState.update { it.copy(keywords = list) } }
        }
        viewModelScope.launch {
            repo.appLimits.collect { list -> _uiState.update { it.copy(appLimits = list) } }
        }
        viewModelScope.launch {
            repo.schedules.collect { list -> _uiState.update { it.copy(schedules = list) } }
        }
        viewModelScope.launch {
            repo.recentEvents.collect { events ->
                _uiState.update { it.copy(recentEvents = events) }
            }
        }
        viewModelScope.launch(Dispatchers.Default) {
            val fourteenDaysAgo = startOfDayMs(-13)
            repo.observeEventsSince(fourteenDaysAgo).collect { events ->
                val startOfToday = startOfDayMs(0)
                val blocksToday = events.count {
                    it.timestamp >= startOfToday && (it.eventType == "DOMAIN_BLOCKED" || it.eventType == "APP_BLOCKED")
                }
                val focusToday = events.filter {
                    it.timestamp >= startOfToday && it.eventType == "FOCUS_COMPLETED"
                }.sumOf { it.durationMinutes }

                val wBlocks = MutableList(7) { 0 }
                val wFocus = MutableList(7) { 0 }
                val wSessions = MutableList(7) { 0 }
                val prevBlocks = MutableList(7) { 0 }
                val prevFocus = MutableList(7) { 0 }

                for (dayOffset in 6 downTo 0) {
                    val idx = 6 - dayOffset
                    val curStart = startOfDayMs(-dayOffset)
                    val curEnd = curStart + 86_400_000L
                    val prevStart = startOfDayMs(-dayOffset - 7)
                    val prevEnd = prevStart + 86_400_000L

                    val curDayEvents = events.filter { it.timestamp in curStart until curEnd }
                    wBlocks[idx] = curDayEvents.count {
                        it.eventType == "DOMAIN_BLOCKED" || it.eventType == "APP_BLOCKED"
                    }
                    val curFocusEvents = curDayEvents.filter { it.eventType == "FOCUS_COMPLETED" }
                    wFocus[idx] = curFocusEvents.sumOf { it.durationMinutes }
                    wSessions[idx] = curFocusEvents.size

                    val prevDayEvents = events.filter { it.timestamp in prevStart until prevEnd }
                    prevBlocks[idx] = prevDayEvents.count {
                        it.eventType == "DOMAIN_BLOCKED" || it.eventType == "APP_BLOCKED"
                    }
                    prevFocus[idx] = prevDayEvents
                        .filter { it.eventType == "FOCUS_COMPLETED" }
                        .sumOf { it.durationMinutes }
                }

                _uiState.update {
                    it.copy(
                        blockedTodayCount = blocksToday,
                        focusMinutesToday = focusToday,
                        weeklyBlocks = wBlocks,
                        weeklyFocusMin = wFocus,
                        weeklyFocusSessions = wSessions,
                        prevWeeklyBlocks = prevBlocks,
                        prevWeeklyFocusMin = prevFocus,
                        totalFocusPrevWeek = prevFocus.sum(),
                        totalBlocksPrevWeek = prevBlocks.sum()
                    )
                }
            }
        }
        viewModelScope.launch {
            repo.goals.collect { list -> _uiState.update { it.copy(goals = list) } }
        }
        viewModelScope.launch {
            repo.habits.collect { list -> _uiState.update { it.copy(habits = list) } }
        }
        viewModelScope.launch {
            repo.achievements.collect { list -> _uiState.update { it.copy(achievements = list) } }
        }
        viewModelScope.launch {
            repo.coachConnection.collect { conn ->
                if (conn != null) _uiState.update { it.copy(coachConnection = conn) }
            }
        }
        viewModelScope.launch {
            repo.coachPermissions.collect { list -> _uiState.update { it.copy(coachPermissions = list) } }
        }
        viewModelScope.launch {
            repo.coachMessages.collect { list -> _uiState.update { it.copy(coachMessages = list) } }
        }
        viewModelScope.launch {
            repo.pendingConfirmations.collect { list -> _uiState.update { it.copy(pendingConfirmations = list) } }
        }
        viewModelScope.launch {
            repo.auditLogs.collect { list -> _uiState.update { it.copy(auditLogs = list) } }
        }
        viewModelScope.launch {
            prefs.mcpToken.collect { token -> _uiState.update { it.copy(mcpTokenConfigured = token.isNotBlank()) } }
        }
        viewModelScope.launch {
            combine(
                prefs.mcpBridgeId,
                prefs.mcpBridgeSecret,
                prefs.mcpServer24hEnabled,
                RunsCoachBackgroundService.isRunning,
                prefs.sleepScreenLockEnabled
            ) { id, secret, enabled24h, running24h, sleepLock ->
                McpSleepTuple(id, secret, enabled24h, running24h, sleepLock)
            }.collect { tuple ->
                val link = if (tuple.bridgeId.isNotBlank() && tuple.secret.isNotBlank()) {
                    LocalMcpHttpServer.buildAgentLinkUri(tuple.bridgeId, tuple.secret)
                } else ""
                val jsonCfg = if (tuple.bridgeId.isNotBlank() && tuple.secret.isNotBlank()) {
                    LocalMcpHttpServer.buildAgentJsonConfig(tuple.bridgeId, tuple.secret)
                } else ""
                _uiState.update {
                    it.copy(
                        mcpEndpointUrl = LocalMcpHttpServer.LOCAL_ENDPOINT_URL,
                        mcpBridgeId = tuple.bridgeId,
                        mcpBridgeSecret = tuple.secret,
                        mcpBridgeLink = link,
                        mcpJsonConfig = jsonCfg,
                        mcpServer24hEnabled = tuple.mcp24hEnabled,
                        mcpService24hRunning = tuple.mcp24hRunning,
                        sleepScreenLockEnabled = tuple.sleepLockEnabled
                    )
                }
            }
        }
        viewModelScope.launch {
            _isMcpBusy.collect { busy -> _uiState.update { it.copy(isMcpBusy = busy) } }
        }
        viewModelScope.launch {
            _installedApps.collect { apps -> _uiState.update { it.copy(installedApps = apps) } }
        }
        viewModelScope.launch {
            _permissions.collect { perms -> _uiState.update { it.copy(permissions = perms) } }
        }
        viewModelScope.launch {
            _toastMessage.collect { msg -> _uiState.update { it.copy(toastMessage = msg) } }
        }
    }

    private fun startFocusTicker() {
        viewModelScope.launch {
            while (true) {
                val endMs = _uiState.value.focusEndEpochMs
                if (endMs > 0L) {
                    val rem = ((endMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                    _focusRemainingSeconds.value = rem
                    if (rem == 0L) {
                        completeFocusSession()
                    }
                } else {
                    _focusRemainingSeconds.value = 0L
                }
                delay(1000L)
            }
        }
    }

    fun refreshSystemState() {
        val ctx = app.applicationContext
        refreshSystemJob?.cancel()
        refreshSystemJob = viewModelScope.launch(Dispatchers.IO) {
            val perms = SystemPermissionsState(
                hasUsageAccess = UsageStatsHelper.hasUsageAccess(ctx),
                hasOverlayPermission = Settings.canDrawOverlays(ctx),
                isDeviceAdminActive = RunsDeviceAdminReceiver.isActive(ctx),
                hasNotificationPermission = RunsSystemAlerts.hasNotificationPermission(ctx),
                isIgnoringBatteryOptimizations = RunsSystemAlerts.isIgnoringBatteryOptimizations(ctx),
                isBrowserShieldEnabled = RunsBrowserShieldService.isEnabledInSystem(ctx),
                isAssistantRoleAvailable = RunsAssistantHelper.isAssistantRoleAvailable(ctx),
                isDefaultAssistantHeld = RunsAssistantHelper.isDefaultAssistantHeld(ctx)
            )
            _permissions.value = perms
            _installedApps.value = UsageStatsHelper.getLaunchableApps(ctx)
        }
    }

    fun onAppResumed(context: Context) {
        refreshSystemState()
        val dl = _uiState.value.downloadState
        if (dl is UpdateDownloadState.AwaitingInstallPermission &&
            ApkUpdateInstaller.canRequestPackageInstalls(context)
        ) {
            installDownloadedApk(context, File(dl.filePath), dl.versionName)
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun postToast(msg: String) {
        showToast(msg)
    }

    private fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun onUserAuthenticated(
        context: Context,
        uid: String,
        displayName: String?,
        email: String?
    ) {
        _uiState.update { it.copy(accountEmail = email.orEmpty(), isLocalMode = false) }
        viewModelScope.launch(Dispatchers.IO) {
            val (bridgeId, secret) = prefs.ensureMcpBridgeCredentials(RunsCloudRepository.defaultBridgeId(uid))
            _uiState.update {
                it.copy(
                    mcpEndpointUrl = LocalMcpHttpServer.LOCAL_ENDPOINT_URL,
                    mcpBridgeId = bridgeId,
                    mcpBridgeSecret = secret,
                    mcpBridgeLink = LocalMcpHttpServer.buildAgentLinkUri(bridgeId, secret),
                    mcpJsonConfig = LocalMcpHttpServer.buildAgentJsonConfig(bridgeId, secret)
                )
            }
            if (lastSyncedUid != uid) {
                lastSyncedUid = uid
                repo.syncWithCloudOnLogin(uid, displayName)
                repo.startRealtimeCloudSync(viewModelScope)
            }
            if (prefs.isMcpServer24hEnabledSnapshot()) {
                RunsCoachBackgroundService.start(context.applicationContext)
            }
        }
    }

    fun onLocalModeStarted(context: Context) {
        _uiState.update { it.copy(accountEmail = "", isLocalMode = true) }
        viewModelScope.launch(Dispatchers.IO) {
            val (bridgeId, secret) = prefs.ensureMcpBridgeCredentials(RunsCloudRepository.defaultBridgeId("local_device"))
            _uiState.update {
                it.copy(
                    mcpEndpointUrl = LocalMcpHttpServer.LOCAL_ENDPOINT_URL,
                    mcpBridgeId = bridgeId,
                    mcpBridgeSecret = secret,
                    mcpBridgeLink = LocalMcpHttpServer.buildAgentLinkUri(bridgeId, secret),
                    mcpJsonConfig = LocalMcpHttpServer.buildAgentJsonConfig(bridgeId, secret)
                )
            }
            if (prefs.isMcpServer24hEnabledSnapshot()) {
                RunsCoachBackgroundService.start(context.applicationContext)
            }
        }
    }

    override fun onCleared() {
        repo.stopRealtimeCloudSync()
        super.onCleared()
    }

    fun copyToClipboard(context: Context, label: String, text: String, feedback: String) {
        if (text.isBlank()) {
            showToast("Credenciais ainda estão sendo preparadas.")
            return
        }
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        showToast(feedback)
    }

    fun setMcpServer24hEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            prefs.setMcpServer24hEnabled(enabled)
            if (enabled) {
                RunsCoachBackgroundService.start(context.applicationContext)
                showToast("Coach 24h em segundo plano ativado.")
            } else {
                RunsCoachBackgroundService.stop(context.applicationContext)
                showToast("Coach 24h em segundo plano pausado.")
            }
        }
    }

    fun rotateMcpBridgeSecret(context: Context) {
        viewModelScope.launch {
            prefs.regenerateMcpBridgeSecret()
            if (prefs.isMcpServer24hEnabledSnapshot()) {
                RunsCoachBackgroundService.refresh(context.applicationContext)
            }
            showToast("Chave MCP renovada. Copie o novo link para seu agente.")
        }
    }

    fun setSleepScreenLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setSleepScreenLockEnabled(enabled)
            repo.syncProfileToCloud(
                displayName = _uiState.value.userName,
                mascotName = _uiState.value.mascotName,
                dailyFocusGoalMinutes = _uiState.value.dailyFocusGoalMinutes
            )
            showToast(
                if (enabled) "Bloqueio de tela automático no Modo Sono ativado."
                else "Bloqueio de tela automático no Modo Sono desativado."
            )
        }
    }

    fun triggerBedtimeLockNow(context: Context) {
        if (RunsDeviceAdminReceiver.isActive(context)) {
            val locked = RunsDeviceAdminReceiver.lockDeviceScreenNow(context)
            if (!locked) {
                showToast("Não foi possível bloquear a tela neste momento.")
            }
        } else {
            showToast("Ative o Admin do dispositivo abaixo para bloquear a tela automaticamente.")
        }
    }

    // ---- Tema, Onboarding & Mascote ----
    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun toggleDarkTheme(enabled: Boolean) {
        viewModelScope.launch { prefs.setDarkTheme(enabled) }
    }

    fun updateUserName(name: String) {
        viewModelScope.launch {
            prefs.setUserName(name)
            repo.syncProfileToCloud(
                displayName = name.trim().take(40),
                mascotName = _uiState.value.mascotName,
                dailyFocusGoalMinutes = _uiState.value.dailyFocusGoalMinutes
            )
            showToast("Nome atualizado.")
        }
    }

    fun updateMascotName(name: String) {
        val clean = name.trim().take(24).ifBlank { "Runs" }
        viewModelScope.launch {
            prefs.setMascotName(clean)
            repo.updateMascotName(clean)
            repo.syncProfileToCloud(
                displayName = _uiState.value.userName,
                mascotName = clean,
                dailyFocusGoalMinutes = _uiState.value.dailyFocusGoalMinutes
            )
            showToast("Companheiro renomeado para $clean.")
        }
    }

    fun updateDailyFocusGoalMinutes(minutes: Int) {
        viewModelScope.launch {
            prefs.setDailyFocusGoalMinutes(minutes)
            repo.syncProfileToCloud(
                displayName = _uiState.value.userName,
                mascotName = _uiState.value.mascotName,
                dailyFocusGoalMinutes = minutes
            )
        }
    }

    fun completeOnboarding(
        selectedTags: Set<String>,
        userName: String = _uiState.value.userName,
        mascotName: String = _uiState.value.mascotName,
        dailyFocusGoalMinutes: Int = _uiState.value.dailyFocusGoalMinutes,
        primaryDistraction: String = _uiState.value.primaryDistraction,
        bedtimeStartHour: Int = 23,
        bedtimeEndHour: Int = 7,
        enableBedtime: Boolean = false,
        createDailyFocusGoal: Boolean = true
    ) {
        val cleanMascot = mascotName.trim().take(24).ifBlank { "Runs" }
        val cleanUser = userName.trim().take(40)
        viewModelScope.launch {
            prefs.completeOnboarding(
                focusTags = selectedTags,
                userName = cleanUser,
                mascotName = cleanMascot,
                dailyFocusGoalMinutes = dailyFocusGoalMinutes,
                primaryDistraction = primaryDistraction
            )
            repo.updateMascotName(cleanMascot)
            repo.upsertBedtimeSchedule(bedtimeStartHour, 0, bedtimeEndHour, 0, enableBedtime)
            repo.syncProfileToCloud(
                displayName = cleanUser,
                mascotName = cleanMascot,
                dailyFocusGoalMinutes = dailyFocusGoalMinutes
            )

            if (createDailyFocusGoal) {
                val goalTitle = "Focar $dailyFocusGoalMinutes min hoje"
                val existing = repo.getGoalsSnapshot()
                if (existing.none { it.frequency == "diaria" && it.title.startsWith("Focar ") }) {
                    val desc = if (primaryDistraction.isNotBlank()) {
                        "Evitar: $primaryDistraction"
                    } else {
                        "Meta diária configurada no plano inicial"
                    }
                    repo.addGoal(goalTitle, desc, "diaria")
                }
            }

            val greeting = if (cleanUser.isNotBlank()) "Tudo pronto, $cleanUser!" else "Tudo pronto!"
            val focusText = if (selectedTags.isEmpty()) {
                "$greeting Estou pronto para caminhar com você."
            } else {
                "$greeting Foco em ${selectedTags.take(2).joinToString(" e ")}."
            }
            repo.recordMascotEvent("GOAL_COMPLETED", "CELEBRANDO", focusText)
        }
    }

    fun reopenOnboarding() {
        viewModelScope.launch { prefs.setOnboardingCompleted(false) }
    }

    fun interactWithMascot() {
        viewModelScope.launch {
            val next = if (_uiState.value.mascotEmotion == MascotEmotion.CURIOSO) {
                MascotEmotion.EMPOLGADO
            } else {
                MascotStateMachine.emotionForEvent("INTERACTION_TAP")
            }
            val messages = listOf(
                "Tô de olho no seu foco hoje!",
                "Qual meta vamos riscar agora?",
                "Pequenos passos viram grandes sequências.",
                "Se precisar de ajuda, chame o Coach MCP."
            )
            repo.setMascotEmotion(next.name, messages.random())
        }
    }

    fun previewEmotion(emotion: MascotEmotion) {
        viewModelScope.launch {
            repo.setMascotEmotion(emotion.name, emotion.defaultMessage)
            if (_uiState.value.overlayEnabled && FloatingMascotOverlayService.isRunning) {
                FloatingMascotOverlayService.wake(
                    context = app,
                    emotionKey = emotion.name,
                    message = emotion.defaultMessage,
                    expressionKey = MascotExpression.BLINK.key,
                    styleKey = _uiState.value.mascotVisualStyle.key
                )
            }
        }
    }

    fun setMascotVisualStyle(style: MascotVisualStyle) {
        viewModelScope.launch {
            prefs.setMascotVisualStyle(style.key)
            _uiState.update { it.copy(mascotVisualStyle = style) }
            if (_uiState.value.overlayEnabled && FloatingMascotOverlayService.isRunning) {
                FloatingMascotOverlayService.wake(
                    context = app,
                    emotionKey = _uiState.value.mascotEmotion.name,
                    message = "Visual ${style.labelPt} ativado!",
                    expressionKey = MascotExpression.SMILE.key,
                    styleKey = style.key
                )
            }
        }
    }

    fun triggerMascotExpression(expression: MascotExpression) {
        _uiState.update {
            it.copy(
                mascotExpression = expression,
                mascotExpressionSeq = it.mascotExpressionSeq + 1
            )
        }
        if (_uiState.value.overlayEnabled && FloatingMascotOverlayService.isRunning) {
            FloatingMascotOverlayService.wake(
                context = app,
                emotionKey = _uiState.value.mascotEmotion.name,
                message = when (expression) {
                    MascotExpression.SMILE -> "Estou contigo! Vamos manter o foco."
                    MascotExpression.WINK -> "Piscadinha do ${uiState.value.mascotName}!"
                    MascotExpression.WAVE -> "Oi! Pronto quando precisares."
                    MascotExpression.ALERT_PULSE -> "Atenção! Proteção alerta."
                    else -> null
                },
                expressionKey = expression.key,
                styleKey = _uiState.value.mascotVisualStyle.key
            )
        }
    }

    fun toggleArmsAndLegs() {
        viewModelScope.launch {
            val current = _uiState.value
            val next = !current.showArmsAndLegs
            _uiState.update { it.copy(showArmsAndLegs = next) }
            app.database.mascotAndCoachDao().upsertMascotProfile(
                MascotProfileEntity(
                    id = 1,
                    name = current.mascotName.ifBlank { "Runs" },
                    emotion = current.mascotEmotion.name,
                    statusBubble = current.mascotBubble,
                    showArmsAndLegs = next
                )
            )
        }
    }

    fun setOverlayEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && !Settings.canDrawOverlays(context)) {
                showToast("Conceda permissão de sobreposição para exibir o mascote flutuante.")
                return@launch
            }
            prefs.setOverlayConfig(enabled)
            if (enabled) {
                val st = _uiState.value
                FloatingMascotOverlayService.start(
                    context = context,
                    sizeDp = st.overlaySizeDp,
                    emotionKey = st.mascotEmotion.name,
                    styleKey = st.mascotVisualStyle.key,
                    autoHideEnabled = st.overlayAutoHideEnabled,
                    autoHideSeconds = st.overlayAutoHideSeconds
                )
                showToast("Mascote Runs flutuante ativado.")
            } else {
                FloatingMascotOverlayService.stop(context)
                showToast("Mascote flutuante ocultado.")
            }
        }
    }

    fun setOverlaySize(context: Context, sizeDp: Int) {
        viewModelScope.launch {
            val st = _uiState.value
            prefs.setOverlayConfig(st.overlayEnabled, sizeDp)
            if (st.overlayEnabled && Settings.canDrawOverlays(context)) {
                if (FloatingMascotOverlayService.isRunning) {
                    FloatingMascotOverlayService.update(
                        context = context,
                        sizeDp = sizeDp,
                        emotionKey = st.mascotEmotion.name,
                        styleKey = st.mascotVisualStyle.key,
                        autoHideEnabled = st.overlayAutoHideEnabled,
                        autoHideSeconds = st.overlayAutoHideSeconds
                    )
                } else {
                    FloatingMascotOverlayService.start(
                        context = context,
                        sizeDp = sizeDp,
                        emotionKey = st.mascotEmotion.name,
                        styleKey = st.mascotVisualStyle.key,
                        autoHideEnabled = st.overlayAutoHideEnabled,
                        autoHideSeconds = st.overlayAutoHideSeconds
                    )
                }
            }
        }
    }

    fun setOverlayAutoHide(context: Context, enabled: Boolean, seconds: Int? = null) {
        viewModelScope.launch {
            val st = _uiState.value
            val targetSec = (seconds ?: st.overlayAutoHideSeconds).coerceIn(4, 30)
            prefs.setOverlayAutoHide(enabled, targetSec)
            if (st.overlayEnabled && FloatingMascotOverlayService.isRunning) {
                FloatingMascotOverlayService.update(
                    context = context,
                    sizeDp = st.overlaySizeDp,
                    emotionKey = st.mascotEmotion.name,
                    styleKey = st.mascotVisualStyle.key,
                    autoHideEnabled = enabled,
                    autoHideSeconds = targetSec
                )
            }
        }
    }

    // ---- Proteção Local (VPN DNS, Domínios, Palavras-chave, Limites, Agendas) ----
    fun onVpnPermissionGranted(context: Context) {
        viewModelScope.launch {
            prefs.setVpnDesiredActive(true)
            RunsVpnService.start(context)
            repo.unlockAchievement("SHIELD_ON")
            repo.logEvent("VPN_STARTED", "VPN Local", "Proteção DNS offline iniciada")
            repo.recordMascotEvent("FOCUS_STARTED", "OUVINDO", "Escudo DNS local ativado!")
            showToast("Proteção Runs ativada.")
        }
    }

    fun stopVpn(context: Context) {
        viewModelScope.launch {
            prefs.setVpnDesiredActive(false)
            RunsVpnService.stop(context)
            repo.logEvent("VPN_STOPPED", "VPN Local", "Proteção DNS pausada pelo usuário")
            repo.recordMascotEvent("TAMPER_DETECTED", "SUSPEITO", "A proteção DNS foi pausada. Quer reativar logo?")
            showToast("Proteção DNS pausada.")
        }
    }

    fun setAutoStartOnBoot(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setAutoStartOnBoot(enabled)
            showToast(if (enabled) "Retomada após reinício ativada." else "Retomada após reinício desativada.")
        }
    }

    fun setRestoreOverlayOnBoot(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setRestoreOverlayOnBoot(enabled)
            showToast(if (enabled) "Mascote flutuante será restaurado ao reiniciar." else "Mascote flutuante não será restaurado ao reiniciar.")
        }
    }

    fun setBootNotifyEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setBootNotifyEnabled(enabled)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setNotificationsEnabled(enabled) }
    }

    // ---- Atualizações do aplicativo ----
    fun saveUpdateSourceUrl(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isNotEmpty() && AppUpdateChecker.resolveSourceUrl(trimmed) == null) {
            _uiState.update { it.copy(updateStatusMessage = "Use URL HTTPS ou usuario/repositorio do GitHub.") }
            showToast("Fonte inválida. Use HTTPS ou usuario/repositorio.")
            return
        }
        viewModelScope.launch {
            prefs.setUpdateSourceUrl(trimmed)
            prefs.setDismissedUpdateVersion("")
            val effective = trimmed.ifBlank { BuildConfig.DEFAULT_UPDATE_REPO }
            _uiState.update {
                it.copy(
                    effectiveUpdateSource = effective,
                    availableUpdate = null,
                    showUpdateDialog = false,
                    downloadState = UpdateDownloadState.Idle,
                    updateStatusMessage = if (trimmed.isBlank()) "Fonte personalizada removida." else "Fonte salva com sucesso."
                )
            }
            showToast(if (trimmed.isBlank()) "Fonte personalizada removida." else "Fonte de atualização salva.")
        }
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoCheckUpdates(enabled) }
    }

    fun openUpdateSettingsSection() {
        _uiState.update { it.copy(openUpdateConfigTrigger = it.openUpdateConfigTrigger + 1) }
    }

    fun checkForUpdates(
        manual: Boolean = true,
        autoDownloadOnFound: Boolean = false,
        context: Context? = null,
        openBrowserFallback: ((String) -> Unit)? = null
    ) {
        val source = _uiState.value.effectiveUpdateSource.trim()
        if (source.isBlank()) {
            if (manual) {
                val msg = "Fonte de atualização indisponível."
                _uiState.update { it.copy(updateStatusMessage = msg) }
                showToast(msg)
            }
            return
        }
        if (_uiState.value.isCheckingUpdate) return

        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingUpdate = true, updateStatusMessage = "Verificando versão mais recente...") }
            val result = AppUpdateChecker.checkForUpdate(
                rawSource = source,
                currentVersionName = BuildConfig.VERSION_NAME,
                currentVersionCode = BuildConfig.VERSION_CODE
            )
            // Só grava o carimbo de verificação quando a consulta teve resposta válida,
            // evitando bloquear novas verificações automáticas por 6h após uma falha offline.
            if (result !is UpdateCheckResult.Error) {
                prefs.setLastUpdateCheckMs(System.currentTimeMillis())
            }

            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    val info = result.info
                    val existingApk = ApkUpdateInstaller.existingValidApk(app, info.versionName)
                    val initialDlState = if (existingApk != null) {
                        UpdateDownloadState.ReadyToInstall(info.versionName, existingApk.absolutePath)
                    } else {
                        UpdateDownloadState.Idle
                    }
                    val isIgnored = !manual && info.versionName.equals(_uiState.value.dismissedUpdateVersion, ignoreCase = true)
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = info,
                            showUpdateDialog = !autoDownloadOnFound && !isIgnored,
                            downloadState = initialDlState,
                            updateStatusMessage = "Nova versão disponível: v${info.versionName}"
                        )
                    }
                    if (autoDownloadOnFound && context != null) {
                        if (info.isDirectApk) {
                            startApkDownload(context, info)
                        } else {
                            openBrowserFallback?.invoke(info.downloadUrl)
                        }
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    val msg = "Você já está na versão mais recente (v${result.currentVersionName})."
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = null,
                            showUpdateDialog = false,
                            downloadState = UpdateDownloadState.Idle,
                            updateStatusMessage = msg
                        )
                    }
                    if (manual) showToast(msg)
                }
                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            updateStatusMessage = result.message
                        )
                    }
                    if (manual) showToast(result.message)
                }
            }
        }
    }

    fun triggerOneTapUpdate(context: Context, openBrowserFallback: (String) -> Unit) {
        val state = _uiState.value
        when (val dl = state.downloadState) {
            is UpdateDownloadState.Downloading -> return
            is UpdateDownloadState.ReadyToInstall -> {
                installDownloadedApk(context, File(dl.filePath), dl.versionName)
                return
            }
            is UpdateDownloadState.AwaitingInstallPermission -> {
                installDownloadedApk(context, File(dl.filePath), dl.versionName)
                return
            }
            else -> Unit
        }

        val info = state.availableUpdate
        if (info != null) {
            if (info.isDirectApk) {
                val forceRedownload = state.downloadState is UpdateDownloadState.Error
                startApkDownload(context, info, forceRedownload = forceRedownload)
            } else {
                _uiState.update { it.copy(showUpdateDialog = false) }
                openBrowserFallback(info.downloadUrl)
            }
        } else {
            checkForUpdates(
                manual = true,
                autoDownloadOnFound = true,
                context = context,
                openBrowserFallback = openBrowserFallback
            )
        }
    }

    fun startApkDownload(context: Context, info: AppUpdateInfo, forceRedownload: Boolean = false) {
        if (!forceRedownload) {
            val cached = ApkUpdateInstaller.existingValidApk(context, info.versionName)
            if (cached != null) {
                _uiState.update {
                    it.copy(
                        showUpdateDialog = false,
                        downloadState = UpdateDownloadState.ReadyToInstall(info.versionName, cached.absolutePath)
                    )
                }
                installDownloadedApk(context, cached, info.versionName)
                return
            }
        } else {
            runCatching {
                File(ApkUpdateInstaller.updatesCacheDir(context), AppUpdateChecker.sanitizedApkFileName(info.versionName)).delete()
            }
        }

        downloadApkJob?.cancel()
        activeDownloadCall?.cancel()

        _uiState.update {
            it.copy(
                showUpdateDialog = false,
                updateBannerDismissedVersion = "",
                downloadState = UpdateDownloadState.Downloading(
                    versionName = info.versionName,
                    progressPercent = 0,
                    downloadedMb = 0f,
                    totalMb = null
                ),
                updateStatusMessage = "Baixando Runs v${info.versionName}..."
            )
        }

        downloadApkJob = viewModelScope.launch {
            val destDir = ApkUpdateInstaller.updatesCacheDir(context)
            val result = AppUpdateChecker.downloadApk(
                url = info.downloadUrl,
                versionName = info.versionName,
                destDir = destDir,
                currentVersionName = BuildConfig.VERSION_NAME,
                onProgress = { percent, dlMb, totalMb ->
                    _uiState.update { current ->
                        if (current.downloadState is UpdateDownloadState.Downloading) {
                            current.copy(
                                downloadState = UpdateDownloadState.Downloading(
                                    versionName = info.versionName,
                                    progressPercent = percent,
                                    downloadedMb = dlMb,
                                    totalMb = totalMb
                                )
                            )
                        } else current
                    }
                },
                onCallCreated = { call -> activeDownloadCall = call }
            )
            activeDownloadCall = null

            when (result) {
                is ApkDownloadResult.Success -> {
                    _uiState.update {
                        it.copy(
                            downloadState = UpdateDownloadState.ReadyToInstall(
                                versionName = info.versionName,
                                filePath = result.file.absolutePath
                            ),
                            updateStatusMessage = "APK v${info.versionName} pronto para instalar."
                        )
                    }
                    installDownloadedApk(context, result.file, info.versionName)
                }
                ApkDownloadResult.Cancelled -> {
                    _uiState.update {
                        it.copy(
                            downloadState = UpdateDownloadState.Idle,
                            updateStatusMessage = "Download da atualização cancelado."
                        )
                    }
                }
                is ApkDownloadResult.Error -> {
                    _uiState.update {
                        it.copy(
                            downloadState = UpdateDownloadState.Error(result.message),
                            updateStatusMessage = result.message
                        )
                    }
                    showToast(result.message)
                }
            }
        }
    }

    fun cancelApkDownload() {
        activeDownloadCall?.cancel()
        downloadApkJob?.cancel()
        activeDownloadCall = null
        downloadApkJob = null
        _uiState.update {
            it.copy(
                downloadState = UpdateDownloadState.Idle,
                updateStatusMessage = "Download da atualização cancelado."
            )
        }
    }

    private fun installDownloadedApk(context: Context, apkFile: File, versionName: String) {
        when (val res = ApkUpdateInstaller.launchApkInstaller(context, apkFile)) {
            ApkLaunchResult.Launched -> {
                _uiState.update {
                    it.copy(
                        downloadState = UpdateDownloadState.ReadyToInstall(versionName, apkFile.absolutePath),
                        updateStatusMessage = "Instalador aberto para a v$versionName."
                    )
                }
            }
            ApkLaunchResult.NeedsPermission -> {
                _uiState.update {
                    it.copy(
                        downloadState = UpdateDownloadState.AwaitingInstallPermission(versionName, apkFile.absolutePath),
                        updateStatusMessage = "Autorize 'Instalar apps desconhecidos' para continuar."
                    )
                }
                showToast("Ative 'Permitir desta fonte' e volte ao Runs para instalar.")
                if (!ApkUpdateInstaller.openInstallPermissionSettings(context)) {
                    showToast("Abra Ajustes do Android e permita instalar apps desconhecidos para o Runs.")
                }
            }
            ApkLaunchResult.MissingFile -> {
                _uiState.update {
                    it.copy(
                        downloadState = UpdateDownloadState.Idle,
                        updateStatusMessage = "Arquivo APK expirado. Toque para baixar novamente."
                    )
                }
                showToast("Arquivo não encontrado. Toque em Atualizar para baixar novamente.")
            }
            is ApkLaunchResult.Incompatible -> {
                _uiState.update {
                    it.copy(
                        downloadState = UpdateDownloadState.Error(res.message),
                        updateStatusMessage = res.message
                    )
                }
                showToast(res.message)
            }
            is ApkLaunchResult.Failed -> {
                _uiState.update {
                    it.copy(
                        downloadState = UpdateDownloadState.Error(res.message),
                        updateStatusMessage = res.message
                    )
                }
                showToast(res.message)
            }
        }
    }

    fun dismissUpdateDialog() {
        _uiState.update { it.copy(showUpdateDialog = false) }
    }

    fun dismissHomeUpdateBanner() {
        val version = _uiState.value.availableUpdate?.versionName.orEmpty()
        _uiState.update { it.copy(updateBannerDismissedVersion = version) }
    }

    fun ignoreAvailableUpdate() {
        val version = _uiState.value.availableUpdate?.versionName ?: return
        viewModelScope.launch {
            prefs.setDismissedUpdateVersion(version)
            _uiState.update {
                it.copy(
                    availableUpdate = null,
                    showUpdateDialog = false,
                    downloadState = UpdateDownloadState.Idle
                )
            }
            showToast("Aviso da versão v$version silenciado.")
        }
    }

    fun addDomain(context: Context, rawDomain: String, category: String = "personalizado") {
        viewModelScope.launch {
            val ok = repo.addDomain(rawDomain, category)
            if (ok) {
                RunsVpnService.reloadRules(context)
                showToast("Site ou link adicionado ao bloqueio imediato.")
            } else {
                showToast("Informe um domínio ou link válido (ex.: exemplo.com).")
            }
        }
    }

    fun toggleDomain(context: Context, domain: BlockedDomainEntity) {
        viewModelScope.launch {
            repo.toggleDomain(domain)
            RunsVpnService.reloadRules(context)
        }
    }

    fun deleteDomain(context: Context, domain: BlockedDomainEntity) {
        viewModelScope.launch {
            repo.deleteDomain(domain)
            showToast("Lista de restrição é permanente e não pode ser apagada.")
        }
    }

    fun addKeyword(context: Context, rawKeyword: String) {
        viewModelScope.launch {
            val ok = repo.addKeyword(rawKeyword)
            if (ok) {
                RunsVpnService.reloadRules(context)
                showToast("Palavra-chave adicionada.")
            } else {
                showToast("A palavra-chave deve ter ao menos 3 caracteres.")
            }
        }
    }

    fun toggleKeyword(context: Context, keyword: BlockedKeywordEntity) {
        viewModelScope.launch {
            repo.toggleKeyword(keyword)
            RunsVpnService.reloadRules(context)
        }
    }

    fun deleteKeyword(context: Context, keyword: BlockedKeywordEntity) {
        viewModelScope.launch {
            repo.deleteKeyword(keyword)
            showToast("Lista de restrição é permanente e não pode ser apagada.")
        }
    }

    fun saveAppLimit(appInfo: InstalledAppInfo, minutes: Int) {
        viewModelScope.launch {
            repo.saveAppLimit(appInfo.packageName, appInfo.label, minutes)
            showToast("Limite de ${minutes} min definido para ${appInfo.label}.")
        }
    }

    fun deleteAppLimit(limit: AppLimitEntity) {
        viewModelScope.launch {
            repo.deleteAppLimit(limit)
            showToast("Lista de restrição é permanente e não pode ser apagada.")
        }
    }

    fun addSchedule(title: String, startHour: Int, startMin: Int, endHour: Int, endMin: Int, mode: String) {
        if (title.isBlank()) {
            showToast("Informe um nome para o agendamento.")
            return
        }
        viewModelScope.launch {
            repo.saveSchedule(
                ScreenScheduleEntity(
                    title = title.trim(),
                    startHour = startHour,
                    startMinute = startMin,
                    endHour = endHour,
                    endMinute = endMin,
                    mode = mode,
                    isEnabled = true
                )
            )
            if (mode == "sono") {
                repo.recordMascotEvent("BEDTIME_STARTED", "DORMINDO", "Agenda de sono configurada: ${title.trim()}.")
            }
            showToast("Agendamento salvo.")
        }
    }

    fun toggleSchedule(schedule: ScreenScheduleEntity) {
        viewModelScope.launch {
            repo.toggleSchedule(schedule)
            if (!schedule.isEnabled && schedule.mode == "sono") {
                repo.recordMascotEvent("BEDTIME_STARTED", "DORMINDO", "Modo sono ativado (${schedule.title}).")
            }
        }
    }

    fun deleteSchedule(schedule: ScreenScheduleEntity) {
        viewModelScope.launch { repo.deleteSchedule(schedule) }
    }

    // ---- Modo Foco ----
    fun startFocusSession(durationMinutes: Int, label: String = "Foco profundo") {
        viewModelScope.launch {
            val endMs = System.currentTimeMillis() + durationMinutes * 60_000L
            prefs.saveFocusSession(endMs, durationMinutes, label)
            _focusRemainingSeconds.value = durationMinutes * 60L
            repo.logEvent("FOCUS_STARTED", label, "Sessão de $durationMinutes min iniciada", durationMinutes)
            repo.recordMascotEvent("FOCUS_STARTED", "OUVINDO", "Modo foco ativo ($durationMinutes min). Bora!")
            showToast("Foco iniciado por $durationMinutes min.")
        }
    }

    fun cancelFocusSession() {
        viewModelScope.launch {
            prefs.clearFocusSession()
            _focusRemainingSeconds.value = 0L
            repo.logEvent("FOCUS_CANCELLED", _uiState.value.focusLabel, "Sessão encerrada antecipadamente")
            repo.recordMascotEvent("TAMPER_DETECTED", "TRISTE", "Sessão de foco pausada. Tudo bem, recomeçamos!")
            showToast("Sessão de foco encerrada.")
        }
    }

    private suspend fun completeFocusSession() {
        val dur = _uiState.value.focusDurationMin
        val label = _uiState.value.focusLabel
        prefs.clearFocusSession()
        repo.recordFocusCompleted(label, dur, source = "app")
        repo.unlockAchievement("FIRST_FOCUS")
        repo.recordMascotEvent("FOCUS_COMPLETED", "CELEBRANDO", "Parabéns! Você completou $dur min de foco!")
        showToast("Sessão de foco concluída!")
    }

    // ---- PIN & Tamper Detection ----
    fun setNewPin(pin: String, confirm: String): String? {
        if (!PinSecurityManager.isValidPinFormat(pin)) return "O PIN deve ter entre 4 e 6 dígitos."
        if (pin != confirm) return "Os PINs não coincidem."
        viewModelScope.launch {
            val (hash, salt) = PinSecurityManager.hashPin(pin)
            prefs.savePinHash(hash, salt)
            repo.unlockAchievement("PIN_SET")
            repo.logEvent("PIN_SET", "Proteção", "PIN de proteção configurado")
            showToast("PIN de proteção ativado.")
        }
        return null
    }

    suspend fun verifyPin(pin: String): Boolean {
        val creds = prefs.getPinCredentials() ?: return true
        val ok = PinSecurityManager.verifyPin(pin, creds.first, creds.second)
        if (ok) {
            prefs.setFailedPinAttempts(0)
        } else {
            val attempts = _uiState.value.failedPinAttempts + 1
            prefs.setFailedPinAttempts(attempts)
            repo.logEvent("TAMPER_DETECTED", "PIN", "Tentativa incorreta de PIN (#$attempts)")
            if (attempts >= 3) {
                repo.recordMascotEvent(
                    "TAMPER_DETECTED",
                    "ALERTA",
                    "Detectei $attempts tentativas incorretas de PIN!"
                )
            }
        }
        return ok
    }

    fun removePin() {
        viewModelScope.launch {
            prefs.clearPin()
            repo.logEvent("PIN_REMOVED", "Proteção", "PIN de proteção removido")
            showToast("PIN removido.")
        }
    }

    // ---- Metas & Hábitos ----
    fun addGoal(title: String, description: String, frequency: String) {
        if (title.isBlank()) {
            showToast("Digite um título para a meta.")
            return
        }
        viewModelScope.launch {
            repo.addGoal(title, description, frequency)
            showToast("Meta adicionada.")
        }
    }

    fun toggleGoal(goal: GoalEntity) {
        viewModelScope.launch { repo.toggleGoalComplete(goal) }
    }

    fun deleteGoal(goal: GoalEntity) {
        viewModelScope.launch { repo.deleteGoal(goal) }
    }

    fun addHabit(title: String, category: String, targetPerWeek: Int) {
        if (title.isBlank()) {
            showToast("Digite um título para o hábito.")
            return
        }
        viewModelScope.launch {
            repo.addHabit(title, category, targetPerWeek)
            showToast("Hábito criado.")
        }
    }

    fun checkInHabit(habit: HabitEntity) {
        viewModelScope.launch { repo.checkInHabit(habit) }
    }

    fun deleteHabit(habit: HabitEntity) {
        viewModelScope.launch { repo.deleteHabit(habit) }
    }

    // ---- Cliente MCP & Coach Externo ----
    fun connectMcpServer(endpointUrl: String, token: String, agentLabel: String) {
        viewModelScope.launch {
            _isMcpBusy.value = true
            repo.recordMascotEvent("MCP_SYNCING", "PENSANDO", "Conectando ao servidor MCP...")
            val finalToken = token.ifBlank { prefs.getMcpTokenSnapshot() }
            when (val result = mcpClient.initializeAndDiscover(endpointUrl, finalToken)) {
                is McpResult.Success -> {
                    val info = result.data
                    if (finalToken.isNotBlank()) prefs.saveMcpToken(finalToken)
                    repo.saveCoachConnection(
                        CoachConnectionEntity(
                            id = 1,
                            agentName = agentLabel.ifBlank { info.serverName },
                            endpointUrl = endpointUrl.trim(),
                            protocolVersion = info.protocolVersion,
                            status = "CONECTADO",
                            lastError = null,
                            lastSyncAt = System.currentTimeMillis(),
                            discoveredToolsCount = info.discoveredTools.size
                        )
                    )
                    repo.unlockAchievement("MCP_LINKED")
                    repo.addAuditLog(
                        "OUTBOUND",
                        "initialize",
                        "Conectado a ${info.serverName} (${info.discoveredTools.size} ferramentas)",
                        "OK"
                    )
                    repo.recordMascotEvent("COACH_MESSAGE_RECEIVED", "FELIZ", "Coach MCP conectado com sucesso!")
                    showToast("Coach MCP conectado!")
                }
                is McpResult.Error -> {
                    repo.saveCoachConnection(
                        _uiState.value.coachConnection.copy(
                            agentName = agentLabel.ifBlank { "Coach MCP" },
                            endpointUrl = endpointUrl.trim(),
                            status = "ERRO",
                            lastError = result.message
                        )
                    )
                    repo.addAuditLog("OUTBOUND", "initialize", result.message, "ERROR")
                    repo.recordMascotEvent("TAMPER_DETECTED", "ALERTA", "Falha ao conectar ao MCP: ${result.message.take(70)}")
                    showToast(result.message)
                }
            }
            _isMcpBusy.value = false
        }
    }

    fun disconnectAndRevokeMcp() {
        viewModelScope.launch {
            prefs.revokeMcpToken()
            repo.saveCoachConnection(CoachConnectionEntity(status = "DESCONECTADO"))
            repo.addAuditLog("LOCAL", "revoke_token", "Credencial MCP revogada pelo usuário", "OK")
            repo.recordMascotEvent("INTERACTION_TAP", "FELIZ", "Coach desconectado. Continuo funcionando offline!")
            showToast("Token revogado e coach desconectado.")
        }
    }

    fun syncContextToCoach() {
        viewModelScope.launch {
            val conn = _uiState.value.coachConnection
            if (conn.endpointUrl.isBlank() || conn.status != "CONECTADO") {
                showToast("Conecte um servidor MCP em Ajustes primeiro.")
                return@launch
            }
            _isMcpBusy.value = true
            repo.recordMascotEvent("MCP_SYNCING", "PENSANDO", "Enviando resumo autorizado ao Coach MCP...")
            val ctx = dispatcher.buildAuthorizedUserContext()
            val token = prefs.getMcpTokenSnapshot()
            when (val res = mcpClient.callTool(conn.endpointUrl, token, "get_user_context", ctx)) {
                is McpResult.Success -> {
                    val reply = extractMcpText(res.data) ?: "Contexto sincronizado com seu coach externo."
                    repo.addCoachMessage("coach", reply, "FALANDO")
                    repo.saveCoachConnection(conn.copy(lastSyncAt = System.currentTimeMillis(), lastError = null))
                    repo.addAuditLog("OUTBOUND", "get_user_context", "Contexto enviado e respondido", "OK")
                    repo.recordMascotEvent("COACH_MESSAGE_RECEIVED", "FALANDO", reply.take(110))
                }
                is McpResult.Error -> {
                    repo.addAuditLog("OUTBOUND", "get_user_context", res.message, "ERROR")
                    showToast(res.message)
                }
            }
            _isMcpBusy.value = false
        }
    }

    fun sendMessageToCoach(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repo.addCoachMessage("user", clean, "OUVINDO")
            val conn = _uiState.value.coachConnection
            if (conn.endpointUrl.isBlank() || conn.status != "CONECTADO") {
                val localNote = "Nenhum agente MCP conectado no momento. Configure seu servidor em Ajustes → Coach MCP para receber respostas do seu coach externo."
                repo.addCoachMessage("sistema", localNote, "PENSANDO")
                repo.recordMascotEvent("INTERACTION_TAP", "CURIOSO", "Conecte um coach MCP em Ajustes quando quiser conversar.")
                return@launch
            }
            _isMcpBusy.value = true
            repo.recordMascotEvent("MCP_SYNCING", "PENSANDO", "Aguardando retorno do Coach MCP...")
            val args = JSONObject().apply {
                put("message", clean)
                put("context", dispatcher.buildAuthorizedUserContext())
            }
            val res = mcpClient.callTool(conn.endpointUrl, prefs.getMcpTokenSnapshot(), "send_coaching_message", args)
            when (res) {
                is McpResult.Success -> {
                    val reply = extractMcpText(res.data) ?: "Mensagem recebida pelo coach MCP."
                    repo.addCoachMessage("coach", reply, "FALANDO")
                    repo.addAuditLog("OUTBOUND", "send_coaching_message", "Mensagem trocada com coach", "OK")
                    repo.recordMascotEvent("COACH_MESSAGE_RECEIVED", "FALANDO", reply.take(110))
                }
                is McpResult.Error -> {
                    repo.addCoachMessage("sistema", "Erro MCP: ${res.message}", "ALERTA")
                    repo.addAuditLog("OUTBOUND", "send_coaching_message", res.message, "ERROR")
                }
            }
            _isMcpBusy.value = false
        }
    }

    fun toggleMcpPermission(perm: CoachPermissionEntity) {
        viewModelScope.launch { repo.updatePermission(perm.copy(isEnabled = !perm.isEnabled)) }
    }

    fun toggleMcpConfirmationRequired(perm: CoachPermissionEntity) {
        viewModelScope.launch { repo.updatePermission(perm.copy(requiresConfirmation = !perm.requiresConfirmation)) }
    }

    fun approveConfirmation(item: PendingConfirmationEntity) {
        viewModelScope.launch {
            dispatcher.applyPendingConfirmation(item)
            RunsVpnService.reloadRules(app)
            showToast("Alteração aprovada e aplicada.")
        }
    }

    fun rejectConfirmation(item: PendingConfirmationEntity) {
        viewModelScope.launch {
            repo.resolveConfirmation(item.id, approved = false)
            repo.addAuditLog("LOCAL", item.toolName, "Rejeitado pelo usuário: ${item.actionTitle}", "DENIED")
            showToast("Solicitação rejeitada.")
        }
    }

    fun clearAuditLogs() {
        viewModelScope.launch { repo.clearAuditLogs() }
    }

    private fun extractMcpText(obj: JSONObject): String? {
        val direct = obj.optString("message").takeIf { it.isNotBlank() }
        if (direct != null) return direct
        val arr = obj.optJSONArray("content") ?: return null
        val first = arr.optJSONObject(0) ?: return null
        return first.optString("text").takeIf { it.isNotBlank() }
    }

    private fun startOfDayMs(dayOffset: Int): Long {
        return Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
    private data class McpSleepTuple(
        val bridgeId: String,
        val secret: String,
        val mcp24hEnabled: Boolean,
        val mcp24hRunning: Boolean,
        val sleepLockEnabled: Boolean
    )
    private data class PersistenceUpdateTuple(
        val restoreOverlayOnBoot: Boolean,
        val bootNotifyEnabled: Boolean,
        val updateSourceUrl: String,
        val autoCheckUpdates: Boolean,
        val dismissedUpdateVersion: String
    )
}
