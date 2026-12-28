package com.example.ai

import android.content.Context
import com.example.RunsApplication
import com.example.data.RunsRepository
import com.example.data.local.ScreenScheduleEntity
import com.example.guardian.RunsBrowserShieldService
import com.example.guardian.RunsDeviceAdminReceiver
import com.example.guardian.RunsVpnService
import com.example.guardian.UsageStatsHelper
import com.example.guardian.WinnersVisualShieldService
import kotlinx.coroutines.flow.first
import java.util.Locale
import java.util.UUID

sealed class CoachUndoSpec {
    data object StopFocus : CoachUndoSpec()
    data class RestoreFocus(val previousEndMs: Long, val previousDurationMin: Int, val previousLabel: String) : CoachUndoSpec()
    data class DeleteGoal(val goalId: Long) : CoachUndoSpec()
    data class UncompleteGoal(val goalId: Long) : CoachUndoSpec()
    data class DeleteHabit(val habitId: Long) : CoachUndoSpec()
    data class UndoHabitCheckin(val habitId: Long) : CoachUndoSpec()
    data class DeleteSchedule(val title: String, val mode: String) : CoachUndoSpec()
    data class RestoreAppLimit(val packageName: String, val appLabel: String, val previousMinutes: Int) : CoachUndoSpec()
}

data class ExecutedCoachAction(
    val id: String = UUID.randomUUID().toString(),
    val type: CoachActionType,
    val title: String,
    val detail: String,
    val undoable: Boolean = false,
    val isUndone: Boolean = false,
    val requiresPin: Boolean = false,
    val status: String = "DONE",
    internal val undoSpec: CoachUndoSpec? = null
)

/**
 * Executor seguro de ações reais do Coach IA dentro das permissões concedidas.
 * - Executa automaticamente ações construtivas/reversíveis com cartão visível + Desfazer.
 * - Nunca desativa proteções críticas nem relaxa limites existentes sem PIN/Ajustes.
 */
object WinnersActionEngine {

    suspend fun executeActions(
        context: Context,
        actions: List<CoachPlannedAction>
    ): List<ExecutedCoachAction> {
        if (actions.isEmpty()) return emptyList()
        val app = context.applicationContext as RunsApplication
        val repo = app.repository
        val prefs = app.preferences
        val results = mutableListOf<ExecutedCoachAction>()

        for (action in actions.take(CoachSecurityGuard.MAX_ACTIONS_PER_TURN)) {
            val outcome = runCatching {
                executeSingle(context, app, repo, action)
            }.getOrElse { err ->
                ExecutedCoachAction(
                    type = action.type,
                    title = "Não foi possível concluir",
                    detail = err.message ?: "Erro inesperado ao executar ação.",
                    status = "FAILED"
                )
            }
            if (outcome != null) {
                results += outcome
                repo.addAuditLog(
                    direction = "AI_COACH",
                    method = action.type.name,
                    summary = "${outcome.title}: ${outcome.detail}",
                    statusCode = outcome.status
                )
            }
        }

        // Mantém notificações de serviço sincronizadas se algo mudou
        if (results.any { it.status == "DONE" && it.type in setOf(CoachActionType.ADD_BLOCKED_DOMAIN, CoachActionType.TOGGLE_ADULT_SHIELD) }) {
            prefs.setVpnDesiredActive(true)
        }
        return results
    }

