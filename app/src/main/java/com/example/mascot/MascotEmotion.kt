package com.example.mascot

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AppleBlueLight
import com.example.ui.theme.MascotEyeWhite
import com.example.ui.theme.RunsAmber
import com.example.ui.theme.RunsCoral
import com.example.ui.theme.RunsEmerald
import com.example.ui.theme.RunsIndigo

/**
 * Silhueta única e permanente da marca Winners (squircle azul inspirado na logo oficial).
 * Mantido como enum por compatibilidade com referências existentes.
 */
enum class MascotShape {
    SQUIRCLE
}

/**
 * Estados emocionais da máquina de estados do mascote único Winners.
 * Todos compartilham o mesmo corpo squircle azul plano e os olhos em cápsula brancos inclinados.
 *
 * Os 4 estados centrais (Happy / Suspicious / Sleepy / Celebrating) convivem com os
 * estados auxiliares de foco e Coach IA na mesma máquina de estados nativa a 60fps.
 */
enum class MascotEmotion(
    val labelPt: String,
    val defaultMessage: String,
    val bodyColor: Color,
    val eyeColor: Color,
    val ringColor: Color,
    val priority: Int,
    val autoReturnAfterMs: Long?
) {
    FELIZ(
        labelPt = "Feliz",
        defaultMessage = "Tudo sob controlo por aqui. Seguimos firmes!",
        bodyColor = AppleBlueLight,
        eyeColor = MascotEyeWhite,
        ringColor = Color(0xFF38BDF8),
        priority = 1,
        autoReturnAfterMs = null
    ),
    CURIOSO(
        labelPt = "Curioso",
        defaultMessage = "Opa! Qual será o nosso próximo desafio de foco?",
        bodyColor = AppleBlueLight,
        eyeColor = MascotEyeWhite,
        ringColor = Color(0xFF5EEAD4),
        priority = 3,
        autoReturnAfterMs = 2200L
    ),
    EMPOLGADO(
        labelPt = "Empolgado",
        defaultMessage = "Que sequência incrível! Estás imparável!",
        bodyColor = AppleBlueLight,
        eyeColor = MascotEyeWhite,
        ringColor = RunsAmber,
        priority = 5,
        autoReturnAfterMs = 3000L
    ),
    CELEBRANDO(
        labelPt = "Celebrando",
        defaultMessage = "Mandaste muito bem! Mais uma conquista registada.",
        bodyColor = AppleBlueLight,
        eyeColor = MascotEyeWhite,
        ringColor = RunsEmerald,
        priority = 5,
        autoReturnAfterMs = 3200L
    ),
    PENSANDO(
        labelPt = "Pensando",
        defaultMessage = "A analisar o teu progresso e prioridades do dia...",
        bodyColor = AppleBlueLight,
        eyeColor = MascotEyeWhite,
        ringColor = Color(0xFF60A5FA),
        priority = 6,
        autoReturnAfterMs = null
    ),
    FALANDO(
        labelPt = "Falando",
        defaultMessage = "Recebi uma orientação nova do teu Coach IA.",
        bodyColor = AppleBlueLight,
        eyeColor = MascotEyeWhite,
        ringColor = RunsIndigo,
        priority = 4,
        autoReturnAfterMs = 2600L
    ),
    OUVINDO(
        labelPt = "Foco",
        defaultMessage = "Foco ativo. Estou a guardar o teu silêncio digital.",
        bodyColor = AppleBlueLight,
        eyeColor = MascotEyeWhite,
        ringColor = Color(0xFF38BDF8),
        priority = 6,
        autoReturnAfterMs = null
    ),
    SUSPEITO(
        labelPt = "Suspeito",
        defaultMessage = "Hmm... detetei uma tentativa de acesso bloqueada.",
        bodyColor = AppleBlueLight,
        eyeColor = MascotEyeWhite,
        ringColor = Color(0xFFFF6B93),
        priority = 8,
        autoReturnAfterMs = 4000L
    ),
    ALERTA(
        labelPt = "Alerta",
        defaultMessage = "Atenção: verifica o estado da tua proteção.",
        bodyColor = AppleBlueLight,
        eyeColor = MascotEyeWhite,
        ringColor = RunsCoral,
        priority = 10,
        autoReturnAfterMs = 3500L
    ),
    TRISTE(
        labelPt = "Triste",
        defaultMessage = "Senti falta do nosso ritmo hoje. Vamos retomar devagar?",
        bodyColor = AppleBlueLight,
        eyeColor = MascotEyeWhite,
        ringColor = Color(0xFF94A3B8),
        priority = 4,
        autoReturnAfterMs = 3000L
    ),
    DORMINDO(
        labelPt = "A dormir",
        defaultMessage = "Hora de descansar a mente. Amanhã continuamos.",
        bodyColor = AppleBlueLight,
        eyeColor = MascotEyeWhite,
        ringColor = Color(0xFF818CF8),
        priority = 2,
        autoReturnAfterMs = null
    );

    val shape: MascotShape get() = MascotShape.SQUIRCLE

    companion object {
        fun fromKey(key: String?): MascotEmotion {
            return entries.firstOrNull { it.name.equals(key, ignoreCase = true) } ?: FELIZ
        }
    }
}

