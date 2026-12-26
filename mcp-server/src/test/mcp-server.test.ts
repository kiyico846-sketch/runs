import assert from "node:assert/strict";
import crypto from "node:crypto";
import type { Server } from "node:http";
import type { AddressInfo } from "node:net";
import { after, before, describe, it } from "node:test";
import { createApp } from "../app.js";
import type { ServerConfig } from "../config.js";
import type { IdentityVerifier } from "../firebaseAuth.js";
import {
  FirestoreRestReader,
  FirestoreRestWriter,
  type RunsDataReader,
  type RunsDataWriter,
} from "../firestoreClient.js";
import { createLogger, redactString, redactValue } from "../logger.js";
import { READ_ONLY_TOOL_NAMES } from "../mcpTools.js";

const TEST_SECRET = crypto.randomBytes(48).toString("base64");
const TEST_UID = "user_alpha_123";
const TEST_ID_TOKEN = "firebase-id-token-alpha";
const TEST_REFRESH_TOKEN = "firebase-refresh-token-alpha";
const TEST_REFRESHED_ID_TOKEN = "firebase-id-token-alpha-refreshed";

const todayEpoch = Math.floor(Date.now() / 86_400_000);

function makeFakeIdentityVerifier(): IdentityVerifier {
  return {
    async verifyIdToken(token: string) {
      if (token !== TEST_ID_TOKEN) {
        throw new Error("invalid token");
      }
      return {
        uid: TEST_UID,
        email: "tester@example.com",
        name: "Test User",
        expiresAtSeconds: Math.floor(Date.now() / 1000) + 3600,
      };
    },
    async refreshIdToken(refreshToken: string) {
      if (refreshToken !== TEST_REFRESH_TOKEN) {
        throw new Error("invalid refresh token");
      }
      return {
        uid: TEST_UID,
        idToken: TEST_REFRESHED_ID_TOKEN,
        refreshToken: "firebase-refresh-token-alpha-rotated",
        expiresInSeconds: 3600,
      };
    },
  };
}

