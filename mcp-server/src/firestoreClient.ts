/**
 * Cliente REST do Firestore autenticado exclusivamente com o Firebase ID Token
 * do próprio utilizador. Isto garante que as Firestore Security Rules
 * (`request.auth.uid == userId`) são aplicadas nativamente em cada leitura,
 * sem contornar permissões com privilégios de administrador.
 */

export interface UserProfileRecord {
  id: string;
  userId: string;
  displayName: string;
  mascotName: string;
  dailyFocusGoalMinutes: number;
  mcpBridgeId: string;
  mcpAgentLink: string;
  sleepStartHour: number;
  sleepEndHour: number;
  sleepModeEnabled: boolean;
  strictProtectionLocked: boolean;
  createdAt: string | null;
  updatedAt: string | null;
}

export interface GoalRecord {
  id: string;
  userId: string;
  title: string;
  description: string;
  frequency: "diaria" | "semanal";
  completed: boolean;
  createdAt: string | null;
  updatedAt: string | null;
}

export interface HabitRecord {
  id: string;
  userId: string;
  title: string;
  cadence: "diario" | "semanal";
  currentStreak: number;
  bestStreak: number;
  lastCompletedEpochDay: number;
  createdAt: string | null;
  updatedAt: string | null;
}

export interface HabitCheckinRecord {
  id: string;
  userId: string;
  habitTitle: string;
  epochDay: number;
  streakAtCheckin: number;
  createdAt: string | null;
  updatedAt: string | null;
}

export interface FocusSessionRecord {
  id: string;
  userId: string;
  label: string;
  durationMinutes: number;
  completedAtEpochMs: number;
  dayEpoch: number;
  source: "app" | "coach";
  createdAt: string | null;
  updatedAt: string | null;
}

export interface RestrictionRecord {
  id: string;
  userId: string;
  kind: "domain" | "keyword" | "app_limit";
  target: string;
  category: string;
  source: string;
  enabled: boolean;
  dailyLimitMinutes: number;
  createdAt: string | null;
  updatedAt: string | null;
}

export interface ScheduleRecord {
  id: string;
  userId: string;
  title: string;
  startHour: number;
  startMinute: number;
  endHour: number;
  endMinute: number;
  mode: "sono" | "foco";
  enabled: boolean;
  createdAt: string | null;
  updatedAt: string | null;
}

export interface McpMessageRecord {
  id: string;
  userId: string;
  sender: "user" | "coach" | "system";
  content: string;
  sourceAgent: string;
  createdAt: string | null;
  updatedAt: string | null;
}

export interface CoachCommandRecord {
  id: string;
  userId: string;
  actionType: string;
  actionTitle: string;
  payloadJson: string;
  status: "PENDENTE" | "EXECUTADO" | "RECUSADO";
  createdAt: string | null;
  updatedAt: string | null;
}

export interface FirestoreUserContext {
  uid: string;
  firebaseIdToken: string;
}

export interface RunsDataReader {
  getUserProfile(ctx: FirestoreUserContext): Promise<UserProfileRecord | null>;
  listGoals(ctx: FirestoreUserContext, limit: number): Promise<GoalRecord[]>;
  listHabits(ctx: FirestoreUserContext, limit: number): Promise<HabitRecord[]>;
  listHabitCheckins(ctx: FirestoreUserContext, limit: number): Promise<HabitCheckinRecord[]>;
  listFocusSessions(ctx: FirestoreUserContext, limit: number): Promise<FocusSessionRecord[]>;
  listRestrictions(ctx: FirestoreUserContext, limit: number): Promise<RestrictionRecord[]>;
  listSchedules(ctx: FirestoreUserContext, limit: number): Promise<ScheduleRecord[]>;
  listMcpMessages(ctx: FirestoreUserContext, limit: number): Promise<McpMessageRecord[]>;
  listCoachCommands(ctx: FirestoreUserContext, limit: number): Promise<CoachCommandRecord[]>;
}

export class FirestoreAccessError extends Error {
  constructor(
    public readonly statusCode: number,
    public readonly safeCode: "UNAUTHENTICATED" | "PERMISSION_DENIED" | "UPSTREAM_ERROR",
    message: string,
  ) {
    super(message);
    this.name = "FirestoreAccessError";
  }
}

interface FirestoreValue {
  stringValue?: string;
  integerValue?: string;
  doubleValue?: number;
  booleanValue?: boolean;
  timestampValue?: string;
  nullValue?: null;
}

interface FirestoreDocument {
  name?: string;
  fields?: Record<string, FirestoreValue>;
}

