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
        defaultMessage = "Recebi uma orientação nova do seu coach MCP.",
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

/**
 * Máquina de estados local do mascote Runs.
 * Funciona 100% offline sem chamadas de API.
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
            "MCP_SYNCING" -> MascotEmotion.PENSANDO
            "TAMPER_DETECTED", "LIMIT_EXCEEDED" -> MascotEmotion.ALERTA
            "INTERACTION_TAP" -> MascotEmotion.CURIOSO
            else -> MascotEmotion.FELIZ
        }
    }
}
