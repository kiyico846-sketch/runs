package com.example.ai

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import com.example.RunsApplication
import com.example.guardian.RunsBrowserShieldService
import com.example.guardian.UsageStatsHelper
import com.example.mascot.MascotEmotion
import com.example.mascot.MascotExpression
import kotlinx.coroutines.flow.first

data class ProactiveDecision(
    val triggerKey: String,
    val emotion: MascotEmotion,
    val expression: MascotExpression,
    val message: String,
    val autoHideSeconds: Int = 10
)

/**
 * Rastreador puro (testável em JVM) de cooldowns e anti-spam para o modo ATIVO da mascote proativa.
 */
class ProactiveCooldownTracker(
    private val perAppCooldownMs: Long = 10 * 60_000L,
    private val limitWarningCooldownMs: Long = 20 * 60_000L,
    private val nightScrollCooldownMs: Long = 15 * 60_000L,
    private val bingeCooldownMs: Long = 15 * 60_000L,
    private val checkInCooldownMs: Long = 3 * 60 * 60_000L
) {
    private val lastFiredByKey = mutableMapOf<String, Long>()
    private var lastGlobalNudgeMs: Long = 0L

    fun canFire(key: String, nowMs: Long, minCooldownMs: Long, minGlobalGapMs: Long = 3 * 60_000L): Boolean {
        val lastForKey = lastFiredByKey[key] ?: 0L
        if (lastForKey > 0L && (nowMs - lastForKey) < minCooldownMs) return false
        if (lastGlobalNudgeMs > 0L && (nowMs - lastGlobalNudgeMs) < minGlobalGapMs) return false
        return true
    }

    fun markFired(key: String, nowMs: Long) {
        lastFiredByKey[key] = nowMs
        lastGlobalNudgeMs = nowMs
    }

    fun evaluate(
        nowMs: Long,
        hourOfDay: Int,
        proactiveEnabled: Boolean,
        muteUntilMs: Long,
        inSleepMode: Boolean,
        isFocusActive: Boolean,
        foregroundPackage: String?,
        foregroundLabel: String?,
        isTrackedProblemApp: Boolean,
        appUsedTodayMin: Int,
        appDailyLimitMin: Int?,
        continuousMinutesInApp: Int,
        focusMinutesToday: Int,
        dailyFocusGoalMin: Int
    ): ProactiveDecision? {
        if (!proactiveEnabled) return null
        if (nowMs < muteUntilMs) return null
        if (inSleepMode) return null

        val pkgKey = foregroundPackage.orEmpty().ifBlank { "global" }
        val appName = foregroundLabel?.takeIf { it.isNotBlank() } ?: "essa app"

        // 1. Alerta de 75% do limite diário
        if (appDailyLimitMin != null && appDailyLimitMin > 0 && appUsedTodayMin >= (appDailyLimitMin * 3) / 4 && appUsedTodayMin < appDailyLimitMin) {
            val key = "limit75_$pkgKey"
            if (canFire(key, nowMs, limitWarningCooldownMs, minGlobalGapMs = 60_000L)) {
                markFired(key, nowMs)
                val left = (appDailyLimitMin - appUsedTodayMin).coerceAtLeast(1)
                return ProactiveDecision(
                    triggerKey = "PROACTIVE_LIMIT_75",
                    emotion = MascotEmotion.ALERTA,
                    expression = MascotExpression.ALERT_PULSE,
                    message = "Ei! Já usaste ${appUsedTodayMin}m de $appName hoje. Faltam só ${left}m para o limite.",
                    autoHideSeconds = 11
                )
            }
        }

        // 2. Madrugada (00h–06h) em app problemática ou scroll
        if (hourOfDay in 0..5 && isTrackedProblemApp) {
            val key = "night_$pkgKey"
            if (canFire(key, nowMs, nightScrollCooldownMs)) {
                markFired(key, nowMs)
                return ProactiveDecision(
                    triggerKey = "PROACTIVE_NIGHT_SCROLL",
                    emotion = MascotEmotion.DORMINDO,
                    expression = MascotExpression.ALERT_PULSE,
                    message = "A essa hora no $appName? 😅 O teu descanso de amanhã agradece se fecharmos agora.",
                    autoHideSeconds = 11
                )
            }
        }

        // 3. Uso contínuo elevado (20 min+ numa app de distração)
        if (isTrackedProblemApp && continuousMinutesInApp >= 20) {
            val key = "binge_$pkgKey"
            if (canFire(key, nowMs, bingeCooldownMs)) {
                markFired(key, nowMs)
                return ProactiveDecision(
                    triggerKey = "PROACTIVE_BINGE",
                    emotion = MascotEmotion.SUSPEITO,
                    expression = MascotExpression.ALERT_PULSE,
                    message = "Já vão ${continuousMinutesInApp} min seguidos no $appName... queres um foco rápido de 25 min?",
                    autoHideSeconds = 12
                )
            }
        }

        // 4. App problemática aberta (reacção bem-humorada estilo GrokBot)
        if (isTrackedProblemApp && !foregroundPackage.isNullOrBlank()) {
            val key = "open_$pkgKey"
            if (canFire(key, nowMs, perAppCooldownMs)) {
                markFired(key, nowMs)
                val line = if (isFocusActive) {
                    "Apanhei-te! 😂 Estás em foco e abriste o $appName. Vamos voltar?"
                } else {
                    "Outra vez por aqui no $appName? 😂 Não tínhamos combinado recuperar o teu tempo?"
                }
                return ProactiveDecision(
                    triggerKey = "PROACTIVE_APP_NUDGE",
                    emotion = MascotEmotion.SUSPEITO,
                    expression = MascotExpression.WINK,
                    message = line,
                    autoHideSeconds = 10
                )
            }
        }

        // 5. Celebração de meta diária de foco atingida
        if (dailyFocusGoalMin > 0 && focusMinutesToday >= dailyFocusGoalMin) {
            val key = "goal_celebration_${nowMs / (24L * 3_600_000L)}"
            if (canFire(key, nowMs, 20 * 60 * 60_000L)) {
                markFired(key, nowMs)
                return ProactiveDecision(
                    triggerKey = "PROACTIVE_CELEBRATION",
                    emotion = MascotEmotion.CELEBRANDO,
                    expression = MascotExpression.SMILE,
                    message = "Boa!! Já bateste a tua meta de ${dailyFocusGoalMin} min de foco hoje. Orgulho! 🏆",
                    autoHideSeconds = 11
                )
            }
        }

        // 6. Check-ins ativos de meio do dia e noite
        if (hourOfDay in listOf(12, 13, 18, 19, 21)) {
            val slot = if (hourOfDay <= 14) "midday" else "evening"
            val key = "checkin_${slot}_${nowMs / (24L * 3_600_000L)}"
            if (canFire(key, nowMs, checkInCooldownMs)) {
                markFired(key, nowMs)
                val msg = if (slot == "midday") {
                    "Check-in rápido! Como está a disciplina hoje? Toca aqui se quiseres um plano para a tarde."
                } else {
                    "Reta final do dia! Queres fechar com 20 min de foco ou preparar o Modo Sono?"
                }
                return ProactiveDecision(
                    triggerKey = "PROACTIVE_CHECKIN",
                    emotion = MascotEmotion.CURIOSO,
                    expression = MascotExpression.WAVE,
                    message = msg,
                    autoHideSeconds = 10
                )
            }
        }

        return null
    }
}