/**
 * Estilo visual interno fixo do mascote Winners (plano, limpo e consistente com a logo).
 * Mantido apenas para compatibilidade de dados sincronizados — nunca exposto para troca na UI.
 */
enum class MascotVisualStyle(val key: String) {
    AIMO_FLAT(key = "AIMO_FLAT");

    companion object {
        fun fromKey(@Suppress("UNUSED_PARAMETER") key: String?): MascotVisualStyle = AIMO_FLAT
    }
}

enum class MascotExpression(val key: String) {
    NONE("none"),
    BLINK("blink"),
    SMILE("smile"),
    WINK("wink"),
    WAVE("wave"),
    ALERT_PULSE("alert_pulse"),
    SUSPICIOUS_SQUINT("suspicious_squint"),
    SLEEP_DRIFT("sleep_drift");

    companion object {
        fun fromKey(key: String?): MascotExpression {
            return entries.firstOrNull {
                it.key.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true)
            } ?: NONE
        }
    }
}

/**
 * Triggers tipados despachados localmente pelos serviços, ViewModel e repositório do Android.
 */
enum class MascotTrigger(val key: String) {
    APP_BLOCKED("APP_BLOCKED"),
    DOMAIN_BLOCKED("DOMAIN_BLOCKED"),
    VISUAL_ADULT_BLOCKED("VISUAL_ADULT_BLOCKED"),
    VISUAL_SUGGESTIVE_WARNING("VISUAL_SUGGESTIVE_WARNING"),
    PINTEREST_LINK_BLOCKED("PINTEREST_LINK_BLOCKED"),
    TAMPER_DETECTED("TAMPER_DETECTED"),
    TAMPER_BLOCKED("TAMPER_BLOCKED"),
    LIMIT_EXCEEDED("LIMIT_EXCEEDED"),
    GOAL_COMPLETED("GOAL_COMPLETED"),
    FOCUS_COMPLETED("FOCUS_COMPLETED"),
    HABIT_COMPLETED("HABIT_COMPLETED"),
    STREAK_MILESTONE("STREAK_MILESTONE"),
    FOCUS_STARTED("FOCUS_STARTED"),
    FOCUS_STOPPED("FOCUS_STOPPED"),
    BEDTIME_STARTED("BEDTIME_STARTED"),
    COACH_MESSAGE_RECEIVED("COACH_MESSAGE_RECEIVED"),
    AI_THINKING("AI_THINKING"),
    MCP_SYNCING("MCP_SYNCING"),
    INTERACTION_TAP("INTERACTION_TAP"),
    RULE_UPDATED("RULE_UPDATED"),
    RESET_IDLE("RESET_IDLE");

    companion object {
        fun fromKey(key: String?): MascotTrigger? =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) }
    }
}

data class MascotTransition(
    val emotion: MascotEmotion,
    val expression: MascotExpression,
    val wakeOverlay: Boolean,
    val autoReturnAfterMs: Long?
)

/**
 * Máquina de estados local do mascote Winners (estilo Rive, 100% offline).
 *
 * Resolve estado alvo, expressão física imediata, prioridade de sobreposição e
 * tempo de retorno automático ao estado base [MascotEmotion.FELIZ].
 */