function makeFakeDataReader(seenCalls: Array<{ method: string; uid: string; token: string }>): RunsDataReader {
  const record = (method: string, ctx: { uid: string; firebaseIdToken: string }) => {
    seenCalls.push({ method, uid: ctx.uid, token: ctx.firebaseIdToken });
  };
  return {
    async getUserProfile(ctx) {
      record("getUserProfile", ctx);
      return {
        id: ctx.uid,
        userId: ctx.uid,
        displayName: "Ana",
        mascotName: "Runs",
        dailyFocusGoalMinutes: 120,
        mcpBridgeId: "bridge-1234",
        mcpAgentLink: "runs://mcp/bridge-1234",
        sleepStartHour: 23,
        sleepEndHour: 7,
        sleepModeEnabled: true,
        strictProtectionLocked: true,
        createdAt: "2026-12-01T10:00:00Z",
        updatedAt: "2026-12-26T08:00:00Z",
      };
    },
    async listGoals(ctx) {
      record("listGoals", ctx);
      return [
        {
          id: "g1",
          userId: ctx.uid,
          title: "Estudar TypeScript",
          description: "Bloco diário de 60 minutos",
          frequency: "diaria",
          completed: true,
          createdAt: "2026-12-20T09:00:00Z",
          updatedAt: "2026-12-26T09:00:00Z",
        },
        {
          id: "g2",
          userId: ctx.uid,
          title: "Ler 20 páginas",
          description: "",
          frequency: "semanal",
          completed: false,
          createdAt: "2026-12-21T09:00:00Z",
          updatedAt: "2026-12-21T09:00:00Z",
        },
      ];
    },
    async listHabits(ctx) {
      record("listHabits", ctx);
      return [
        {
          id: "h1",
          userId: ctx.uid,
          title: "Sem redes antes das 9h",
          cadence: "diario",
          currentStreak: 5,
          bestStreak: 12,
          lastCompletedEpochDay: todayEpoch,
          createdAt: "2026-12-10T07:00:00Z",
          updatedAt: "2026-12-26T07:00:00Z",
        },
      ];
    },
    async listHabitCheckins(ctx) {
      record("listHabitCheckins", ctx);
      return [
        {
          id: "hc1",
          userId: ctx.uid,
          habitTitle: "Sem redes antes das 9h",
          epochDay: todayEpoch,
          streakAtCheckin: 5,
          createdAt: "2026-12-26T07:05:00Z",
          updatedAt: "2026-12-26T07:05:00Z",
        },
      ];
    },
    async listFocusSessions(ctx) {
      record("listFocusSessions", ctx);
      return [
        {
          id: "fs1",
          userId: ctx.uid,
          label: "Foco profundo",
          durationMinutes: 45,
          completedAtEpochMs: Date.now() - 10_000,
          dayEpoch: todayEpoch,
          source: "app",
          createdAt: "2026-12-26T08:45:00Z",
          updatedAt: "2026-12-26T08:45:00Z",
        },
      ];
    },
    async listRestrictions(ctx) {
      record("listRestrictions", ctx);
      return [
        {
          id: "r1",
          userId: ctx.uid,
          kind: "domain",
          target: "example-distraction.test",
          category: "social",
          source: "user",
          enabled: true,
          dailyLimitMinutes: 0,
          createdAt: "2026-12-01T10:00:00Z",
          updatedAt: "2026-12-01T10:00:00Z",
        },
      ];
    },
    async listSchedules(ctx) {
      record("listSchedules", ctx);
      return [
        {
          id: "s1",
          userId: ctx.uid,
          title: "Modo Sono",
          startHour: 23,
          startMinute: 0,
          endHour: 7,
          endMinute: 0,
          mode: "sono",
          enabled: true,
          createdAt: "2026-12-01T10:00:00Z",
          updatedAt: "2026-12-01T10:00:00Z",
        },
      ];
    },
    async listMcpMessages(ctx) {
      record("listMcpMessages", ctx);
      return [
        {
          id: "m1",
          userId: ctx.uid,
          sender: "coach",
          content: "Bom trabalho na sequência!",
          sourceAgent: "manus-agent",
          createdAt: "2026-12-26T08:00:00Z",
          updatedAt: "2026-12-26T08:00:00Z",
        },
      ];
    },
    async listCoachCommands(ctx) {
      record("listCoachCommands", ctx);
      return [
        {
          id: "c1",
          userId: ctx.uid,
          actionType: "suggest_focus",
          actionTitle: "Sugerir bloco de 25m",
          payloadJson: "{}",
          status: "EXECUTADO",
          createdAt: "2026-12-26T08:10:00Z",
          updatedAt: "2026-12-26T08:15:00Z",
        },
      ];
    },
  };
}

function pkcePair() {
  const verifier = crypto.randomBytes(32).toString("base64url");
  const challenge = crypto.createHash("sha256").update(verifier, "ascii").digest("base64url");
  return { verifier, challenge };
}

function extractInputValue(html: string, name: string): string {
  const re = new RegExp(`name="${name}"[^>]*value="([^"]*)"`);
  const match = re.exec(html);
  assert.ok(match && match[1], `Missing hidden input ${name}`);
  return match[1];
}

async function rpc(
  baseUrl: string,
  token: string,
  method: string,
  params: Record<string, unknown> = {},
  id = 1,
) {
  const res = await fetch(`${baseUrl}/mcp`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Accept: "application/json, text/event-stream",
      Authorization: `Bearer ${token}`,
    },
    body: JSON.stringify({ jsonrpc: "2.0", id, method, params }),
  });
  return { res, body: (await res.json()) as Record<string, unknown> };
}