/**
 * Motor Android do modo ATIVO da mascote proativa.
 * Chamado periodicamente pelo `RunsCoachBackgroundService` quando o ecrã está ligado e desbloqueado.
 */
object ProactiveMascotEngine {
    private val tracker = ProactiveCooldownTracker()
    private var lastFgPackage: String? = null
    private var fgStartMs: Long = 0L

    private val COMMON_DISTRACTION_KEYWORDS = listOf(
        "tiktok", "musically", "trill", "instagram", "facebook",
        "twitter", "reddit", "pinterest", "snapchat", "youtube", "twitch"
    )

    suspend fun evaluateTick(context: Context, inSleepMode: Boolean) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        if (!pm.isInteractive) return
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km?.isKeyguardLocked == true) return

        val app = context.applicationContext as RunsApplication
        val prefs = app.preferences
        val repo = app.repository

        val proactiveEnabled = prefs.isProactiveMascotEnabledSnapshot()
        val muteUntil = prefs.getMascotMuteUntilMsSnapshot()
        val nowMs = System.currentTimeMillis()
        if (!proactiveEnabled || nowMs < muteUntil || inSleepMode) return

        val hasUsage = UsageStatsHelper.hasUsageAccess(context)
        val fgPkg = RunsBrowserShieldService.currentForegroundPackage.takeIf { it.isNotBlank() }
            ?: if (hasUsage) UsageStatsHelper.getForegroundPackageName(context) else null

        // Não interromper dentro do próprio Winners
        if (fgPkg == context.packageName) {
            lastFgPackage = fgPkg
            fgStartMs = nowMs
            return
        }

        if (fgPkg != lastFgPackage) {
            lastFgPackage = fgPkg
            fgStartMs = nowMs
        }
        val continuousMin = if (!fgPkg.isNullOrBlank() && fgStartMs > 0L) {
            ((nowMs - fgStartMs) / 60_000L).toInt()
        } else 0

        val limits = repo.getAppLimitsSnapshot()
        val matchedLimit = fgPkg?.let { pkg -> limits.firstOrNull { it.packageName == pkg && it.isEnabled } }
        val fgLabel = fgPkg?.let { UsagePatternAnalyzer.resolveAppLabel(context, it) }
        val primaryDistraction = prefs.primaryDistraction.first().lowercase()

        val isProblemApp = matchedLimit != null || (fgPkg != null && (
            COMMON_DISTRACTION_KEYWORDS.any { it in fgPkg.lowercase() } ||
                (primaryDistraction.length >= 3 && (
                    primaryDistraction in fgPkg.lowercase() ||
                        primaryDistraction in fgLabel.orEmpty().lowercase()
                    ))
            ))

        val usageToday = if (hasUsage && fgPkg != null) {
            UsageStatsHelper.getTodayUsageByPackage(context)[fgPkg] ?: (matchedLimit?.usedTodayMinutes ?: 0)
        } else 0

        val startOfToday = UsagePatternAnalyzer.startOfDayMs(0)
        val focusToday = repo.getEventsSince(startOfToday)
            .filter { it.eventType == "FOCUS_COMPLETED" }
            .sumOf { it.durationMinutes }
        val focusGoal = prefs.dailyFocusGoalMinutes.first()
        val isFocusActive = prefs.focusEndEpochMs.first() > nowMs
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)

        val decision = tracker.evaluate(
            nowMs = nowMs,
            hourOfDay = hour,
            proactiveEnabled = proactiveEnabled,
            muteUntilMs = muteUntil,
            inSleepMode = inSleepMode,
            isFocusActive = isFocusActive,
            foregroundPackage = fgPkg,
            foregroundLabel = fgLabel,
            isTrackedProblemApp = isProblemApp,
            appUsedTodayMin = usageToday,
            appDailyLimitMin = matchedLimit?.dailyLimitMinutes,
            continuousMinutesInApp = continuousMin,
            focusMinutesToday = focusToday,
            dailyFocusGoalMin = focusGoal
        ) ?: return

        val canOverlay = Settings.canDrawOverlays(context)
        repo.recordMascotEvent(
            trigger = decision.triggerKey,
            emotion = decision.emotion.name,
            message = decision.message,
            expression = decision.expression.key,
            wakeOverlay = canOverlay
        )
    }
}
