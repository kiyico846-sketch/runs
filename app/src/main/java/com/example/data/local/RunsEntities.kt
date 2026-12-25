package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Entidades locais do banco Room (offline-first).
 * Campos `remoteId` e `updatedAt` preparam sincronização futura com Supabase sem refatorar o domínio.
 */

@Entity(
    tableName = "blocked_domains",
    indices = [Index(value = ["domain"], unique = true)]
)
data class BlockedDomainEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val domain: String,
    val category: String, // "adulto", "distracao", "personalizado"
    val source: String = "usuario", // "sistema" ou "usuario"
    val isEnabled: Boolean = true,
    val hitCount: Int = 0,
    val remoteId: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "blocked_keywords",
    indices = [Index(value = ["keyword"], unique = true)]
)
data class BlockedKeywordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val keyword: String,
    val isEnabled: Boolean = true,
    val hitCount: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "app_limits",
    indices = [Index(value = ["packageName"], unique = true)]
)
data class AppLimitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appLabel: String,
    val dailyLimitMinutes: Int,
    val usedTodayMinutes: Int = 0,
    val isEnabled: Boolean = true,
    val blockWhenExceeded: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "screen_schedules")
data class ScreenScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
    val mode: String, // "sono" ou "foco"
    val daysCsv: String = "1,2,3,4,5,6,7", // 1 = Dom .. 7 = Sáb
    val isEnabled: Boolean = false,
    val remoteId: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "usage_events")
data class UsageEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventType: String, // DOMAIN_BLOCKED, APP_BLOCKED, FOCUS_STARTED, FOCUS_COMPLETED, TAMPER_DETECTED, BOOT_RESTORED, GOAL_COMPLETED, HABIT_COMPLETED, BEDTIME_STARTED
    val target: String,
    val detail: String,
    val durationMinutes: Int = 0,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val frequency: String = "diaria", // "diaria" ou "semanal"
    val targetCount: Int = 1,
    val currentCount: Int = 0,
    val isCompleted: Boolean = false,
    val completedAt: Long? = null,
    val remoteId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val category: String = "disciplina", // "disciplina", "foco", "sono", "bem_estar"
    val targetPerWeek: Int = 7,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val lastCompletedEpochDay: Long? = null,
    val remoteId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "achievements",
    indices = [Index(value = ["code"], unique = true)]
)
data class AchievementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    val title: String,
    val description: String,
    val iconKey: String,
    val unlockedAt: Long? = null
)

@Entity(tableName = "mascot_profiles")
data class MascotProfileEntity(
    @PrimaryKey val id: Int = 1,
    val name: String = "Runs",
    val emotion: String = "FELIZ",
    val statusBubble: String = "Estou aqui com você. Pronto para proteger seu foco hoje.",
    val showArmsAndLegs: Boolean = false,
    val overlayEnabled: Boolean = false,
    val overlaySizeDp: Int = 68,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "mascot_events")
data class MascotEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val triggerEvent: String,
    val resultingEmotion: String,
    val message: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "coach_connections")
data class CoachConnectionEntity(
    @PrimaryKey val id: Int = 1,
    val agentName: String = "Coach MCP",
    val endpointUrl: String = "",
    val protocolVersion: String = "2024-11-05",
    val status: String = "DESCONECTADO", // DESCONECTADO, CONECTADO, ERRO
    val lastError: String? = null,
    val lastSyncAt: Long? = null,
    val discoveredToolsCount: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "coach_permissions",
    indices = [Index(value = ["toolName"], unique = true)]
)
data class CoachPermissionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val toolName: String,
    val displayTitle: String,
    val description: String,
    val isEnabled: Boolean = true,
    val requiresConfirmation: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "coach_messages")
data class CoachMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sender: String, // "coach", "user", "sistema"
    val content: String,
    val emotionHint: String = "FALANDO",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "pending_confirmations")
data class PendingConfirmationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val toolName: String,
    val actionTitle: String,
    val payloadJson: String,
    val status: String = "PENDENTE", // PENDENTE, APROVADO, REJEITADO
    val createdAt: Long = System.currentTimeMillis(),
    val resolvedAt: Long? = null
)

@Entity(tableName = "mcp_audit_logs")
data class McpAuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val direction: String, // "OUTBOUND", "INBOUND", "LOCAL"
    val method: String,
    val summary: String,
    val statusCode: String, // "OK", "CONFIRM", "ERROR", "DENIED"
    val timestamp: Long = System.currentTimeMillis()
)
