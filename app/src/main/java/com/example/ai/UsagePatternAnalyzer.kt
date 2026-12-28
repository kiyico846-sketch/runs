package com.example.ai

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import com.example.RunsApplication
import com.example.guardian.RunsBrowserShieldService
import com.example.guardian.RunsDeviceAdminReceiver
import com.example.guardian.RunsVpnService
import com.example.guardian.UsageStatsHelper
import com.example.guardian.WinnersVisualShieldService
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.Locale

data class AppUsageDigest(
    val packageName: String,
    val label: String,
    val minutesToday: Int,
    val avgDailyMinutes7d: Int,
    val sessionsToday: Int,
    val dailyLimitMinutes: Int? = null
)

data class UsagePatternSnapshot(
    val userName: String,
    val mascotName: String,
    val primaryDistraction: String,
    val focusMinutesToday: Int,
    val dailyFocusGoalMinutes: Int,
    val focusMinutes7d: Int,
    val blockedTodayCount: Int,
    val blocked7dCount: Int,
    val peakHourToday: Int?,
    val lateNightMinutesToday: Int,
    val totalScreenMinutesToday: Int,
    val foregroundPackage: String?,
    val foregroundLabel: String?,
    val topApps: List<AppUsageDigest>,
    val activeGoals: List<String>,
    val habitsSummary: List<String>,
    val activeSchedules: List<String>,
    val vpnActive: Boolean,
    val browserShieldActive: Boolean,
    val visualShieldActive: Boolean,
    val pinterestBlockEnabled: Boolean,
    val settingsProtectEnabled: Boolean,
    val deviceAdminActive: Boolean,
    val hasUsageAccess: Boolean,
    val isFocusActive: Boolean,
    val focusRemainingMin: Int,
    val recentEventsSummary: List<String>,
    val hourOfDay: Int
) {
    /**
     * Resumo compacto (~250–320 tokens) pronto para enviar ao Gemini sem enviar logs brutos pesados.
     */
    fun toPromptSummary(): String = buildString {
        val hh = String.format(Locale.US, "%02dh", hourOfDay)
        val safeUser = CoachSecurityGuard.sanitizeContextValue(userName, 40).ifBlank { "Amigo(a)" }
        val safeMascot = CoachSecurityGuard.sanitizeContextValue(mascotName, 24).ifBlank { "Winners" }
        val safeDistraction = CoachSecurityGuard.sanitizeContextValue(primaryDistraction, 60)
        val safeFgLabel = CoachSecurityGuard.sanitizeContextValue(foregroundLabel, 40)
        val safeFgPkg = CoachSecurityGuard.sanitizeContextValue(foregroundPackage, 64)

        appendLine("Hora atual: $hh | Utilizador: $safeUser | Mascote: $safeMascot")
        if (safeDistraction.isNotBlank()) {
            appendLine("Principal distração declarada: $safeDistraction")
        }
        if (safeFgLabel.isNotBlank()) {
            appendLine("App aberta agora: $safeFgLabel ($safeFgPkg)")
        }
        appendLine(
            "Foco hoje: ${focusMinutesToday}/${dailyFocusGoalMinutes} min " +
                "(7d: ${focusMinutes7d} min) | " +
                "Foco ativo agora: ${if (isFocusActive) "sim (${focusRemainingMin} min rest.)" else "não"}"
        )
        appendLine("Bloqueios hoje: $blockedTodayCount (7d: $blocked7dCount)")
        if (hasUsageAccess) {
            appendLine(
                "Ecrã hoje: ${totalScreenMinutesToday} min | " +
                    "Madrugada (00h–06h): ${lateNightMinutesToday} min | " +
                    "Pico hoje: ${peakHourToday?.let { String.format(Locale.US, "%02dh", it) } ?: "n/d"}"
            )
            if (topApps.isNotEmpty()) {
                appendLine("Top apps hoje:")
                topApps.forEach { app ->
                    val safeAppLabel = CoachSecurityGuard.sanitizeContextValue(app.label, 40).ifBlank { "App" }
                    val lim = app.dailyLimitMinutes?.let { " / limite ${it}m" } ?: ""
                    appendLine("- $safeAppLabel: ${app.minutesToday}m (méd 7d: ${app.avgDailyMinutes7d}m, ${app.sessionsToday} sessões$lim)")
                }
            }
        } else {
            appendLine("Acesso a estatísticas de uso do Android: não concedido")
        }
        appendLine(
            "Proteções: VPN=${yesNo(vpnActive)}, BrowserShield=${yesNo(browserShieldActive)}, " +
                "VisualIA=${yesNo(visualShieldActive)}, PinterestBlock=${yesNo(pinterestBlockEnabled)}, " +
                "AjustesShield=${yesNo(settingsProtectEnabled)}, Admin=${yesNo(deviceAdminActive)}"
        )
        val safeGoals = activeGoals.mapNotNull { CoachSecurityGuard.sanitizeContextValue(it, 60).ifBlank { null } }
        val safeHabits = habitsSummary.mapNotNull { CoachSecurityGuard.sanitizeContextValue(it, 60).ifBlank { null } }
        val safeSchedules = activeSchedules.mapNotNull { CoachSecurityGuard.sanitizeContextValue(it, 70).ifBlank { null } }
        val safeEvents = recentEventsSummary.mapNotNull { CoachSecurityGuard.sanitizeContextValue(it, 60).ifBlank { null } }

        if (safeGoals.isNotEmpty()) appendLine("Metas pendentes: ${safeGoals.joinToString("; ")}")
        if (safeHabits.isNotEmpty()) appendLine("Hábitos: ${safeHabits.joinToString("; ")}")
        if (safeSchedules.isNotEmpty()) appendLine("Horários ativos: ${safeSchedules.joinToString("; ")}")
        if (safeEvents.isNotEmpty()) appendLine("Eventos recentes: ${safeEvents.joinToString("; ")}")
    }.trim()

    private fun yesNo(value: Boolean): String = if (value) "ON" else "OFF"
}