function docIdFromName(name: string | undefined): string {
  if (!name) return "";
  const idx = name.lastIndexOf("/");
  return idx >= 0 ? name.slice(idx + 1) : name;
}

function asString(v: FirestoreValue | undefined, fallback = ""): string {
  return typeof v?.stringValue === "string" ? v.stringValue : fallback;
}

function asInt(v: FirestoreValue | undefined, fallback = 0): number {
  if (typeof v?.integerValue === "string") {
    const parsed = Number.parseInt(v.integerValue, 10);
    return Number.isFinite(parsed) ? parsed : fallback;
  }
  if (typeof v?.doubleValue === "number" && Number.isFinite(v.doubleValue)) {
    return Math.trunc(v.doubleValue);
  }
  return fallback;
}

function asBool(v: FirestoreValue | undefined, fallback = false): boolean {
  return typeof v?.booleanValue === "boolean" ? v.booleanValue : fallback;
}

function asTimestamp(v: FirestoreValue | undefined): string | null {
  return typeof v?.timestampValue === "string" ? v.timestampValue : null;
}

function validateUserId(uid: string): string {
  // Reject path traversal or delimiter characters in UID
  if (!/^[A-Za-z0-9_-]{1,128}$/.test(uid)) {
    throw new FirestoreAccessError(401, "UNAUTHENTICATED", "Identificador de utilizador inválido.");
  }
  return uid;
}

export class FirestoreRestReader implements RunsDataReader {
  private readonly baseDocumentsUrl: string;

  constructor(
    projectId: string,
    databaseId: string,
    private readonly fetchImpl: typeof fetch = fetch,
  ) {
    this.baseDocumentsUrl =
      `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}` +
      `/databases/${encodeURIComponent(databaseId)}/documents`;
  }

  private async requestJson<T>(url: string, firebaseIdToken: string): Promise<T | null> {
    const res = await this.fetchImpl(url, {
      method: "GET",
      headers: {
        Authorization: `Bearer ${firebaseIdToken}`,
        Accept: "application/json",
      },
      signal: AbortSignal.timeout(10_000),
    });

    if (res.status === 404) {
      return null;
    }
    if (res.status === 401) {
      throw new FirestoreAccessError(
        401,
        "UNAUTHENTICATED",
        "Sessão Firebase expirada ou inválida. Renova o token OAuth.",
      );
    }
    if (res.status === 403) {
      throw new FirestoreAccessError(
        403,
        "PERMISSION_DENIED",
        "Sem permissão para aceder aos dados deste utilizador.",
      );
    }
    if (!res.ok) {
      throw new FirestoreAccessError(
        502,
        "UPSTREAM_ERROR",
        "Erro temporário ao consultar o Firestore.",
      );
    }
    return (await res.json()) as T;
  }

  private async listCollection(
    ctx: FirestoreUserContext,
    collection:
      | "goals"
      | "habits"
      | "habit_checkins"
      | "focus_sessions"
      | "restrictions"
      | "schedules"
      | "mcp_messages"
      | "coach_commands",
    limit: number,
  ): Promise<FirestoreDocument[]> {
    const uid = validateUserId(ctx.uid);
    const safeLimit = Math.max(1, Math.min(200, Math.trunc(limit)));
    const url =
      `${this.baseDocumentsUrl}/users/${encodeURIComponent(uid)}/${collection}` +
      `?pageSize=${safeLimit}`;
    const body = await this.requestJson<{ documents?: FirestoreDocument[] }>(
      url,
      ctx.firebaseIdToken,
    );
    return Array.isArray(body?.documents) ? body.documents : [];
  }

  async getUserProfile(ctx: FirestoreUserContext): Promise<UserProfileRecord | null> {
    const uid = validateUserId(ctx.uid);
    const url = `${this.baseDocumentsUrl}/users/${encodeURIComponent(uid)}`;
    const doc = await this.requestJson<FirestoreDocument>(url, ctx.firebaseIdToken);
    if (!doc?.fields) return null;
    const f = doc.fields;
    return {
      id: docIdFromName(doc.name),
      userId: asString(f.userId, uid),
      displayName: asString(f.displayName),
      mascotName: asString(f.mascotName),
      dailyFocusGoalMinutes: asInt(f.dailyFocusGoalMinutes),
      mcpBridgeId: asString(f.mcpBridgeId),
      mcpAgentLink: asString(f.mcpAgentLink),
      sleepStartHour: asInt(f.sleepStartHour),
      sleepEndHour: asInt(f.sleepEndHour),
      sleepModeEnabled: asBool(f.sleepModeEnabled),
      strictProtectionLocked: asBool(f.strictProtectionLocked),
      createdAt: asTimestamp(f.createdAt),
      updatedAt: asTimestamp(f.updatedAt),
    };
  }

