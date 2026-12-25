package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        BlockedDomainEntity::class,
        BlockedKeywordEntity::class,
        AppLimitEntity::class,
        ScreenScheduleEntity::class,
        UsageEventEntity::class,
        GoalEntity::class,
        HabitEntity::class,
        AchievementEntity::class,
        MascotProfileEntity::class,
        MascotEventEntity::class,
        CoachConnectionEntity::class,
        CoachPermissionEntity::class,
        CoachMessageEntity::class,
        PendingConfirmationEntity::class,
        McpAuditLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class RunsDatabase : RoomDatabase() {
    abstract fun protectionDao(): ProtectionDao
    abstract fun disciplineDao(): DisciplineDao
    abstract fun mascotAndCoachDao(): MascotAndCoachDao

    companion object {
        @Volatile
        private var INSTANCE: RunsDatabase? = null

        fun getInstance(context: Context): RunsDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): RunsDatabase {
            return Room.databaseBuilder(
                context,
                RunsDatabase::class.java,
                "runs_guardian.db"
            )
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedDefaults(getInstance(context))
                        }
                    }
                })
                .build()
        }

        /**
         * Apenas configurações base do aplicativo (listas de proteção offline, catálogo de conquistas,
         * permissões MCP e perfil do mascote). Nenhum dado falso de usuário é inserido.
         */
        suspend fun seedDefaults(db: RunsDatabase) {
            val protection = db.protectionDao()
            val discipline = db.disciplineDao()
            val mascotCoach = db.mascotAndCoachDao()

            protection.insertDomains(DEFAULT_BLOCKED_DOMAINS)
            protection.insertKeywords(DEFAULT_BLOCKED_KEYWORDS)
            protection.insertSchedules(DEFAULT_SCHEDULES)
            discipline.insertAchievements(DEFAULT_ACHIEVEMENTS)
            mascotCoach.insertPermissions(DEFAULT_MCP_PERMISSIONS)
            mascotCoach.insertMascotProfileIgnore(MascotProfileEntity())
            mascotCoach.insertCoachConnectionIgnore(CoachConnectionEntity())
        }

        val DEFAULT_BLOCKED_DOMAINS = listOf(
            // Lista base offline de proteção contra conteúdo adulto
            "pornhub.com",
            "xvideos.com",
            "xnxx.com",
            "xhamster.com",
            "redtube.com",
            "youporn.com",
            "onlyfans.com",
            "chaturbate.com",
            "stripchat.com",
            "cam4.com",
            "bongacams.com",
            "spankbang.com",
            "eporner.com",
            "rule34.xxx"
        ).map {
            BlockedDomainEntity(domain = it, category = "adulto", source = "sistema", isEnabled = true)
        } + listOf(
            // Domínios de distração opcionais (desativados por padrão para o usuário decidir)
            "tiktok.com",
            "instagram.com",
            "x.com",
            "reddit.com"
        ).map {
            BlockedDomainEntity(domain = it, category = "distracao", source = "sistema", isEnabled = false)
        }

        val DEFAULT_BLOCKED_KEYWORDS = listOf(
            "porn", "xxx", "hentai", "nsfw", "camgirl", "escort", "apostas"
        ).map { BlockedKeywordEntity(keyword = it, isEnabled = true) }

        val DEFAULT_SCHEDULES = listOf(
            ScreenScheduleEntity(
                title = "Horário de Dormir",
                startHour = 23,
                startMinute = 0,
                endHour = 7,
                endMinute = 0,
                mode = "sono",
                isEnabled = false
            ),
            ScreenScheduleEntity(
                title = "Bloco de Foco Manhã",
                startHour = 9,
                startMinute = 0,
                endHour = 12,
                endMinute = 0,
                mode = "foco",
                isEnabled = false
            )
        )

        val DEFAULT_ACHIEVEMENTS = listOf(
            AchievementEntity(code = "FIRST_GOAL", title = "Primeiro Passo", description = "Concluiu sua primeira meta no Runs.", iconKey = "flag"),
            AchievementEntity(code = "FIRST_FOCUS", title = "Mente Blindada", description = "Finalizou uma sessão completa de foco.", iconKey = "timer"),
            AchievementEntity(code = "STREAK_3", title = "Ritmo Constante", description = "Manteve um hábito por 3 dias seguidos.", iconKey = "flame"),
            AchievementEntity(code = "STREAK_7", title = "Semana Inabalável", description = "Alcançou uma sequência de 7 dias.", iconKey = "trophy"),
            AchievementEntity(code = "SHIELD_ON", title = "Escudo Ativo", description = "Ativou a VPN local de proteção DNS.", iconKey = "shield"),
            AchievementEntity(code = "MCP_LINKED", title = "Coach Conectado", description = "Conectou um agente externo via MCP.", iconKey = "hub"),
            AchievementEntity(code = "PIN_SET", title = "Acesso Trancado", description = "Definiu um PIN de proteção contra alterações.", iconKey = "lock")
        )

        val DEFAULT_MCP_PERMISSIONS = listOf(
            CoachPermissionEntity(
                toolName = "get_user_context",
                displayTitle = "Ler contexto do usuário",
                description = "Permite que o coach conheça metas, hábitos e preferências.",
                isEnabled = true,
                requiresConfirmation = false
            ),
            CoachPermissionEntity(
                toolName = "get_progress",
                displayTitle = "Ler progresso e streaks",
                description = "Compartilha estatísticas de conclusão e conquistas.",
                isEnabled = true,
                requiresConfirmation = false
            ),
            CoachPermissionEntity(
                toolName = "get_activity_summary",
                displayTitle = "Resumo de atividade",
                description = "Compartilha bloqueios recentes e sessões de foco.",
                isEnabled = true,
                requiresConfirmation = false
            ),
            CoachPermissionEntity(
                toolName = "get_recent_events",
                displayTitle = "Ler eventos recentes",
                description = "Consulta eventos locais de proteção e foco.",
                isEnabled = true,
                requiresConfirmation = false
            ),
            CoachPermissionEntity(
                toolName = "send_coaching_message",
                displayTitle = "Enviar mensagem ao Runs",
                description = "Permite que o coach envie dicas e reações para o mascote.",
                isEnabled = true,
                requiresConfirmation = false
            ),
            CoachPermissionEntity(
                toolName = "manage_goals",
                displayTitle = "Gerenciar metas",
                description = "Criar ou atualizar metas diárias e semanais.",
                isEnabled = true,
                requiresConfirmation = true
            ),
            CoachPermissionEntity(
                toolName = "manage_habits",
                displayTitle = "Gerenciar hábitos",
                description = "Criar ou ajustar hábitos recorrentes.",
                isEnabled = true,
                requiresConfirmation = true
            ),
            CoachPermissionEntity(
                toolName = "manage_protection",
                displayTitle = "Alterar proteção (sensível)",
                description = "Exige confirmação manual (e PIN se ativo) para alterar regras.",
                isEnabled = true,
                requiresConfirmation = true
            )
        )
    }
}
