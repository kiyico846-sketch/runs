package com.example.data.cloud

import kotlinx.coroutines.flow.Flow

/**
 * Contrato de sincronização na nuvem agnóstico ao fornecedor.
 *
 * Implementação atual: [RunsCloudRepository] (Firebase Auth + Cloud Firestore).
 *
 * Mapa preparado para migração futura para **Supabase** (sem alterar o `RunsRepository` nem a UI):
 * - Firebase Auth UID             -> `auth.users.id` (UUID com RLS `user_id = auth.uid()`)
 * - `users/{uid}`                 -> tabela `user_profiles`
 * - `users/{uid}/goals`           -> tabela `goals`
 * - `users/{uid}/habits`          -> tabela `habits`
 * - `users/{uid}/habit_checkins`  -> tabela `habit_checkins`
 * - `users/{uid}/restrictions`    -> tabela `restrictions`
 * - `users/{uid}/schedules`       -> tabela `schedules`
 * - `users/{uid}/focus_sessions`  -> tabela `focus_sessions`
 * - `users/{uid}/mcp_messages`    -> tabela `coach_messages`
 */
interface CloudSyncGateway {
    fun isAuthenticated(): Boolean

    fun observeProfile(): Flow<CloudStreamState<UserProfileDoc?>>
    fun observeGoals(): Flow<CloudStreamState<List<GoalDoc>>>
    fun observeHabits(): Flow<CloudStreamState<List<HabitDoc>>>
    fun observeRestrictions(): Flow<CloudStreamState<List<RestrictionDoc>>>
    fun observeSchedules(): Flow<CloudStreamState<List<ScheduleDoc>>>
    fun observeFocusSessions(): Flow<CloudStreamState<List<FocusSessionDoc>>>

    suspend fun getAllUserCloudState(): Result<CloudSyncBundle>

    suspend fun upsertUserProfile(
        displayName: String,
        mascotName: String,
        dailyFocusGoalMinutes: Int,
        mcpBridgeId: String,
        mcpAgentLink: String,
        sleepStartHour: Int,
        sleepEndHour: Int,
        sleepModeEnabled: Boolean,
        strictProtectionLocked: Boolean,
        extras: AccountPreferencesPayload = AccountPreferencesPayload()
    ): Result<Unit>

    suspend fun upsertGoal(
        title: String,
        description: String,
        frequency: String,
        completed: Boolean
    ): Result<Unit>

    suspend fun deleteGoal(title: String, frequency: String): Result<Unit>

    suspend fun upsertHabit(
        title: String,
        cadence: String,
        currentStreak: Int,
        bestStreak: Int,
        lastCompletedEpochDay: Long?
    ): Result<Unit>

    suspend fun deleteHabit(title: String): Result<Unit>

    suspend fun recordHabitCheckin(
        habitTitle: String,
        epochDay: Long,
        streakAtCheckin: Int
    ): Result<Unit>

    suspend fun deleteHabitCheckin(habitTitle: String, epochDay: Long): Result<Unit>

    suspend fun recordFocusSession(
        label: String,
        durationMinutes: Int,
        completedAtEpochMs: Long,
        dayEpoch: Long,
        source: String = "app"
    ): Result<Unit>

    suspend fun upsertRestriction(
        kind: String,
        target: String,
        category: String,
        source: String,
        enabled: Boolean,
        dailyLimitMinutes: Int = 0
    ): Result<Unit>

    suspend fun upsertSchedule(
        title: String,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        mode: String,
        enabled: Boolean
    ): Result<Unit>

    suspend fun deleteSchedule(title: String, mode: String): Result<Unit>

    suspend fun addMcpMessage(
        sender: String,
        content: String,
        sourceAgent: String = "Winners"
    ): Result<Unit>
}

data class AccountPreferencesPayload(
    val accountEmail: String = "",
    val themeMode: String = "SYSTEM",
    val protectionPreset: String = "EQUILIBRADO",
    val mascotEmotion: String = "FELIZ",
    val mascotVisualStyle: String = "AIMO_FLAT",
    val showArmsAndLegs: Boolean = false,
    val selectedFocusTags: List<String> = emptyList(),
    val visualScanIntervalSeconds: Int = 7,
    val pinterestLinkBlockEnabled: Boolean = true,
    val settingsSelfProtectEnabled: Boolean = true,
    val proactiveMascotEnabled: Boolean = true,
    val overlayAutoHideEnabled: Boolean = true,
    val overlayAutoHideSeconds: Int = 8,
    val notificationsEnabled: Boolean = true,
    val autoStartOnBoot: Boolean = true,
    val restoreOverlayOnBoot: Boolean = true,
    val bootNotifyEnabled: Boolean = true,
    val termsAcceptedVersion: String = "",
    val markTermsAcceptedNow: Boolean = false
)
