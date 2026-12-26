import { Router, type Request, type Response } from "express";
import { z } from "zod";
import {
  FirestoreAccessError,
  type FirestoreUserContext,
  type RunsDataReader,
  type RunsDataWriter,
} from "./firestoreClient.js";
import type { Logger } from "./logger.js";
import type { AccessTokenPayload } from "./oauth.js";

export const MASCOT_EMOTIONS = [
  "FELIZ",
  "CURIOSO",
  "EMPOLGADO",
  "CELEBRANDO",
  "PENSANDO",
  "FALANDO",
  "OUVINDO",
  "SUSPEITO",
  "ALERTA",
  "TRISTE",
  "DORMINDO",
] as const;

export const MASCOT_EXPRESSIONS = [
  "none",
  "blink",
  "smile",
  "wink",
  "wave",
  "alert_pulse",
] as const;

const MoodBodySchema = z.object({
  emotion: z.enum(MASCOT_EMOTIONS),
  expression: z.enum(MASCOT_EXPRESSIONS).default("smile"),
  message: z.string().trim().max(200).optional(),
  wakeOverlay: z.boolean().default(true),
  autoHideSeconds: z.number().int().min(4).max(30).optional(),
});

const MessageBodySchema = z.object({
  message: z.string().trim().min(1).max(600),
  emotion: z.enum(MASCOT_EMOTIONS).default("FALANDO"),
  expression: z.enum(MASCOT_EXPRESSIONS).default("smile"),
  sourceAgent: z.string().trim().min(1).max(80).default("external-agent"),
  wakeOverlay: z.boolean().default(true),
  autoHideSeconds: z.number().int().min(4).max(30).optional(),
});

const AlertBodySchema = z.object({
  target: z.string().trim().min(1).max(120),
  reason: z.string().trim().min(1).max(240),
  severity: z.enum(["warn", "block"]).default("warn"),
  emotion: z.enum(["SUSPEITO", "ALERTA"]).default("ALERTA"),
  launchShield: z.boolean().default(false),
});

const ActionBodySchema = z.discriminatedUnion("actionType", [
  z.object({
    actionType: z.literal("START_FOCUS"),
    minutes: z.number().int().min(5).max(180).default(25),
    label: z.string().trim().min(1).max(80).default("Coach IA"),
  }),
  z.object({
    actionType: z.literal("TRIGGER_SLEEP"),
    reason: z.string().trim().max(180).default("Coach ativou o Modo Sono."),
  }),
  z.object({
    actionType: z.literal("ADD_GOAL"),
    title: z.string().trim().min(1).max(120),
    description: z.string().trim().max(240).default(""),
    frequency: z.enum(["diaria", "semanal"]).default("diaria"),
  }),
  z.object({
    actionType: z.literal("ADD_RESTRICTION"),
    kind: z.enum(["domain", "keyword", "app_limit"]),
    target: z.string().trim().min(1).max(180),
    category: z.string().trim().min(1).max(40).default("coach"),
    dailyLimitMinutes: z.number().int().min(0).max(1440).default(0),
  }),
]);

export interface AgentApiDeps {
  dataReader: RunsDataReader;
  dataWriter: RunsDataWriter;
  logger: Logger;
  authenticate: (req: Request, res: Response, requiredScope: "mcp:read" | "agent:write") => AccessTokenPayload | null;
}

function handleError(res: Response, logger: Logger, route: string, err: unknown): void {
  if (err instanceof FirestoreAccessError) {
    logger.warn("Agent API Firestore error", { route, code: err.safeCode, status: err.statusCode });
    res.status(err.statusCode).json({ error: err.safeCode.toLowerCase(), message: err.message });
    return;
  }
  logger.error("Agent API unexpected error", { route });
  res.status(500).json({ error: "internal_error", message: "Erro interno ao processar pedido." });
}

function userCtxFrom(access: AccessTokenPayload): FirestoreUserContext {
  return { uid: access.uid, firebaseIdToken: access.idToken };
}

function currentEpochDay(): number {
  return Math.floor(Date.now() / 86_400_000);
}

/**
 * API REST direta (/v1/agent/...) para o agente externo atuar como coach IA 24h
 * em segundo plano através do mascote flutuante Runs.
 */