object MascotStateMachine {
    fun emotionForEvent(event: String): MascotEmotion {
        return when (event.uppercase()) {
            "APP_BLOCKED", "DOMAIN_BLOCKED", "VISUAL_SUGGESTIVE_WARNING" -> MascotEmotion.SUSPEITO
            "GOAL_COMPLETED", "FOCUS_COMPLETED", "HABIT_COMPLETED" -> MascotEmotion.CELEBRANDO
            "STREAK_MILESTONE" -> MascotEmotion.EMPOLGADO
            "FOCUS_STARTED" -> MascotEmotion.OUVINDO
            "FOCUS_STOPPED" -> MascotEmotion.CURIOSO
            "BEDTIME_STARTED" -> MascotEmotion.DORMINDO
            "COACH_MESSAGE_RECEIVED" -> MascotEmotion.FALANDO
            "AI_THINKING", "MCP_SYNCING" -> MascotEmotion.PENSANDO
            "TAMPER_DETECTED", "TAMPER_BLOCKED", "LIMIT_EXCEEDED",
            "VISUAL_ADULT_BLOCKED", "PINTEREST_LINK_BLOCKED" -> MascotEmotion.ALERTA
            "INTERACTION_TAP" -> MascotEmotion.CURIOSO
            "RESET_IDLE" -> MascotEmotion.FELIZ
            else -> MascotEmotion.FELIZ
        }
    }

    fun isInfractionOrUrgentEvent(trigger: String, emotion: String): Boolean {
        val t = trigger.uppercase()
        val e = emotion.uppercase()
        return t in setOf(
            "APP_BLOCKED",
            "DOMAIN_BLOCKED",
            "TAMPER_DETECTED",
            "TAMPER_BLOCKED",
            "LIMIT_EXCEEDED",
            "VISUAL_ADULT_BLOCKED",
            "VISUAL_SUGGESTIVE_WARNING",
            "PINTEREST_LINK_BLOCKED",
            "COACH_MESSAGE_RECEIVED",
            "BEDTIME_STARTED",
            "REMOTE_ALERT",
            "REMOTE_MOOD",
            "REMOTE_MESSAGE"
        ) || e in setOf("ALERTA", "SUSPEITO")
    }

    fun expressionForEvent(trigger: String, emotion: String): MascotExpression {
        val t = trigger.uppercase()
        val e = emotion.uppercase()
        return when {
            t in setOf(
                "TAMPER_DETECTED", "TAMPER_BLOCKED", "LIMIT_EXCEEDED",
                "VISUAL_ADULT_BLOCKED", "PINTEREST_LINK_BLOCKED", "REMOTE_ALERT"
            ) || e == "ALERTA" -> MascotExpression.ALERT_PULSE
            t in setOf("APP_BLOCKED", "DOMAIN_BLOCKED", "VISUAL_SUGGESTIVE_WARNING") ||
                e == "SUSPEITO" -> MascotExpression.SUSPICIOUS_SQUINT
            t == "BEDTIME_STARTED" || e == "DORMINDO" -> MascotExpression.SLEEP_DRIFT
            t in setOf("GOAL_COMPLETED", "FOCUS_COMPLETED", "HABIT_COMPLETED", "STREAK_MILESTONE") ||
                e in setOf("CELEBRANDO", "EMPOLGADO") -> MascotExpression.SMILE
            t == "INTERACTION_TAP" -> MascotExpression.WINK
            t == "COACH_MESSAGE_RECEIVED" || e == "FALANDO" -> MascotExpression.WAVE
            else -> MascotExpression.BLINK
        }
    }

    fun autoReturnAfterMs(emotion: MascotEmotion): Long? = emotion.autoReturnAfterMs

    fun resolveTransition(
        trigger: String,
        requestedEmotion: String? = null,
        requestedExpression: String? = null,
        wakeOverlayOverride: Boolean? = null
    ): MascotTransition {
        val emotion = if (!requestedEmotion.isNullOrBlank()) {
            MascotEmotion.fromKey(requestedEmotion)
        } else {
            emotionForEvent(trigger)
        }
        val expression = if (!requestedExpression.isNullOrBlank()) {
            MascotExpression.fromKey(requestedExpression)
        } else {
            expressionForEvent(trigger, emotion.name)
        }
        val wakeOverlay = wakeOverlayOverride ?: isInfractionOrUrgentEvent(trigger, emotion.name)
        return MascotTransition(
            emotion = emotion,
            expression = expression,
            wakeOverlay = wakeOverlay,
            autoReturnAfterMs = autoReturnAfterMs(emotion)
        )
    }

    /**
     * Indica se um estado transitório pode retornar suavemente para [MascotEmotion.FELIZ]
     * sem interromper estados contínuos como foco ou sono.
     */
    fun shouldAutoReturnToIdle(emotion: MascotEmotion): Boolean = emotion.autoReturnAfterMs != null
}