    private suspend fun executeSingle(
        context: Context,
        app: RunsApplication,
        repo: RunsRepository,
        action: CoachPlannedAction
    ): ExecutedCoachAction? {
        val prefs = app.preferences
        return when (action.type) {
            CoachActionType.START_FOCUS -> {
                val mins = (if (action.valueMinutes > 0) action.valueMinutes else 25).coerceIn(5, 180)
                val label = action.label.ifBlank { "Foco profundo" }
                val prevEnd = prefs.focusEndEpochMs.first()
                val prevDur = prefs.focusDurationMin.first()
                val prevLabel = prefs.focusLabel.first()
                val endMs = System.currentTimeMillis() + mins * 60_000L
                prefs.saveFocusSession(endMs, mins, label)
                repo.recordMascotEvent("FOCUS_STARTED", "OUVINDO", "Foco iniciado: $mins min ($label)")
                repo.logEvent("FOCUS_STARTED", label, "Iniciado pelo Coach IA ($mins min)", mins)
                val undo = if (prevEnd > System.currentTimeMillis()) {
                    CoachUndoSpec.RestoreFocus(prevEnd, prevDur, prevLabel)
                } else {
                    CoachUndoSpec.StopFocus
                }
                ExecutedCoachAction(
                    type = action.type,
                    title = "Foco ativo: $mins min",
                    detail = label,
                    undoable = true,
                    undoSpec = undo
                )
            }

            CoachActionType.CANCEL_FOCUS -> {
                val activeSleep = RunsRepository.findActiveSleepSchedule(repo.getActiveSchedulesSnapshot())
                if (activeSleep != null && prefs.hasPin.first()) {
                    return ExecutedCoachAction(
                        type = action.type,
                        title = "Modo Sono ativo",
                        detail = "Durante o horário de sono protegido, o foco não pode ser cancelado pelo chat sem PIN.",
                        requiresPin = true,
                        status = "REQUIRES_PIN"
                    )
                }
                val prevEnd = prefs.focusEndEpochMs.first()
                val prevDur = prefs.focusDurationMin.first()
                val prevLabel = prefs.focusLabel.first()
                if (prevEnd <= System.currentTimeMillis()) {
                    return ExecutedCoachAction(
                        type = action.type,
                        title = "Sem foco ativo",
                        detail = "Não havia nenhuma sessão de foco em curso.",
                        status = "SKIPPED"
                    )
                }
                prefs.clearFocusSession()
                repo.recordMascotEvent("FOCUS_STOPPED", "CURIOSO", "Sessão de foco encerrada.")
                ExecutedCoachAction(
                    type = action.type,
                    title = "Foco cancelado",
                    detail = prevLabel,
                    undoable = true,
                    undoSpec = CoachUndoSpec.RestoreFocus(prevEnd, prevDur, prevLabel)
                )
            }

            CoachActionType.SET_APP_LIMIT -> {
                val mins = (if (action.valueMinutes > 0) action.valueMinutes else 30).coerceIn(5, 720)
                val query = action.target.ifBlank { action.label }.trim()
                if (query.isBlank()) {
                    return ExecutedCoachAction(
                        type = action.type,
                        title = "Falta indicar a app",
                        detail = "Diz-me o nome da app para definir o limite.",
                        status = "SKIPPED"
                    )
                }
                val match = findInstalledApp(context, query)
                if (match == null) {
                    return ExecutedCoachAction(
                        type = action.type,
                        title = "App não encontrada",
                        detail = "Não encontrei \"$query\" instalada neste telemóvel.",
                        status = "SKIPPED"
                    )
                }
                if (RunsRepository.isProtectedPackage(match.packageName, context.packageName)) {
                    return ExecutedCoachAction(
                        type = action.type,
                        title = "App protegida",
                        detail = "${match.label} faz parte do sistema ou do próprio Winners e não pode ser bloqueada.",
                        status = "SKIPPED"
                    )
                }
                val existing = repo.getAppLimitsSnapshot().firstOrNull { it.packageName == match.packageName }
                // Regra de segurança: nunca relaxar um limite existente via chat sem PIN.
                if (existing != null && existing.isEnabled && mins > existing.dailyLimitMinutes) {
                    return ExecutedCoachAction(
                        type = action.type,
                        title = "Proteção por PIN",
                        detail = "${match.label} já tem limite de ${existing.dailyLimitMinutes} min. Para aumentar para $mins min, usa o PIN em Proteção.",
                        requiresPin = true,
                        status = "REQUIRES_PIN"
                    )
                }
                repo.saveAppLimit(match.packageName, match.label, mins, blockWhenExceeded = true)
                repo.logEvent("RULE_UPDATED", match.label, "Limite diário definido pelo Coach IA: $mins min")
                repo.recordMascotEvent("RULE_UPDATED", "FELIZ", "Limite diário de ${match.label}: $mins min/dia.")
                ExecutedCoachAction(
                    type = action.type,
                    title = "Limite: ${match.label}",
                    detail = "$mins min por dia",
                    undoable = existing != null,
                    undoSpec = existing?.let {
                        CoachUndoSpec.RestoreAppLimit(it.packageName, it.appLabel, it.dailyLimitMinutes)
                    }
                )
            }

            CoachActionType.ADD_SCHEDULE -> {
                val modeNormalized = if (action.mode.contains("BED", ignoreCase = true) ||
                    action.mode.contains("SONO", ignoreCase = true)
                ) "BEDTIME" else "FOCUS"
                val title = action.label.ifBlank {
                    if (modeNormalized == "BEDTIME") "Modo Sono" else "Bloco de Foco"
                }
                val sH = action.startHour.coerceIn(0, 23)
                val sM = action.startMinute.coerceIn(0, 59)
                val eH = action.endHour.coerceIn(0, 23)
                val eM = action.endMinute.coerceIn(0, 59)
                val rangeText = String.format(Locale.US, "%02d:%02d–%02d:%02d", sH, sM, eH, eM)
                if (modeNormalized == "BEDTIME") {
                    val activeSchedules = repo.getActiveSchedulesSnapshot()
                    val existingSleep = activeSchedules.firstOrNull { it.mode == "sono" && it.isEnabled }
                    val inSleepNow = RunsRepository.findActiveSleepSchedule(activeSchedules) != null
                    if (inSleepNow || (existingSleep != null && prefs.hasPin.first())) {
                        return ExecutedCoachAction(
                            type = action.type,
                            title = "Horário de sono protegido",
                            detail = "Já tens um horário de sono ativo. Para alterar ou encurtar este horário, confirma o PIN em Proteção.",
                            requiresPin = true,
                            status = "REQUIRES_PIN"
                        )
                    }
                    repo.upsertBedtimeSchedule(sH, sM, eH, eM, enabled = true)
                } else {
                    repo.saveSchedule(
                        ScreenScheduleEntity(
                            title = title,
                            startHour = sH,
                            startMinute = sM,
                            endHour = eH,
                            endMinute = eM,
                            mode = modeNormalized,
                            isEnabled = true
                        )
                    )
                }
                repo.logEvent("SCHEDULE_ADDED", title, "Horário criado pelo Coach IA: $rangeText")
                ExecutedCoachAction(
                    type = action.type,
                    title = "Horário: $title",
                    detail = rangeText,
                    undoable = true,
                    undoSpec = CoachUndoSpec.DeleteSchedule(title, if (modeNormalized == "BEDTIME") "sono" else modeNormalized)
                )
            }

            CoachActionType.ADD_BLOCKED_DOMAIN -> {
                val raw = action.target.ifBlank { action.label }.trim()
                val ok = repo.addDomain(raw, category = "coach")
                if (!ok) {
                    ExecutedCoachAction(
                        type = action.type,
                        title = "Domínio inválido",
                        detail = "Verifica o endereço \"$raw\" (ex.: exemplo.com).",
                        status = "SKIPPED"
                    )
                } else {
                    ExecutedCoachAction(
                        type = action.type,
                        title = "Domínio bloqueado",
                        detail = "$raw (regra permanente)",
                        undoable = false
                    )
                }
            }

            CoachActionType.ADD_BLOCKED_KEYWORD -> {
                val raw = action.target.ifBlank { action.label }.trim()
                val ok = repo.addKeyword(raw)
                if (!ok) {
                    ExecutedCoachAction(
                        type = action.type,
                        title = "Termo inválido",
                        detail = "Usa um termo específico com pelo menos 3 letras/números (sem palavras genéricas como com/http).",
                        status = "SKIPPED"
                    )
                } else {
                    ExecutedCoachAction(
                        type = action.type,
                        title = "Termo bloqueado",
                        detail = "$raw (regra permanente)",
                        undoable = false
                    )
                }
            }

            CoachActionType.TOGGLE_ADULT_SHIELD -> {
                if (!action.enabled) {
                    return ExecutedCoachAction(
                        type = action.type,
                        title = "Requer PIN",
                        detail = "Para desativar proteções críticas (adulto, VPN, Pinterest ou Ajustes), abre Proteção e confirma o PIN.",
                        requiresPin = true,
                        status = "REQUIRES_PIN"
                    )
                }
                prefs.setBlockAdultEnabled(true)
                prefs.setPinterestLinkBlockEnabled(true)
                prefs.setSettingsSelfProtectEnabled(true)
                repo.logEvent("SHIELD_ENABLED", "Proteção adulta", "Ativada pelo Coach IA")
                ExecutedCoachAction(
                    type = action.type,
                    title = "Proteção reforçada",
                    detail = "Filtro adulto, Pinterest e Ajustes ligados",
                    undoable = false
                )
            }

            CoachActionType.ADD_GOAL -> {
                val title = action.label.ifBlank { action.target }.trim()
                if (title.isBlank()) return null
                val freq = if (action.mode.contains("SEM", ignoreCase = true)) "semanal" else "diaria"
                val id = repo.addGoal(title, "Criada com o Coach IA", freq)
                ExecutedCoachAction(
                    type = action.type,
                    title = "Meta criada",
                    detail = "$title ($freq)",
                    undoable = true,
                    undoSpec = CoachUndoSpec.DeleteGoal(id)
                )
            }

            CoachActionType.COMPLETE_GOAL -> {
                val query = action.target.ifBlank { action.label }.trim().lowercase()
                val match = repo.getGoalsSnapshot().firstOrNull {
                    !it.isCompleted && (query.isBlank() || it.title.lowercase().contains(query))
                }
                if (match == null) {
                    ExecutedCoachAction(
                        type = action.type,
                        title = "Meta não encontrada",
                        detail = "Não encontrei meta pendente correspondente.",
                        status = "SKIPPED"
                    )
                } else {
                    repo.toggleGoalComplete(match)
                    ExecutedCoachAction(
                        type = action.type,
                        title = "Meta concluída",
                        detail = match.title,
                        undoable = true,
                        undoSpec = CoachUndoSpec.UncompleteGoal(match.id)
                    )
                }
            }

            CoachActionType.ADD_HABIT -> {
                val title = action.label.ifBlank { action.target }.trim()
                if (title.isBlank()) return null
                val id = repo.addHabit(title, category = "Foco", targetPerWeek = 7)
                ExecutedCoachAction(
                    type = action.type,
                    title = "Hábito criado",
                    detail = title,
                    undoable = true,
                    undoSpec = CoachUndoSpec.DeleteHabit(id)
                )
            }

            CoachActionType.CHECKIN_HABIT -> {
                val query = action.target.ifBlank { action.label }.trim().lowercase()
                val match = repo.getHabitsSnapshot().firstOrNull {
                    query.isBlank() || it.title.lowercase().contains(query)
                }
                if (match == null) {
                    ExecutedCoachAction(
                        type = action.type,
                        title = "Hábito não encontrado",
                        detail = "Não encontrei hábito correspondente.",
                        status = "SKIPPED"
                    )
                } else {
                    val today = RunsRepository.currentEpochDay()
                    if (match.lastCompletedEpochDay == today) {
                        ExecutedCoachAction(
                            type = action.type,
                            title = "Já concluído hoje",
                            detail = match.title,
                            status = "SKIPPED"
                        )
                    } else {
                        val updated = repo.checkInHabit(match)
                        ExecutedCoachAction(
                            type = action.type,
                            title = "Check-in feito",
                            detail = "${match.title} (${updated.currentStreak}d seguidos)",
                            undoable = true,
                            undoSpec = CoachUndoSpec.UndoHabitCheckin(match.id)
                        )
                    }
                }
            }

            CoachActionType.GET_STATS, CoachActionType.GET_STATUS -> {
                val snap = UsagePatternAnalyzer.collectSnapshot(context)
                val shieldsOn = listOf(
                    snap.vpnActive,
                    snap.browserShieldActive,
                    snap.visualShieldActive,
                    snap.deviceAdminActive
                ).count { it }
                ExecutedCoachAction(
                    type = action.type,
                    title = "Resumo atualizado",
                    detail = "Foco: ${snap.focusMinutesToday}/${snap.dailyFocusGoalMinutes}m • Ecrã: ${snap.totalScreenMinutesToday}m • Escudos: $shieldsOn/4",
                    undoable = false
                )
            }

            CoachActionType.CREATE_PLAN -> {
                val title = action.label.ifBlank { "Plano de disciplina digital" }
                val id = repo.addGoal(title, action.target.ifBlank { "Plano criado pelo Coach IA" }, "diaria")
                ExecutedCoachAction(
                    type = action.type,
                    title = "Plano guardado",
                    detail = title,
                    undoable = true,
                    undoSpec = CoachUndoSpec.DeleteGoal(id)
                )
            }
        }
    }