  async listGoals(ctx: FirestoreUserContext, limit: number): Promise<GoalRecord[]> {
    const docs = await this.listCollection(ctx, "goals", limit);
    return docs.map((d) => {
      const f = d.fields ?? {};
      const freq = asString(f.frequency) === "semanal" ? "semanal" : "diaria";
      return {
        id: docIdFromName(d.name),
        userId: asString(f.userId, ctx.uid),
        title: asString(f.title),
        description: asString(f.description),
        frequency: freq,
        completed: asBool(f.completed),
        createdAt: asTimestamp(f.createdAt),
        updatedAt: asTimestamp(f.updatedAt),
      };
    });
  }

  async listHabits(ctx: FirestoreUserContext, limit: number): Promise<HabitRecord[]> {
    const docs = await this.listCollection(ctx, "habits", limit);
    return docs.map((d) => {
      const f = d.fields ?? {};
      const cadence = asString(f.cadence) === "semanal" ? "semanal" : "diario";
      return {
        id: docIdFromName(d.name),
        userId: asString(f.userId, ctx.uid),
        title: asString(f.title),
        cadence,
        currentStreak: asInt(f.currentStreak),
        bestStreak: asInt(f.bestStreak),
        lastCompletedEpochDay: asInt(f.lastCompletedEpochDay, -1),
        createdAt: asTimestamp(f.createdAt),
        updatedAt: asTimestamp(f.updatedAt),
      };
    });
  }

  async listHabitCheckins(ctx: FirestoreUserContext, limit: number): Promise<HabitCheckinRecord[]> {
    const docs = await this.listCollection(ctx, "habit_checkins", limit);
    return docs.map((d) => {
      const f = d.fields ?? {};
      return {
        id: docIdFromName(d.name),
        userId: asString(f.userId, ctx.uid),
        habitTitle: asString(f.habitTitle),
        epochDay: asInt(f.epochDay),
        streakAtCheckin: asInt(f.streakAtCheckin),
        createdAt: asTimestamp(f.createdAt),
        updatedAt: asTimestamp(f.updatedAt),
      };
    });
  }

  async listFocusSessions(ctx: FirestoreUserContext, limit: number): Promise<FocusSessionRecord[]> {
    const docs = await this.listCollection(ctx, "focus_sessions", limit);
    return docs.map((d) => {
      const f = d.fields ?? {};
      const source = asString(f.source) === "coach" ? "coach" : "app";
      return {
        id: docIdFromName(d.name),
        userId: asString(f.userId, ctx.uid),
        label: asString(f.label),
        durationMinutes: asInt(f.durationMinutes),
        completedAtEpochMs: asInt(f.completedAtEpochMs),
        dayEpoch: asInt(f.dayEpoch),
        source,
        createdAt: asTimestamp(f.createdAt),
        updatedAt: asTimestamp(f.updatedAt),
      };
    });
  }

  async listRestrictions(ctx: FirestoreUserContext, limit: number): Promise<RestrictionRecord[]> {
    const docs = await this.listCollection(ctx, "restrictions", limit);
    return docs.map((d) => {
      const f = d.fields ?? {};
      const rawKind = asString(f.kind);
      const kind: RestrictionRecord["kind"] =
        rawKind === "keyword" || rawKind === "app_limit" ? rawKind : "domain";
      return {
        id: docIdFromName(d.name),
        userId: asString(f.userId, ctx.uid),
        kind,
        target: asString(f.target),
        category: asString(f.category),
        source: asString(f.source),
        enabled: asBool(f.enabled),
        dailyLimitMinutes: asInt(f.dailyLimitMinutes),
        createdAt: asTimestamp(f.createdAt),
        updatedAt: asTimestamp(f.updatedAt),
      };
    });
  }

  async listSchedules(ctx: FirestoreUserContext, limit: number): Promise<ScheduleRecord[]> {
    const docs = await this.listCollection(ctx, "schedules", limit);
    return docs.map((d) => {
      const f = d.fields ?? {};
      const mode = asString(f.mode) === "foco" ? "foco" : "sono";
      return {
        id: docIdFromName(d.name),
        userId: asString(f.userId, ctx.uid),
        title: asString(f.title),
        startHour: asInt(f.startHour),
        startMinute: asInt(f.startMinute),
        endHour: asInt(f.endHour),
        endMinute: asInt(f.endMinute),
        mode,
        enabled: asBool(f.enabled),
        createdAt: asTimestamp(f.createdAt),
        updatedAt: asTimestamp(f.updatedAt),
      };
    });
  }

