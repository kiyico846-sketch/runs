package com.example.data

import com.example.data.cloud.AccountPreferencesPayload
import com.example.data.cloud.CloudStreamState
import com.example.data.cloud.CloudSyncBundle
import com.example.data.cloud.CloudSyncGateway
import com.example.data.cloud.FocusSessionDoc
import com.example.data.cloud.GoalDoc
import com.example.data.cloud.HabitDoc
import com.example.data.cloud.RestrictionDoc
import com.example.data.cloud.RunsCloudRepository
import com.example.data.cloud.ScheduleDoc
import com.example.data.cloud.UserProfileDoc
import com.example.data.local.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Calendar

class RunsRepository(
    private val db: RunsDatabase,
    private val prefs: RunsPreferences,
    private val cloud: CloudSyncGateway? = null
) {
    private val protectionDao = db.protectionDao()
    private val disciplineDao = db.disciplineDao()
    private val mascotCoachDao = db.mascotAndCoachDao()
    private val realtimeSyncJobs = mutableListOf<Job>()
    private val activeCloud: CloudSyncGateway?
        get() = cloud?.takeIf { it.isAuthenticated() }

    /**
     * Callback opcional (ex.: RunsApplication) para acordar o mascote flutuante
     * imediatamente em infrações, alertas ou eventos do Coach.
     */
    @Volatile
    var onMascotEventListener: ((trigger: String, emotion: String, message: String, expression: String?, wakeOverlay: Boolean) -> Unit)? = null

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

    // Regras de domínio & palavras-chave (Lista estritamente imutável após adição)
    suspend fun getActiveRules(): Pair<List<String>, List<String>> {
        return protectionDao.getActiveDomainStrings() to protectionDao.getActiveKeywordStrings()
    }

    /**
     * Aceita domínios (exemplo.com) ou links completos (https://youtube.com/shorts).
     * Quando há caminho específico além de '/', registra o padrão de link nas regras de
     * palavra-chave/URL para o Escudo de Navegador sem quebrar o restante do site raiz.
     */
    suspend fun addDomain(rawDomain: String, category: String = "personalizado"): Boolean {
        val cleanHost = normalizeDomain(rawDomain)
        if (!isValidDomain(cleanHost)) return false

        val specificLink = extractSpecificUrlPattern(rawDomain, cleanHost)
        if (specificLink != null) {
            protectionDao.insertKeyword(BlockedKeywordEntity(keyword = specificLink, isEnabled = true))
            logEvent("RULE_UPDATED", specificLink, "Link específico bloqueado ($category)")
            activeCloud?.upsertRestriction(
                kind = "keyword",
                target = specificLink,
                category = "link",
                source = "usuario",
                enabled = true
            )
            return true
        }

        protectionDao.insertDomain(
            BlockedDomainEntity(domain = cleanHost, category = category, source = "usuario", isEnabled = true)
        )
        logEvent("RULE_UPDATED", cleanHost, "Domínio adicionado permanentemente ($category)")
        activeCloud?.upsertRestriction(
            kind = "domain",
            target = cleanHost,
            category = category,
            source = "usuario",
            enabled = true
        )
        return true
    }

    suspend fun toggleDomain(entity: BlockedDomainEntity) {
        val nextEnabled = !entity.isEnabled
        protectionDao.updateDomain(entity.copy(isEnabled = nextEnabled, updatedAt = System.currentTimeMillis()))
        activeCloud?.upsertRestriction(
            kind = "domain",
            target = entity.domain,
            category = entity.category,
            source = entity.source,
            enabled = nextEnabled
        )
    }

    /**
     * Lista de restrições é imutável: nenhum item pode ser apagado após adicionado.
     */
    suspend fun deleteDomain(entity: BlockedDomainEntity): Boolean {
        logEvent("RULE_DELETE_BLOCKED", entity.domain, "Remoção bloqueada: lista de restrição imutável")
        return false
    }

    suspend fun addKeyword(rawKeyword: String): Boolean {
        val clean = normalizeKeyword(rawKeyword)
        if (!isAllowedKeyword(clean)) return false
        protectionDao.insertKeyword(BlockedKeywordEntity(keyword = clean, isEnabled = true))
        logEvent("RULE_UPDATED", clean, "Palavra-chave adicionada permanentemente")
        activeCloud?.upsertRestriction(
            kind = "keyword",
            target = clean,
            category = "palavra",
            source = "usuario",
            enabled = true
        )
        return true
    }

    suspend fun toggleKeyword(entity: BlockedKeywordEntity) {
        val nextEnabled = !entity.isEnabled
        protectionDao.updateKeyword(entity.copy(isEnabled = nextEnabled, updatedAt = System.currentTimeMillis()))
        activeCloud?.upsertRestriction(
            kind = "keyword",
            target = entity.keyword,
            category = "palavra",
            source = "usuario",
            enabled = nextEnabled
        )
    }

    /**
     * Lista de restrições é imutável: nenhuma palavra-chave pode ser apagada.
     */
    suspend fun deleteKeyword(entity: BlockedKeywordEntity): Boolean {
        logEvent("RULE_DELETE_BLOCKED", entity.keyword, "Remoção bloqueada: lista de restrição imutável")
        return false
    }

    suspend fun recordRuleBlocked(
        kind: String,
        ruleKey: String,
        targetLabel: String,
        detail: String = "Bloqueado pelo Escudo Runs"
    ) {
        when (kind) {
            "domain" -> protectionDao.incrementDomainHit(ruleKey)
            "keyword" -> protectionDao.incrementKeywordHit(ruleKey)
        }
        logEvent("DOMAIN_BLOCKED", targetLabel, detail)
        recordMascotEvent("APP_BLOCKED", "SUSPEITO", "Bloqueei $targetLabel para proteger seu foco.")
    }

    suspend fun recordDomainBlocked(domain: String, detail: String = "Bloqueado pela VPN DNS local") {
        recordRuleBlocked("domain", domain, domain, detail)
    }

    // Limites de Apps (também protegidos contra exclusão)
    suspend fun saveAppLimit(packageName: String, label: String, minutes: Int, blockWhenExceeded: Boolean = true) {
        val cleanPkg = packageName.trim()
        if (isProtectedPackage(cleanPkg)) return
        val clamped = minutes.coerceIn(5, 720)
        protectionDao.upsertAppLimit(
            AppLimitEntity(
                packageName = cleanPkg,
                appLabel = label.trim().take(60),
                dailyLimitMinutes = clamped,
                isEnabled = true,
                blockWhenExceeded = blockWhenExceeded,
                updatedAt = System.currentTimeMillis()
            )
        )
        activeCloud?.upsertRestriction(
            kind = "app_limit",
            target = cleanPkg,
            category = label.trim().take(40),
            source = "usuario",
            enabled = true,
            dailyLimitMinutes = clamped
        )
    }

    suspend fun deleteAppLimit(limit: AppLimitEntity): Boolean {
        logEvent("RULE_DELETE_BLOCKED", limit.appLabel, "Limite de app não pode ser apagado da lista")
        return false
    }

    suspend fun getAppLimitsSnapshot(): List<AppLimitEntity> = protectionDao.observeAppLimits().first()

    // Agendas
    suspend fun saveSchedule(schedule: ScreenScheduleEntity) {
        if (schedule.id == 0L) {
            protectionDao.insertSchedule(schedule)
        } else {
            protectionDao.updateSchedule(schedule.copy(updatedAt = System.currentTimeMillis()))
        }
        activeCloud?.upsertSchedule(
            title = schedule.title,
            startHour = schedule.startHour,
            startMinute = schedule.startMinute,
            endHour = schedule.endHour,
            endMinute = schedule.endMinute,
            mode = schedule.mode,
            enabled = schedule.isEnabled
        )
    }

    suspend fun toggleSchedule(schedule: ScreenScheduleEntity) {
        val next = !schedule.isEnabled
        protectionDao.updateSchedule(schedule.copy(isEnabled = next, updatedAt = System.currentTimeMillis()))
        activeCloud?.upsertSchedule(
            title = schedule.title,
            startHour = schedule.startHour,
            startMinute = schedule.startMinute,
            endHour = schedule.endHour,
            endMinute = schedule.endMinute,
            mode = schedule.mode,
            enabled = next
        )
    }

    suspend fun deleteSchedule(schedule: ScreenScheduleEntity) {
        protectionDao.deleteSchedule(schedule)
        activeCloud?.deleteSchedule(schedule.title, schedule.mode)
    }

    suspend fun getActiveSchedulesSnapshot(): List<ScreenScheduleEntity> = protectionDao.getActiveSchedules()

    suspend fun upsertBedtimeSchedule(startHour: Int, startMinute: Int, endHour: Int, endMinute: Int, enabled: Boolean) {
        val existing = protectionDao.getBedtimeSchedule()
        val sH = startHour.coerceIn(0, 23)
        val sM = startMinute.coerceIn(0, 59)
        val eH = endHour.coerceIn(0, 23)
        val eM = endMinute.coerceIn(0, 59)
        if (existing != null) {
            protectionDao.updateSchedule(
                existing.copy(
                    startHour = sH,
                    startMinute = sM,
                    endHour = eH,
                    endMinute = eM,
                    isEnabled = enabled,
                    updatedAt = System.currentTimeMillis()
                )
            )
        } else {
            protectionDao.insertSchedule(
                ScreenScheduleEntity(
                    title = "Horário de Dormir",
                    startHour = sH,
                    startMinute = sM,
                    endHour = eH,
                    endMinute = eM,
                    mode = "sono",
                    isEnabled = enabled
                )
            )
        }
        activeCloud?.upsertSchedule(
            title = existing?.title ?: "Horário de Dormir",
            startHour = sH,
            startMinute = sM,
            endHour = eH,
            endMinute = eM,
            mode = "sono",
            enabled = enabled
        )
    }

    // Eventos & Sessões de Foco sincronizadas em tempo real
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

    suspend fun recordFocusCompleted(
        label: String,
        durationMinutes: Int,
        source: String = "app"
    ) {
        val nowMs = System.currentTimeMillis()
        val cleanLabel = label.trim().ifBlank { "Foco profundo" }
        val safeDur = durationMinutes.coerceIn(1, 360)
        protectionDao.insertEvent(
            UsageEventEntity(
                eventType = "FOCUS_COMPLETED",
                target = cleanLabel,
                detail = "Sessão concluída ($safeDur min)",
                durationMinutes = safeDur,
                timestamp = nowMs
            )
        )
        unlockAchievement("FIRST_FOCUS")
        recordMascotEvent("FOCUS_COMPLETED", "CELEBRANDO", "Parabéns! Você completou $safeDur min de foco!")
        activeCloud?.recordFocusSession(
            label = cleanLabel,
            durationMinutes = safeDur,
            completedAtEpochMs = nowMs,
            dayEpoch = currentEpochDay(),
            source = source
        )
    }

    suspend fun getEventsSince(sinceMs: Long): List<UsageEventEntity> = protectionDao.getEventsSince(sinceMs)

    // Metas & Hábitos
    suspend fun addGoal(title: String, description: String, frequency: String): Long {
        val cleanTitle = title.trim()
        val cleanDesc = description.trim()
        val id = disciplineDao.insertGoal(
            GoalEntity(title = cleanTitle, description = cleanDesc, frequency = frequency)
        )
        activeCloud?.upsertGoal(cleanTitle, cleanDesc, frequency, completed = false)
        return id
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
        activeCloud?.upsertGoal(goal.title, goal.description, goal.frequency, completed = nowCompleted)
        if (nowCompleted) {
            logEvent("GOAL_COMPLETED", goal.title, "Meta ${goal.frequency} concluída")
            unlockAchievement("FIRST_GOAL")
            recordMascotEvent("GOAL_COMPLETED", "CELEBRANDO", "Boa! Meta concluída: ${goal.title}")
        }
        return nowCompleted
    }

    suspend fun deleteGoal(goal: GoalEntity) {
        disciplineDao.deleteGoal(goal)
        activeCloud?.deleteGoal(goal.title, goal.frequency)
    }

    suspend fun addHabit(title: String, category: String, targetPerWeek: Int): Long {
        val cleanTitle = title.trim()
        val id = disciplineDao.insertHabit(
            HabitEntity(title = cleanTitle, category = category, targetPerWeek = targetPerWeek.coerceIn(1, 7))
        )
        activeCloud?.upsertHabit(cleanTitle, "diario", 0, 0, -1L)
        return id
    }

    suspend fun checkInHabit(habit: HabitEntity): HabitEntity {
        val todayEpochDay = currentEpochDay()
        if (habit.lastCompletedEpochDay == todayEpochDay) {
            val newStreak = (habit.currentStreak - 1).coerceAtLeast(0)
            val updated = habit.copy(
                currentStreak = newStreak,
                lastCompletedEpochDay = null,
                updatedAt = System.currentTimeMillis()
            )
            disciplineDao.updateHabit(updated)
            activeCloud?.upsertHabit(habit.title, "diario", newStreak, habit.bestStreak, -1L)
            activeCloud?.deleteHabitCheckin(habit.title, todayEpochDay)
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
        activeCloud?.upsertHabit(habit.title, "diario", newStreak, newBest, todayEpochDay)
        activeCloud?.recordHabitCheckin(habit.title, todayEpochDay, newStreak)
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
        activeCloud?.deleteHabit(habit.title)
    }

    suspend fun getGoalsSnapshot(): List<GoalEntity> = disciplineDao.getGoalsSnapshot()
    suspend fun getHabitsSnapshot(): List<HabitEntity> = disciplineDao.getHabitsSnapshot()

    suspend fun unlockAchievement(code: String): Boolean {
        return disciplineDao.unlockAchievement(code) > 0
    }

    // Mascote (despacho local unificado através da máquina de estados)
    suspend fun recordMascotEvent(
        trigger: String,
        emotion: String,
        message: String,
        expression: String? = null,
        wakeOverlay: Boolean? = null
    ) {
        val transition = com.example.mascot.MascotStateMachine.resolveTransition(
            trigger = trigger,
            requestedEmotion = emotion,
            requestedExpression = expression,
            wakeOverlayOverride = wakeOverlay
        )
        mascotCoachDao.insertMascotEvent(
            MascotEventEntity(
                triggerEvent = trigger,
                resultingEmotion = transition.emotion.name,
                message = message
            )
        )
        mascotCoachDao.updateMascotState(emotion = transition.emotion.name, message = message)
        onMascotEventListener?.invoke(
            trigger,
            transition.emotion.name,
            message,
            transition.expression.key,
            transition.wakeOverlay
        )
    }

    suspend fun setMascotEmotion(emotion: String, message: String, expression: String? = null) {
        val resolved = com.example.mascot.MascotEmotion.fromKey(emotion)
        mascotCoachDao.updateMascotState(emotion = resolved.name, message = message)
        onMascotEventListener?.invoke("MOOD_CHANGED", resolved.name, message, expression, false)
    }

    suspend fun updateMascotName(name: String) {
        val clean = name.trim().take(24).ifBlank { "Winners" }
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
        activeCloud?.addMcpMessage(sender = sender, content = content, sourceAgent = "Runs")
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

    // Sincronização inicial + escuta em tempo real Room <-> Firestore
    suspend fun syncWithCloudOnLogin(
        uid: String,
        fallbackDisplayName: String?,
        fallbackEmail: String? = null
    ) {
        val remote = cloud ?: return
        ensureSeeded()
        if (!fallbackEmail.isNullOrBlank()) {
            prefs.setAccountEmail(fallbackEmail)
        }
        val (bridgeId, _) = prefs.ensureMcpBridgeCredentials(RunsCloudRepository.defaultBridgeId(uid))
        val agentLink = "runs://mcp/$bridgeId"

        val bundle: CloudSyncBundle? = remote.getAllUserCloudState().getOrNull()
        if (bundle != null) {
            val remoteProfile = bundle.profile
            if (remoteProfile != null) {
                mergeProfileFromCloud(remoteProfile)
                val (localTermsVersion, _) = prefs.getTermsAcceptedSnapshot()
                val shouldPushTermsOrEmail =
                    (remoteProfile.accountEmail.isBlank() && !fallbackEmail.isNullOrBlank()) ||
                        (remoteProfile.termsAcceptedVersion != localTermsVersion &&
                            localTermsVersion == RunsPreferences.CURRENT_TERMS_VERSION)
                if (shouldPushTermsOrEmail) {
                    syncProfileToCloud(
                        displayName = prefs.userName.first().ifBlank { remoteProfile.displayName },
                        mascotName = prefs.mascotName.first().ifBlank { remoteProfile.mascotName },
                        dailyFocusGoalMinutes = prefs.dailyFocusGoalMinutes.first(),
                        markTermsAcceptedNow = localTermsVersion == RunsPreferences.CURRENT_TERMS_VERSION &&
                            remoteProfile.termsAcceptedVersion != localTermsVersion
                    )
                }
            } else {
                val localName = prefs.userName.first().ifBlank { fallbackDisplayName.orEmpty() }
                if (localName.isNotBlank()) prefs.setUserName(localName)
                val localMascot = prefs.mascotName.first()
                val localGoal = prefs.dailyFocusGoalMinutes.first()
                val bedtime = protectionDao.getBedtimeSchedule()
                val (localTermsVersion, _) = prefs.getTermsAcceptedSnapshot()
                remote.upsertUserProfile(
                    displayName = localName,
                    mascotName = localMascot,
                    dailyFocusGoalMinutes = localGoal,
                    mcpBridgeId = bridgeId,
                    mcpAgentLink = agentLink,
                    sleepStartHour = bedtime?.startHour ?: 23,
                    sleepEndHour = bedtime?.endHour ?: 7,
                    sleepModeEnabled = bedtime?.isEnabled ?: false,
                    strictProtectionLocked = true,
                    extras = buildAccountPreferencesPayload(
                        markTermsAcceptedNow = localTermsVersion.isNotBlank()
                    )
                )
            }

            mergeRestrictionsFromCloud(bundle.restrictions)
            mergeGoalsFromCloud(bundle.goals)
            mergeHabitsFromCloud(bundle.habits)
            mergeSchedulesFromCloud(bundle.schedules)
            mergeFocusSessionsFromCloud(bundle.focusSessions)

            // Sobe itens locais ainda ausentes na nuvem
            val localDomains = protectionDao.observeDomains().first()
            localDomains.filter { it.source == "usuario" }.forEach { d ->
                remote.upsertRestriction("domain", d.domain, d.category, d.source, d.isEnabled)
            }
            protectionDao.observeKeywords().first().forEach { k ->
                remote.upsertRestriction("keyword", k.keyword, "palavra", "usuario", k.isEnabled)
            }
            disciplineDao.getGoalsSnapshot().forEach { g ->
                remote.upsertGoal(g.title, g.description, g.frequency, g.isCompleted)
            }
            disciplineDao.getHabitsSnapshot().forEach { h ->
                remote.upsertHabit(h.title, "diario", h.currentStreak, h.bestStreak, h.lastCompletedEpochDay)
            }
            protectionDao.observeSchedules().first().forEach { s ->
                remote.upsertSchedule(s.title, s.startHour, s.startMinute, s.endHour, s.endMinute, s.mode, s.isEnabled)
            }
            val fourteenDaysAgo = System.currentTimeMillis() - 14L * 86_400_000L
            protectionDao.getEventsSince(fourteenDaysAgo)
                .filter { it.eventType == "FOCUS_COMPLETED" && it.durationMinutes > 0 }
                .forEach { ev ->
                    val evDay = (ev.timestamp / 86_400_000L).coerceAtLeast(0L)
                    remote.recordFocusSession(
                        label = ev.target,
                        durationMinutes = ev.durationMinutes,
                        completedAtEpochMs = ev.timestamp,
                        dayEpoch = evDay,
                        source = "app"
                    )
                }
        }
    }

    fun startRealtimeCloudSync(scope: CoroutineScope) {
        val remote = cloud ?: return
        stopRealtimeCloudSync()

        realtimeSyncJobs += scope.launch(Dispatchers.IO) {
            remote.observeProfile().collect { stream ->
                if (stream is CloudStreamState.Success && stream.data != null) {
                    mergeProfileFromCloud(stream.data)
                }
            }
        }
        realtimeSyncJobs += scope.launch(Dispatchers.IO) {
            remote.observeGoals().collect { stream ->
                if (stream is CloudStreamState.Success) {
                    mergeGoalsFromCloud(stream.data)
                }
            }
        }
        realtimeSyncJobs += scope.launch(Dispatchers.IO) {
            remote.observeHabits().collect { stream ->
                if (stream is CloudStreamState.Success) {
                    mergeHabitsFromCloud(stream.data)
                }
            }
        }
        realtimeSyncJobs += scope.launch(Dispatchers.IO) {
            remote.observeRestrictions().collect { stream ->
                if (stream is CloudStreamState.Success) {
                    mergeRestrictionsFromCloud(stream.data)
                }
            }
        }
        realtimeSyncJobs += scope.launch(Dispatchers.IO) {
            remote.observeSchedules().collect { stream ->
                if (stream is CloudStreamState.Success) {
                    mergeSchedulesFromCloud(stream.data)
                }
            }
        }
        realtimeSyncJobs += scope.launch(Dispatchers.IO) {
            remote.observeFocusSessions().collect { stream ->
                if (stream is CloudStreamState.Success) {
                    mergeFocusSessionsFromCloud(stream.data)
                }
            }
        }
    }

    fun stopRealtimeCloudSync() {
        realtimeSyncJobs.forEach { it.cancel() }
        realtimeSyncJobs.clear()
    }

    private suspend fun mergeProfileFromCloud(remoteProfile: UserProfileDoc) {
        if (remoteProfile.accountEmail.isNotBlank()) {
            prefs.setAccountEmail(remoteProfile.accountEmail)
        }
        if (remoteProfile.displayName.isNotBlank()) prefs.setUserName(remoteProfile.displayName)
        if (remoteProfile.mascotName.isNotBlank()) {
            prefs.setMascotName(remoteProfile.mascotName)
            updateMascotName(remoteProfile.mascotName)
        }
        prefs.setDailyFocusGoalMinutes(remoteProfile.dailyFocusGoalMinutes)
        if (remoteProfile.mcpBridgeId.isNotBlank()) {
            prefs.ensureMcpBridgeCredentials(remoteProfile.mcpBridgeId)
        }

        // Preferências de conta e aparência (diagnóstico de vícios NUNCA é sincronizado)
        if (remoteProfile.themeMode.isNotBlank()) {
            prefs.setThemeMode(ThemeMode.fromKey(remoteProfile.themeMode))
        }
        if (remoteProfile.protectionPreset.isNotBlank()) {
            prefs.setProtectionPreset(remoteProfile.protectionPreset)
        }
        if (remoteProfile.mascotVisualStyle.isNotBlank()) {
            prefs.setMascotVisualStyle(remoteProfile.mascotVisualStyle)
        }
        if (remoteProfile.selectedFocusTags.isNotEmpty()) {
            prefs.setSelectedFocusTags(remoteProfile.selectedFocusTags.toSet())
        }
        val existingMascot = mascotCoachDao.observeMascotProfile().first()
        val desiredMascotName = remoteProfile.mascotName.ifBlank { existingMascot?.name ?: "Winners" }
        val desiredEmotion = remoteProfile.mascotEmotion.ifBlank { existingMascot?.emotion ?: "FELIZ" }
        mascotCoachDao.upsertMascotProfile(
            MascotProfileEntity(
                id = 1,
                name = desiredMascotName,
                emotion = desiredEmotion,
                statusBubble = existingMascot?.statusBubble ?: "Estou contigo. Pronto para proteger o teu foco hoje.",
                showArmsAndLegs = false
            )
        )
        prefs.setVisualScanIntervalSeconds(remoteProfile.visualScanIntervalSeconds.coerceIn(7, 20))
        prefs.setPinterestLinkBlockEnabled(remoteProfile.pinterestLinkBlockEnabled)
        prefs.setSettingsSelfProtectEnabled(remoteProfile.settingsSelfProtectEnabled)
        prefs.setProactiveMascotEnabled(remoteProfile.proactiveMascotEnabled)
        prefs.setOverlayAutoHide(
            enabled = remoteProfile.overlayAutoHideEnabled,
            seconds = remoteProfile.overlayAutoHideSeconds.coerceIn(4, 30)
        )
        prefs.setNotificationsEnabled(remoteProfile.notificationsEnabled)
        prefs.setAutoStartOnBoot(remoteProfile.autoStartOnBoot)
        prefs.setRestoreOverlayOnBoot(remoteProfile.restoreOverlayOnBoot)
        prefs.setBootNotifyEnabled(remoteProfile.bootNotifyEnabled)

        if (remoteProfile.termsAcceptedVersion.isNotBlank()) {
            val (localVer, localAtMs) = prefs.getTermsAcceptedSnapshot()
            val remoteAtMs = remoteProfile.termsAcceptedAt?.toDate()?.time ?: 0L
            val shouldApplyRemote = localVer.isBlank() ||
                (remoteProfile.termsAcceptedVersion == RunsPreferences.CURRENT_TERMS_VERSION &&
                    localVer != RunsPreferences.CURRENT_TERMS_VERSION) ||
                (remoteProfile.termsAcceptedVersion == localVer && remoteAtMs > localAtMs)
            if (shouldApplyRemote) {
                prefs.setTermsAccepted(
                    version = remoteProfile.termsAcceptedVersion,
                    acceptedAtMs = if (remoteAtMs > 0L) remoteAtMs else System.currentTimeMillis()
                )
            }
        }
    }

    private suspend fun mergeRestrictionsFromCloud(remoteRestrictions: List<RestrictionDoc>) {
        val localDomains = protectionDao.observeDomains().first().associateBy { it.domain.lowercase() }
        remoteRestrictions.filter { it.kind == "domain" }.forEach { res ->
            val key = res.target.lowercase()
            val existing = localDomains[key]
            if (existing == null) {
                protectionDao.insertDomain(
                    BlockedDomainEntity(
                        domain = key,
                        category = res.category,
                        source = res.source,
                        isEnabled = res.enabled
                    )
                )
            } else if (existing.isEnabled != res.enabled) {
                protectionDao.updateDomain(existing.copy(isEnabled = res.enabled, updatedAt = System.currentTimeMillis()))
            }
        }
        val localKeywords = protectionDao.observeKeywords().first().associateBy { it.keyword.lowercase() }
        remoteRestrictions.filter { it.kind == "keyword" }.forEach { res ->
            val key = res.target.lowercase()
            val existing = localKeywords[key]
            if (existing == null) {
                protectionDao.insertKeyword(
                    BlockedKeywordEntity(keyword = key, isEnabled = res.enabled)
                )
            } else if (existing.isEnabled != res.enabled) {
                protectionDao.updateKeyword(existing.copy(isEnabled = res.enabled, updatedAt = System.currentTimeMillis()))
            }
        }
        val localLimits = protectionDao.observeAppLimits().first().associateBy { it.packageName }
        remoteRestrictions.filter { it.kind == "app_limit" }.forEach { res ->
            if (!localLimits.containsKey(res.target) && res.dailyLimitMinutes > 0) {
                protectionDao.upsertAppLimit(
                    AppLimitEntity(
                        packageName = res.target,
                        appLabel = res.category,
                        dailyLimitMinutes = res.dailyLimitMinutes,
                        isEnabled = res.enabled
                    )
                )
            }
        }
    }

    private suspend fun mergeGoalsFromCloud(remoteGoals: List<GoalDoc>) {
        val localGoals = disciplineDao.getGoalsSnapshot().associateBy { "${it.frequency}_${it.title.lowercase()}" }
        remoteGoals.forEach { g ->
            val key = "${g.frequency}_${g.title.lowercase()}"
            val existing = localGoals[key]
            if (existing == null) {
                disciplineDao.insertGoal(
                    GoalEntity(
                        title = g.title,
                        description = g.description,
                        frequency = g.frequency,
                        isCompleted = g.completed,
                        completedAt = if (g.completed) System.currentTimeMillis() else null
                    )
                )
            } else if (existing.isCompleted != g.completed || existing.description != g.description) {
                disciplineDao.updateGoal(
                    existing.copy(
                        description = g.description,
                        isCompleted = g.completed,
                        completedAt = if (g.completed) (existing.completedAt ?: System.currentTimeMillis()) else null,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    private suspend fun mergeHabitsFromCloud(remoteHabits: List<HabitDoc>) {
        val localHabits = disciplineDao.getHabitsSnapshot().associateBy { it.title.lowercase() }
        remoteHabits.forEach { h ->
            val remoteEpoch = if (h.lastCompletedEpochDay >= 0L) h.lastCompletedEpochDay else null
            val existing = localHabits[h.title.lowercase()]
            if (existing == null) {
                disciplineDao.insertHabit(
                    HabitEntity(
                        title = h.title,
                        currentStreak = h.currentStreak,
                        bestStreak = h.bestStreak,
                        lastCompletedEpochDay = remoteEpoch
                    )
                )
            } else {
                val mergedBest = maxOf(existing.bestStreak, h.bestStreak)
                val mergedEpoch = maxOf(existing.lastCompletedEpochDay ?: -1L, h.lastCompletedEpochDay)
                    .takeIf { it >= 0L }
                val mergedStreak = if ((h.lastCompletedEpochDay) > (existing.lastCompletedEpochDay ?: -1L)) {
                    h.currentStreak
                } else {
                    maxOf(existing.currentStreak, h.currentStreak)
                }
                if (mergedBest != existing.bestStreak ||
                    mergedEpoch != existing.lastCompletedEpochDay ||
                    mergedStreak != existing.currentStreak
                ) {
                    disciplineDao.updateHabit(
                        existing.copy(
                            currentStreak = mergedStreak,
                            bestStreak = mergedBest,
                            lastCompletedEpochDay = mergedEpoch,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
        }
    }

    private suspend fun mergeSchedulesFromCloud(remoteSchedules: List<ScheduleDoc>) {
        remoteSchedules.forEach { s ->
            val existing = protectionDao.findScheduleByModeAndTitle(s.mode, s.title)
            if (existing == null) {
                protectionDao.insertSchedule(
                    ScreenScheduleEntity(
                        title = s.title,
                        startHour = s.startHour,
                        startMinute = s.startMinute,
                        endHour = s.endHour,
                        endMinute = s.endMinute,
                        mode = s.mode,
                        isEnabled = s.enabled
                    )
                )
            } else if (existing.startHour != s.startHour ||
                existing.startMinute != s.startMinute ||
                existing.endHour != s.endHour ||
                existing.endMinute != s.endMinute ||
                existing.isEnabled != s.enabled
            ) {
                protectionDao.updateSchedule(
                    existing.copy(
                        startHour = s.startHour,
                        startMinute = s.startMinute,
                        endHour = s.endHour,
                        endMinute = s.endMinute,
                        isEnabled = s.enabled,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    private suspend fun mergeFocusSessionsFromCloud(remoteSessions: List<FocusSessionDoc>) {
        remoteSessions.forEach { session ->
            val ts = session.completedAtEpochMs
            if (ts > 0L && session.durationMinutes > 0) {
                val similarCount = protectionDao.countSimilarEvent("FOCUS_COMPLETED", ts, session.durationMinutes)
                if (similarCount == 0) {
                    protectionDao.insertEvent(
                        UsageEventEntity(
                            eventType = "FOCUS_COMPLETED",
                            target = session.label.ifBlank { "Foco profundo" },
                            detail = "Sessão sincronizada (${session.durationMinutes} min)",
                            durationMinutes = session.durationMinutes,
                            timestamp = ts
                        )
                    )
                }
            }
        }
    }

    private suspend fun buildAccountPreferencesPayload(
        markTermsAcceptedNow: Boolean = false
    ): AccountPreferencesPayload {
        val mascot = mascotCoachDao.observeMascotProfile().first()
        val (termsVer, _) = prefs.getTermsAcceptedSnapshot()
        return AccountPreferencesPayload(
            accountEmail = prefs.accountEmail.first(),
            themeMode = prefs.themeMode.first().name,
            protectionPreset = prefs.protectionPreset.first(),
            mascotEmotion = mascot?.emotion ?: "FELIZ",
            mascotVisualStyle = com.example.mascot.MascotVisualStyle.AIMO_FLAT.key,
            showArmsAndLegs = false,
            selectedFocusTags = prefs.selectedFocusTags.first().toList(),
            visualScanIntervalSeconds = prefs.visualScanIntervalSeconds.first().coerceIn(7, 20),
            pinterestLinkBlockEnabled = prefs.pinterestLinkBlockEnabled.first(),
            settingsSelfProtectEnabled = prefs.settingsSelfProtectEnabled.first(),
            proactiveMascotEnabled = prefs.proactiveMascotEnabled.first(),
            overlayAutoHideEnabled = prefs.overlayAutoHideEnabled.first(),
            overlayAutoHideSeconds = prefs.overlayAutoHideSeconds.first().coerceIn(4, 30),
            notificationsEnabled = prefs.notificationsEnabled.first(),
            autoStartOnBoot = prefs.autoStartOnBoot.first(),
            restoreOverlayOnBoot = prefs.restoreOverlayOnBoot.first(),
            bootNotifyEnabled = prefs.bootNotifyEnabled.first(),
            termsAcceptedVersion = termsVer,
            markTermsAcceptedNow = markTermsAcceptedNow
        )
    }

    suspend fun syncProfileToCloud(
        displayName: String,
        mascotName: String,
        dailyFocusGoalMinutes: Int,
        markTermsAcceptedNow: Boolean = false
    ) {
        val remote = activeCloud ?: return
        val (bridgeId, _) = prefs.ensureMcpBridgeCredentials()
        val bedtime = protectionDao.getBedtimeSchedule()
        remote.upsertUserProfile(
            displayName = displayName,
            mascotName = mascotName,
            dailyFocusGoalMinutes = dailyFocusGoalMinutes,
            mcpBridgeId = bridgeId,
            mcpAgentLink = "runs://mcp/$bridgeId",
            sleepStartHour = bedtime?.startHour ?: 23,
            sleepEndHour = bedtime?.endHour ?: 7,
            sleepModeEnabled = bedtime?.isEnabled ?: false,
            strictProtectionLocked = true,
            extras = buildAccountPreferencesPayload(markTermsAcceptedNow = markTermsAcceptedNow)
        )
    }

    companion object {
        private val BROAD_KEYWORD_STOPWORDS = setOf(
            "com", "net", "org", "edu", "gov", "http", "https", "www",
            "html", "htm", "android", "winners", "system", "google",
            "app", "site", "web", "url", "link", "search", "home"
        )

        private val RESERVED_OR_LOCAL_DOMAINS = setOf(
            "localhost",
            "localdomain",
            "ip6-localhost",
            "appassets.androidplatform.net"
        )

        private val IPV4_REGEX = Regex("^\\d{1,3}(?:\\.\\d{1,3}){3}$")

        private val PROTECTED_SYSTEM_PACKAGES = setOf(
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.samsung.android.settings",
            "com.miui.securitycenter",
            "com.android.phone",
            "com.android.dialer",
            "com.google.android.dialer",
            "com.samsung.android.dialer",
            "com.android.contacts",
            "com.android.mms",
            "com.google.android.apps.messaging",
            "com.android.emergency",
            "com.google.android.apps.safetyhub",
            "com.google.android.apps.nexuslauncher",
            "com.sec.android.app.launcher",
            "com.miui.home"
        )

        fun isProtectedPackage(packageName: String, selfPackageName: String? = null): Boolean {
            val pkg = packageName.trim().lowercase()
            if (pkg.isEmpty()) return true
            if (!selfPackageName.isNullOrBlank() && pkg == selfPackageName.trim().lowercase()) return true
            return pkg in PROTECTED_SYSTEM_PACKAGES
        }

        fun normalizeKeyword(rawKeyword: String): String {
            return rawKeyword.trim()
                .replace(Regex("[\\u0000-\\u001F\\u007F]"), "")
                .removePrefix("https://")
                .removePrefix("http://")
                .lowercase()
                .trimEnd('/')
                .take(100)
        }

        fun isAllowedKeyword(cleanKeyword: String): Boolean {
            if (cleanKeyword.length < 3 || cleanKeyword.length > 100) return false
            if (cleanKeyword.contains('<') || cleanKeyword.contains('>') ||
                cleanKeyword.contains("javascript:") || cleanKeyword.contains("data:")
            ) return false
            val alnumCount = cleanKeyword.count { it.isLetterOrDigit() }
            if (alnumCount < 3) return false
            if (cleanKeyword in BROAD_KEYWORD_STOPWORDS) return false
            return true
        }

        fun normalizeDomain(input: String): String {
            return input.trim()
                .replace(Regex("[\\u0000-\\u001F\\u007F]"), "")
                .lowercase()
                .removePrefix("https://")
                .removePrefix("http://")
                .removePrefix("www.")
                .substringAfter("@")
                .substringBefore("/")
                .substringBefore("?")
                .substringBefore("#")
                .substringBefore(":")
                .trim('.')
        }

        fun extractSpecificUrlPattern(rawInput: String, cleanHost: String): String? {
            val cleaned = rawInput.trim().lowercase()
                .removePrefix("https://")
                .removePrefix("http://")
                .removePrefix("www.")
            val idx = cleaned.indexOf('/')
            if (idx < 0) return null
            val tail = cleaned.substring(idx + 1).trimEnd('/')
            if (tail.isBlank() || tail.contains('<') || tail.contains('>')) return null
            return "$cleanHost/$tail".take(160)
        }

        fun isValidDomain(domain: String): Boolean {
            if (domain.length < 4 || domain.length > 253 || domain.contains(" ")) return false
            if (domain in RESERVED_OR_LOCAL_DOMAINS) return false
            if (domain.endsWith(".local") || domain.endsWith(".internal") || domain.endsWith(".localhost")) return false
            if (IPV4_REGEX.matches(domain)) return false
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

        fun findActiveSleepSchedule(
            schedules: List<ScreenScheduleEntity>,
            cal: Calendar = Calendar.getInstance()
        ): ScreenScheduleEntity? {
            val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            return schedules.firstOrNull { sch ->
                if (!sch.isEnabled || sch.mode != "sono") return@firstOrNull false
                val startMin = sch.startHour * 60 + sch.startMinute
                val endMin = sch.endHour * 60 + sch.endMinute
                if (startMin == endMin) {
                    false
                } else if (startMin < endMin) {
                    nowMin in startMin until endMin
                } else {
                    nowMin >= startMin || nowMin < endMin
                }
            }
        }
    }
}