/**
 * Analisador local de hábitos e padrões reais de utilização do Android.
 * Combina UsageStatsManager + UsageEvents + base local Room num retrato compacto e económico em tokens.
 */
object UsagePatternAnalyzer {

    private val IGNORED_PACKAGES = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.samsung.android.settings",
        "com.google.android.apps.nexuslauncher",
        "com.sec.android.app.launcher",
        "com.miui.home",
        "com.huawei.android.launcher",
        "com.oppo.launcher",
        "com.oneplus.launcher"
    )

    suspend fun collectSnapshot(
        context: Context,
        preferredForegroundPkg: String? = null
    ): UsagePatternSnapshot {
        val app = context.applicationContext as RunsApplication
        val repo = app.repository
        val prefs = app.preferences

        val nowMs = System.currentTimeMillis()
        val calNow = Calendar.getInstance()
        val startOfTodayMs = startOfDayMs(0)
        val startOf7dMs = startOfDayMs(-6)

        val userName = prefs.userName.first()
        val mascotName = prefs.mascotName.first()
        val primaryDistraction = prefs.primaryDistraction.first()
        val dailyGoal = prefs.dailyFocusGoalMinutes.first()
        val focusEndMs = prefs.focusEndEpochMs.first()
        val pinterestBlock = prefs.pinterestLinkBlockEnabled.first()
        val settingsProtect = prefs.settingsSelfProtectEnabled.first()

        val goals = repo.goals.first()
        val habits = repo.habits.first()
        val limits = repo.getAppLimitsSnapshot()
        val limitsByPkg = limits.filter { it.isEnabled }.associateBy { it.packageName }
        val schedules = repo.getActiveSchedulesSnapshot()
        val events7d = repo.getEventsSince(startOf7dMs)

        val focusToday = events7d
            .filter { it.timestamp >= startOfTodayMs && it.eventType == "FOCUS_COMPLETED" }
            .sumOf { it.durationMinutes }
        val focus7d = events7d
            .filter { it.eventType == "FOCUS_COMPLETED" }
            .sumOf { it.durationMinutes }
        val blocksToday = events7d.count {
            it.timestamp >= startOfTodayMs && (it.eventType == "DOMAIN_BLOCKED" || it.eventType == "APP_BLOCKED")
        }
        val blocks7d = events7d.count {
            it.eventType == "DOMAIN_BLOCKED" || it.eventType == "APP_BLOCKED"
        }

        val hasUsageAccess = UsageStatsHelper.hasUsageAccess(context)
        val fgPkgRaw = preferredForegroundPkg?.takeIf { it.isNotBlank() && it != context.packageName }
            ?: RunsBrowserShieldService.currentForegroundPackage.takeIf { it.isNotBlank() && it != context.packageName }
            ?: if (hasUsageAccess) UsageStatsHelper.getForegroundPackageName(context) else null
        val fgPkg = fgPkgRaw?.takeIf { it != context.packageName && it !in IGNORED_PACKAGES }
        val fgLabel = fgPkg?.let { resolveAppLabel(context, it) }

        val telemetry = if (hasUsageAccess) {
            readUsageTelemetry(context, startOfTodayMs, startOf7dMs, nowMs, limitsByPkg)
        } else {
            RawTelemetry()
        }

        val vsStatus = WinnersVisualShieldService.status.value
        val activeGoalsList = goals.filter { !it.isCompleted }.take(5).map { it.title }
        val habitsList = habits.take(5).map { "${it.title} (${it.currentStreak}d)" }
        val scheduleList = schedules.take(5).map { sch ->
            val range = String.format(
                Locale.US,
                "%02d:%02d–%02d:%02d",
                sch.startHour, sch.startMinute, sch.endHour, sch.endMinute
            )
            "${sch.title} ($range, ${sch.mode})"
        }
        val recentEvents = events7d.sortedByDescending { it.timestamp }.take(5).map {
            "${it.eventType}:${it.target.take(28)}"
        }

        return UsagePatternSnapshot(
            userName = userName,
            mascotName = mascotName,
            primaryDistraction = primaryDistraction,
            focusMinutesToday = focusToday,
            dailyFocusGoalMinutes = dailyGoal,
            focusMinutes7d = focus7d,
            blockedTodayCount = blocksToday,
            blocked7dCount = blocks7d,
            peakHourToday = telemetry.peakHour,
            lateNightMinutesToday = telemetry.lateNightMinutes,
            totalScreenMinutesToday = telemetry.totalTodayMinutes,
            foregroundPackage = fgPkg,
            foregroundLabel = fgLabel,
            topApps = telemetry.topApps,
            activeGoals = activeGoalsList,
            habitsSummary = habitsList,
            activeSchedules = scheduleList,
            vpnActive = RunsVpnService.isRunning.value,
            browserShieldActive = RunsBrowserShieldService.isEnabledInSystem(context),
            visualShieldActive = vsStatus.isRunning && !vsStatus.isPaused,
            pinterestBlockEnabled = pinterestBlock,
            settingsProtectEnabled = settingsProtect,
            deviceAdminActive = RunsDeviceAdminReceiver.isActive(context),
            hasUsageAccess = hasUsageAccess,
            isFocusActive = focusEndMs > nowMs,
            focusRemainingMin = ((focusEndMs - nowMs) / 60_000L).toInt().coerceAtLeast(0),
            recentEventsSummary = recentEvents,
            hourOfDay = calNow.get(Calendar.HOUR_OF_DAY)
        )
    }

    private data class RawTelemetry(
        val topApps: List<AppUsageDigest> = emptyList(),
        val totalTodayMinutes: Int = 0,
        val peakHour: Int? = null,
        val lateNightMinutes: Int = 0
    )

    private fun readUsageTelemetry(
        context: Context,
        startOfTodayMs: Long,
        startOf7dMs: Long,
        nowMs: Long,
        limitsByPkg: Map<String, com.example.data.local.AppLimitEntity>
    ): RawTelemetry {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return RawTelemetry()

        val todayMap = UsageStatsHelper.getTodayUsageByPackage(context)
            .filterKeys { it != context.packageName && it !in IGNORED_PACKAGES }

        val stats7d = runCatching {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startOf7dMs, nowMs)
        }.getOrDefault(emptyList())

        val total7dMsByPkg = mutableMapOf<String, Long>()
        for (stat in stats7d) {
            val pkg = stat.packageName ?: continue
            if (pkg == context.packageName || pkg in IGNORED_PACKAGES) continue
            if (stat.totalTimeInForeground > 0L) {
                total7dMsByPkg[pkg] = (total7dMsByPkg[pkg] ?: 0L) + stat.totalTimeInForeground
            }
        }

        val sessionCounts = mutableMapOf<String, Int>()
        val hourMinutes = IntArray(24)
        var lateNightMs = 0L

        runCatching {
            val events = usm.queryEvents(startOfTodayMs, nowMs)
            val event = UsageEvents.Event()
            var activePkg: String? = null
            var activeStartMs = 0L
            val cal = Calendar.getInstance()

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val pkg = event.packageName ?: continue
                if (pkg == context.packageName || pkg in IGNORED_PACKAGES) continue
                val type = event.eventType
                val isResume = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    type == UsageEvents.Event.ACTIVITY_RESUMED
                } else {
                    @Suppress("DEPRECATION")
                    type == UsageEvents.Event.MOVE_TO_FOREGROUND
                }
                val isPause = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    type == UsageEvents.Event.ACTIVITY_PAUSED
                } else {
                    @Suppress("DEPRECATION")
                    type == UsageEvents.Event.MOVE_TO_BACKGROUND
                }
                if (isResume) {
                    sessionCounts[pkg] = (sessionCounts[pkg] ?: 0) + 1
                    activePkg = pkg
                    activeStartMs = event.timeStamp
                } else if (isPause && activePkg == pkg && activeStartMs > 0L && event.timeStamp > activeStartMs) {
                    val durMs = (event.timeStamp - activeStartMs).coerceAtMost(4L * 3_600_000L)
                    cal.timeInMillis = activeStartMs
                    val hour = cal.get(Calendar.HOUR_OF_DAY)
                    hourMinutes[hour] += (durMs / 60_000L).toInt()
                    if (hour in 0..5) lateNightMs += durMs
                    activePkg = null
                    activeStartMs = 0L
                }
            }
        }

        val peakIdx = hourMinutes.indices.maxByOrNull { hourMinutes[it] }
        val peakHour = if (peakIdx != null && hourMinutes[peakIdx] > 0) peakIdx else null

        val topApps = todayMap.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { (pkg, minsToday) ->
                val avg7d = ((total7dMsByPkg[pkg] ?: 0L) / 60_000L / 7L).toInt()
                AppUsageDigest(
                    packageName = pkg,
                    label = resolveAppLabel(context, pkg),
                    minutesToday = minsToday,
                    avgDailyMinutes7d = maxOf(avg7d, if (minsToday > 0) minsToday / 7 else 0),
                    sessionsToday = sessionCounts[pkg] ?: 0,
                    dailyLimitMinutes = limitsByPkg[pkg]?.dailyLimitMinutes
                )
            }

        return RawTelemetry(
            topApps = topApps,
            totalTodayMinutes = todayMap.values.sum(),
            peakHour = peakHour,
            lateNightMinutes = (lateNightMs / 60_000L).toInt()
        )
    }

    fun resolveAppLabel(context: Context, packageName: String): String {
        return runCatching {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString().takeIf { it.isNotBlank() } ?: packageName
        }.getOrDefault(packageName)
    }

    fun startOfDayMs(dayOffset: Int): Long {
        return Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /**
     * Calcula a hora de pico de forma pura e testável em JVM.
     */
    fun computePeakHour(minutesByHour: IntArray): Int? {
        if (minutesByHour.isEmpty()) return null
        val bestIdx = minutesByHour.indices.maxByOrNull { minutesByHour[it] } ?: return null
        return if (minutesByHour[bestIdx] > 0) bestIdx else null
    }
}
