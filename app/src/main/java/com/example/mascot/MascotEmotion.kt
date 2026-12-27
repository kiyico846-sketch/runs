package com.example.mascot

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AppleBlueDark
import com.example.ui.theme.AppleSky
import com.example.ui.theme.MascotBodyBlack
import com.example.ui.theme.MascotEyeInk
import com.example.ui.theme.MascotEyeWhite
import com.example.ui.theme.RunsAmber
import com.example.ui.theme.RunsCoral
import com.example.ui.theme.RunsEmerald
import com.example.ui.theme.RunsIndigo

enum class MascotShape {
    CIRCLE,
    CLOUD,
    HEXAGON,
    SQUIRCLE,
    TRIANGLE,
    BURST,
    DROPLET
}

enum class MascotEmotion(
    val labelPt: String,
    val shapeLabelPt: String,
    val defaultMessage: String,
    val shape: MascotShape,
    val bodyColor: Color,
    val eyeColor: Color,
    val ringColor: Color
) {
    FELIZ(
        labelPt = "Feliz",
        shapeLabelPt = "Orbe",
        defaultMessage = "Tudo sob controle por aqui. Seguimos firmes!",
        shape = MascotShape.CIRCLE,
        bodyColor = MascotBodyBlack,
        eyeColor = MascotEyeWhite,
        ringColor = Color(0xFF38BDF8)
    ),
    CURIOSO(
        labelPt = "Curioso",
        shapeLabelPt = "Orbe",
        defaultMessage = "Opa! Qual será o nosso próximo desafio de foco?",
        shape = MascotShape.CIRCLE,
        bodyColor = Color(0xFF0FB5B0),
        eyeColor = MascotEyeWhite,
        ringColor = Color(0xFF5EEAD4)
    ),
    EMPOLGADO(
        labelPt = "Empolgado",
        shapeLabelPt = "Hexágono",
        defaultMessage = "Que sequência incrível! Você está voando!",
        shape = MascotShape.HEXAGON,
        bodyColor = RunsAmber,
        eyeColor = MascotEyeInk,
        ringColor = Color(0xFFFFD60A)
    ),
    CELEBRANDO(
        labelPt = "Celebrando",
        shapeLabelPt = "Nuvem",
        defaultMessage = "Mandou muito bem! Mais uma conquista registrada.",
        shape = MascotShape.CLOUD,
        bodyColor = RunsEmerald,
        eyeColor = MascotEyeWhite,
        ringColor = Color(0xFF4ADE80)
    ),
    PENSANDO(
        labelPt = "Pensando",
        shapeLabelPt = "Squircle",
        defaultMessage = "Analisando seu progresso e prioridades do dia...",
        shape = MascotShape.SQUIRCLE,
        bodyColor = AppleBlueDark,
        eyeColor = MascotEyeWhite,
        ringColor = Color(0xFF60A5FA)
    ),
    FALANDO(
        labelPt = "Falando",
        shapeLabelPt = "Cápsula",
        defaultMessage = "Recebi uma orientação nova do seu Coach IA.",
        shape = MascotShape.SQUIRCLE,
        bodyColor = RunsIndigo,
        eyeColor = MascotEyeWhite,
        ringColor = Color(0xFFA78BFA)
    ),
    OUVINDO(
        labelPt = "Ouvindo",
        shapeLabelPt = "Círculo",
        defaultMessage = "Foco ativado. Estou guardando seu silêncio digital.",
        shape = MascotShape.CIRCLE,
        bodyColor = MascotBodyBlack,
        eyeColor = AppleSky,
        ringColor = Color(0xFF38BDF8)
    ),
    SUSPEITO(
        labelPt = "Suspeito",
        shapeLabelPt = "Triângulo",
        defaultMessage = "Hmm... detectei uma tentativa de acesso bloqueada.",
        shape = MascotShape.TRIANGLE,
        bodyColor = Color(0xFFFF4D7D),
        eyeColor = MascotEyeWhite,
        ringColor = Color(0xFFFF9EBB)
    ),
    ALERTA(
        labelPt = "Alerta",
        shapeLabelPt = "Estrela",
        defaultMessage = "Atenção: verifique o status da sua proteção.",
        shape = MascotShape.BURST,
        bodyColor = RunsCoral,
        eyeColor = MascotEyeWhite,
        ringColor = Color(0xFFFF8A80)
    ),
    TRISTE(
        labelPt = "Triste",
        shapeLabelPt = "Gota",
        defaultMessage = "Senti falta do nosso ritmo hoje. Vamos retomar devagar?",
        shape = MascotShape.DROPLET,
        bodyColor = Color(0xFF475569),
        eyeColor = MascotEyeWhite,
        ringColor = Color(0xFF64748B)
    ),
    DORMINDO(
        labelPt = "Dormindo",
        shapeLabelPt = "Nuvem",
        defaultMessage = "Hora de descansar a mente. Amanhã continuamos.",
        shape = MascotShape.CLOUD,
        bodyColor = Color(0xFF171A2E),
        eyeColor = Color(0xFFE0E7FF),
        ringColor = Color(0xFF818CF8)
    );

    companion object {
        fun fromKey(key: String?): MascotEmotion {
            return entries.firstOrNull { it.name.equals(key, ignoreCase = true) } ?: FELIZ
        }
    }
}

