package com.example.guardian

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Telephony
import android.telecom.TelecomManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.RunsApplication
import com.example.data.RunsRepository
import com.example.data.cloud.CloudStreamState
import com.example.data.local.ScreenScheduleEntity
import com.example.mcp.LocalMcpHttpServer
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

/**
 * Serviço 24/7 em segundo plano do Runs:
 * - Mantém o servidor MCP local (127.0.0.1:8765/mcp) ativo para agentes externos;
 * - Escuta comandos remotos do Coach no Firestore (users/{uid}/coach_commands);
 * - Monitora o Modo Sono para bloquear a tela automaticamente na hora de dormir e
 *   barrar aplicativos noturnos/de risco liberando somente apps essenciais de emergência.
 */
class RunsCoachBackgroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var localMcpServer: LocalMcpHttpServer? = null
    private var commandsJob: Job? = null
    private var sleepMonitorJob: Job? = null
    private var lastShieldLaunchMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        val notification = buildNotification("Coach 24h & Modo Sono ativos em segundo plano")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        _isRunning.value = true

        val app = applicationContext as RunsApplication
        scope.launch {
            val enabled24h = app.preferences.isMcpServer24hEnabledSnapshot()
            if (enabled24h) {
                startLocalMcp(app)
            }
        }
        startCloudCoachCommandLoop(app)
        startBedtimeMonitorLoop(app)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val app = applicationContext as RunsApplication
        when (action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_REFRESH -> {
                scope.launch {
                    val enabled24h = app.preferences.isMcpServer24hEnabledSnapshot()
                    if (enabled24h) startLocalMcp(app) else stopLocalMcp()
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        _isRunning.value = false
        commandsJob?.cancel()
        sleepMonitorJob?.cancel()
        localMcpServer?.destroy()
        localMcpServer = null
        scope.cancel()
        super.onDestroy()
    }

    private fun startLocalMcp(app: RunsApplication) {
        if (localMcpServer == null) {
            localMcpServer = LocalMcpHttpServer(
                context = this,
                dispatcher = app.coachToolDispatcher,
                secretProvider = { app.preferences.ensureMcpBridgeCredentials().second }
            )
        }
        localMcpServer?.start()
    }

    private fun stopLocalMcp() {
        localMcpServer?.stop()
    }

    private fun startCloudCoachCommandLoop(app: RunsApplication) {
        commandsJob?.cancel()
        commandsJob = scope.launch {
            while (isActive) {
                val user = Firebase.auth.currentUser
                if (user == null) {
                    delay(4_000L)
                    continue
                }
                runCatching {
                    app.cloudRepository.observePendingCoachCommands().collect { stream ->
                        if (stream is CloudStreamState.Success) {
                            for (cmd in stream.data) {
                                val toolName = when (cmd.actionType) {
                                    "ADD_GOAL" -> "manage_goals"
                                    "ADD_RESTRICTION" -> "manage_protection"
                                    "SEND_MESSAGE" -> "send_coaching_message"
                                    "SYNC_CONTEXT" -> "get_user_context"
                                    else -> cmd.actionType
                                }
                                val payload = runCatching { JSONObject(cmd.payloadJson) }.getOrDefault(JSONObject())
                                val outcome = when (cmd.actionType) {
                                    "SET_MASCOT_MOOD" -> {
                                        val emotion = payload.optString("emotion", "FELIZ").uppercase()
                                        val expression = payload.optString("expression", "blink").ifBlank { "blink" }
                                        val message = payload.optString("message", "").trim()
                                        val wakeOverlay = payload.optBoolean("wakeOverlay", true)
                                        val autoHideSec = payload.optInt("autoHideSeconds", 0).takeIf { it in 4..30 }
                                        val displayMsg = message.ifBlank {
                                            com.example.mascot.MascotEmotion.fromKey(emotion).defaultMessage
                                        }
                                        app.repository.setMascotEmotion(emotion, displayMsg, expression)
                                        val styleKey = app.preferences.getMascotVisualStyleSnapshot()
                                        if (wakeOverlay) {
                                            com.example.mascot.FloatingMascotOverlayService.wake(
                                                context = this@RunsCoachBackgroundService,
                                                emotionKey = emotion,
                                                message = message.ifBlank { null },
                                                expressionKey = expression,
                                                styleKey = styleKey,
                                                autoHideSeconds = autoHideSec
                                            )
                                        } else {
                                            com.example.mascot.FloatingMascotOverlayService.update(
                                                context = this@RunsCoachBackgroundService,
                                                sizeDp = app.preferences.getBootRestoreSnapshot().overlaySizeDp,
                                                emotionKey = emotion,
                                                styleKey = styleKey,
                                                expressionKey = expression,
                                                message = message.ifBlank { null },
                                                autoHideSeconds = autoHideSec
                                            )
                                        }
                                        app.repository.recordMascotEvent(
                                            trigger = "REMOTE_MOOD",
                                            emotion = emotion,
                                            message = displayMsg,
                                            expression = expression,
                                            wakeOverlay = false
                                        )
                                        "EXECUTADO"
                                    }
                                    "SHOW_OVERLAY_MESSAGE" -> {
                                        val message = payload.optString("message", "").trim().take(160)
                                        val emotion = payload.optString("emotion", "FALANDO").uppercase()
                                        val expression = payload.optString("expression", "wave").ifBlank { "wave" }
                                        val wakeOverlay = payload.optBoolean("wakeOverlay", true)
                                        val autoHideSec = payload.optInt("autoHideSeconds", 0).takeIf { it in 4..30 }
                                        if (message.isNotBlank()) {
                                            app.repository.addCoachMessage("coach", message, emotion)
                                            app.repository.recordMascotEvent(
                                                trigger = "REMOTE_MESSAGE",
                                                emotion = emotion,
                                                message = message,
                                                expression = expression,
                                                wakeOverlay = false
                                            )
                                            if (wakeOverlay) {
                                                com.example.mascot.FloatingMascotOverlayService.wake(
                                                    context = this@RunsCoachBackgroundService,
                                                    emotionKey = emotion,
                                                    message = message,
                                                    expressionKey = expression,
                                                    styleKey = app.preferences.getMascotVisualStyleSnapshot(),
                                                    autoHideSeconds = autoHideSec
                                                )
                                            }
                                            "EXECUTADO"
                                        } else {
                                            "RECUSADO"
                                        }
                                    }
                                    "TRIGGER_WARNING", "BLOCK_NOW" -> {
                                        val target = payload.optString("target", "Ação externa").trim().take(80).ifBlank { "Ação externa" }
                                        val reason = payload.optString("reason", "Atenção: ação bloqueada pelo seu Coach IA.").trim().take(180)
                                        val emotion = payload.optString("emotion", "ALERTA").uppercase()
                                        val launchShield = payload.optBoolean("launchShield", cmd.actionType == "BLOCK_NOW")
                                        app.repository.logEvent(
                                            if (cmd.actionType == "BLOCK_NOW") "APP_BLOCKED" else "LIMIT_EXCEEDED",
                                            target,
                                            reason
                                        )
                                        app.repository.recordMascotEvent(
                                            trigger = "REMOTE_ALERT",
                                            emotion = emotion,
                                            message = reason,
                                            expression = com.example.mascot.MascotExpression.ALERT_PULSE.key,
                                            wakeOverlay = false
                                        )
                                        com.example.mascot.FloatingMascotOverlayService.wake(
                                            context = this@RunsCoachBackgroundService,
                                            emotionKey = emotion,
                                            message = reason,
                                            expressionKey = com.example.mascot.MascotExpression.ALERT_PULSE.key,
                                            styleKey = app.preferences.getMascotVisualStyleSnapshot()
                                        )
                                        if (cmd.actionType == "BLOCK_NOW" && launchShield) {
                                            ContentShieldActivity.launch(
                                                context = this@RunsCoachBackgroundService,
                                                blockedTarget = target,
                                                reason = reason
                                            )
                                        }
                                        "EXECUTADO"
                                    }
                                    "TRIGGER_SLEEP" -> {
                                        RunsDeviceAdminReceiver.lockDeviceScreenNow(this@RunsCoachBackgroundService)
                                        app.repository.recordMascotEvent(
                                            "BEDTIME_STARTED",
                                            "DORMINDO",
                                            "Coach ativou o Modo Sono.",
                                            expression = com.example.mascot.MascotExpression.BLINK.key,
                                            wakeOverlay = true
                                        )
                                        "EXECUTADO"
                                    }
                                    "START_FOCUS" -> {
                                        val mins = payload.optInt("minutes", 25).coerceIn(5, 180)
                                        val endMs = System.currentTimeMillis() + mins * 60_000L
                                        val label = payload.optString("label", "Coach 24h")
                                        app.preferences.saveFocusSession(endMs, mins, label)
                                        app.repository.logEvent("FOCUS_STARTED", "Coach 24h", "Sessão iniciada pelo agente ($mins min)", mins)
                                        app.repository.recordMascotEvent(
                                            "FOCUS_STARTED",
                                            "OUVINDO",
                                            "Foco de $mins min iniciado pelo Coach!",
                                            expression = com.example.mascot.MascotExpression.SMILE.key,
                                            wakeOverlay = true
                                        )
                                        "EXECUTADO"
                                    }
                                    else -> {
                                        val res = app.coachToolDispatcher.dispatchToolCall(toolName, payload)
                                        if (toolName == "manage_protection") {
                                            RunsVpnService.reloadRules(this@RunsCoachBackgroundService)
                                        }
                                        if (res.optString("status") == "denied") "RECUSADO" else "EXECUTADO"
                                    }
                                }
                                app.cloudRepository.updateCoachCommandStatus(cmd.id, outcome)
                            }
                        }
                    }
                }
                delay(5_000L)
            }
        }
    }

    private var lastUsageRefreshMs = 0L
    private var cachedTodayUsage: Map<String, Int> = emptyMap()

    private fun startBedtimeMonitorLoop(app: RunsApplication) {
        sleepMonitorJob?.cancel()
        sleepMonitorJob = scope.launch {
            while (isActive) {
                runCatching {
                    val schedules = app.repository.getActiveSchedulesSnapshot()
                    val activeSleep = RunsRepository.findActiveSleepSchedule(schedules)
                    if (activeSleep != null) {
                        enforceSleepWindow(app, activeSleep)
                    } else {
                        enforceDaytimeAppLimits(app)
                    }
                }
                delay(2_500L)
            }
        }
    }

    private suspend fun enforceDaytimeAppLimits(app: RunsApplication) {
        val limits = app.repository.getAppLimitsSnapshot()
            .filter { it.isEnabled && it.blockWhenExceeded }
        if (limits.isEmpty()) return

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isInteractive) return

        val fgPackage = UsageStatsHelper.getForegroundPackageName(this@RunsCoachBackgroundService) ?: return
        val matched = limits.firstOrNull { it.packageName == fgPackage } ?: return

        val now = System.currentTimeMillis()
        if (now - lastUsageRefreshMs > 12_000L) {
            lastUsageRefreshMs = now
            cachedTodayUsage = UsageStatsHelper.getTodayUsageByPackage(this@RunsCoachBackgroundService)
        }
        val usedMin = cachedTodayUsage[fgPackage] ?: matched.usedTodayMinutes
        if (usedMin < matched.dailyLimitMinutes) return

        if (now - lastShieldLaunchMs < 2_500L) return
        lastShieldLaunchMs = now

        val reason = "Limite diário de ${matched.dailyLimitMinutes} min atingido em ${matched.appLabel} ($usedMin min hoje)."
        app.repository.logEvent("APP_BLOCKED", matched.appLabel, reason)
        app.repository.recordMascotEvent("APP_BLOCKED", "ALERTA", reason)
        ContentShieldActivity.launch(
            context = this@RunsCoachBackgroundService,
            blockedTarget = matched.appLabel,
            reason = reason
        )
    }

    private suspend fun enforceSleepWindow(app: RunsApplication, schedule: ScreenScheduleEntity) {
        val cal = Calendar.getInstance()
        val windowKey = String.format(
            Locale.US,
            "%04d-%02d-%02d_%02d:%02d-%02d:%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
            schedule.startHour,
            schedule.startMinute,
            schedule.endHour,
            schedule.endMinute
        )

        val lastLocked = app.preferences.getLastSleepLockWindow()
        if (lastLocked != windowKey) {
            app.preferences.setLastSleepLockWindow(windowKey)
            app.repository.logEvent("BEDTIME_STARTED", schedule.title, "Hora de dormir iniciada — protegendo tela")
            app.repository.recordMascotEvent("BEDTIME_STARTED", "DORMINDO", "Chegou a hora de dormir. Bloqueando distrações!")
            if (app.preferences.isSleepScreenLockEnabledSnapshot()) {
                RunsDeviceAdminReceiver.lockDeviceScreenNow(this@RunsCoachBackgroundService)
            }
        }

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isInteractive) return

        val fgPackage = UsageStatsHelper.getForegroundPackageName(this@RunsCoachBackgroundService) ?: return
        if (isEssentialOrAllowedDuringSleep(fgPackage)) return

        val now = System.currentTimeMillis()
        if (now - lastShieldLaunchMs < 2_200L) return
        lastShieldLaunchMs = now

        val label = resolveAppLabel(fgPackage)
        val windowLabel = "%02d:%02d → %02d:%02d".format(
            schedule.startHour,
            schedule.startMinute,
            schedule.endHour,
            schedule.endMinute
        )
        app.repository.logEvent("APP_BLOCKED", label, "Bloqueado no Modo Sono (${schedule.title})")
        app.repository.recordMascotEvent(
            trigger = "APP_BLOCKED",
            emotion = "SUSPEITO",
            message = "$label bloqueado no Modo Sono.",
            expression = com.example.mascot.MascotExpression.ALERT_PULSE.key,
            wakeOverlay = true
        )
        SleepShieldActivity.launch(
            context = this@RunsCoachBackgroundService,
            blockedAppName = label,
            scheduleTitle = schedule.title,
            scheduleWindow = windowLabel
        )
    }

    private fun isEssentialOrAllowedDuringSleep(pkg: String): Boolean {
        if (pkg == packageName) return true
        if (pkg in CORE_ESSENTIAL_PACKAGES) return true

        val telecom = getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        val defaultDialer = runCatching { telecom?.defaultDialerPackage }.getOrNull()
        if (!defaultDialer.isNullOrBlank() && pkg == defaultDialer) return true

        val defaultSms = runCatching { Telephony.Sms.getDefaultSmsPackage(this) }.getOrNull()
        if (!defaultSms.isNullOrBlank() && pkg == defaultSms) return true

        val launcherPkg = runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        }.getOrNull()
        if (!launcherPkg.isNullOrBlank() && pkg == launcherPkg) return true

        return false
    }

    private fun resolveAppLabel(pkg: String): String {
        return runCatching {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(pkg)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Coach 24h & Modo Sono",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Mantém o link MCP 24h ativo e aplica a proteção automática de sono."
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun buildNotification(text: String): Notification {
        val pi = PendingIntent.getActivity(
            this,
            5101,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_runs_notification)
            .setContentTitle("Runs Coach 24h")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pi)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "runs_coach_24h_channel"
        private const val NOTIFICATION_ID = 5101
        private const val ACTION_START = "com.example.guardian.ACTION_START_COACH_24H"
        private const val ACTION_REFRESH = "com.example.guardian.ACTION_REFRESH_COACH_24H"
        private const val ACTION_STOP = "com.example.guardian.ACTION_STOP_COACH_24H"

        private val CORE_ESSENTIAL_PACKAGES = setOf(
            "com.android.systemui",
            "com.android.settings",
            "com.android.phone",
            "com.android.server.telecom",
            "com.android.dialer",
            "com.google.android.dialer",
            "com.samsung.android.dialer",
            "com.android.contacts",
            "com.google.android.contacts",
            "com.samsung.android.app.contacts",
            "com.android.deskclock",
            "com.google.android.deskclock",
            "com.sec.android.app.clockpackage",
            "com.android.emergency",
            "com.google.android.apps.safetyhub",
            "com.android.mms",
            "com.google.android.apps.messaging",
            "com.samsung.android.messaging"
        )

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, RunsCoachBackgroundService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun refresh(context: Context) {
            val intent = Intent(context, RunsCoachBackgroundService::class.java).apply {
                action = ACTION_REFRESH
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RunsCoachBackgroundService::class.java))
        }
    }
}
