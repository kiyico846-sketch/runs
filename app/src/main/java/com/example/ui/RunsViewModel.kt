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
import com.example.ai.CoachSecurityGuard
import com.example.ai.ExecutedCoachAction
import com.example.ai.UsagePatternAnalyzer
import com.example.ai.WinnersActionEngine
import com.example.ai.WinnersAiEngine
import com.example.assistant.RunsAssistantHelper
import com.example.data.local.*
import com.example.guardian.AddictionLevel
import com.example.guardian.InstalledAppInfo
import com.example.guardian.PinSecurityManager
import com.example.guardian.ProtectionPreset
import com.example.guardian.RunsBrowserShieldService
import com.example.guardian.RunsCoachBackgroundService
import com.example.guardian.RunsDeviceAdminReceiver
import com.example.guardian.RunsSystemAlerts
import com.example.guardian.RunsVpnService
import com.example.guardian.UsageStatsHelper
import com.example.guardian.VisualShieldMode
import com.example.guardian.VisualShieldStatus
import com.example.guardian.WinnersVisualShieldService
import com.example.mascot.FloatingMascotOverlayService
import com.example.mascot.MascotEmotion
import com.example.mascot.MascotExpression
import com.example.mascot.MascotStateMachine
import com.example.mascot.MascotVisualStyle
import com.example.update.ApkDownloadResult
import com.example.update.ApkLaunchResult
import com.example.update.ApkUpdateInstaller
import com.example.update.AppUpdateChecker
import com.example.update.AppUpdateInfo
import com.example.update.UpdateCheckResult
import com.example.update.UpdateInstallStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import okhttp3.Call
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
    val mascotName: String = "Winners",
    val dailyFocusGoalMinutes: Int = 60,
    val primaryDistraction: String = "",
    val diagnosisScore: Int = 0,
    val diagnosisLevel: AddictionLevel? = null,
    val estimatedDailyHours: Float = 0f,
    val protectionPreset: ProtectionPreset = ProtectionPreset.EQUILIBRADO,
    val isVpnActive: Boolean = false,
    val vpnDesiredActive: Boolean = false,
    val autoStartOnBoot: Boolean = true,
    val restoreOverlayOnBoot: Boolean = true,
    val bootNotifyEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val blockAdultEnabled: Boolean = true,
    val hasPin: Boolean = false,
    val failedPinAttempts: Int = 0,
    val pinLockoutUntilMs: Long = 0L,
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
    val mascotVisualStyle: MascotVisualStyle = MascotVisualStyle.AIMO_FLAT,
    val mascotExpression: MascotExpression = MascotExpression.NONE,
    val mascotExpressionSeq: Int = 0,
    val mascotBubble: String = "Estou aqui com você. Pronto para proteger seu foco hoje.",
    val showArmsAndLegs: Boolean = false,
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
    val isCoachBusy: Boolean = false,
    val coachStreamingText: String = "",
    val coachError: String? = null,
    val executedCoachActions: List<ExecutedCoachAction> = emptyList(),
    val coachSuggestedChips: List<String> = emptyList(),
    val proactiveMascotEnabled: Boolean = true,
    val mascotMuteUntilMs: Long = 0L,
    val accountEmail: String = "",
    val isLocalMode: Boolean = false,
    val termsAcceptedVersion: String = "",
    val termsAcceptedAtMs: Long = 0L,
    val hasAcceptedCurrentTerms: Boolean = false,
    val backgroundProtectionEnabled: Boolean = true,
    val backgroundProtectionRunning: Boolean = false,
    val sleepScreenLockEnabled: Boolean = true,
    val visualShieldStatus: VisualShieldStatus = VisualShieldStatus(),
    val visualScanIntervalSeconds: Int = 7,
    val pinterestLinkBlockEnabled: Boolean = true,
    val settingsSelfProtectEnabled: Boolean = true,
    val tempSettingsUnlockUntilMs: Long = 0L,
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

    private val _toastMessage = MutableStateFlow<String?>(null)
    private val _focusRemainingSeconds = MutableStateFlow(0L)
    private val _isCoachBusy = MutableStateFlow(false)
    private val _coachStreamingText = MutableStateFlow("")
    private val _coachError = MutableStateFlow<String?>(null)
    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val _permissions = MutableStateFlow(SystemPermissionsState())

    private val _uiState = MutableStateFlow(RunsUiState())
    val uiState: StateFlow<RunsUiState> = _uiState.asStateFlow()

    private var refreshSystemJob: Job? = null
    private var downloadApkJob: Job? = null
    private var activeDownloadCall: Call? = null
    private var autoUpdateChecked = false
    private var lastSyncedUid: String? = null
    private var mascotAutoReturnJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repo.ensureSeeded()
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
                prefs.diagnosisScore,
                prefs.diagnosisLevel,
                prefs.estimatedDailyHours,
                prefs.protectionPreset
            ) { score, levelKey, hours, presetKey ->
                Quad(score, AddictionLevel.fromKey(levelKey), hours, ProtectionPreset.fromKey(presetKey))
            }.collect { (score, level, hours, preset) ->
                _uiState.update {
                    it.copy(
                        diagnosisScore = score,
                        diagnosisLevel = level,
                        estimatedDailyHours = hours,
                        protectionPreset = preset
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
                prefs.pinLockoutUntilMs,
                prefs.overlayEnabled
            ) { adult, hasPin, fails, lockoutUntil, overlay ->
                listOf(adult, hasPin, fails, lockoutUntil, overlay)
            }.collect { vals ->
                _uiState.update {
                    it.copy(
                        blockAdultEnabled = vals[0] as Boolean,
                        hasPin = vals[1] as Boolean,
                        failedPinAttempts = vals[2] as Int,
                        pinLockoutUntilMs = vals[3] as Long,
                        overlayEnabled = vals[4] as Boolean
                    )
                }
            }
        }

        viewModelScope.launch {
            prefs.overlaySizeDp.collect { size ->
                _uiState.update { it.copy(overlaySizeDp = size) }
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
                prefs.proactiveMascotEnabled,
                prefs.mascotMuteUntilMs
            ) { enabled, muteUntil ->
                enabled to muteUntil
            }.collect { (enabled, muteUntil) ->
                _uiState.update {
                    it.copy(
                        proactiveMascotEnabled = enabled,
                        mascotMuteUntilMs = muteUntil
                    )
                }
            }
        }

        viewModelScope.launch {
            combine(
                prefs.accountEmail,
                prefs.termsAcceptedVersion,
                prefs.termsAcceptedAtMs
            ) { email, termsVer, termsAtMs ->
                Triple(email, termsVer, termsAtMs)
            }.collect { (email, termsVer, termsAtMs) ->
                _uiState.update {
                    it.copy(
                        accountEmail = if (it.isLocalMode) "" else email.ifBlank { it.accountEmail },
                        termsAcceptedVersion = termsVer,
                        termsAcceptedAtMs = termsAtMs,
                        hasAcceptedCurrentTerms = termsVer == RunsPreferences.CURRENT_TERMS_VERSION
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
                    val emotion = MascotEmotion.fromKey(profile.emotion)
                    _uiState.update {
                        it.copy(
                            mascotEmotion = emotion,
                            mascotBubble = profile.statusBubble,
                            showArmsAndLegs = false
                        )
                    }
                    mascotAutoReturnJob?.cancel()
                    val delayMs = MascotStateMachine.autoReturnAfterMs(emotion)
                    if (MascotStateMachine.shouldAutoReturnToIdle(emotion) && delayMs != null) {
                        mascotAutoReturnJob = viewModelScope.launch {
                            delay(delayMs)
                            if (_uiState.value.mascotEmotion == emotion) {
                                repo.setMascotEmotion(
                                    MascotEmotion.FELIZ.name,
                                    MascotEmotion.FELIZ.defaultMessage
                                )
                            }
                        }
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
            combine(
                prefs.mcpServer24hEnabled,
                RunsCoachBackgroundService.isRunning,
                prefs.sleepScreenLockEnabled
            ) { enabled24h, running24h, sleepLock ->
                Triple(enabled24h, running24h, sleepLock)
            }.collect { (enabled24h, running24h, sleepLock) ->
                _uiState.update {
                    it.copy(
                        backgroundProtectionEnabled = enabled24h,
                        backgroundProtectionRunning = running24h,
                        sleepScreenLockEnabled = sleepLock
                    )
                }
            }
        }
        viewModelScope.launch {
            WinnersVisualShieldService.status.collect { vs ->
                _uiState.update { it.copy(visualShieldStatus = vs) }
            }
        }
        viewModelScope.launch {
            combine(
                prefs.visualScanIntervalSeconds,
                prefs.pinterestLinkBlockEnabled,
                prefs.settingsSelfProtectEnabled,
                prefs.tempSettingsUnlockUntilMs
            ) { interval, pinterest, selfProtect, unlockUntil ->
                Quad(interval, pinterest, selfProtect, unlockUntil)
            }.collect { (interval, pinterest, selfProtect, unlockUntil) ->
                _uiState.update {
                    it.copy(
                        visualScanIntervalSeconds = interval,
                        pinterestLinkBlockEnabled = pinterest,
                        settingsSelfProtectEnabled = selfProtect,
                        tempSettingsUnlockUntilMs = unlockUntil
                    )
                }
            }
        }
        viewModelScope.launch {
            combine(_isCoachBusy, _coachStreamingText, _coachError) { busy, streaming, err ->
                Triple(busy, streaming, err)
            }.collect { (busy, streaming, err) ->
                _uiState.update {
                    it.copy(
                        isCoachBusy = busy,
                        coachStreamingText = streaming,
                        coachError = err
                    )
                }
            }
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
            if (!email.isNullOrBlank()) {
                prefs.setAccountEmail(email)
            }
            if (lastSyncedUid != uid) {
                lastSyncedUid = uid
                repo.syncWithCloudOnLogin(uid, displayName, email)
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
            if (prefs.isMcpServer24hEnabledSnapshot()) {
                RunsCoachBackgroundService.start(context.applicationContext)
            }
        }
    }

    private suspend fun syncCurrentProfileToCloud(markTermsAcceptedNow: Boolean = false) {
        val st = _uiState.value
        repo.syncProfileToCloud(
            displayName = st.userName,
            mascotName = st.mascotName,
            dailyFocusGoalMinutes = st.dailyFocusGoalMinutes,
            markTermsAcceptedNow = markTermsAcceptedNow
        )
    }

    fun acceptCurrentTerms() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            prefs.setTermsAccepted(RunsPreferences.CURRENT_TERMS_VERSION, now)
            _uiState.update {
                it.copy(
                    termsAcceptedVersion = RunsPreferences.CURRENT_TERMS_VERSION,
                    termsAcceptedAtMs = now,
                    hasAcceptedCurrentTerms = true
                )
            }
            syncCurrentProfileToCloud(markTermsAcceptedNow = true)
            showToast("Termos e Política de Privacidade aceites (v${RunsPreferences.CURRENT_TERMS_VERSION}).")
        }
    }

    override fun onCleared() {
        repo.stopRealtimeCloudSync()
        super.onCleared()
    }

    fun setBackgroundProtectionEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            prefs.setMcpServer24hEnabled(enabled)
            if (enabled) {
                RunsCoachBackgroundService.start(context.applicationContext)
                showToast("Proteção Winners 24h ativada.")
            } else {
                RunsCoachBackgroundService.stop(context.applicationContext)
                showToast("Proteção Winners 24h pausada.")
            }
        }
    }

    fun applyProtectionPreset(context: Context, preset: ProtectionPreset) {
        viewModelScope.launch {
            val appCtx = context.applicationContext
            prefs.setProtectionPreset(preset.name)
            prefs.setBlockAdultEnabled(preset.enablesAdultBlock)
            prefs.setPinterestLinkBlockEnabled(preset.enablesPinterestLinkBlock)
            prefs.setSettingsSelfProtectEnabled(preset.enablesSettingsSelfProtect)
            prefs.setAutoStartOnBoot(preset.enablesAutoStartOnBoot)
            prefs.setMcpServer24hEnabled(preset.enablesBackgroundProtection)
            prefs.setSleepScreenLockEnabled(preset.enablesSleepScreenLock)
            prefs.setProactiveMascotEnabled(preset.enablesProactiveMascot)

            if (preset.enablesBackgroundProtection) {
                RunsCoachBackgroundService.start(appCtx)
            } else {
                RunsCoachBackgroundService.stop(appCtx)
            }
            if (!preset.requiresVpn && RunsVpnService.isRunning.value) {
                prefs.setVpnDesiredActive(false)
                RunsVpnService.stop(appCtx)
            }

            repo.logEvent("PRESET_APPLIED", "Proteção", "Modo ${preset.labelPt} ativado")
            repo.recordMascotEvent(
                trigger = "PROTECTION_CHANGED",
                emotion = if (preset == ProtectionPreset.BLINDADO) "CELEBRANDO" else "FELIZ",
                message = "Modo ${preset.labelPt} ativo: ${preset.shortSubtitlePt}."
            )
            syncCurrentProfileToCloud()
            showToast("Modo ${preset.labelPt} aplicado.")
        }
    }

    fun setVisualScanIntervalSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(7, 20)
        viewModelScope.launch {
            prefs.setVisualScanIntervalSeconds(clamped)
            syncCurrentProfileToCloud()
            showToast("Intervalo de verificação ajustado para ${clamped}s.")
        }
    }

    fun setPinterestLinkBlockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setPinterestLinkBlockEnabled(enabled)
            syncCurrentProfileToCloud()
            showToast(
                if (enabled) "Bloqueio de links externos no Pinterest ativado."
                else "Bloqueio de links externos no Pinterest desativado."
            )
        }
    }

    fun setSettingsSelfProtectEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setSettingsSelfProtectEnabled(enabled)
            syncCurrentProfileToCloud()
            showToast(
                if (enabled) "Proteção da página do Winners nos Ajustes ativada."
                else "Proteção da página do Winners nos Ajustes desativada."
            )
        }
    }

    fun unlockSettingsTemporarily(minutes: Int = 5) {
        viewModelScope.launch {
            val until = System.currentTimeMillis() + minutes * 60_000L
            prefs.setTempSettingsUnlockUntilMs(until)
            repo.logEvent("SETTINGS_UNLOCK", "Ajustes", "Desbloqueio temporário de $minutes min concedido")
            showToast("Página do Winners nos Ajustes liberada por $minutes minutos.")
        }
    }

    fun startAccessibilityVisualShield(context: Context): Boolean {
        if (!RunsBrowserShieldService.isEnabledInSystem(context)) {
            showToast("Ative primeiro o serviço de acessibilidade do Winners.")
            return false
        }
        viewModelScope.launch {
            prefs.setVisualShieldDesired(true)
            val started = RunsBrowserShieldService.startAccessibilityVisualShield()
            if (started) {
                showToast("Escudo Visual pontual ativado (sem gravar ecrã).")
            } else {
                showToast("Aguarde o serviço de acessibilidade iniciar e tente novamente.")
            }
        }
        return true
    }

    fun stopVisualShield(context: Context) {
        viewModelScope.launch {
            prefs.setVisualShieldDesired(false)
            val mode = _uiState.value.visualShieldStatus.mode
            if (mode == VisualShieldMode.ACCESSIBILITY_SNAPSHOT) {
                RunsBrowserShieldService.stopAccessibilityVisualShield()
            } else {
                WinnersVisualShieldService.stop(context)
            }
            showToast("Escudo Visual IA desligado.")
        }
    }

    fun togglePauseVisualShield(context: Context) {
        val mode = _uiState.value.visualShieldStatus.mode
        if (mode == VisualShieldMode.ACCESSIBILITY_SNAPSHOT) {
            RunsBrowserShieldService.togglePauseAccessibilityVisualShield()
        } else {
            WinnersVisualShieldService.togglePause(context)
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
        viewModelScope.launch {
            prefs.setThemeMode(mode)
            syncCurrentProfileToCloud()
        }
    }

    fun toggleDarkTheme(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setDarkTheme(enabled)
            syncCurrentProfileToCloud()
        }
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
        val clean = name.trim().take(24).ifBlank { "Winners" }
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
        createDailyFocusGoal: Boolean = true,
        diagnosisScore: Int = _uiState.value.diagnosisScore,
        diagnosisLevel: String = _uiState.value.diagnosisLevel?.name.orEmpty(),
        estimatedDailyHours: Float = _uiState.value.estimatedDailyHours,
        protectionPreset: ProtectionPreset = _uiState.value.protectionPreset
    ) {
        val cleanMascot = mascotName.trim().take(24).ifBlank { "Winners" }
        val cleanUser = userName.trim().take(40)
        viewModelScope.launch {
            prefs.completeOnboarding(
                focusTags = selectedTags,
                userName = cleanUser,
                mascotName = cleanMascot,
                dailyFocusGoalMinutes = dailyFocusGoalMinutes,
                primaryDistraction = primaryDistraction,
                diagnosisScore = diagnosisScore,
                diagnosisLevel = diagnosisLevel,
                estimatedDailyHours = estimatedDailyHours,
                protectionPreset = protectionPreset.name
            )
            // Aplica automaticamente os pré-ajustes do modo escolhido no onboarding
            prefs.setBlockAdultEnabled(protectionPreset.enablesAdultBlock)
            prefs.setPinterestLinkBlockEnabled(protectionPreset.enablesPinterestLinkBlock)
            prefs.setSettingsSelfProtectEnabled(protectionPreset.enablesSettingsSelfProtect)
            prefs.setAutoStartOnBoot(protectionPreset.enablesAutoStartOnBoot)
            prefs.setMcpServer24hEnabled(protectionPreset.enablesBackgroundProtection)
            prefs.setSleepScreenLockEnabled(protectionPreset.enablesSleepScreenLock || enableBedtime)
            prefs.setProactiveMascotEnabled(protectionPreset.enablesProactiveMascot)
            if (protectionPreset.enablesBackgroundProtection) {
                RunsCoachBackgroundService.start(app.applicationContext)
            }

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
            val focusText = "$greeting Modo ${protectionPreset.labelPt} ligado. Vamos recuperar o teu tempo."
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
                "Se precisar de apoio, chama o Coach IA."
            )
            repo.setMascotEmotion(next.name, messages.random())
        }
    }

    fun previewEmotion(emotion: MascotEmotion) {
        viewModelScope.launch {
            repo.setMascotEmotion(emotion.name, emotion.defaultMessage)
            syncCurrentProfileToCloud()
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

    fun setMascotVisualStyle(@Suppress("UNUSED_PARAMETER") style: MascotVisualStyle) {
        viewModelScope.launch {
            val fixed = MascotVisualStyle.AIMO_FLAT
            prefs.setMascotVisualStyle(fixed.key)
            _uiState.update { it.copy(mascotVisualStyle = fixed) }
            syncCurrentProfileToCloud()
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
                    MascotExpression.SUSPICIOUS_SQUINT -> "Hmm... algo suspeito detetado."
                    MascotExpression.SLEEP_DRIFT -> "Modo descanso ativo."
                    else -> null
                },
                expressionKey = expression.key,
                styleKey = MascotVisualStyle.AIMO_FLAT.key
            )
        }
    }

    fun toggleArmsAndLegs() {
        viewModelScope.launch {
            val current = _uiState.value
            _uiState.update { it.copy(showArmsAndLegs = false) }
            app.database.mascotAndCoachDao().upsertMascotProfile(
                MascotProfileEntity(
                    id = 1,
                    name = current.mascotName.ifBlank { "Winners" },
                    emotion = current.mascotEmotion.name,
                    statusBubble = current.mascotBubble,
                    showArmsAndLegs = false
                )
            )
            syncCurrentProfileToCloud()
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
                showToast("Mascote Winners flutuante ativado.")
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
            syncCurrentProfileToCloud()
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
            showToast("Proteção Winners ativada.")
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
            syncCurrentProfileToCloud()
            showToast(if (enabled) "Retomada após reinício ativada." else "Retomada após reinício desativada.")
        }
    }

    fun setRestoreOverlayOnBoot(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setRestoreOverlayOnBoot(enabled)
            syncCurrentProfileToCloud()
            showToast(if (enabled) "Mascote flutuante será restaurado ao reiniciar." else "Mascote flutuante não será restaurado ao reiniciar.")
        }
    }

    fun setBootNotifyEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setBootNotifyEnabled(enabled)
            syncCurrentProfileToCloud()
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setNotificationsEnabled(enabled)
            syncCurrentProfileToCloud()
        }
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
                updateStatusMessage = "Baixando Winners v${info.versionName}..."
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
                showToast("Ative 'Permitir desta fonte' e volte ao Winners para instalar.")
                if (!ApkUpdateInstaller.openInstallPermissionSettings(context)) {
                    showToast("Abra Ajustes do Android e permita instalar apps desconhecidos para o Winners.")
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
        val now = System.currentTimeMillis()
        val lockoutUntil = prefs.getPinLockoutUntilMsSnapshot()
        if (now < lockoutUntil) {
            val remSec = PinSecurityManager.remainingLockoutSeconds(lockoutUntil, now)
            repo.logEvent("TAMPER_DETECTED", "PIN", "Tentativa durante bloqueio temporário (${remSec}s)")
            showToast("Muitas tentativas incorretas. Aguarda ${remSec}s.")
            return false
        }
        if (!PinSecurityManager.isValidPinFormat(pin)) {
            return false
        }
        val ok = PinSecurityManager.verifyPin(pin, creds.first, creds.second)
        if (ok) {
            prefs.setFailedPinAttempts(0)
            prefs.setPinLockoutUntilMs(0L)
        } else {
            val attempts = _uiState.value.failedPinAttempts + 1
            prefs.setFailedPinAttempts(attempts)
            val lockMs = PinSecurityManager.lockoutDurationMs(attempts)
            if (lockMs > 0L) {
                prefs.setPinLockoutUntilMs(now + lockMs)
                val sec = (lockMs / 1000L).toInt()
                showToast("PIN bloqueado por ${sec}s após $attempts falhas.")
            }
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

    // ---- Coach IA Nativo (Firebase AI Logic / Gemini) ----
    private fun buildCoachContextSummary(): String {
        val s = _uiState.value
        val activeGoals = s.goals.filter { !it.isCompleted }.take(5).joinToString("; ") { it.title }
        val habitsSummary = s.habits.take(5).joinToString("; ") { "${it.title} (${it.currentStreak}d)" }
        val recent = s.recentEvents.take(5).joinToString("; ") { "${it.eventType}: ${it.target}" }
        return buildString {
            appendLine("Utilizador: ${s.userName.ifBlank { "Amigo(a)" }}")
            appendLine("Mascote: ${s.mascotName.ifBlank { "Winners" }}")
            appendLine("Foco hoje: ${s.focusMinutesToday} min (meta: ${s.dailyFocusGoalMinutes} min)")
            appendLine("Bloqueios hoje: ${s.blockedTodayCount}")
            appendLine("VPN DNS ativa: ${if (s.isVpnActive) "sim" else "não"}")
            appendLine("Escudo Visual IA: ${if (s.visualShieldStatus.isRunning && !s.visualShieldStatus.isPaused) "ativo" else "inativo"}")
            appendLine("Bloqueio Pinterest: ${if (s.pinterestLinkBlockEnabled) "ativo" else "desativado"}")
            if (activeGoals.isNotBlank()) appendLine("Metas pendentes: $activeGoals")
            if (habitsSummary.isNotBlank()) appendLine("Hábitos: $habitsSummary")
            if (recent.isNotBlank()) appendLine("Eventos recentes: $recent")
        }.trim()
    }

    fun requestDailyCoachInsight() {
        if (_isCoachBusy.value) return
        sendStructuredPromptToCoach(
            userVisibleText = "Faz-me um resumo rápido do meu foco hoje e dá-me 1 dica prática.",
            saveUserBubble = false,
            extraDirective = "Faz um resumo motivador e objetivo do dia do utilizador usando os padrões reais abaixo e sugere 1 ação concreta em `suggestedChips` (inclui `GET_STATS` em `actions`)."
        )
    }

    fun sendMessageToCoach(text: String) {
        val clean = CoachSecurityGuard.sanitizeUserMessage(text)
        if (clean.isEmpty() || _isCoachBusy.value) return

        val threat = CoachSecurityGuard.inspectChatThreat(text)
        if (threat.blocked) {
            viewModelScope.launch {
                repo.addAuditLog("SECURITY_BLOCKED", "CHAT_FIREWALL", "Chat bloqueou: ${threat.category}", "BLOCKED")
                repo.logEvent("TAMPER_DETECTED", "Coach IA", "Tentativa bloqueada (${threat.category})")
                repo.addCoachMessage("coach", threat.safeReplyPt, "SUSPEITO")
                repo.recordMascotEvent(
                    trigger = "TAMPER_DETECTED",
                    emotion = "SUSPEITO",
                    message = threat.safeReplyPt,
                    expression = MascotExpression.ALERT_PULSE.key
                )
                _coachError.value = threat.safeReplyPt
            }
            return
        }

        if (!CoachSecurityGuard.chatRateLimiter.tryAcquire()) {
            val waitSec = CoachSecurityGuard.chatRateLimiter.retryAfterSeconds()
            val msg = "Muitas mensagens seguidas. Aguarda ${waitSec}s antes de enviar novamente."
            _coachError.value = msg
            viewModelScope.launch {
                repo.addAuditLog("SECURITY_BLOCKED", "RATE_LIMIT", "Limite de chat atingido (${waitSec}s)", "RATE_LIMITED")
            }
            return
        }

        sendStructuredPromptToCoach(userVisibleText = clean, saveUserBubble = true, extraDirective = null)
    }

    private fun sendStructuredPromptToCoach(
        userVisibleText: String,
        saveUserBubble: Boolean,
        extraDirective: String?
    ) {
        val safeUserText = CoachSecurityGuard.sanitizeUserMessage(userVisibleText)
        if (safeUserText.isBlank()) return
        viewModelScope.launch {
            if (saveUserBubble) {
                repo.addCoachMessage("user", safeUserText, "OUVINDO")
            }
            _coachError.value = null
            _coachStreamingText.value = ""
            _isCoachBusy.value = true
            repo.recordMascotEvent("AI_THINKING", "PENSANDO", "A pensar na melhor dica para ti...")
            try {
                val snapshot = UsagePatternAnalyzer.collectSnapshot(app)
                val recentHistory = _uiState.value.coachMessages.takeLast(6).joinToString("\n") { msg ->
                    val role = if (msg.sender == "user") "Utilizador" else "Coach"
                    "$role: ${CoachSecurityGuard.sanitizeContextValue(msg.content, CoachSecurityGuard.MAX_HISTORY_ENTRY_CHARS)}"
                }
                val prompt = CoachSecurityGuard.buildIsolatedCoachPrompt(
                    contextSummary = snapshot.toPromptSummary(),
                    recentHistory = recentHistory,
                    userMessage = safeUserText,
                    extraDirective = extraDirective
                )

                val structured = WinnersAiEngine.askCoachStructured(prompt)
                val actionResults = WinnersActionEngine.executeActions(app, structured.actions)

                _coachStreamingText.value = ""
                repo.addCoachMessage("coach", structured.replyPt, structured.mascotEmotion)
                repo.recordMascotEvent(
                    trigger = "COACH_MESSAGE_RECEIVED",
                    emotion = structured.mascotEmotion,
                    message = structured.replyPt.take(110),
                    expression = structured.mascotExpression
                )
                if (actionResults.isNotEmpty() || structured.suggestedChips.isNotEmpty()) {
                    _uiState.update { st ->
                        st.copy(
                            executedCoachActions = (st.executedCoachActions + actionResults).takeLast(6),
                            coachSuggestedChips = if (structured.suggestedChips.isNotEmpty()) {
                                structured.suggestedChips
                            } else {
                                st.coachSuggestedChips
                            }
                        )
                    }
                }
                if (actionResults.any { it.status == "DONE" }) {
                    refreshSystemState()
                }
            } catch (e: TimeoutCancellationException) {
                val msg = "O Coach IA demorou demasiado a responder. Tenta novamente em instantes."
                _coachStreamingText.value = ""
                _coachError.value = msg
                repo.recordMascotEvent("TAMPER_DETECTED", "ALERTA", msg)
            } catch (e: CancellationException) {
                _coachStreamingText.value = ""
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Não foi possível contactar o Coach IA neste momento."
                _coachStreamingText.value = ""
                _coachError.value = msg
                repo.recordMascotEvent("TAMPER_DETECTED", "ALERTA", "Erro ao falar com o Coach IA.")
            } finally {
                _isCoachBusy.value = false
            }
        }
    }

    fun undoCoachAction(record: ExecutedCoachAction) {
        viewModelScope.launch {
            val ok = WinnersActionEngine.undoAction(app, record)
            if (ok) {
                _uiState.update { st ->
                    st.copy(
                        executedCoachActions = st.executedCoachActions.map {
                            if (it.id == record.id) it.copy(isUndone = true) else it
                        }
                    )
                }
                showToast("Ação desfeita.")
                refreshSystemState()
            } else {
                showToast("Não foi possível desfazer esta ação.")
            }
        }
    }

    fun toggleProactiveMascot(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setProactiveMascotEnabled(enabled)
            syncCurrentProfileToCloud()
            showToast(if (enabled) "Mascote proativa (modo ativo) ligada." else "Intervenções proativas pausadas.")
        }
    }

    fun muteMascotOneHour() {
        viewModelScope.launch {
            val until = System.currentTimeMillis() + 60 * 60_000L
            prefs.setMascotMuteUntilMs(until)
            showToast("Mascote silenciada por 1 hora.")
        }
    }

    fun clearMascotMute() {
        viewModelScope.launch {
            prefs.setMascotMuteUntilMs(0L)
            showToast("Mascote reativada!")
        }
    }

    fun clearCoachError() {
        _coachError.value = null
    }

    fun rejectConfirmation(item: PendingConfirmationEntity) {
        viewModelScope.launch {
            repo.resolveConfirmation(item.id, approved = false)
            showToast("Solicitação descartada.")
        }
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
    private data class PersistenceUpdateTuple(
        val restoreOverlayOnBoot: Boolean,
        val bootNotifyEnabled: Boolean,
        val updateSourceUrl: String,
        val autoCheckUpdates: Boolean,
        val dismissedUpdateVersion: String
    )
}
