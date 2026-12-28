package com.example.guardian

import kotlin.math.roundToInt

/**
 * Nível de dependência digital estimado a partir do diagnóstico inicial do onboarding.
 */
enum class AddictionLevel(
    val labelPt: String,
    val shortBadgePt: String,
    val headlinePt: String,
    val advicePt: String
) {
    LEVE(
        labelPt = "Leve",
        shortBadgePt = "Controlável",
        headlinePt = "Ainda tens o leme na mão",
        advicePt = "Alguns ajustes simples agora impedem que o scroll automático vire hábito difícil."
    ),
    MODERADO(
        labelPt = "Moderado",
        shortBadgePt = "Atenção",
        headlinePt = "O ecrã já rouba parte do teu dia",
        advicePt = "Limites claros e blocos de foco devolvem horas inteiras sem precisares de força de vontade extrema."
    ),
    ELEVADO(
        labelPt = "Elevado",
        shortBadgePt = "Risco alto",
        headlinePt = "O ciclo de dopamina está forte",
        advicePt = "Vale a pena reduzir a tentação na raiz com proteção ativa e bloqueio noturno."
    ),
    CRITICO(
        labelPt = "Crítico",
        shortBadgePt = "Urgente",
        headlinePt = "Hora de travar isto hoje mesmo",
        advicePt = "Um escudo firme com proteção contínua ajuda-te a cortar o automático e recuperar o teu ritmo."
    );

    companion object {
        fun fromKey(raw: String?): AddictionLevel? =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
    }
}

/**
 * 3 modos simples de proteção que substituem várias opções técnicas separadas.
 */
enum class ProtectionPreset(
    val labelPt: String,
    val shortSubtitlePt: String,
    val badgePt: String,
    val summaryPt: String
) {
    LEVE(
        labelPt = "Leve",
        shortSubtitlePt = "Avisos e foco sem travar o telemóvel",
        badgePt = "Suave",
        summaryPt = "Lembretes gentis do Coach e filtro básico quando ligares o foco."
    ),
    EQUILIBRADO(
        labelPt = "Equilibrado",
        shortSubtitlePt = "Bloqueia conteúdo adulto e distrações",
        badgePt = "Recomendado",
        summaryPt = "Filtra sites impróprios, reduz cliques de risco e mantém o Coach ativo."
    ),
    BLINDADO(
        labelPt = "Blindado",
        shortSubtitlePt = "Proteção firme 24h contra recaídas",
        badgePt = "Máximo",
        summaryPt = "Tudo no modo Equilibrado mais bloqueio de ajustes, início automático e descanso noturno."
    );

    val requiresVpn: Boolean
        get() = this != LEVE

    val enablesAdultBlock: Boolean
        get() = this != LEVE

    val enablesPinterestLinkBlock: Boolean
        get() = this != LEVE

    val enablesSettingsSelfProtect: Boolean
        get() = this == BLINDADO

    val enablesAutoStartOnBoot: Boolean
        get() = this == BLINDADO

    val enablesBackgroundProtection: Boolean
        get() = this != LEVE

    val enablesSleepScreenLock: Boolean
        get() = this == BLINDADO

    val enablesProactiveMascot: Boolean
        get() = true

    companion object {
        fun fromKey(raw: String?): ProtectionPreset =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: EQUILIBRADO
    }
}

/**
 * Respostas do diagnóstico rápido de 5 perguntas no Onboarding.
 * Índices numéricos seguem a ordem das opções (0..3).
 */
data class AddictionDiagnosisInput(
    val dailyHoursChoice: Int,
    val wakeOrNightChoice: Int,
    val lossOfControlChoice: Int,
    val mainTrigger: String,
    val desiredReward: String
)

data class AddictionDiagnosisResult(
    val score: Int,
    val level: AddictionLevel,
    val estimatedDailyHours: Float,
    val wastedDaysPerYear: Int,
    val recoverableHoursPerMonth: Int,
    val suggestedDailyFocusMin: Int,
    val recommendedPreset: ProtectionPreset,
    val mainTrigger: String,
    val desiredReward: String
)

object AddictionDiagnosisCalculator {
    fun evaluate(input: AddictionDiagnosisInput): AddictionDiagnosisResult {
        val h = input.dailyHoursChoice.coerceIn(0, 3)
        val n = input.wakeOrNightChoice.coerceIn(0, 3)
        val c = input.lossOfControlChoice.coerceIn(0, 3)

        val estimatedHours = when (h) {
            0 -> 1.5f
            1 -> 3.0f
            2 -> 5.0f
            else -> 7.0f
        }

        // Pontuação ponderada de 0 a 100
        val hoursPoints = h * 15          // 0..45
        val nightPoints = n * 9           // 0..27
        val controlPoints = c * 9         // 0..27
        val score = (hoursPoints + nightPoints + controlPoints + 1).coerceIn(5, 100)

        val level = when {
            score < 28 -> AddictionLevel.LEVE
            score < 55 -> AddictionLevel.MODERADO
            score < 78 -> AddictionLevel.ELEVADO
            else -> AddictionLevel.CRITICO
        }

        val wastedDaysPerYear = ((estimatedHours * 365f) / 24f).roundToInt().coerceAtLeast(1)
        // Assumindo recuperar ~40% a ~55% das horas perdidas com hábitos melhores
        val recoveryRatio = when (level) {
            AddictionLevel.LEVE -> 0.40f
            AddictionLevel.MODERADO -> 0.45f
            AddictionLevel.ELEVADO -> 0.50f
            AddictionLevel.CRITICO -> 0.55f
        }
        val recoverableHoursPerMonth = (estimatedHours * 30f * recoveryRatio).roundToInt().coerceAtLeast(6)

        val suggestedFocusMin = when (level) {
            AddictionLevel.LEVE -> 30
            AddictionLevel.MODERADO -> 45
            AddictionLevel.ELEVADO -> 60
            AddictionLevel.CRITICO -> 90
        }

        val recommendedPreset = when (level) {
            AddictionLevel.LEVE -> ProtectionPreset.LEVE
            AddictionLevel.MODERADO -> ProtectionPreset.EQUILIBRADO
            AddictionLevel.ELEVADO, AddictionLevel.CRITICO -> ProtectionPreset.BLINDADO
        }

        val normalizedTrigger = input.mainTrigger.trim().take(60)
            .ifBlank { "Redes & vídeos curtos" }
        val normalizedReward = input.desiredReward.trim().take(60)
            .ifBlank { "Foco" }

        return AddictionDiagnosisResult(
            score = score,
            level = level,
            estimatedDailyHours = estimatedHours,
            wastedDaysPerYear = wastedDaysPerYear,
            recoverableHoursPerMonth = recoverableHoursPerMonth,
            suggestedDailyFocusMin = suggestedFocusMin,
            recommendedPreset = recommendedPreset,
            mainTrigger = normalizedTrigger,
            desiredReward = normalizedReward
        )
    }

    fun formatDailyHoursPt(hours: Float): String {
        return when {
            hours <= 1.6f -> "1h30"
            hours >= 6.9f -> "7h+"
            else -> "${hours.roundToInt()}h"
        }
    }
}