    suspend fun undoAction(context: Context, record: ExecutedCoachAction): Boolean {
        val spec = record.undoSpec ?: return false
        if (!record.undoable || record.isUndone) return false
        val app = context.applicationContext as RunsApplication
        val repo = app.repository
        val prefs = app.preferences

        return runCatching {
            when (spec) {
                CoachUndoSpec.StopFocus -> {
                    prefs.clearFocusSession()
                    true
                }
                is CoachUndoSpec.RestoreFocus -> {
                    prefs.saveFocusSession(spec.previousEndMs, spec.previousDurationMin, spec.previousLabel)
                    true
                }
                is CoachUndoSpec.DeleteGoal -> {
                    val goal = repo.getGoalsSnapshot().firstOrNull { it.id == spec.goalId } ?: return@runCatching false
                    repo.deleteGoal(goal)
                    true
                }
                is CoachUndoSpec.UncompleteGoal -> {
                    val goal = repo.getGoalsSnapshot().firstOrNull { it.id == spec.goalId } ?: return@runCatching false
                    if (goal.isCompleted) repo.toggleGoalComplete(goal)
                    true
                }
                is CoachUndoSpec.DeleteHabit -> {
                    val habit = repo.getHabitsSnapshot().firstOrNull { it.id == spec.habitId } ?: return@runCatching false
                    repo.deleteHabit(habit)
                    true
                }
                is CoachUndoSpec.UndoHabitCheckin -> {
                    val habit = repo.getHabitsSnapshot().firstOrNull { it.id == spec.habitId } ?: return@runCatching false
                    if (habit.lastCompletedEpochDay == RunsRepository.currentEpochDay()) {
                        repo.checkInHabit(habit)
                    }
                    true
                }
                is CoachUndoSpec.DeleteSchedule -> {
                    val sch = repo.getActiveSchedulesSnapshot().firstOrNull {
                        it.title.equals(spec.title, ignoreCase = true)
                    } ?: return@runCatching false
                    repo.deleteSchedule(sch)
                    true
                }
                is CoachUndoSpec.RestoreAppLimit -> {
                    repo.saveAppLimit(spec.packageName, spec.appLabel, spec.previousMinutes, blockWhenExceeded = true)
                    true
                }
            }
        }.getOrDefault(false)
    }

    private data class MatchedApp(val packageName: String, val label: String)

    private fun findInstalledApp(context: Context, query: String): MatchedApp? {
        val q = query.trim().lowercase()
        val installed = runCatching { UsageStatsHelper.getLaunchableApps(context) }
            .getOrDefault(emptyList())
            .filterNot { RunsRepository.isProtectedPackage(it.packageName, context.packageName) }
        val exact = installed.firstOrNull {
            it.label.equals(query, ignoreCase = true) || it.packageName.equals(query, ignoreCase = true)
        }
        val partial = installed.firstOrNull {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
        val chosen = exact ?: partial ?: return null
        return MatchedApp(chosen.packageName, chosen.label)
    }

    /**
     * Auxiliar rápido para mostrar o estado resumido das proteções no painel flutuante.
     */
    fun countActiveCoreProtections(context: Context): Int {
        var count = 0
        if (RunsVpnService.isRunning.value) count++
        if (RunsBrowserShieldService.isEnabledInSystem(context)) count++
        val vs = WinnersVisualShieldService.status.value
        if (vs.isRunning && !vs.isPaused) count++
        if (RunsDeviceAdminReceiver.isActive(context)) count++
        return count
    }
}