enum class MascotVisualStyle(val key: String, val labelPt: String, val subtitlePt: String) {
    AURA_GLASS(
        key = "AURA_GLASS",
        labelPt = "Aura Vítreo",
        subtitlePt = "Estilo AIMO Pro com brilho gradiente e halo"
    ),
    AIMO_FLAT(
        key = "AIMO_FLAT",
        labelPt = "AIMO Flat",
        subtitlePt = "Silhueta limpa com olhos inclinados e contraste automático"
    );

    companion object {
        fun fromKey(key: String?): MascotVisualStyle {
            return entries.firstOrNull { it.name.equals(key, ignoreCase = true) } ?: AURA_GLASS
        }
    }
}

enum class MascotExpression(val key: String, val labelPt: String) {
    NONE("none", "Natural"),
    BLINK("blink", "Piscar"),
    SMILE("smile", "Sorrir"),
    WINK("wink", "Piscadela"),
    WAVE("wave", "Acenar"),
    ALERT_PULSE("alert_pulse", "Alerta");

    companion object {
        fun fromKey(key: String?): MascotExpression {
            return entries.firstOrNull { it.key.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true) } ?: NONE
        }
    }
}

/**
 * Contraste automático inspirado no AIMO: corpos luminosos (L > 62%) usam olhos escuros (#10131A),
 * e corpos escuros/saturados usam branco suave (#F6F7FB).
 */
fun aimoContrastEyeColor(bodyColor: Color): Color {
    val max = maxOf(bodyColor.red, bodyColor.green, bodyColor.blue)
    val min = minOf(bodyColor.red, bodyColor.green, bodyColor.blue)
    val lightness = (max + min) / 2f
    return if (lightness > 0.62f) Color(0xFF10131A) else Color(0xFFF6F7FB)
}

/**
 * Máquina de estados local da mascote Winners.
 * Funciona 100% offline para transições instantâneas.
 */
object MascotStateMachine {
    fun emotionForEvent(event: String): MascotEmotion {
        return when (event.uppercase()) {
            "APP_BLOCKED", "DOMAIN_BLOCKED" -> MascotEmotion.SUSPEITO
            "GOAL_COMPLETED", "FOCUS_COMPLETED" -> MascotEmotion.CELEBRANDO
            "HABIT_COMPLETED" -> MascotEmotion.CELEBRANDO
            "STREAK_MILESTONE" -> MascotEmotion.EMPOLGADO
            "FOCUS_STARTED" -> MascotEmotion.OUVINDO
            "BEDTIME_STARTED" -> MascotEmotion.DORMINDO
            "COACH_MESSAGE_RECEIVED" -> MascotEmotion.FALANDO
            "AI_THINKING", "MCP_SYNCING" -> MascotEmotion.PENSANDO
            "TAMPER_DETECTED", "LIMIT_EXCEEDED" -> MascotEmotion.ALERTA
            "INTERACTION_TAP" -> MascotEmotion.CURIOSO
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
            "LIMIT_EXCEEDED",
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
            t in setOf("APP_BLOCKED", "DOMAIN_BLOCKED", "TAMPER_DETECTED", "LIMIT_EXCEEDED", "REMOTE_ALERT") -> MascotExpression.ALERT_PULSE
            e in setOf("ALERTA", "SUSPEITO") -> MascotExpression.ALERT_PULSE
            t in setOf("GOAL_COMPLETED", "FOCUS_COMPLETED", "HABIT_COMPLETED", "STREAK_MILESTONE") -> MascotExpression.SMILE
            e in setOf("CELEBRANDO", "EMPOLGADO") -> MascotExpression.SMILE
            t == "INTERACTION_TAP" -> MascotExpression.WINK
            t == "COACH_MESSAGE_RECEIVED" -> MascotExpression.WAVE
            else -> MascotExpression.BLINK
        }
    }
}
