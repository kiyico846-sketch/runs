package com.example.data

import com.example.data.local.*
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.util.Calendar

class RunsRepository(
    private val db: RunsDatabase,
    private val prefs: RunsPreferences
) {
    private val protectionDao = db.protectionDao()
    private val disciplineDao = db.disciplineDao()
    private val mascotCoachDao = db.mascotAndCoachDao()

    // Fluxos de Proteção
    val domains: Flow<List<BlockedDomainEntity>> = protectionDao.observeDomains()
    val keywords: Flow<List<BlockedKeywordEntity>> = protectionDao.observeKeywords()
    val appLimits: Flow<List<AppLimitEntity>> = protectionDao.observeAppLimits()
    val schedules: Flow<List<ScreenScheduleEntity>> = protectionDao.observeSchedules()
    val recentEvents: Flow<List<UsageEventEntity>> = protectionDao.observeRecentEvents()

    fun observeEventsSince(sinceEpochMs: Long): Flow<List<UsageEventEntity>> =
        protectionDao.observeEventsSince(sinceEpochMs)

    // Fluxos de Disciplina
    val goals: Flow<List<GoalEntity>> = disciplineDao.observeGoals()
    val habits: Flow<List<HabitEntity>> = disciplineDao.observeHabits()
    val achievements: Flow<List<AchievementEntity>> = disciplineDao.observeAchievements()

    // Fluxos de Mascote & Coach MCP
    val mascotProfile: Flow<MascotProfileEntity?> = mascotCoachDao.observeMascotProfile()
    val mascotEvents: Flow<List<MascotEventEntity>> = mascotCoachDao.observeMascotEvents()
    val coachConnection: Flow<CoachConnectionEntity?> = mascotCoachDao.observeCoachConnection()
    val coachPermissions: Flow<List<CoachPermissionEntity>> = mascotCoachDao.observeCoachPermissions()
    val coachMessages: Flow<List<CoachMessageEntity>> = mascotCoachDao.observeCoachMessages()
    val pendingConfirmations: Flow<List<PendingConfirmationEntity>> = mascotCoachDao.observePendingConfirmations()
    val auditLogs: Flow<List<McpAuditLogEntity>> = mascotCoachDao.observeAuditLogs()

    // Preferências
    val darkTheme: Flow<Boolean> = prefs.darkTheme
    val vpnDesiredActive: Flow<Boolean> = prefs.vpnDesiredActive
    val autoStartOnBoot: Flow<Boolean> = prefs.autoStartOnBoot
    val notificationsEnabled: Flow<Boolean> = prefs.notificationsEnabled
    val blockAdultEnabled: Flow<Boolean> = prefs.blockAdultEnabled
    val hasPin: Flow<Boolean> = prefs.hasPin
    val failedPinAttempts: Flow<Int> = prefs.failedPinAttempts
    val focusEndEpochMs: Flow<Long> = prefs.focusEndEpochMs
    val focusDurationMin: Flow<Int> = prefs.focusDurationMin
    val focusLabel: Flow<String> = prefs.focusLabel
    val mcpToken: Flow<String> = prefs.mcpToken
    val overlayEnabled: Flow<Boolean> = prefs.overlayEnabled
    val overlaySizeDp: Flow<Int> = prefs.overlaySizeDp

    suspend fun ensureSeeded() {
        RunsDatabase.seedDefaults(db)
    }

    // Regras de domínio & palavras-chave
    suspend fun getActiveRules(): Pair<List<String>, List<String>> {
        return protectionDao.getActiveDomainStrings() to protectionDao.getActiveKeywordStrings()
    }

    suspend fun addDomain(rawDomain: String, category: String = "personalizado"): Boolean {
        val clean = normalizeDomain(rawDomain)
        if (!isValidDomain(clean)) return false
        protectionDao.insertDomain(
            BlockedDomainEntity(domain = clean, category = category, source = "usuario", isEnabled = true)
        )
        logEvent("RULE_UPDATED", clean, "Domínio adicionado ($category)")
        return true
    }

    suspend fun toggleDomain(entity: BlockedDomainEntity) {
        protectionDao.updateDomain(entity.copy(isEnabled = !entity.isEnabled, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteDomain(entity: BlockedDomainEntity) {
        protectionDao.deleteDomain(entity)
        logEvent("RULE_REMOVED", entity.domain, "Domínio removido da lista")
    }

    suspend fun addKeyword(rawKeyword: String): Boolean {
        val clean = rawKeyword.trim().lowercase()
        if (clean.length < 3) return false
        protectionDao.insertKeyword(BlockedKeywordEntity(keyword = clean, isEnabled = true))
        logEvent("RULE_UPDATED", clean, "Palavra-chave adicionada")
        return true
    }

    suspend fun toggleKeyword(entity: BlockedKeywordEntity) {
        protectionDao.updateKeyword(entity.copy(isEnabled = !entity.isEnabled, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteKeyword(entity: BlockedKeywordEntity) {
        protectionDao.deleteKeyword(entity)
    }

    suspend fun recordDomainBlocked(domain: String, detail: String = "Bloqueado pela VPN DNS local") {
        protectionDao.incrementDomainHit(domain)
        logEvent("DOMAIN_BLOCKED", domain, detail)
        recordMascotEvent("APP_BLOCKED", "SUSPEITO", "Bloqueei $domain para proteger seu foco.")
    }

    // Limites de Apps
    suspend fun saveAppLimit(packageName: String, label: String, minutes: Int, blockWhenExceeded: Boolean = true) {
        protectionDao.upsertAppLimit(
            AppLimitEntity(
                packageName = packageName,
                appLabel = label,
                dailyLimitMinutes = minutes.coerceIn(5, 720),
                isEnabled = true,
                blockWhenExceeded = blockWhenExceeded,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteAppLimit(limit: AppLimitEntity) {
        protectionDao.deleteAppLimit(limit)
    }

    // Agendas
    suspend fun saveSchedule(schedule: ScreenScheduleEntity) {
        if (schedule.id == 0L) {
            protectionDao.insertSchedule(schedule)
        } else {
            protectionDao.updateSchedule(schedule.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun toggleSchedule(schedule: ScreenScheduleEntity) {
        protectionDao.updateSchedule(schedule.copy(isEnabled = !schedule.isEnabled, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteSchedule(schedule: ScreenScheduleEntity) {
        protectionDao.deleteSchedule(schedule)
    }

    suspend fun upsertBedtimeSchedule(startHour: Int, startMinute: Int, endHour: Int, endMinute: Int, enabled: Boolean) {
        val existing = protectionDao.getBedtimeSchedule()
        if (existing != null) {
            protectionDao.updateSchedule(
                existing.copy(
                    startHour = startHour.coerceIn(0, 23),
                    startMinute = startMinute.coerceIn(0, 59),
                    endHour = endHour.coerceIn(0, 23),
                    endMinute = endMinute.coerceIn(0, 59),
                    isEnabled = enabled,
                    updatedAt = System.currentTimeMillis()
                )
            )
        } else {
            protectionDao.insertSchedule(
                ScreenScheduleEntity(
                    title = "Horário de Dormir",
                    startHour = startHour.coerceIn(0, 23),
                    startMinute = startMinute.coerceIn(0, 59),
                    endHour = endHour.coerceIn(0, 23),
                    endMinute = endMinute.coerceIn(0, 59),
                    mode = "sono",
                    isEnabled = enabled
                )
            )
        }
    }

    // Eventos
    suspend fun logEvent(type: String, target: String, detail: String, durationMinutes: Int = 0) {
        protectionDao.insertEvent(
            UsageEventEntity(
                eventType = type,
                target = target,
                detail = detail,
                durationMinutes = durationMinutes,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun getEventsSince(sinceMs: Long): List<UsageEventEntity> = protectionDao.getEventsSince(sinceMs)

    // Metas & Hábitos
    suspend fun addGoal(title: String, description: String, frequency: String): Long {
        return disciplineDao.insertGoal(
            GoalEntity(title = title.trim(), description = description.trim(), frequency = frequency)
        )
    }

    suspend fun toggleGoalComplete(goal: GoalEntity): Boolean {
        val nowCompleted = !goal.isCompleted
        disciplineDao.updateGoal(
            goal.copy(
                isCompleted = nowCompleted,
                completedAt = if (nowCompleted) System.currentTimeMillis() else null,
                currentCount = if (nowCompleted) goal.targetCount else 0,
                updatedAt = System.currentTimeMillis()
            )
        )
        if (nowCompleted) {
            logEvent("GOAL_COMPLETED", goal.title, "Meta ${goal.frequency} concluída")
            unlockAchievement("FIRST_GOAL")
            recordMascotEvent("GOAL_COMPLETED", "CELEBRANDO", "Boa! Meta concluída: ${goal.title}")
        }
        return nowCompleted
    }

    suspend fun deleteGoal(goal: GoalEntity) {
        disciplineDao.deleteGoal(goal)
    }

    suspend fun addHabit(title: String, category: String, targetPerWeek: Int): Long {
        return disciplineDao.insertHabit(
            HabitEntity(title = title.trim(), category = category, targetPerWeek = targetPerWeek.coerceIn(1, 7))
        )
    }

    suspend fun checkInHabit(habit: HabitEntity): HabitEntity {
        val todayEpochDay = currentEpochDay()
        if (habit.lastCompletedEpochDay == todayEpochDay) {
            // Desfazer check-in de hoje
            val newStreak = (habit.currentStreak - 1).coerceAtLeast(0)
            val updated = habit.copy(
                currentStreak = newStreak,
                lastCompletedEpochDay = null,
                updatedAt = System.currentTimeMillis()
            )
            disciplineDao.updateHabit(updated)
            return updated
        }
        val wasYesterday = habit.lastCompletedEpochDay == todayEpochDay - 1
        val newStreak = if (wasYesterday) habit.currentStreak + 1 else 1
        val newBest = maxOf(habit.bestStreak, newStreak)
        val updated = habit.copy(
            currentStreak = newStreak,
            bestStreak = newBest,
            lastCompletedEpochDay = todayEpochDay,
            updatedAt = System.currentTimeMillis()
        )
        disciplineDao.updateHabit(updated)
        logEvent("HABIT_COMPLETED", habit.title, "Sequência atual: $newStreak dia(s)")
        if (newStreak >= 3) unlockAchievement("STREAK_3")
        if (newStreak >= 7) unlockAchievement("STREAK_7")
        val emotion = if (newStreak >= 3) "EMPOLGADO" else "CELEBRANDO"
        val msg = if (newStreak >= 3) {
            "$newStreak dias seguidos em ${habit.title}! Ritmo incrível."
        } else {
            "Hábito registrado: ${habit.title}."
        }
        recordMascotEvent("HABIT_COMPLETED", emotion, msg)
        return updated
    }

    suspend fun deleteHabit(habit: HabitEntity) {
        disciplineDao.deleteHabit(habit)
    }

    suspend fun getGoalsSnapshot(): List<GoalEntity> = disciplineDao.getGoalsSnapshot()
    suspend fun getHabitsSnapshot(): List<HabitEntity> = disciplineDao.getHabitsSnapshot()

    suspend fun unlockAchievement(code: String): Boolean {
        return disciplineDao.unlockAchievement(code) > 0
    }

    // Mascote
    suspend fun recordMascotEvent(trigger: String, emotion: String, message: String) {
        mascotCoachDao.insertMascotEvent(
            MascotEventEntity(triggerEvent = trigger, resultingEmotion = emotion, message = message)
        )
        mascotCoachDao.updateMascotState(emotion = emotion, message = message)
    }

    suspend fun setMascotEmotion(emotion: String, message: String) {
        mascotCoachDao.updateMascotState(emotion = emotion, message = message)
    }

    suspend fun updateMascotName(name: String) {
        val clean = name.trim().take(24).ifBlank { "Runs" }
        mascotCoachDao.updateMascotName(clean)
    }

    // Coach MCP
    suspend fun saveCoachConnection(connection: CoachConnectionEntity) {
        mascotCoachDao.upsertCoachConnection(connection.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun getCoachConnectionSnapshot(): CoachConnectionEntity? = mascotCoachDao.getCoachConnectionSnapshot()

    suspend fun updatePermission(permission: CoachPermissionEntity) {
        mascotCoachDao.updatePermission(permission.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun getPermission(toolName: String): CoachPermissionEntity? = mascotCoachDao.getPermission(toolName)

    suspend fun addCoachMessage(sender: String, content: String, emotionHint: String = "FALANDO") {
        mascotCoachDao.insertCoachMessage(
            CoachMessageEntity(sender = sender, content = content, emotionHint = emotionHint)
        )
    }

    suspend fun clearCoachMessages() = mascotCoachDao.clearCoachMessages()

    suspend fun queueConfirmation(toolName: String, title: String, payloadJson: String): Long {
        val id = mascotCoachDao.insertPendingConfirmation(
            PendingConfirmationEntity(toolName = toolName, actionTitle = title, payloadJson = payloadJson)
        )
        addAuditLog("INBOUND", toolName, "Aguardando confirmação manual: $title", "CONFIRM")
        return id
    }

    suspend fun resolveConfirmation(id: Long, approved: Boolean) {
        mascotCoachDao.resolveConfirmation(id, if (approved) "APROVADO" else "REJEITADO")
    }

    suspend fun addAuditLog(direction: String, method: String, summary: String, statusCode: String) {
        mascotCoachDao.insertAuditLog(
            McpAuditLogEntity(
                direction = direction,
                method = method,
                summary = summary,
                statusCode = statusCode
            )
        )
    }

    suspend fun clearAuditLogs() = mascotCoachDao.clearAuditLogs()

    companion object {
        fun normalizeDomain(input: String): String {
            return input.trim().lowercase()
                .removePrefix("https://")
                .removePrefix("http://")
                .removePrefix("www.")
                .substringBefore("/")
                .substringBefore("?")
                .trim('.')
        }

        fun isValidDomain(domain: String): Boolean {
            if (domain.length < 4 || domain.contains(" ")) return false
            val regex = Regex("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)+$")
            return regex.matches(domain)
        }

        fun currentEpochDay(): Long {
            val cal = Calendar.getInstance()
            return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                LocalDate.now().toEpochDay()
            } else {
                val msPerDay = 86_400_000L
                val offset = cal.timeZone.getOffset(cal.timeInMillis)
                (cal.timeInMillis + offset) / msPerDay
            }
        }
    }
}
