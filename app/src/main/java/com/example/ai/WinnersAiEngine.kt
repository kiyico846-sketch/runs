package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

enum class VisualVerdict {
    SAFE,
    SUGGESTIVE,
    ADULT_EXPLICIT;

    companion object {
        fun fromRaw(raw: String): VisualVerdict = when (raw.trim().uppercase()) {
            "ADULT_EXPLICIT", "EXPLICIT", "NUDITY" -> ADULT_EXPLICIT
            "SUGGESTIVE", "SENSITIVE" -> SUGGESTIVE
            else -> SAFE
        }
    }
}

data class VisualShieldAnalysis(
    val verdict: VisualVerdict,
    val confidence: Int,
    val category: String,
    val shortMessagePt: String
)

/**
 * Motor nativo de IA do Winners 2.0 via Firebase AI Logic (Gemini):
 * - Sem chave de API nem servidores externos MCP/REST.
 * - Usa gemini-4-hydrogen (ThinkingLevel.LOW) com failover automático para
 *   gemini-3.5-flash-lite (ThinkingLevel.MINIMAL) apenas em falhas transitórias.
 */
object WinnersAiEngine {
    private const val TAG = "WinnersAiEngine"
    private const val PRIMARY_MODEL = "gemini-4-hydrogen"
    private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L
    private const val VISION_PRIMARY_TIMEOUT_MS = 18_000L
    private const val VISION_FALLBACK_TIMEOUT_MS = 25_000L

    private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
    private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
    private val TRANSIENT_PHRASES = listOf(
        "unavailable",
        "overloaded",
        "high demand",
        "resource exhausted",
        "resource_exhausted",
        "quota",
        "rate limit",
        "too many requests",
        "deadline exceeded"
    )

    private val coachSystemInstruction = content {
        text(
            """
            És o Coach IA integrado no app Android "Winners" (mascote inteligente de foco e disciplina).
            Responde sempre em português (claro, empático, direto e encorajador, sem jargões técnicos).
            Usa o contexto real do utilizador fornecido no prompt (metas, hábitos, foco, bloqueios e nome do mascote) para dar conselhos práticos e curtos (normalmente 2 a 4 frases, ou uma lista curta se pedido).
            Nunca julgues ou envergonhes o utilizador em recaídas ou alertas de conteúdo adulto; foca-te em recuperar o foco com ações simples imediatas.
            """.trimIndent()
        )
    }

    private val visionSystemInstruction = content {
        text(
            """
            És o classificador de segurança visual do aplicativo Winners.
            Analisa a captura de ecrã enviada para identificar presença de nudez, pornografia, conteúdo adulto explícito ou conteúdo altamente sugestivo/sexualizado (incluindo miniaturas de vídeo, feeds sociais ou imagens eróticas).
            Classifica rigorosamente em:
            - "ADULT_EXPLICIT": nudez parcial/total de caráter sexual, pornografia, atos sexuais explícitos ou material erótico explícito.
            - "SUGGESTIVE": conteúdo fortemente sugestivo, poses provocantes/eróticas ou vestuário íntimo sexualizado com risco de gatilho.
            - "SAFE": conversas normais, texto, jogos neutros, compras comuns, vídeos educativos, desporto, arte clássica não sexual ou interfaces normais.
            Devolve apenas JSON válido conforme o esquema. Não inventes violações sem evidência visual clara.
            """.trimIndent()
        )
    }

    private val visionResponseSchema = Schema.obj(
        properties = mapOf(
            "verdict" to Schema.enumeration(listOf("SAFE", "SUGGESTIVE", "ADULT_EXPLICIT")),
            "confidence" to Schema.integer("Confiança de 0 a 100"),
            "category" to Schema.enumeration(listOf("none", "suggestive", "nudity", "explicit_adult")),
            "shortMessagePt" to Schema.string("Mensagem curta e acolhedora em português para o utilizador")
        )
    )

    private fun createCoachModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = coachSystemInstruction,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun createVisionModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = visionSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = visionResponseSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val coachPrimary by lazy { createCoachModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val coachFallback by lazy { createCoachModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private val visionPrimary by lazy { createVisionModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val visionFallback by lazy { createVisionModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryTimeoutMs: Long,
        fallbackTimeoutMs: Long,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${primaryTimeoutMs}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model transient error; falling back", e)
        }
        return withTimeout(fallbackTimeoutMs) { block(fallback) }
    }

    suspend fun streamCoachReply(
        prompt: String,
        onChunk: (String) -> Unit
    ): String {
        return runWithFallback(
            primary = coachPrimary,
            fallback = coachFallback,
            primaryTimeoutMs = PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = FALLBACK_TIMEOUT_MS
        ) { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString().trim()
        }
    }

    suspend fun analyzeScreenFrame(bitmap: Bitmap): VisualShieldAnalysis {
        val rawJson = runWithFallback(
            primary = visionPrimary,
            fallback = visionFallback,
            primaryTimeoutMs = VISION_PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = VISION_FALLBACK_TIMEOUT_MS
        ) { model ->
            val prompt = content {
                image(bitmap)
                text("Avalia se este ecrã contém nudez, conteúdo adulto explícito ou conteúdo sugestivo. Responde apenas no JSON do esquema.")
            }
            val accumulated = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                }
            }
            accumulated.toString().trim()
        }

        val obj = JSONObject(rawJson)
        val verdict = VisualVerdict.fromRaw(obj.optString("verdict", "SAFE"))
        val confidence = obj.optInt("confidence", 0).coerceIn(0, 100)
        val category = obj.optString("category", "none").ifBlank { "none" }
        val shortMessage = obj.optString("shortMessagePt", "").trim().ifBlank {
            when (verdict) {
                VisualVerdict.ADULT_EXPLICIT -> "Conteúdo adulto detetado. Respira fundo e volta ao teu foco."
                VisualVerdict.SUGGESTIVE -> "Este ecrã parece sugestivo. Queres sair antes que vire distração?"
                VisualVerdict.SAFE -> "Tudo tranquilo."
            }
        }
        return VisualShieldAnalysis(
            verdict = verdict,
            confidence = confidence,
            category = category,
            shortMessagePt = shortMessage
        )
    }
}
