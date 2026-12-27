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
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.RunsApplication
import com.example.ai.ProactiveMascotEngine
import com.example.data.local.ScreenScheduleEntity
import com.example.mascot.FloatingMascotOverlayService
import com.example.mascot.MascotExpression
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
import java.util.Calendar
import java.util.Locale

/**
 * Serviço 24/7 em segundo plano do Winners 2.0 (sem MCP nem API externa):
 * - Monitora o Modo Sono para bloquear a tela automaticamente na hora de dormir.
 * - Vigia revogações externas de permissões sensíveis (incluindo via Shizuku + App Ops)
 *   e dispara alerta imediato caso alguma proteção ativada seja desativada sem PIN.
 */
class RunsCoachBackgroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var sleepMonitorJob: Job? = null
    private var tamperWatchdogJob: Job? = null
    private var proactiveMascotJob: Job? = null
    @Volatile
    private var isInSleepWindowNow: Boolean = false
    private var lastShieldLaunchMs = 0L
    private var lastTamperAlertMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        val notification = buildNotification("Proteção Winners 24h & Modo Sono ativos")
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
        startBedtimeMonitorLoop(app)
        startTamperWatchdogLoop(app)
        startProactiveMascotLoop(app)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        _isRunning.value = false
        sleepMonitorJob?.cancel()
        tamperWatchdogJob?.cancel()
        proactiveMascotJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun startProactiveMascotLoop(app: RunsApplication) {
        proactiveMascotJob?.cancel()
        proactiveMascotJob = scope.launch {
            delay(20_000L)
            while (isActive) {
                runCatching {
                    ProactiveMascotEngine.evaluateTick(
                        context = this@RunsCoachBackgroundService,
                        inSleepMode = isInSleepWindowNow
                    )
                }
                delay(50_000L)
            }
        }
    }

    /**
     * Deteta revogações externas de permissões sensíveis (ex.: via Shizuku + App Ops
     * ou Ajustes) fora de uma janela autorizada de desbloqueio por PIN.
     */
    private fun startTamperWatchdogLoop(app: RunsApplication) {
        tamperWatchdogJob?.cancel()
        tamperWatchdogJob = scope.launch {
            delay(8_000L)
            while (isActive) {
                runCatching {
                    val unlockUntil = app.preferences.getTempSettingsUnlockUntilMsSnapshot()
                    val (a11yArmed, overlayArmed, adminArmed) = app.preferences.getArmedProtectionsSnapshot()

                    val a11yActive = RunsBrowserShieldService.isEnabledInSystem(this@RunsCoachBackgroundService)
                    val overlayActive = Settings.canDrawOverlays(this@RunsCoachBackgroundService)
                    val adminActive = RunsDeviceAdminReceiver.isActive(this@RunsCoachBackgroundService)

                    // Arma automaticamente assim que cada permissão for concedida
                    if (a11yActive && !a11yArmed) app.preferences.setArmedProtections(a11y = true)
                    if (overlayActive && !overlayArmed) app.preferences.setArmedProtections(overlay = true)
                    if (adminActive && !adminArmed) app.preferences.setArmedProtections(admin = true)

                    if (System.currentTimeMillis() > unlockUntil) {
                        val revoked = mutableListOf<String>()
                        if (a11yArmed && !a11yActive) revoked.add("Escudo de Navegador/Pinterest")
                        if (overlayArmed && !overlayActive) revoked.add("Mascote sobreposto")
                        if (adminArmed && !adminActive) revoked.add("Admin do dispositivo")

                        if (revoked.isNotEmpty()) {
                            val now = System.currentTimeMillis()
                            if (now - lastTamperAlertMs > 60_000L) {
                                lastTamperAlertMs = now
                                val joined = revoked.joinToString(", ")
                                val msg = "Atenção: $joined foi desativado fora do Winners. Reative para manter a proteção."
                                app.repository.logEvent("TAMPER_DETECTED", joined, msg)
                                app.repository.recordMascotEvent(
                                    trigger = "TAMPER_DETECTED",
                                    emotion = "ALERTA",
                                    message = msg,
                                    expression = MascotExpression.ALERT_PULSE.key,
                                    wakeOverlay = true
                                )
                                postTamperAlertNotification(msg)
                            }
                        }
                    }
                }
                delay(12_000L)
            }
        }
    }

    private fun startBedtimeMonitorLoop(app: RunsApplication) {
        sleepMonitorJob?.cancel()
        sleepMonitorJob = scope.launch {
            while (isActive) {
                runCatching {
                    val activeSchedules = app.repository.getActiveSchedulesSnapshot()
                    val bedtime = activeSchedules.firstOrNull { it.mode == "BEDTIME" && it.isEnabled }
                    val insideSleep = bedtime != null && isInsideWindow(bedtime)
                    isInSleepWindowNow = insideSleep
                    if (insideSleep && bedtime != null) {
                        enforceSleepWindow(app, bedtime)
                    } else {
                        checkAppLimitsFallback(app)
                    }
                }
                delay(3_500L)
            }
        }
    }

    private fun isInsideWindow(schedule: ScreenScheduleEntity): Boolean {
        val cal = Calendar.getInstance()
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val startMin = schedule.startHour * 60 + schedule.startMinute
        val endMin = schedule.endHour * 60 + schedule.endMinute
        return if (startMin <= endMin) {
            nowMin in startMin until endMin
        } else {
            nowMin >= startMin || nowMin < endMin
        }
    }

    private suspend fun checkAppLimitsFallback(app: RunsApplication) {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isInteractive) return
        val limits = app.repository.appLimits.first().filter { it.isEnabled && it.blockWhenExceeded }
        if (limits.isEmpty()) return

        val fgPackage = UsageStatsHelper.getForegroundPackageName(this) ?: return
        if (fgPackage == packageName) return
        val matched = limits.firstOrNull { it.packageName == fgPackage } ?: return
        val usageMap = UsageStatsHelper.getTodayUsageByPackage(this)
        val usedMin = usageMap[fgPackage] ?: matched.usedTodayMinutes
        if (usedMin < matched.dailyLimitMinutes) return

        val now = System.currentTimeMillis()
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
            expression = MascotExpression.ALERT_PULSE.key,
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

    private fun postTamperAlertNotification(message: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val pi = PendingIntent.getActivity(
            this,
            5199,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alert = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_runs_notification)
            .setContentTitle("Alerta de proteção — Winners")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(TAMPER_NOTIFICATION_ID, alert)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Winners 24h & Modo Sono",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Monitora o Modo Sono e vigia revogações externas de proteção."
                }
                nm.createNotificationChannel(ch)
            }
            if (nm.getNotificationChannel(ALERT_CHANNEL_ID) == null) {
                val alertCh = NotificationChannel(
                    ALERT_CHANNEL_ID,
                    "Alertas de desativação",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Avisa imediatamente se uma proteção do Winners for desativada fora do app."
                }
                nm.createNotificationChannel(alertCh)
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
            .setContentTitle("Winners Proteção 24h")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pi)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "winners_protection_24h_channel"
        private const val ALERT_CHANNEL_ID = "winners_tamper_alert_channel"
        private const val NOTIFICATION_ID = 5101
        private const val TAMPER_NOTIFICATION_ID = 5199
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
