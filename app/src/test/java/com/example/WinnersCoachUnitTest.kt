package com.example

import com.example.ai.CoachActionType
import com.example.ai.ProactiveCooldownTracker
import com.example.ai.UsagePatternAnalyzer
import com.example.ai.WinnersAiEngine
import com.example.mascot.MascotEmotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WinnersCoachUnitTest {

    @Test
    fun parseStructuredReply_parsesValidJsonAndFiltersUnknownActions() {
        val raw = """
            ```json
            {
              "replyPt": "Feito! Limite do TikTok definido em 30 min.",
              "mascotEmotion": "CELEBRANDO",
              "mascotExpression": "smile",
              "actions": [
                {"type": "SET_APP_LIMIT", "target": "TikTok", "valueMinutes": 30},
                {"type": "UNKNOWN_DANGEROUS_ACTION", "target": "system"},
                {"type": "ADD_SCHEDULE", "label": "Noite", "startHour": 25, "startMinute": 10, "endHour": 7, "endMinute": 0, "mode": "BEDTIME"}
              ],
              "suggestedChips": ["Foco 25m", "Foco 25m", "Meu resumo"]
            }
            ```
        """.trimIndent()

        val result = WinnersAiEngine.parseStructuredReply(raw)
        assertEquals("Feito! Limite do TikTok definido em 30 min.", result.replyPt)
        assertEquals(MascotEmotion.CELEBRANDO.name, result.mascotEmotion)
        assertEquals("smile", result.mascotExpression)
        assertEquals(2, result.actions.size)
        assertEquals(CoachActionType.SET_APP_LIMIT, result.actions[0].type)
        assertEquals("TikTok", result.actions[0].target)
        assertEquals(30, result.actions[0].valueMinutes)
        assertEquals(CoachActionType.ADD_SCHEDULE, result.actions[1].type)
        assertEquals(23, result.actions[1].startHour)
        assertEquals(listOf("Foco 25m", "Meu resumo"), result.suggestedChips)
    }

    @Test
    fun parseStructuredReply_handlesMalformedJsonGracefully() {
        val result = WinnersAiEngine.parseStructuredReply("Respira fundo e começa com 15 minutos de foco.")
        assertTrue(result.replyPt.contains("15 minutos"))
        assertTrue(result.actions.isEmpty())
    }

    @Test
    fun computePeakHour_handlesEmptyZeroedAndPeak() {
        assertNull(UsagePatternAnalyzer.computePeakHour(IntArray(0)))
        assertNull(UsagePatternAnalyzer.computePeakHour(IntArray(24)))
        val hours = IntArray(24)
        hours[9] = 20
        hours[22] = 65
        hours[14] = 40
        assertEquals(22, UsagePatternAnalyzer.computePeakHour(hours))
    }

    @Test
    fun proactiveTracker_respectsMuteSleepAndCooldown() {
        val tracker = ProactiveCooldownTracker()
        val t0 = 1_000_000L

        // Silenciada
        assertNull(
            tracker.evaluate(
                nowMs = t0,
                hourOfDay = 15,
                proactiveEnabled = true,
                muteUntilMs = t0 + 60_000L,
                inSleepMode = false,
                isFocusActive = false,
                foregroundPackage = "com.zhiliaoapp.musically",
                foregroundLabel = "TikTok",
                isTrackedProblemApp = true,
                appUsedTodayMin = 10,
                appDailyLimitMin = 30,
                continuousMinutesInApp = 2,
                focusMinutesToday = 0,
                dailyFocusGoalMin = 60
            )
        )

        // Modo Sono ativo
        assertNull(
            tracker.evaluate(
                nowMs = t0,
                hourOfDay = 23,
                proactiveEnabled = true,
                muteUntilMs = 0L,
                inSleepMode = true,
                isFocusActive = false,
                foregroundPackage = "com.zhiliaoapp.musically",
                foregroundLabel = "TikTok",
                isTrackedProblemApp = true,
                appUsedTodayMin = 10,
                appDailyLimitMin = 30,
                continuousMinutesInApp = 2,
                focusMinutesToday = 0,
                dailyFocusGoalMin = 60
            )
        )

        // Primeira entrada em app problemática -> reage com humor/SUSPEITO
        val first = tracker.evaluate(
            nowMs = t0,
            hourOfDay = 15,
            proactiveEnabled = true,
            muteUntilMs = 0L,
            inSleepMode = false,
            isFocusActive = false,
            foregroundPackage = "com.zhiliaoapp.musically",
            foregroundLabel = "TikTok",
            isTrackedProblemApp = true,
            appUsedTodayMin = 10,
            appDailyLimitMin = 30,
            continuousMinutesInApp = 2,
            focusMinutesToday = 0,
            dailyFocusGoalMin = 60
        )
        assertNotNull(first)
        assertEquals(MascotEmotion.SUSPEITO, first?.emotion)

        // Reabertura dentro do cooldown -> não faz spam
        val spam = tracker.evaluate(
            nowMs = t0 + 2 * 60_000L,
            hourOfDay = 15,
            proactiveEnabled = true,
            muteUntilMs = 0L,
            inSleepMode = false,
            isFocusActive = false,
            foregroundPackage = "com.zhiliaoapp.musically",
            foregroundLabel = "TikTok",
            isTrackedProblemApp = true,
            appUsedTodayMin = 11,
            appDailyLimitMin = 30,
            continuousMinutesInApp = 3,
            focusMinutesToday = 0,
            dailyFocusGoalMin = 60
        )
        assertNull(spam)

        // Alerta de 75% do limite após 1 minuto global
        val limit75 = tracker.evaluate(
            nowMs = t0 + 2 * 60_000L,
            hourOfDay = 15,
            proactiveEnabled = true,
            muteUntilMs = 0L,
            inSleepMode = false,
            isFocusActive = false,
            foregroundPackage = "com.zhiliaoapp.musically",
            foregroundLabel = "TikTok",
            isTrackedProblemApp = true,
            appUsedTodayMin = 24,
            appDailyLimitMin = 30,
            continuousMinutesInApp = 5,
            focusMinutesToday = 0,
            dailyFocusGoalMin = 60
        )
        assertNotNull(limit75)
        assertEquals(MascotEmotion.ALERTA, limit75?.emotion)
    }

    @Test
    fun proactiveTracker_triggersLateNightWarningAndCelebration() {
        val tracker = ProactiveCooldownTracker()
        val t0 = 5_000_000L

        val night = tracker.evaluate(
            nowMs = t0,
            hourOfDay = 2,
            proactiveEnabled = true,
            muteUntilMs = 0L,
            inSleepMode = false,
            isFocusActive = false,
            foregroundPackage = "com.instagram.android",
            foregroundLabel = "Instagram",
            isTrackedProblemApp = true,
            appUsedTodayMin = 15,
            appDailyLimitMin = null,
            continuousMinutesInApp = 4,
            focusMinutesToday = 0,
            dailyFocusGoalMin = 60
        )
        assertNotNull(night)
        assertEquals("PROACTIVE_NIGHT_SCROLL", night?.triggerKey)
        assertEquals(MascotEmotion.DORMINDO, night?.emotion)

        val celebration = tracker.evaluate(
            nowMs = t0 + 5 * 60_000L,
            hourOfDay = 16,
            proactiveEnabled = true,
            muteUntilMs = 0L,
            inSleepMode = false,
            isFocusActive = false,
            foregroundPackage = "com.example.reader",
            foregroundLabel = "Leitor",
            isTrackedProblemApp = false,
            appUsedTodayMin = 10,
            appDailyLimitMin = null,
            continuousMinutesInApp = 10,
            focusMinutesToday = 65,
            dailyFocusGoalMin = 60
        )
        assertNotNull(celebration)
        assertEquals("PROACTIVE_CELEBRATION", celebration?.triggerKey)
        assertEquals(MascotEmotion.CELEBRANDO, celebration?.emotion)
    }
}
