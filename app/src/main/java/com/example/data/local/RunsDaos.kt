package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProtectionDao {
    @Query("SELECT * FROM blocked_domains ORDER BY source DESC, domain ASC")
    fun observeDomains(): Flow<List<BlockedDomainEntity>>

    @Query("SELECT domain FROM blocked_domains WHERE isEnabled = 1")
    suspend fun getActiveDomainStrings(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDomain(domain: BlockedDomainEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDomains(domains: List<BlockedDomainEntity>)

    @Update
    suspend fun updateDomain(domain: BlockedDomainEntity)

    @Delete
    suspend fun deleteDomain(domain: BlockedDomainEntity)

    @Query("UPDATE blocked_domains SET hitCount = hitCount + 1, updatedAt = :ts WHERE domain = :domain")
    suspend fun incrementDomainHit(domain: String, ts: Long = System.currentTimeMillis())

    @Query("SELECT * FROM blocked_keywords ORDER BY keyword ASC")
    fun observeKeywords(): Flow<List<BlockedKeywordEntity>>

    @Query("SELECT keyword FROM blocked_keywords WHERE isEnabled = 1")
    suspend fun getActiveKeywordStrings(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertKeyword(keyword: BlockedKeywordEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertKeywords(keywords: List<BlockedKeywordEntity>)

    @Update
    suspend fun updateKeyword(keyword: BlockedKeywordEntity)

    @Delete
    suspend fun deleteKeyword(keyword: BlockedKeywordEntity)

    @Query("UPDATE blocked_keywords SET hitCount = hitCount + 1, updatedAt = :ts WHERE keyword = :keyword")
    suspend fun incrementKeywordHit(keyword: String, ts: Long = System.currentTimeMillis())

    @Query("SELECT * FROM app_limits ORDER BY appLabel ASC")
    fun observeAppLimits(): Flow<List<AppLimitEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAppLimit(limit: AppLimitEntity)

    @Delete
    suspend fun deleteAppLimit(limit: AppLimitEntity)

    @Query("SELECT * FROM screen_schedules ORDER BY startHour ASC, startMinute ASC")
    fun observeSchedules(): Flow<List<ScreenScheduleEntity>>

    @Query("SELECT * FROM screen_schedules WHERE isEnabled = 1")
    suspend fun getActiveSchedules(): List<ScreenScheduleEntity>

    @Query("SELECT * FROM screen_schedules WHERE mode = 'sono' ORDER BY id ASC LIMIT 1")
    suspend fun getBedtimeSchedule(): ScreenScheduleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSchedule(schedule: ScreenScheduleEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSchedules(schedules: List<ScreenScheduleEntity>)

    @Update
    suspend fun updateSchedule(schedule: ScreenScheduleEntity)

    @Delete
    suspend fun deleteSchedule(schedule: ScreenScheduleEntity)

    @Query("SELECT * FROM screen_schedules WHERE mode = :mode AND LOWER(title) = LOWER(:title) LIMIT 1")
    suspend fun findScheduleByModeAndTitle(mode: String, title: String): ScreenScheduleEntity?

    @Query("SELECT * FROM usage_events ORDER BY timestamp DESC LIMIT 120")
    fun observeRecentEvents(): Flow<List<UsageEventEntity>>

    @Query("SELECT * FROM usage_events WHERE timestamp >= :since ORDER BY timestamp DESC")
    fun observeEventsSince(since: Long): Flow<List<UsageEventEntity>>

    @Query("SELECT * FROM usage_events WHERE timestamp >= :since ORDER BY timestamp DESC")
    suspend fun getEventsSince(since: Long): List<UsageEventEntity>

    @Query("SELECT COUNT(*) FROM usage_events WHERE eventType = :eventType AND ABS(timestamp - :ts) < 2500 AND durationMinutes = :dur")
    suspend fun countSimilarEvent(eventType: String, ts: Long, dur: Int): Int

    @Insert
    suspend fun insertEvent(event: UsageEventEntity): Long
}

@Dao
interface DisciplineDao {
    @Query("SELECT * FROM goals ORDER BY isCompleted ASC, createdAt DESC")
    fun observeGoals(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals ORDER BY isCompleted ASC, createdAt DESC")
    suspend fun getGoalsSnapshot(): List<GoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoal(goal: GoalEntity): Long

    @Update
    suspend fun updateGoal(goal: GoalEntity)

    @Delete
    suspend fun deleteGoal(goal: GoalEntity)

    @Query("SELECT * FROM habits ORDER BY currentStreak DESC, title ASC")
    fun observeHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits ORDER BY currentStreak DESC, title ASC")
    suspend fun getHabitsSnapshot(): List<HabitEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHabit(habit: HabitEntity): Long

    @Update
    suspend fun updateHabit(habit: HabitEntity)

    @Delete
    suspend fun deleteHabit(habit: HabitEntity)

    @Query("SELECT * FROM achievements ORDER BY (unlockedAt IS NULL) ASC, id ASC")
    fun observeAchievements(): Flow<List<AchievementEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAchievements(items: List<AchievementEntity>)

    @Query("UPDATE achievements SET unlockedAt = :ts WHERE code = :code AND unlockedAt IS NULL")
    suspend fun unlockAchievement(code: String, ts: Long = System.currentTimeMillis()): Int
}

@Dao
interface MascotAndCoachDao {
    @Query("SELECT * FROM mascot_profiles WHERE id = 1")
    fun observeMascotProfile(): Flow<MascotProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMascotProfile(profile: MascotProfileEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMascotProfileIgnore(profile: MascotProfileEntity)

    @Query("UPDATE mascot_profiles SET emotion = :emotion, statusBubble = :message, updatedAt = :ts WHERE id = 1")
    suspend fun updateMascotState(emotion: String, message: String, ts: Long = System.currentTimeMillis())

    @Query("UPDATE mascot_profiles SET name = :name, updatedAt = :ts WHERE id = 1")
    suspend fun updateMascotName(name: String, ts: Long = System.currentTimeMillis())

    @Query("SELECT * FROM mascot_events ORDER BY timestamp DESC LIMIT 40")
    fun observeMascotEvents(): Flow<List<MascotEventEntity>>

    @Insert
    suspend fun insertMascotEvent(event: MascotEventEntity)

    @Query("SELECT * FROM coach_connections WHERE id = 1")
    fun observeCoachConnection(): Flow<CoachConnectionEntity?>

    @Query("SELECT * FROM coach_connections WHERE id = 1")
    suspend fun getCoachConnectionSnapshot(): CoachConnectionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCoachConnection(connection: CoachConnectionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCoachConnectionIgnore(connection: CoachConnectionEntity)

    @Query("SELECT * FROM coach_permissions ORDER BY id ASC")
    fun observeCoachPermissions(): Flow<List<CoachPermissionEntity>>

    @Query("SELECT * FROM coach_permissions WHERE toolName = :toolName LIMIT 1")
    suspend fun getPermission(toolName: String): CoachPermissionEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPermissions(permissions: List<CoachPermissionEntity>)

    @Update
    suspend fun updatePermission(permission: CoachPermissionEntity)

    @Query("SELECT * FROM coach_messages ORDER BY timestamp ASC")
    fun observeCoachMessages(): Flow<List<CoachMessageEntity>>

    @Insert
    suspend fun insertCoachMessage(message: CoachMessageEntity): Long

    @Query("DELETE FROM coach_messages")
    suspend fun clearCoachMessages()

    @Query("SELECT * FROM pending_confirmations ORDER BY (status = 'PENDENTE') DESC, createdAt DESC")
    fun observePendingConfirmations(): Flow<List<PendingConfirmationEntity>>

    @Insert
    suspend fun insertPendingConfirmation(confirmation: PendingConfirmationEntity): Long

    @Query("UPDATE pending_confirmations SET status = :status, resolvedAt = :ts WHERE id = :id")
    suspend fun resolveConfirmation(id: Long, status: String, ts: Long = System.currentTimeMillis())

    @Query("SELECT * FROM mcp_audit_logs ORDER BY timestamp DESC LIMIT 80")
    fun observeAuditLogs(): Flow<List<McpAuditLogEntity>>

    @Insert
    suspend fun insertAuditLog(log: McpAuditLogEntity)

    @Query("DELETE FROM mcp_audit_logs")
    suspend fun clearAuditLogs()
}