  async listMcpMessages(ctx: FirestoreUserContext, limit: number): Promise<McpMessageRecord[]> {
    const docs = await this.listCollection(ctx, "mcp_messages", limit);
    return docs.map((d) => {
      const f = d.fields ?? {};
      const rawSender = asString(f.sender);
      const sender: McpMessageRecord["sender"] =
        rawSender === "coach" || rawSender === "system" ? rawSender : "user";
      return {
        id: docIdFromName(d.name),
        userId: asString(f.userId, ctx.uid),
        sender,
        content: asString(f.content),
        sourceAgent: asString(f.sourceAgent),
        createdAt: asTimestamp(f.createdAt),
        updatedAt: asTimestamp(f.updatedAt),
      };
    });
  }

  async listCoachCommands(ctx: FirestoreUserContext, limit: number): Promise<CoachCommandRecord[]> {
    const docs = await this.listCollection(ctx, "coach_commands", limit);
    return docs.map((d) => {
      const f = d.fields ?? {};
      const rawStatus = asString(f.status);
      const status: CoachCommandRecord["status"] =
        rawStatus === "EXECUTADO" || rawStatus === "RECUSADO" ? rawStatus : "PENDENTE";
      return {
        id: docIdFromName(d.name),
        userId: asString(f.userId, ctx.uid),
        actionType: asString(f.actionType),
        actionTitle: asString(f.actionTitle),
        payloadJson: asString(f.payloadJson),
        status,
        createdAt: asTimestamp(f.createdAt),
        updatedAt: asTimestamp(f.updatedAt),
      };
    });
  }
}

export interface CreateCoachCommandInput {
  actionType: string;
  actionTitle: string;
  payloadJson: string;
  status?: "PENDENTE";
}

export interface CreateMcpMessageInput {
  sender: "user" | "coach" | "system";
  content: string;
  sourceAgent: string;
}

export interface CreateGoalInput {
  title: string;
  description: string;
  frequency: "diaria" | "semanal";
}

export interface CreateRestrictionInput {
  kind: "domain" | "keyword" | "app_limit";
  target: string;
  category: string;
  source: string;
  enabled: boolean;
  dailyLimitMinutes: number;
}

export interface RunsDataWriter {
  createCoachCommand(ctx: FirestoreUserContext, input: CreateCoachCommandInput): Promise<CoachCommandRecord>;
  createMcpMessage(ctx: FirestoreUserContext, input: CreateMcpMessageInput): Promise<McpMessageRecord>;
  createGoal(ctx: FirestoreUserContext, input: CreateGoalInput): Promise<GoalRecord>;
  createRestriction(ctx: FirestoreUserContext, input: CreateRestrictionInput): Promise<RestrictionRecord>;
}

/**
 * Escritor REST do Firestore autenticado com o próprio Firebase ID Token do utilizador.
 * Cumpre estritamente as regras isValid* e imutabilidade de firestore.rules (sem apagar restrições).
 */
export class FirestoreRestWriter implements RunsDataWriter {
  private readonly baseDocumentsUrl: string;

  constructor(
    projectId: string,
    databaseId: string,
    private readonly fetchImpl: typeof fetch = fetch,
  ) {
    this.baseDocumentsUrl =
      `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}` +
      `/databases/${encodeURIComponent(databaseId)}/documents`;
  }