export function createAgentApiRouter(deps: AgentApiDeps): Router {
  const { dataReader, dataWriter, logger, authenticate } = deps;
  const router = Router();

  router.get("/context", async (req: Request, res: Response) => {
    const access = authenticate(req, res, "mcp:read");
    if (!access) return;

    const parsedDays = z.coerce.number().int().min(1).max(30).default(7).safeParse(req.query.recentDays);
    if (!parsedDays.success) {
      res.status(400).json({ error: "invalid_request", message: "recentDays deve estar entre 1 e 30." });
      return;
    }

    try {
      const ctx = userCtxFrom(access);
      const sinceDay = currentEpochDay() - (parsedDays.data - 1);
      const [profile, goals, habits, checkins, focusSessions, restrictions, schedules] = await Promise.all([
        dataReader.getUserProfile(ctx),
        dataReader.listGoals(ctx, 50),
        dataReader.listHabits(ctx, 50),
        dataReader.listHabitCheckins(ctx, 100),
        dataReader.listFocusSessions(ctx, 100),
        dataReader.listRestrictions(ctx, 100),
        dataReader.listSchedules(ctx, 25),
      ]);

      const recentFocus = focusSessions.filter((s) => s.dayEpoch >= sinceDay);
      const recentCheckins = checkins.filter((c) => c.epochDay >= sinceDay);

      res.status(200).json({
        app: "Runs",
        apiVersion: "v1",
        windowDays: parsedDays.data,
        profile,
        goals,
        habits,
        checkins: recentCheckins,
        focus: {
          sessionsCount: recentFocus.length,
          totalMinutes: recentFocus.reduce((acc, s) => acc + s.durationMinutes, 0),
          recentSessions: recentFocus.slice(0, 20),
        },
        restrictions,
        schedules,
      });
    } catch (err) {
      handleError(res, logger, "GET /v1/agent/context", err);
    }
  });

  router.get("/mascot", async (req: Request, res: Response) => {
    const access = authenticate(req, res, "mcp:read");
    if (!access) return;

    try {
      const ctx = userCtxFrom(access);
      const [profile, messages, commands] = await Promise.all([
        dataReader.getUserProfile(ctx),
        dataReader.listMcpMessages(ctx, 20),
        dataReader.listCoachCommands(ctx, 20),
      ]);
      res.status(200).json({
        mascotName: profile?.mascotName || "Runs",
        sleepModeEnabled: profile?.sleepModeEnabled ?? false,
        strictProtectionLocked: profile?.strictProtectionLocked ?? false,
        recentMessages: messages.sort((a, b) => (b.createdAt ?? "").localeCompare(a.createdAt ?? "")),
        recentCommands: commands.sort((a, b) => (b.createdAt ?? "").localeCompare(a.createdAt ?? "")),
      });
    } catch (err) {
      handleError(res, logger, "GET /v1/agent/mascot", err);
    }
  });

  router.post("/mascot/mood", async (req: Request, res: Response) => {
    const access = authenticate(req, res, "agent:write");
    if (!access) return;

    const parsed = MoodBodySchema.safeParse(req.body);
    if (!parsed.success) {
      res.status(400).json({ error: "invalid_request", message: "Parâmetros de humor/expressão inválidos." });
      return;
    }

    try {
      const ctx = userCtxFrom(access);
      const payload = {
        emotion: parsed.data.emotion,
        expression: parsed.data.expression,
        message: parsed.data.message ?? "",
        wakeOverlay: parsed.data.wakeOverlay,
        autoHideSeconds: parsed.data.autoHideSeconds,
      };
      const command = await dataWriter.createCoachCommand(ctx, {
        actionType: "SET_MASCOT_MOOD",
        actionTitle: `Humor: ${parsed.data.emotion} (${parsed.data.expression})`,
        payloadJson: JSON.stringify(payload),
      });
      logger.info("Agent queued mascot mood command", {
        emotion: parsed.data.emotion,
        expression: parsed.data.expression,
        uidPrefix: access.uid.slice(0, 6),
      });
      res.status(202).json({ status: "queued", command });
    } catch (err) {
      handleError(res, logger, "POST /v1/agent/mascot/mood", err);
    }
  });

  router.post("/mascot/message", async (req: Request, res: Response) => {
    const access = authenticate(req, res, "agent:write");
    if (!access) return;

    const parsed = MessageBodySchema.safeParse(req.body);
    if (!parsed.success) {
      res.status(400).json({ error: "invalid_request", message: "Mensagem inválida (1..600 caracteres)." });
      return;
    }

    try {
      const ctx = userCtxFrom(access);
      const [msg, command] = await Promise.all([
        dataWriter.createMcpMessage(ctx, {
          sender: "coach",
          content: parsed.data.message,
          sourceAgent: parsed.data.sourceAgent,
        }),
        dataWriter.createCoachCommand(ctx, {
          actionType: "SHOW_OVERLAY_MESSAGE",
          actionTitle: `Mensagem do coach (${parsed.data.sourceAgent})`,
          payloadJson: JSON.stringify({
            message: parsed.data.message.slice(0, 180),
            emotion: parsed.data.emotion,
            expression: parsed.data.expression,
            wakeOverlay: parsed.data.wakeOverlay,
            autoHideSeconds: parsed.data.autoHideSeconds,
          }),
        }),
      ]);
      logger.info("Agent queued mascot message", {
        emotion: parsed.data.emotion,
        uidPrefix: access.uid.slice(0, 6),
      });
      res.status(202).json({ status: "queued", message: msg, command });
    } catch (err) {
      handleError(res, logger, "POST /v1/agent/mascot/message", err);
    }
  });

  router.post("/mascot/alert", async (req: Request, res: Response) => {
    const access = authenticate(req, res, "agent:write");
    if (!access) return;

    const parsed = AlertBodySchema.safeParse(req.body);
    if (!parsed.success) {
      res.status(400).json({ error: "invalid_request", message: "Parâmetros de alerta inválidos." });
      return;
    }

    try {
      const ctx = userCtxFrom(access);
      const actionType = parsed.data.severity === "block" ? "BLOCK_NOW" : "TRIGGER_WARNING";
      const command = await dataWriter.createCoachCommand(ctx, {
        actionType,
        actionTitle: `${parsed.data.severity === "block" ? "Bloqueio" : "Aviso"}: ${parsed.data.target}`.slice(0, 140),
        payloadJson: JSON.stringify({
          target: parsed.data.target,
          reason: parsed.data.reason,
          severity: parsed.data.severity,
          emotion: parsed.data.emotion,
          expression: "alert_pulse",
          launchShield: parsed.data.launchShield,
          wakeOverlay: true,
        }),
      });
      logger.info("Agent queued infraction alert", {
        actionType,
        uidPrefix: access.uid.slice(0, 6),
      });
      res.status(202).json({ status: "queued", command });
    } catch (err) {
      handleError(res, logger, "POST /v1/agent/mascot/alert", err);
    }
  });

  router.post("/actions", async (req: Request, res: Response) => {
    const access = authenticate(req, res, "agent:write");
    if (!access) return;

    const parsed = ActionBodySchema.safeParse(req.body);
    if (!parsed.success) {
      res.status(400).json({ error: "invalid_request", message: "Ação ou argumentos inválidos." });
      return;
    }

    try {
      const ctx = userCtxFrom(access);
      const action = parsed.data;
      if (action.actionType === "ADD_GOAL") {
        const goal = await dataWriter.createGoal(ctx, {
          title: action.title,
          description: action.description,
          frequency: action.frequency,
        });
        res.status(201).json({ status: "created", goal });
        return;
      }
      if (action.actionType === "ADD_RESTRICTION") {
        const restriction = await dataWriter.createRestriction(ctx, {
          kind: action.kind,
          target: action.target,
          category: action.category,
          source: "coach",
          enabled: true,
          dailyLimitMinutes: action.dailyLimitMinutes,
        });
        res.status(201).json({ status: "created", restriction });
        return;
      }
      const command = await dataWriter.createCoachCommand(ctx, {
        actionType: action.actionType,
        actionTitle:
          action.actionType === "START_FOCUS"
            ? `Iniciar foco (${action.minutes}m): ${action.label}`
            : "Ativar Modo Sono via Coach IA",
        payloadJson: JSON.stringify(action),
      });
      logger.info("Agent queued background action", {
        actionType: action.actionType,
        uidPrefix: access.uid.slice(0, 6),
      });
      res.status(202).json({ status: "queued", command });
    } catch (err) {
      handleError(res, logger, "POST /v1/agent/actions", err);
    }
  });

  return router;
}
