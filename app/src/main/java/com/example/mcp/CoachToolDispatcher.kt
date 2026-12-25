package com.example.mcp

import com.example.data.RunsRepository
import com.example.data.local.PendingConfirmationEntity
import org.json.JSONArray
import org.json.JSONObject

/**
 * CoachContextService + Despachante auditado das 8 ferramentas MCP sugeridas:
 * - get_user_context
 * - get_progress
 * - manage_goals
 * - manage_habits
 * - manage_protection (sempre sensível: passa por confirmação explícita se habilitada)
 * - get_activity_summary
 * - get_recent_events
 * - send_coaching_message
 */
class CoachToolDispatcher(private val repository: RunsRepository) {

    suspend fun buildAuthorizedUserContext(): JSONObject {
        val goals = repository.getGoalsSnapshot()
        val habits = repository.getHabitsSnapshot()
        val since24h = System.currentTimeMillis() - 86_400_000L
        val events = repository.getEventsSince(since24h)

        val blocksToday = events.count { it.eventType == "DOMAIN_BLOCKED" || it.eventType == "APP_BLOCKED" }
        val focusMinutes = events.filter { it.eventType == "FOCUS_COMPLETED" }.sumOf { it.durationMinutes }

        return JSONObject().apply {
            put("app", "Runs")
            put("locale", "pt-BR")
            put("goals_total", goals.size)
            put("goals_completed", goals.count { it.isCompleted })
            put("goals", JSONArray().apply {
                goals.take(15).forEach { g ->
                    put(JSONObject().apply {
                        put("id", g.id)
                        put("title", g.title)
                        put("frequency", g.frequency)
                        put("completed", g.isCompleted)
                    })
                }
            })
            put("habits", JSONArray().apply {
                habits.take(15).forEach { h ->
                    put(JSONObject().apply {
                        put("id", h.id)
                        put("title", h.title)
                        put("streak", h.currentStreak)
                        put("best_streak", h.bestStreak)
                    })
                }
            })
            put("activity_24h", JSONObject().apply {
                put("blocked_attempts", blocksToday)
                put("focus_minutes", focusMinutes)
                put("events_count", events.size)
            })
        }
    }

    suspend fun dispatchToolCall(toolName: String, args: JSONObject): JSONObject {
        val permission = repository.getPermission(toolName)
        if (permission != null && !permission.isEnabled) {
            repository.addAuditLog("INBOUND", toolName, "Bloqueado por permissão revogada pelo usuário", "DENIED")
            return JSONObject().put("status", "denied").put("message", "Ferramenta desativada nas permissões MCP.")
        }

        if (permission?.requiresConfirmation == true && toolName in setOf("manage_protection", "manage_goals", "manage_habits")) {
            val actionTitle = when (toolName) {
                "manage_protection" -> "Coach solicitou alterar regra de proteção: ${args.optString("target", "configuração")}"
                "manage_goals" -> "Coach sugeriu meta: ${args.optString("title", "nova meta")}"
                "manage_habits" -> "Coach sugeriu hábito: ${args.optString("title", "novo hábito")}"
                else -> "Ação pendente: $toolName"
            }
            repository.queueConfirmation(toolName, actionTitle, args.toString())
            repository.recordMascotEvent("COACH_MESSAGE_RECEIVED", "PENSANDO", "O coach propôs uma alteração. Confira sua confirmação!")
            return JSONObject().put("status", "awaiting_user_confirmation").put("action", actionTitle)
        }

        return executeApprovedTool(toolName, args)
    }

    suspend fun applyPendingConfirmation(item: PendingConfirmationEntity) {
        val args = runCatching { JSONObject(item.payloadJson) }.getOrDefault(JSONObject())
        executeApprovedTool(item.toolName, args)
        repository.resolveConfirmation(item.id, approved = true)
        repository.addAuditLog("LOCAL", item.toolName, "Aprovado pelo usuário: ${item.actionTitle}", "OK")
    }

    private suspend fun executeApprovedTool(toolName: String, args: JSONObject): JSONObject {
        return when (toolName) {
            "get_user_context", "get_progress", "get_activity_summary" -> {
                val ctx = buildAuthorizedUserContext()
                repository.addAuditLog("OUTBOUND", toolName, "Contexto autorizado compartilhado", "OK")
                ctx
            }
            "get_recent_events" -> {
                val since = System.currentTimeMillis() - 86_400_000L * 3
                val events = repository.getEventsSince(since).take(25)
                val arr = JSONArray()
                events.forEach {
                    arr.put(JSONObject().apply {
                        put("type", it.eventType)
                        put("target", it.target)
                        put("detail", it.detail)
                        put("ts", it.timestamp)
                    })
                }
                repository.addAuditLog("OUTBOUND", toolName, "${events.size} eventos recentes retornados", "OK")
                JSONObject().put("events", arr)
            }
            "send_coaching_message" -> {
                val text = args.optString("message").trim()
                val emotion = args.optString("emotion", "FALANDO")
                if (text.isNotEmpty()) {
                    repository.addCoachMessage("coach", text, emotion)
                    repository.recordMascotEvent("COACH_MESSAGE_RECEIVED", emotion, text.take(120))
                    repository.addAuditLog("INBOUND", toolName, "Mensagem entregue ao mascote Runs", "OK")
                }
                JSONObject().put("status", "delivered")
            }
            "manage_goals" -> {
                val title = args.optString("title").trim()
                val freq = args.optString("frequency", "diaria")
                if (title.isNotEmpty()) {
                    repository.addGoal(title, args.optString("description", ""), freq)
                    repository.addAuditLog("INBOUND", toolName, "Meta criada via MCP: $title", "OK")
                }
                JSONObject().put("status", "ok")
            }
            "manage_habits" -> {
                val title = args.optString("title").trim()
                val category = args.optString("category", "disciplina")
                if (title.isNotEmpty()) {
                    repository.addHabit(title, category, args.optInt("targetPerWeek", 7))
                    repository.addAuditLog("INBOUND", toolName, "Hábito criado via MCP: $title", "OK")
                }
                JSONObject().put("status", "ok")
            }
            "manage_protection" -> {
                val action = args.optString("action")
                val target = args.optString("target")
                if (action == "block_domain" && target.isNotBlank()) {
                    repository.addDomain(target, "personalizado")
                }
                repository.addAuditLog("INBOUND", toolName, "Regra de proteção aplicada: $action $target", "OK")
                JSONObject().put("status", "applied")
            }
            else -> {
                repository.addAuditLog("INBOUND", toolName, "Ferramenta desconhecida", "ERROR")
                JSONObject().put("status", "unknown_tool")
            }
        }
    }
}