  private async postDocument(
    ctx: FirestoreUserContext,
    collection: "coach_commands" | "mcp_messages" | "goals" | "restrictions",
    fields: Record<string, FirestoreValue>,
  ): Promise<FirestoreDocument> {
    const uid = validateUserId(ctx.uid);
    const url = `${this.baseDocumentsUrl}/users/${encodeURIComponent(uid)}/${collection}`;
    const res = await this.fetchImpl(url, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${ctx.firebaseIdToken}`,
        "Content-Type": "application/json",
        Accept: "application/json",
      },
      body: JSON.stringify({ fields }),
      signal: AbortSignal.timeout(10_000),
    });

    if (res.status === 401) {
      throw new FirestoreAccessError(
        401,
        "UNAUTHENTICATED",
        "Sessão Firebase expirada ou inválida. Renova o token OAuth.",
      );
    }
    if (res.status === 403) {
      throw new FirestoreAccessError(
        403,
        "PERMISSION_DENIED",
        "Sem permissão para gravar dados deste utilizador.",
      );
    }
    if (!res.ok) {
      throw new FirestoreAccessError(
        502,
        "UPSTREAM_ERROR",
        "Erro temporário ao gravar comando no Firestore.",
      );
    }
    return (await res.json()) as FirestoreDocument;
  }

  async createCoachCommand(
    ctx: FirestoreUserContext,
    input: CreateCoachCommandInput,
  ): Promise<CoachCommandRecord> {
    const nowIso = new Date().toISOString();
    const doc = await this.postDocument(ctx, "coach_commands", {
      userId: { stringValue: ctx.uid },
      actionType: { stringValue: input.actionType.slice(0, 40) },
      actionTitle: { stringValue: input.actionTitle.slice(0, 140) },
      payloadJson: { stringValue: input.payloadJson.slice(0, 2000) },
      status: { stringValue: "PENDENTE" },
      createdAt: { timestampValue: nowIso },
      updatedAt: { timestampValue: nowIso },
    });
    return {
      id: docIdFromName(doc.name),
      userId: ctx.uid,
      actionType: input.actionType.slice(0, 40),
      actionTitle: input.actionTitle.slice(0, 140),
      payloadJson: input.payloadJson.slice(0, 2000),
      status: "PENDENTE",
      createdAt: nowIso,
      updatedAt: nowIso,
    };
  }

  async createMcpMessage(
    ctx: FirestoreUserContext,
    input: CreateMcpMessageInput,
  ): Promise<McpMessageRecord> {
    const nowIso = new Date().toISOString();
    const doc = await this.postDocument(ctx, "mcp_messages", {
      userId: { stringValue: ctx.uid },
      sender: { stringValue: input.sender },
      content: { stringValue: input.content.slice(0, 2000) },
      sourceAgent: { stringValue: input.sourceAgent.slice(0, 80) },
      createdAt: { timestampValue: nowIso },
      updatedAt: { timestampValue: nowIso },
    });
    return {
      id: docIdFromName(doc.name),
      userId: ctx.uid,
      sender: input.sender,
      content: input.content.slice(0, 2000),
      sourceAgent: input.sourceAgent.slice(0, 80),
      createdAt: nowIso,
      updatedAt: nowIso,
    };
  }

  async createGoal(ctx: FirestoreUserContext, input: CreateGoalInput): Promise<GoalRecord> {
    const nowIso = new Date().toISOString();
    const doc = await this.postDocument(ctx, "goals", {
      userId: { stringValue: ctx.uid },
      title: { stringValue: input.title.slice(0, 120) },
      description: { stringValue: input.description.slice(0, 240) },
      frequency: { stringValue: input.frequency },
      completed: { booleanValue: false },
      createdAt: { timestampValue: nowIso },
      updatedAt: { timestampValue: nowIso },
    });
    return {
      id: docIdFromName(doc.name),
      userId: ctx.uid,
      title: input.title.slice(0, 120),
      description: input.description.slice(0, 240),
      frequency: input.frequency,
      completed: false,
      createdAt: nowIso,
      updatedAt: nowIso,
    };
  }

  async createRestriction(
    ctx: FirestoreUserContext,
    input: CreateRestrictionInput,
  ): Promise<RestrictionRecord> {
    const nowIso = new Date().toISOString();
    const doc = await this.postDocument(ctx, "restrictions", {
      userId: { stringValue: ctx.uid },
      kind: { stringValue: input.kind },
      target: { stringValue: input.target.slice(0, 180) },
      category: { stringValue: input.category.slice(0, 40) },
      source: { stringValue: input.source.slice(0, 30) },
      enabled: { booleanValue: input.enabled },
      dailyLimitMinutes: { integerValue: String(Math.max(0, Math.min(1440, Math.trunc(input.dailyLimitMinutes)))) },
      createdAt: { timestampValue: nowIso },
      updatedAt: { timestampValue: nowIso },
    });
    return {
      id: docIdFromName(doc.name),
      userId: ctx.uid,
      kind: input.kind,
      target: input.target.slice(0, 180),
      category: input.category.slice(0, 40),
      source: input.source.slice(0, 30),
      enabled: input.enabled,
      dailyLimitMinutes: Math.max(0, Math.min(1440, Math.trunc(input.dailyLimitMinutes))),
      createdAt: nowIso,
      updatedAt: nowIso,
    };
  }
}
