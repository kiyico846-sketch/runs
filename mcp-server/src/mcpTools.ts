import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { z } from "zod";
import {
  FirestoreAccessError,
  type FirestoreUserContext,
  type RunsDataReader,
} from "./firestoreClient.js";
import type { Logger } from "./logger.js";

const MS_PER_DAY = 86_400_000;

function currentEpochDay(): number {
  return Math.floor(Date.now() / MS_PER_DAY);
}

function okResult(payload: unknown) {
  return {
    content: [
      {
        type: "text" as const,
        text: JSON.stringify(payload, null, 2),
      },
    ],
  };
}

function errorResult(message: string) {
  return {
    isError: true,
    content: [
      {
        type: "text" as const,
        text: JSON.stringify({ error: message }),
      },
    ],
  };
}

export const READ_ONLY_TOOL_NAMES = [
  "get_user_profile",
  "get_user_context",
  "list_goals",
  "list_habits",
  "list_habit_checkins",
  "list_focus_sessions",
  "get_progress_summary",
  "list_restrictions",
  "list_schedules",
  "list_mcp_activity",
] as const;

export function createRunsMcpServer(
  dataReader: RunsDataReader,
  userCtx: FirestoreUserContext,
  logger: Logger,
): McpServer {
  const server = new McpServer(
    {
      name: "runs-remote-mcp",
      version: "1.0.0",
    },
    {
      capabilities: {
        tools: {},
      },
    },
  );

  async function runSafely(toolName: string, fn: () => Promise<unknown>) {
    try {
      const data = await fn();
      logger.info("MCP read tool succeeded", {
        tool: toolName,
        uidPrefix: userCtx.uid.slice(0, 6),
      });
      return okResult(data);
    } catch (err) {
      if (err instanceof FirestoreAccessError) {
        logger.warn("MCP read tool access error", {
          tool: toolName,
          code: err.safeCode,
          statusCode: err.statusCode,
        });
        return errorResult(err.message);
      }
      logger.error("MCP read tool unexpected failure", { tool: toolName });
      return errorResult("Não foi possível concluir a leitura solicitada.");
    }
  }

  server.registerTool(
    "get_user_profile",
    {
      title: "Perfil do utilizador Runs",
      description:
        "Lê o perfil autenticado (/users/{uid}), nome do mascote, meta diária de foco, configuração de sono e estado de proteção estrita.",
      inputSchema: {},
      annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false },
    },
    async () =>
      runSafely("get_user_profile", async () => {
        const profile = await dataReader.getUserProfile(userCtx);
        if (!profile) {
          return { found: false, profile: null };
        }
        return { found: true, profile };
      }),
  );

  server.registerTool(
    "get_user_context",
    {
      title: "Contexto consolidado do utilizador",
      description:
        "Agrega em modo de leitura o perfil, resumo de metas, hábitos, sessões de foco recentes, restrições e horários do utilizador autenticado.",
      inputSchema: {
        recentDays: z.number().int().min(1).max(30).default(7).describe("Janela de dias recentes (1..30)."),
      },
      annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false },
    },
    async ({ recentDays }) =>
      runSafely("get_user_context", async () => {
        const sinceDay = currentEpochDay() - (recentDays - 1);
        const [profile, goals, habits, focusSessions, restrictions, schedules] = await Promise.all([
          dataReader.getUserProfile(userCtx),
          dataReader.listGoals(userCtx, 50),
          dataReader.listHabits(userCtx, 50),
          dataReader.listFocusSessions(userCtx, 100),
          dataReader.listRestrictions(userCtx, 100),
          dataReader.listSchedules(userCtx, 25),
        ]);

        const recentFocus = focusSessions.filter((s) => s.dayEpoch >= sinceDay);
        const focusMinutes = recentFocus.reduce((acc, s) => acc + s.durationMinutes, 0);

        return {
          app: "Runs",
          mode: "read_only",
          windowDays: recentDays,
          profile,
          goalsSummary: {
            total: goals.length,
            completed: goals.filter((g) => g.completed).length,
            sample: goals.slice(0, 15),
          },
          habitsSummary: {
            total: habits.length,
            sample: habits.slice(0, 15),
          },
          focusSummary: {
            sessionsCount: recentFocus.length,
            totalMinutes: focusMinutes,
          },
          protectionSummary: {
            restrictionsCount: restrictions.length,
            enabledRestrictionsCount: restrictions.filter((r) => r.enabled).length,
            schedulesCount: schedules.length,
            enabledSchedulesCount: schedules.filter((s) => s.enabled).length,
          },
          note: "Eventos locais de bloqueio da VPN (Room) existem apenas no dispositivo Android e não estão sincronizados no Firestore.",
        };
      }),
  );

  server.registerTool(
    "list_goals",
    {
      title: "Listar metas",
      description: "Lista as metas (/users/{uid}/goals) com filtros opcionais de conclusão e frequência.",
      inputSchema: {
        completed: z.boolean().optional().describe("Filtra metas concluídas (true) ou pendentes (false)."),
        frequency: z.enum(["diaria", "semanal"]).optional().describe("Filtra por frequência."),
        limit: z.number().int().min(1).max(100).default(25).describe("Máximo de registos (1..100)."),
      },
      annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false },
    },
    async ({ completed, frequency, limit }) =>
      runSafely("list_goals", async () => {
        const raw = await dataReader.listGoals(userCtx, Math.max(limit, 100));
        const filtered = raw.filter((g) => {
          if (completed !== undefined && g.completed !== completed) return false;
          if (frequency !== undefined && g.frequency !== frequency) return false;
          return true;
        });
        const items = filtered.slice(0, limit);
        return { count: items.length, totalMatched: filtered.length, items };
      }),
  );

  server.registerTool(
    "list_habits",
    {
      title: "Listar hábitos",
      description: "Lista os hábitos e sequências (/users/{uid}/habits) com filtro opcional de cadência.",
      inputSchema: {
        cadence: z.enum(["diario", "semanal"]).optional().describe("Filtra por cadência."),
        limit: z.number().int().min(1).max(100).default(25).describe("Máximo de registos (1..100)."),
      },
      annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false },
    },
    async ({ cadence, limit }) =>
      runSafely("list_habits", async () => {
        const raw = await dataReader.listHabits(userCtx, Math.max(limit, 100));
        const filtered = raw.filter((h) => (cadence ? h.cadence === cadence : true));
        const items = filtered.slice(0, limit);
        return { count: items.length, totalMatched: filtered.length, items };
      }),
  );

  server.registerTool(
    "list_habit_checkins",
    {
      title: "Listar check-ins de hábitos",
      description:
        "Lista registos diários de conclusão de hábitos (/users/{uid}/habit_checkins) ordenados dos mais recentes.",
      inputSchema: {
        habitTitle: z.string().trim().min(1).max(120).optional().describe("Filtro exato ou parcial por título."),
        sinceEpochDay: z.number().int().min(0).optional().describe("Dia epoch mínimo (inclusive)."),
        limit: z.number().int().min(1).max(100).default(50).describe("Máximo de registos (1..100)."),
      },
      annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false },
    },
    async ({ habitTitle, sinceEpochDay, limit }) =>
      runSafely("list_habit_checkins", async () => {
        const raw = await dataReader.listHabitCheckins(userCtx, 200);
        const normalizedTitle = habitTitle?.toLowerCase();
        const filtered = raw
          .filter((c) => {
            if (sinceEpochDay !== undefined && c.epochDay < sinceEpochDay) return false;
            if (normalizedTitle && !c.habitTitle.toLowerCase().includes(normalizedTitle)) return false;
            return true;
          })
          .sort((a, b) => b.epochDay - a.epochDay);
        const items = filtered.slice(0, limit);
        return { count: items.length, totalMatched: filtered.length, items };
      }),
  );

  server.registerTool(
    "list_focus_sessions",
    {
      title: "Listar sessões de foco",
      description:
        "Lista o histórico imutável de sessões de foco concluídas (/users/{uid}/focus_sessions).",
      inputSchema: {
        sinceDayEpoch: z.number().int().min(0).optional().describe("Dia epoch mínimo (inclusive)."),
        source: z.enum(["app", "coach"]).optional().describe("Origem da sessão."),
        limit: z.number().int().min(1).max(100).default(50).describe("Máximo de registos (1..100)."),
      },
      annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false },
    },
    async ({ sinceDayEpoch, source, limit }) =>
      runSafely("list_focus_sessions", async () => {
        const raw = await dataReader.listFocusSessions(userCtx, 200);
        const filtered = raw
          .filter((s) => {
            if (sinceDayEpoch !== undefined && s.dayEpoch < sinceDayEpoch) return false;
            if (source !== undefined && s.source !== source) return false;
            return true;
          })
          .sort((a, b) => b.completedAtEpochMs - a.completedAtEpochMs);
        const items = filtered.slice(0, limit);
        return { count: items.length, totalMatched: filtered.length, items };
      }),
  );

  server.registerTool(
    "get_progress_summary",
    {
      title: "Resumo de progresso",
      description:
        "Calcula métricas de progresso (minutos de foco, taxa de metas concluídas, melhores sequências e check-ins) na janela de dias indicada.",
      inputSchema: {
        days: z.number().int().min(1).max(90).default(7).describe("Janela temporal em dias (1..90)."),
      },
      annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false },
    },
    async ({ days }) =>
      runSafely("get_progress_summary", async () => {
        const today = currentEpochDay();
        const sinceDay = today - (days - 1);
        const [goals, habits, checkins, sessions] = await Promise.all([
          dataReader.listGoals(userCtx, 100),
          dataReader.listHabits(userCtx, 100),
          dataReader.listHabitCheckins(userCtx, 200),
          dataReader.listFocusSessions(userCtx, 200),
        ]);

        const windowSessions = sessions.filter((s) => s.dayEpoch >= sinceDay);
        const windowCheckins = checkins.filter((c) => c.epochDay >= sinceDay);
        const totalFocusMinutes = windowSessions.reduce((acc, s) => acc + s.durationMinutes, 0);
        const completedGoals = goals.filter((g) => g.completed).length;

        const focusByDay: Record<string, number> = {};
        for (const s of windowSessions) {
          const key = String(s.dayEpoch);
          focusByDay[key] = (focusByDay[key] ?? 0) + s.durationMinutes;
        }

        const topHabits = [...habits]
          .sort((a, b) => b.currentStreak - a.currentStreak)
          .slice(0, 5)
          .map((h) => ({
            title: h.title,
            cadence: h.cadence,
            currentStreak: h.currentStreak,
            bestStreak: h.bestStreak,
          }));

        return {
          windowDays: days,
          sinceEpochDay: sinceDay,
          todayEpochDay: today,
          focus: {
            sessionsCount: windowSessions.length,
            totalMinutes: totalFocusMinutes,
            averageMinutesPerDay: Math.round((totalFocusMinutes / days) * 10) / 10,
            minutesByEpochDay: focusByDay,
          },
          goals: {
            total: goals.length,
            completed: completedGoals,
            completionRatePercent:
              goals.length > 0 ? Math.round((completedGoals / goals.length) * 100) : 0,
          },
          habits: {
            total: habits.length,
            checkinsInWindow: windowCheckins.length,
            topStreaks: topHabits,
          },
        };
      }),
  );

  server.registerTool(
    "list_restrictions",
    {
      title: "Listar restrições",
      description:
        "Lista regras de restrição imutáveis (/users/{uid}/restrictions) de domínios, palavras-chave e limites de apps.",
      inputSchema: {
        kind: z.enum(["domain", "keyword", "app_limit"]).optional().describe("Tipo de restrição."),
        enabled: z.boolean().optional().describe("Filtra regras ativas/inativas."),
        limit: z.number().int().min(1).max(100).default(50).describe("Máximo de registos (1..100)."),
      },
      annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false },
    },
    async ({ kind, enabled, limit }) =>
      runSafely("list_restrictions", async () => {
        const raw = await dataReader.listRestrictions(userCtx, 200);
        const filtered = raw.filter((r) => {
          if (kind !== undefined && r.kind !== kind) return false;
          if (enabled !== undefined && r.enabled !== enabled) return false;
          return true;
        });
        const items = filtered.slice(0, limit);
        return { count: items.length, totalMatched: filtered.length, items };
      }),
  );

  server.registerTool(
    "list_schedules",
    {
      title: "Listar horários",
      description: "Lista janelas de sono e foco configuradas (/users/{uid}/schedules).",
      inputSchema: {
        mode: z.enum(["sono", "foco"]).optional().describe("Modo do horário."),
        enabled: z.boolean().optional().describe("Filtra horários ativos/inativos."),
        limit: z.number().int().min(1).max(50).default(25).describe("Máximo de registos (1..50)."),
      },
      annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false },
    },
    async ({ mode, enabled, limit }) =>
      runSafely("list_schedules", async () => {
        const raw = await dataReader.listSchedules(userCtx, 100);
        const filtered = raw.filter((s) => {
          if (mode !== undefined && s.mode !== mode) return false;
          if (enabled !== undefined && s.enabled !== enabled) return false;
          return true;
        });
        const items = filtered.slice(0, limit);
        return { count: items.length, totalMatched: filtered.length, items };
      }),
  );

  server.registerTool(
    "list_mcp_activity",
    {
      title: "Listar atividade MCP",
      description:
        "Lista o histórico de mensagens (/users/{uid}/mcp_messages) e/ou comandos do coach (/users/{uid}/coach_commands).",
      inputSchema: {
        stream: z.enum(["messages", "commands", "both"]).default("both").describe("Coleção a consultar."),
        status: z
          .enum(["PENDENTE", "EXECUTADO", "RECUSADO"])
          .optional()
          .describe("Filtro opcional de estado (aplicável aos comandos)."),
        limit: z.number().int().min(1).max(50).default(25).describe("Máximo por coleção (1..50)."),
      },
      annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false },
    },
    async ({ stream, status, limit }) =>
      runSafely("list_mcp_activity", async () => {
        const result: Record<string, unknown> = {};
        if (stream === "messages" || stream === "both") {
          const messages = await dataReader.listMcpMessages(userCtx, limit);
          messages.sort((a, b) => (b.createdAt ?? "").localeCompare(a.createdAt ?? ""));
          result.messages = messages.slice(0, limit);
        }
        if (stream === "commands" || stream === "both") {
          const rawCommands = await dataReader.listCoachCommands(userCtx, 100);
          const filtered = rawCommands
            .filter((c) => (status ? c.status === status : true))
            .sort((a, b) => (b.createdAt ?? "").localeCompare(a.createdAt ?? ""));
          result.commands = filtered.slice(0, limit);
        }
        return result;
      }),
  );

  return server;
}
