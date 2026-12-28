package com.example

import com.example.guardian.AddictionDiagnosisCalculator
import com.example.guardian.AddictionDiagnosisInput
import com.example.guardian.AddictionLevel
import com.example.guardian.ProtectionPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectionAndDiagnosisUnitTest {

    @Test
    fun lowChoicesProduceLeveDiagnosisAndPreset() {
        val result = AddictionDiagnosisCalculator.evaluate(
            AddictionDiagnosisInput(
                dailyHoursChoice = 0,
                wakeOrNightChoice = 0,
                lossOfControlChoice = 0,
                mainTrigger = "Redes & vídeos curtos",
                desiredReward = "Foco"
            )
        )
        assertEquals(AddictionLevel.LEVE, result.level)
        assertEquals(ProtectionPreset.LEVE, result.recommendedPreset)
        assertTrue(result.score in 5..27)
        assertEquals(23, result.wastedDaysPerYear)
        assertTrue(result.recoverableHoursPerMonth >= 6)
    }

    @Test
    fun moderateChoicesProduceModeradoDiagnosisAndEquilibradoPreset() {
        val result = AddictionDiagnosisCalculator.evaluate(
            AddictionDiagnosisInput(
                dailyHoursChoice = 1,
                wakeOrNightChoice = 1,
                lossOfControlChoice = 1,
                mainTrigger = "Tudo um pouco",
                desiredReward = "Sono & energia"
            )
        )
        assertEquals(AddictionLevel.MODERADO, result.level)
        assertEquals(ProtectionPreset.EQUILIBRADO, result.recommendedPreset)
        assertEquals(46, result.wastedDaysPerYear)
        assertEquals(45, result.suggestedDailyFocusMin)
    }

    @Test
    fun highChoicesProduceElevadoDiagnosisAndBlindadoPreset() {
        val result = AddictionDiagnosisCalculator.evaluate(
            AddictionDiagnosisInput(
                dailyHoursChoice = 2,
                wakeOrNightChoice = 2,
                lossOfControlChoice = 2,
                mainTrigger = "Conteúdo adulto",
                desiredReward = "Paz mental"
            )
        )
        assertEquals(AddictionLevel.ELEVADO, result.level)
        assertEquals(ProtectionPreset.BLINDADO, result.recommendedPreset)
        assertEquals(76, result.wastedDaysPerYear)
        assertEquals(60, result.suggestedDailyFocusMin)
    }

    @Test
    fun maxChoicesProduceCriticoDiagnosisAndBlindadoPreset() {
        val result = AddictionDiagnosisCalculator.evaluate(
            AddictionDiagnosisInput(
                dailyHoursChoice = 3,
                wakeOrNightChoice = 3,
                lossOfControlChoice = 3,
                mainTrigger = "Jogos ou apostas",
                desiredReward = "Tempo real"
            )
        )
        assertEquals(AddictionLevel.CRITICO, result.level)
        assertEquals(ProtectionPreset.BLINDADO, result.recommendedPreset)
        assertEquals(100, result.score)
        assertEquals(106, result.wastedDaysPerYear)
        assertEquals(90, result.suggestedDailyFocusMin)
    }

    @Test
    fun outOfRangeInputsAndBlankTextAreNormalizedSafely() {
        val result = AddictionDiagnosisCalculator.evaluate(
            AddictionDiagnosisInput(
                dailyHoursChoice = -5,
                wakeOrNightChoice = 99,
                lossOfControlChoice = 2,
                mainTrigger = "   ",
                desiredReward = ""
            )
        )
        assertTrue(result.score in 5..100)
        assertEquals("Redes & vídeos curtos", result.mainTrigger)
        assertEquals("Foco", result.desiredReward)
    }

    @Test
    fun protectionPresetFromKeyAndCapabilitiesMatchExpectations() {
        assertEquals(ProtectionPreset.LEVE, ProtectionPreset.fromKey("leve"))
        assertEquals(ProtectionPreset.BLINDADO, ProtectionPreset.fromKey("BLINDADO"))
        assertEquals(ProtectionPreset.EQUILIBRADO, ProtectionPreset.fromKey("desconhecido"))
        assertEquals(ProtectionPreset.EQUILIBRADO, ProtectionPreset.fromKey(null))

        assertFalse(ProtectionPreset.LEVE.requiresVpn)
        assertTrue(ProtectionPreset.EQUILIBRADO.requiresVpn)
        assertTrue(ProtectionPreset.EQUILIBRADO.enablesAdultBlock)
        assertFalse(ProtectionPreset.EQUILIBRADO.enablesSettingsSelfProtect)
        assertTrue(ProtectionPreset.BLINDADO.enablesSettingsSelfProtect)
        assertTrue(ProtectionPreset.BLINDADO.enablesAutoStartOnBoot)
        assertTrue(ProtectionPreset.BLINDADO.enablesSleepScreenLock)
    }
}