describe("Runs Remote Streamable HTTP MCP Server", () => {
  let server: Server;
  let baseUrl = "";
  const seenFirestoreCalls: Array<{ method: string; uid: string; token: string }> = [];
  const seenWrites: Array<{ collection: string; actionType?: string; uid: string; token: string; body: unknown }> = [];
  const logLines: string[] = [];

  let clientId = "";
  const redirectUri = "https://agent.example.test/oauth/callback";
  let accessToken = "";
  let refreshToken = "";
  let readOnlyAccessToken = "";

  const makeFakeDataWriter = (): RunsDataWriter => ({
    async createCoachCommand(ctx, input) {
      seenWrites.push({ collection: "coach_commands", actionType: input.actionType, uid: ctx.uid, token: ctx.firebaseIdToken, body: input });
      return { id: "cmd_1", userId: ctx.uid, actionType: input.actionType, actionTitle: input.actionTitle, payloadJson: input.payloadJson, status: "PENDENTE", createdAt: "2026-12-26T10:00:00Z", updatedAt: "2026-12-26T10:00:00Z" };
    },
    async createMcpMessage(ctx, input) {
      seenWrites.push({ collection: "mcp_messages", uid: ctx.uid, token: ctx.firebaseIdToken, body: input });
      return { id: "msg_1", userId: ctx.uid, sender: input.sender, content: input.content, sourceAgent: input.sourceAgent, createdAt: "2026-12-26T10:00:00Z", updatedAt: "2026-12-26T10:00:00Z" };
    },
    async createGoal(ctx, input) {
      seenWrites.push({ collection: "goals", uid: ctx.uid, token: ctx.firebaseIdToken, body: input });
      return { id: "goal_1", userId: ctx.uid, title: input.title, description: input.description, frequency: input.frequency, completed: false, createdAt: "2026-12-26T10:00:00Z", updatedAt: "2026-12-26T10:00:00Z" };
    },
    async createRestriction(ctx, input) {
      seenWrites.push({ collection: "restrictions", uid: ctx.uid, token: ctx.firebaseIdToken, body: input });
      return { id: "res_1", userId: ctx.uid, kind: input.kind, target: input.target, category: input.category, source: input.source, enabled: input.enabled, dailyLimitMinutes: input.dailyLimitMinutes, createdAt: "2026-12-26T10:00:00Z", updatedAt: "2026-12-26T10:00:00Z" };
    },
  });

  before(async () => {
    const logger = createLogger((line) => logLines.push(line));
    const config: ServerConfig = {
      nodeEnv: "test",
      port: 0,
      publicBaseUrl: "http://127.0.0.1:0",
      mcpResourceUrl: "http://127.0.0.1:0/mcp",
      firebaseProjectId: "gen-lang-client-0976029784",
      firestoreDatabaseId: "ai-studio-android-runs-a875f726-0ad8-4506-bfa8-3f585149c38d",
      firebaseWebApiKey: "public-web-key-placeholder",
      firebaseAuthDomain: "gen-lang-client-0976029784.firebaseapp.com",
      googleWebClientId: "",
      oauthTokenSecret: TEST_SECRET,
      allowedCorsOrigins: new Set(["https://trusted.example.test"]),
      accessTokenTtlSeconds: 3600,
      refreshTokenTtlSeconds: 86_400,
      authCodeTtlSeconds: 120,
      allowLoopbackRedirectUris: true,
    };

    const { app } = createApp({
      config,
      identityVerifier: makeFakeIdentityVerifier(),
      dataReader: makeFakeDataReader(seenFirestoreCalls),
      dataWriter: makeFakeDataWriter(),
      logger,
    });

    await new Promise<void>((resolve) => {
      server = app.listen(0, "127.0.0.1", () => resolve());
    });
    const addr = server.address() as AddressInfo;
    baseUrl = `http://127.0.0.1:${addr.port}`;
    config.publicBaseUrl = baseUrl;
    config.mcpResourceUrl = `${baseUrl}/mcp`;
  });

  after(async () => {
    await new Promise<void>((resolve, reject) => {
      server.close((err) => (err ? reject(err) : resolve()));
    });
  });

  it("exposes healthz and OAuth 2.1 discovery metadata (RFC 9728 & RFC 8414)", async () => {
    const health = await fetch(`${baseUrl}/healthz`);
    assert.equal(health.status, 200);
    assert.deepEqual(await health.json(), { ok: true, service: "runs-mcp-server" });

    const prm = await fetch(`${baseUrl}/.well-known/oauth-protected-resource`);
    assert.equal(prm.status, 200);
    const prmJson = (await prm.json()) as Record<string, unknown>;
    assert.equal(prmJson.resource, `${baseUrl}/mcp`);
    assert.deepEqual(prmJson.authorization_servers, [baseUrl]);
    assert.deepEqual(prmJson.bearer_methods_supported, ["header"]);

    const asm = await fetch(`${baseUrl}/.well-known/oauth-authorization-server`);
    assert.equal(asm.status, 200);
    const asmJson = (await asm.json()) as Record<string, unknown>;
    assert.deepEqual(asmJson.code_challenge_methods_supported, ["S256"]);
    assert.equal(asmJson.authorization_endpoint, `${baseUrl}/oauth/authorize`);
    assert.equal(asmJson.token_endpoint, `${baseUrl}/oauth/token`);
    assert.equal(asmJson.registration_endpoint, `${baseUrl}/oauth/register`);
  });

  it("rejects unauthorized calls and query-string tokens on /mcp", async () => {
    const noAuthPost = await fetch(`${baseUrl}/mcp`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ jsonrpc: "2.0", id: 1, method: "initialize", params: {} }),
    });
    assert.equal(noAuthPost.status, 401);
    const wwwAuth = noAuthPost.headers.get("www-authenticate") ?? "";
    assert.match(wwwAuth, /resource_metadata="/);
    assert.match(wwwAuth, /oauth-protected-resource/);

    const noAuthGet = await fetch(`${baseUrl}/mcp`);
    assert.equal(noAuthGet.status, 401);

    const invalidBearer = await fetch(`${baseUrl}/mcp`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: "Bearer totally-invalid-token",
      },
      body: JSON.stringify({ jsonrpc: "2.0", id: 1, method: "initialize", params: {} }),
    });
    assert.equal(invalidBearer.status, 401);
    assert.match(invalidBearer.headers.get("www-authenticate") ?? "", /error="invalid_token"/);

    const queryToken = await fetch(`${baseUrl}/mcp?token=should-never-be-accepted`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ jsonrpc: "2.0", id: 1, method: "tools/list" }),
    });
    assert.equal(queryToken.status, 400);

    const queryAccessToken = await fetch(`${baseUrl}/mcp?access_token=abc`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({}),
    });
    assert.equal(queryAccessToken.status, 400);
  });

  it("registers OAuth client dynamically and rejects unsafe redirect_uri", async () => {
    const badReg = await fetch(`${baseUrl}/oauth/register`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        client_name: "Unsafe",
        redirect_uris: ["http://evil.example.com/callback"],
      }),
    });
    assert.equal(badReg.status, 400);

    const goodReg = await fetch(`${baseUrl}/oauth/register`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        client_name: "Manus Test Agent",
        redirect_uris: [redirectUri],
        token_endpoint_auth_method: "none",
      }),
    });
    assert.equal(goodReg.status, 201);
    const regJson = (await goodReg.json()) as { client_id: string };
    assert.ok(regJson.client_id.startsWith("rc_"));
    clientId = regJson.client_id;
  });

  it("completes full OAuth 2.1 + PKCE S256 flow and blocks code replay", async () => {
    const { verifier, challenge } = pkcePair();
    const authUrl = new URL(`${baseUrl}/oauth/authorize`);
    authUrl.searchParams.set("response_type", "code");
    authUrl.searchParams.set("client_id", clientId);
    authUrl.searchParams.set("redirect_uri", redirectUri);
    authUrl.searchParams.set("state", "xyz-state-123");
    authUrl.searchParams.set("code_challenge", challenge);
    authUrl.searchParams.set("code_challenge_method", "S256");
    authUrl.searchParams.set("resource", `${baseUrl}/mcp`);

    const consentRes = await fetch(authUrl);
    assert.equal(consentRes.status, 200);
    assert.ok(consentRes.headers.get("content-security-policy"));
    const cookieHeader = consentRes.headers.get("set-cookie") ?? "";
    const csrfCookie = cookieHeader.split(";")[0] ?? "";
    assert.match(csrfCookie, /^runs_oauth_csrf=/);
    const html = await consentRes.text();
    const consentToken = extractInputValue(html, "consent_token");
    const csrfToken = extractInputValue(html, "csrf_token");

    // Wrong CSRF rejected
    const badCsrf = await fetch(`${baseUrl}/oauth/authorize/approve`, {
      method: "POST",
      headers: {
        "Content-Type": "application/x-www-form-urlencoded",
        Cookie: "runs_oauth_csrf=wrong",
      },
      body: new URLSearchParams({
        consent_token: consentToken,
        csrf_token: csrfToken,
        decision: "allow",
        firebase_id_token: TEST_ID_TOKEN,
        firebase_refresh_token: TEST_REFRESH_TOKEN,
      }),
      redirect: "manual",
    });
    assert.equal(badCsrf.status, 403);

    // Valid consent approval returns 302 with authorization code
    const approveRes = await fetch(`${baseUrl}/oauth/authorize/approve`, {
      method: "POST",
      headers: {
        "Content-Type": "application/x-www-form-urlencoded",
        Cookie: csrfCookie,
      },
      body: new URLSearchParams({
        consent_token: consentToken,
        csrf_token: csrfToken,
        decision: "allow",
        firebase_id_token: TEST_ID_TOKEN,
        firebase_refresh_token: TEST_REFRESH_TOKEN,
      }),
      redirect: "manual",
    });
    assert.equal(approveRes.status, 302);
    const location = new URL(approveRes.headers.get("location") ?? "");
    assert.equal(location.origin + location.pathname, redirectUri);
    assert.equal(location.searchParams.get("state"), "xyz-state-123");
    const code = location.searchParams.get("code") ?? "";
    assert.ok(code.length > 20);

    // Wrong PKCE verifier rejected
    const badVerifier = await fetch(`${baseUrl}/oauth/token`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "authorization_code",
        client_id: clientId,
        redirect_uri: redirectUri,
        code,
        code_verifier: crypto.randomBytes(32).toString("base64url"),
      }),
    });
    assert.equal(badVerifier.status, 400);

    // Valid exchange succeeds
    const tokenRes = await fetch(`${baseUrl}/oauth/token`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "authorization_code",
        client_id: clientId,
        redirect_uri: redirectUri,
        code,
        code_verifier: verifier,
        resource: `${baseUrl}/mcp`,
      }),
    });
    assert.equal(tokenRes.status, 200);
    const tokenJson = (await tokenRes.json()) as {
      access_token: string;
      refresh_token: string;
      token_type: string;
      scope: string;
    };
    assert.equal(tokenJson.token_type, "Bearer");
    assert.equal(tokenJson.scope, "mcp:read agent:write");
    accessToken = tokenJson.access_token;
    refreshToken = tokenJson.refresh_token;

    // Also mint a read-only token to verify 403 insufficient_scope on write routes
    const roPkce = pkcePair();
    const roAuthUrl = new URL(`${baseUrl}/oauth/authorize`);
    roAuthUrl.searchParams.set("response_type", "code");
    roAuthUrl.searchParams.set("client_id", clientId);
    roAuthUrl.searchParams.set("redirect_uri", redirectUri);
    roAuthUrl.searchParams.set("code_challenge", roPkce.challenge);
    roAuthUrl.searchParams.set("code_challenge_method", "S256");
    roAuthUrl.searchParams.set("scope", "mcp:read");
    const roConsent = await fetch(roAuthUrl);
    const roCookie = (roConsent.headers.get("set-cookie") ?? "").split(";")[0] ?? "";
    const roHtml = await roConsent.text();
    const roApprove = await fetch(`${baseUrl}/oauth/authorize/approve`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded", Cookie: roCookie },
      body: new URLSearchParams({
        consent_token: extractInputValue(roHtml, "consent_token"),
        csrf_token: extractInputValue(roHtml, "csrf_token"),
        decision: "allow",
        firebase_id_token: TEST_ID_TOKEN,
        firebase_refresh_token: TEST_REFRESH_TOKEN,
      }),
      redirect: "manual",
    });
    const roCode = new URL(roApprove.headers.get("location") ?? "").searchParams.get("code") ?? "";
    const roTokRes = await fetch(`${baseUrl}/oauth/token`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "authorization_code",
        client_id: clientId,
        redirect_uri: redirectUri,
        code: roCode,
        code_verifier: roPkce.verifier,
      }),
    });
    const roTokJson = (await roTokRes.json()) as { access_token: string; scope: string };
    assert.equal(roTokJson.scope, "mcp:read");
    readOnlyAccessToken = roTokJson.access_token;

    // Replayed authorization code rejected
    const replayRes = await fetch(`${baseUrl}/oauth/token`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "authorization_code",
        client_id: clientId,
        redirect_uri: redirectUri,
        code,
        code_verifier: verifier,
      }),
    });
    assert.equal(replayRes.status, 400);
  });

  it("handles MCP initialize, tools/list (10 read-only tools), and valid tools/call", async () => {
    const init = await rpc(baseUrl, accessToken, "initialize", {
      protocolVersion: "2024-11-05",
      capabilities: {},
      clientInfo: { name: "test-client", version: "1.0.0" },
    });
    assert.equal(init.res.status, 200);
    const initResult = init.body.result as {
      serverInfo: { name: string };
      capabilities: { tools?: object };
    };
    assert.equal(initResult.serverInfo.name, "runs-remote-mcp");
    assert.ok(initResult.capabilities.tools);

    const list = await rpc(baseUrl, accessToken, "tools/list", {}, 2);
    assert.equal(list.res.status, 200);
    const listResult = list.body.result as {
      tools: Array<{ name: string; annotations?: { readOnlyHint?: boolean } }>;
    };
    const names = listResult.tools.map((t) => t.name).sort();
    assert.deepEqual(names, [...READ_ONLY_TOOL_NAMES].sort());
    for (const tool of listResult.tools) {
      assert.equal(tool.annotations?.readOnlyHint, true, `${tool.name} must be read-only`);
    }

    // Call get_progress_summary
    const summaryCall = await rpc(
      baseUrl,
      accessToken,
      "tools/call",
      { name: "get_progress_summary", arguments: { days: 7 } },
      3,
    );
    assert.equal(summaryCall.res.status, 200);
    const summaryResult = summaryCall.body.result as {
      isError?: boolean;
      content: Array<{ text: string }>;
    };
    assert.ok(!summaryResult.isError);
    const summaryData = JSON.parse(summaryResult.content[0]?.text ?? "{}") as {
      focus: { totalMinutes: number };
      goals: { completed: number; total: number };
    };
    assert.equal(summaryData.focus.totalMinutes, 45);
    assert.equal(summaryData.goals.completed, 1);
    assert.equal(summaryData.goals.total, 2);

    // Ensure every Firestore read received the authenticated user's UID and Firebase ID token
    assert.ok(seenFirestoreCalls.length >= 4);
    for (const call of seenFirestoreCalls) {
      assert.equal(call.uid, TEST_UID);
      assert.equal(call.token, TEST_ID_TOKEN);
    }

    // Validate invalid arguments are rejected safely
    const invalidArgCall = await rpc(
      baseUrl,
      accessToken,
      "tools/call",
      { name: "list_goals", arguments: { limit: 9999 } },
      4,
    );
    assert.equal(invalidArgCall.res.status, 200);
    const errPayload = invalidArgCall.body as {
      result?: { isError?: boolean };
      error?: { code?: number };
    };
    assert.ok(errPayload.result?.isError || errPayload.error);
  });

  it("rotates refresh tokens and enforces token revocation", async () => {
    const refreshRes = await fetch(`${baseUrl}/oauth/token`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "refresh_token",
        client_id: clientId,
        refresh_token: refreshToken,
      }),
    });
    assert.equal(refreshRes.status, 200);
    const rotated = (await refreshRes.json()) as {
      access_token: string;
      refresh_token: string;
    };

    // Old refresh token cannot be reused
    const oldRefreshReuse = await fetch(`${baseUrl}/oauth/token`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "refresh_token",
        client_id: clientId,
        refresh_token: refreshToken,
      }),
    });
    assert.equal(oldRefreshReuse.status, 400);

    // Revoke the new access token and verify /mcp returns 401
    const revokeRes = await fetch(`${baseUrl}/oauth/revoke`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({ token: rotated.access_token }),
    });
    assert.equal(revokeRes.status, 200);

    const revokedCall = await rpc(baseUrl, rotated.access_token, "tools/list", {}, 5);
    assert.equal(revokedCall.res.status, 401);
  });

  it("uses named Firestore database and caller ID token in FirestoreRestReader", async () => {
    let capturedUrl = "";
    let capturedAuth = "";
    const fakeFetch: typeof fetch = async (input, init) => {
      capturedUrl = String(input);
      const headers = new Headers(init?.headers);
      capturedAuth = headers.get("authorization") ?? "";
      return new Response(JSON.stringify({ documents: [] }), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      });
    };
    const reader = new FirestoreRestReader(
      "gen-lang-client-0976029784",
      "ai-studio-android-runs-a875f726-0ad8-4506-bfa8-3f585149c38d",
      fakeFetch,
    );
    await reader.listGoals({ uid: TEST_UID, firebaseIdToken: "user-own-jwt" }, 10);
    assert.ok(
      capturedUrl.includes(
        "/databases/ai-studio-android-runs-a875f726-0ad8-4506-bfa8-3f585149c38d/documents/users/user_alpha_123/goals?pageSize=10",
      ),
    );
    assert.equal(capturedAuth, "Bearer user-own-jwt");

    let capturedWriteUrl = "";
    let capturedWriteAuth = "";
    const writer = new FirestoreRestWriter(
      "gen-lang-client-0976029784",
      "ai-studio-android-runs-a875f726-0ad8-4506-bfa8-3f585149c38d",
      async (input, init) => {
        capturedWriteUrl = String(input);
        capturedWriteAuth = new Headers(init?.headers).get("authorization") ?? "";
        return new Response(JSON.stringify({ name: "projects/p/databases/d/documents/users/u/coach_commands/c1" }), {
          status: 200,
          headers: { "Content-Type": "application/json" },
        });
      },
    );
    await writer.createCoachCommand(
      { uid: TEST_UID, firebaseIdToken: "user-own-jwt" },
      { actionType: "SET_MASCOT_MOOD", actionTitle: "Sorriso", payloadJson: "{}" },
    );
    assert.ok(capturedWriteUrl.includes("/users/user_alpha_123/coach_commands"));
    assert.equal(capturedWriteAuth, "Bearer user-own-jwt");
  });

  it("supports direct external agent REST API (/v1/agent/...) with scope enforcement", async () => {
    const ctxRes = await fetch(`${baseUrl}/v1/agent/context?recentDays=7`, {
      headers: { Authorization: `Bearer ${readOnlyAccessToken}` },
    });
    assert.equal(ctxRes.status, 200);
    const ctxJson = (await ctxRes.json()) as { app: string; focus: { totalMinutes: number } };
    assert.equal(ctxJson.app, "Runs");
    assert.equal(ctxJson.focus.totalMinutes, 45);

    // Read-only token must be rejected with 403 on write routes
    const deniedMood = await fetch(`${baseUrl}/v1/agent/mascot/mood`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: `Bearer ${readOnlyAccessToken}`,
      },
      body: JSON.stringify({ emotion: "FELIZ", expression: "smile" }),
    });
    assert.equal(deniedMood.status, 403);

    // Full scope token can set mood/expression, send overlay message, trigger infraction alert, and add goal
    const moodRes = await fetch(`${baseUrl}/v1/agent/mascot/mood`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${accessToken}` },
      body: JSON.stringify({ emotion: "CELEBRANDO", expression: "smile", message: "Bom foco!" }),
    });
    assert.equal(moodRes.status, 202);

    const msgRes = await fetch(`${baseUrl}/v1/agent/mascot/message`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${accessToken}` },
      body: JSON.stringify({ message: "Volta ao foco por 25m.", emotion: "FALANDO", expression: "blink" }),
    });
    assert.equal(msgRes.status, 202);

    const alertRes = await fetch(`${baseUrl}/v1/agent/mascot/alert`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${accessToken}` },
      body: JSON.stringify({ target: "distraction.test", reason: "Acesso bloqueado.", severity: "block", launchShield: true }),
    });
    assert.equal(alertRes.status, 202);

    const actionRes = await fetch(`${baseUrl}/v1/agent/actions`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${accessToken}` },
      body: JSON.stringify({ actionType: "ADD_GOAL", title: "Dormir às 23h", frequency: "diaria" }),
    });
    assert.equal(actionRes.status, 201);

    const badEmotion = await fetch(`${baseUrl}/v1/agent/mascot/mood`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${accessToken}` },
      body: JSON.stringify({ emotion: "INVALID_MOOD" }),
    });
    assert.equal(badEmotion.status, 400);

    assert.ok(seenWrites.some((w) => w.actionType === "SET_MASCOT_MOOD"));
    assert.ok(seenWrites.some((w) => w.actionType === "SHOW_OVERLAY_MESSAGE"));
    assert.ok(seenWrites.some((w) => w.actionType === "BLOCK_NOW"));
    assert.ok(seenWrites.some((w) => w.collection === "goals"));
    for (const w of seenWrites) {
      assert.equal(w.uid, TEST_UID);
      assert.equal(w.token, TEST_ID_TOKEN);
    }
  });

  it("redacts tokens and sensitive fields in structured logs", () => {
    const sample = redactString("Authorization: Bearer secret12345 ?token=abc999");
    assert.ok(!sample.includes("secret12345"));
    assert.ok(!sample.includes("abc999"));

    const redacted = redactValue({
      authorization: "Bearer xyz",
      access_token: "secret",
      nested: { code_verifier: "v123", okField: "safe" },
    }) as {
      authorization: string;
      access_token: string;
      nested: { code_verifier: string; okField: string };
    };
    assert.equal(redacted.authorization, "[REDACTED]");
    assert.equal(redacted.access_token, "[REDACTED]");
    assert.equal(redacted.nested.code_verifier, "[REDACTED]");
    assert.equal(redacted.nested.okField, "safe");

    const combinedLogs = logLines.join("\n");
    assert.ok(!combinedLogs.includes(TEST_ID_TOKEN));
    assert.ok(!combinedLogs.includes(TEST_REFRESH_TOKEN));
    assert.ok(!combinedLogs.includes(accessToken));
  });
});
