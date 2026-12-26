import crypto from "node:crypto";
import type { Request, Response } from "express";
import { z } from "zod";
import type { ServerConfig } from "./config.js";
import {
  constantTimeEqual,
  randomToken,
  sha256Hex,
  TokenCipher,
  verifyPkceS256,
} from "./crypto.js";
import type { IdentityVerifier } from "./firebaseAuth.js";
import type { Logger } from "./logger.js";
import { renderConsentPage, renderErrorPage } from "./consentPage.js";

export const SUPPORTED_SCOPES = ["mcp:read", "agent:write"] as const;
const CSRF_COOKIE_NAME = "runs_oauth_csrf";
const MAX_TRACKED_HASHES = 20_000;

interface RegisteredClientPayload {
  name: string;
  redirectUris: string[];
  authMethod: "none" | "client_secret_post" | "client_secret_basic";
  secretHash?: string;
  createdAt: number;
}

interface ConsentSessionPayload {
  clientId: string;
  clientName: string;
  redirectUri: string;
  state?: string;
  codeChallenge: string;
  scope: string;
  resource: string;
  csrfHash: string;
  exp: number;
}

interface AuthCodePayload {
  jti: string;
  clientId: string;
  redirectUri: string;
  codeChallenge: string;
  scope: string;
  resource: string;
  uid: string;
  idToken: string;
  idTokenExp: number;
  firebaseRefreshToken: string;
  exp: number;
}

export interface AccessTokenPayload {
  jti: string;
  uid: string;
  idToken: string;
  scope: string;
  resource: string;
  clientId: string;
  exp: number;
}

interface RefreshTokenPayload {
  jti: string;
  uid: string;
  firebaseRefreshToken: string;
  scope: string;
  resource: string;
  clientId: string;
  exp: number;
}

const RegisterClientSchema = z.object({
  client_name: z.string().trim().min(1).max(120).optional(),
  redirect_uris: z.array(z.string().trim().min(1).max(512)).min(1).max(10),
  grant_types: z.array(z.string()).optional(),
  response_types: z.array(z.string()).optional(),
  token_endpoint_auth_method: z
    .enum(["none", "client_secret_post", "client_secret_basic"])
    .optional(),
  scope: z.string().optional(),
});

function parseCookies(headerValue: string | undefined): Record<string, string> {
  const result: Record<string, string> = {};
  if (!headerValue) return result;
  for (const part of headerValue.split(";")) {
    const idx = part.indexOf("=");
    if (idx <= 0) continue;
    const key = part.slice(0, idx).trim();
    const val = part.slice(idx + 1).trim();
    try {
      result[key] = decodeURIComponent(val);
    } catch {
      result[key] = val;
    }
  }
  return result;
}

function nowSeconds(): number {
  return Math.floor(Date.now() / 1000);
}

function isAllowedRedirectUri(raw: string, allowLoopback: boolean): boolean {
  let u: URL;
  try {
    u = new URL(raw);
  } catch {
    return false;
  }
  if (u.hash) return false;
  if (u.protocol === "https:") return true;
  if (
    allowLoopback &&
    u.protocol === "http:" &&
    (u.hostname === "127.0.0.1" || u.hostname === "localhost" || u.hostname === "[::1]")
  ) {
    return true;
  }
  return false;
}

function isAllowedResource(resource: string, config: ServerConfig): boolean {
  const clean = resource.replace(/\/+$/, "");
  return clean === config.mcpResourceUrl || clean === config.publicBaseUrl;
}

function parseClientSecretFromRequest(
  req: Request,
): { clientId?: string; clientSecret?: string } {
  const auth = req.header("authorization");
  if (auth && auth.toLowerCase().startsWith("basic ")) {
    const b64 = auth.slice(6).trim();
    try {
      const decoded = Buffer.from(b64, "base64").toString("utf8");
      const sep = decoded.indexOf(":");
      if (sep > 0) {
        return {
          clientId: decodeURIComponent(decoded.slice(0, sep)),
          clientSecret: decodeURIComponent(decoded.slice(sep + 1)),
        };
      }
    } catch {
      return {};
    }
  }
  const body = (req.body ?? {}) as Record<string, unknown>;
  return {
    clientId: typeof body.client_id === "string" ? body.client_id : undefined,
    clientSecret: typeof body.client_secret === "string" ? body.client_secret : undefined,
  };
}

export class OAuthServer {
  private readonly cipher: TokenCipher;
  private readonly usedAuthCodes = new Map<string, number>();
  private readonly revokedTokenIds = new Map<string, number>();

  constructor(
    private readonly config: ServerConfig,
    private readonly identityVerifier: IdentityVerifier,
    private readonly logger: Logger,
  ) {
    this.cipher = new TokenCipher(config.oauthTokenSecret);
  }

  private pruneMap(map: Map<string, number>): void {
    const now = nowSeconds();
    for (const [k, exp] of map.entries()) {
      if (exp <= now) map.delete(k);
    }
    if (map.size > MAX_TRACKED_HASHES) {
      const overflow = map.size - MAX_TRACKED_HASHES;
      let removed = 0;
      for (const k of map.keys()) {
        map.delete(k);
        removed += 1;
        if (removed >= overflow) break;
      }
    }
  }

  private deriveClientSecret(clientIdSeed: string): string {
    return crypto
      .createHmac("sha256", this.config.oauthTokenSecret)
      .update(`client-secret:${clientIdSeed}`, "utf8")
      .digest("base64url");
  }

  getProtectedResourceMetadata(): Record<string, unknown> {
    return {
      resource: this.config.mcpResourceUrl,
      authorization_servers: [this.config.publicBaseUrl],
      scopes_supported: [...SUPPORTED_SCOPES],
      bearer_methods_supported: ["header"],
      resource_name: "Runs Remote MCP Server (Read-Only)",
    };
  }

  getAuthorizationServerMetadata(): Record<string, unknown> {
    const base = this.config.publicBaseUrl;
    return {
      issuer: base,
      authorization_endpoint: `${base}/oauth/authorize`,
      token_endpoint: `${base}/oauth/token`,
      registration_endpoint: `${base}/oauth/register`,
      revocation_endpoint: `${base}/oauth/revoke`,
      response_types_supported: ["code"],
      response_modes_supported: ["query"],
      grant_types_supported: ["authorization_code", "refresh_token"],
      code_challenge_methods_supported: ["S256"],
      token_endpoint_auth_methods_supported: [
        "none",
        "client_secret_post",
        "client_secret_basic",
      ],
      scopes_supported: [...SUPPORTED_SCOPES],
    };
  }

  handleRegisterClient = (req: Request, res: Response): void => {
    const parsed = RegisterClientSchema.safeParse(req.body);
    if (!parsed.success) {
      res.status(400).json({
        error: "invalid_client_metadata",
        error_description: "Metadados de registo OAuth inválidos.",
      });
      return;
    }

    const { redirect_uris, client_name, token_endpoint_auth_method } = parsed.data;
    for (const uri of redirect_uris) {
      if (!isAllowedRedirectUri(uri, this.config.allowLoopbackRedirectUris)) {
        res.status(400).json({
          error: "invalid_redirect_uri",
          error_description: "Cada redirect_uri deve usar HTTPS (ou loopback quando permitido).",
        });
        return;
      }
    }

    const authMethod = token_endpoint_auth_method ?? "none";
    const seed = randomToken(18);
    const issuedSecret = authMethod === "none" ? undefined : this.deriveClientSecret(seed);
    const payload: RegisteredClientPayload = {
      name: client_name ?? "Agente MCP",
      redirectUris: redirect_uris,
      authMethod,
      secretHash: issuedSecret ? sha256Hex(issuedSecret) : undefined,
      createdAt: nowSeconds(),
    };

    const clientId = `rc_${this.cipher.seal("client_id", payload)}`;
    this.logger.info("OAuth client dynamically registered", {
      authMethod,
      redirectCount: redirect_uris.length,
    });

    const responseBody: Record<string, unknown> = {
      client_id: clientId,
      client_id_issued_at: payload.createdAt,
      client_name: payload.name,
      redirect_uris: payload.redirectUris,
      grant_types: ["authorization_code", "refresh_token"],
      response_types: ["code"],
      token_endpoint_auth_method: authMethod,
      scope: "mcp:read agent:write",
    };
    if (issuedSecret) {
      responseBody.client_secret = issuedSecret;
      responseBody.client_secret_expires_at = 0;
    }
    res.status(201).json(responseBody);
  };

  private loadClient(clientId: string): RegisteredClientPayload | null {
    if (!clientId.startsWith("rc_")) return null;
    return this.cipher.unseal<RegisteredClientPayload>("client_id", clientId.slice(3));
  }

  private setConsentCsp(res: Response, nonce: string): void {
    const authOrigin = `https://${this.config.firebaseAuthDomain}`;
    res.setHeader(
      "Content-Security-Policy",
      [
        "default-src 'none'",
        `script-src 'nonce-${nonce}' https://www.gstatic.com https://apis.google.com`,
        `style-src 'nonce-${nonce}'`,
        "img-src 'self' data: https://*.googleusercontent.com",
        `connect-src 'self' https://identitytoolkit.googleapis.com https://securetoken.googleapis.com https://www.googleapis.com ${authOrigin}`,
        `frame-src ${authOrigin} https://accounts.google.com`,
        "form-action 'self'",
        "base-uri 'none'",
        "frame-ancestors 'none'",
      ].join("; "),
    );
    res.setHeader("Cache-Control", "no-store");
    res.setHeader("Pragma", "no-cache");
    res.setHeader("X-Content-Type-Options", "nosniff");
    res.setHeader("Referrer-Policy", "no-referrer");
  }

  handleAuthorizeGet = (req: Request, res: Response): void => {
    const nonce = randomToken(16);
    this.setConsentCsp(res, nonce);

    const responseType = typeof req.query.response_type === "string" ? req.query.response_type : "";
    const clientId = typeof req.query.client_id === "string" ? req.query.client_id : "";
    const redirectUri = typeof req.query.redirect_uri === "string" ? req.query.redirect_uri : "";
    const state = typeof req.query.state === "string" ? req.query.state : undefined;
    const codeChallenge = typeof req.query.code_challenge === "string" ? req.query.code_challenge : "";
    const codeChallengeMethod =
      typeof req.query.code_challenge_method === "string" ? req.query.code_challenge_method : "";
    const rawResource =
      typeof req.query.resource === "string" && req.query.resource.trim().length > 0
        ? req.query.resource.trim()
        : this.config.mcpResourceUrl;

    const client = this.loadClient(clientId);
    if (!client) {
      res
        .status(400)
        .type("html")
        .send(renderErrorPage(nonce, "Cliente inválido", "O client_id fornecido não é válido."));
      return;
    }

    if (!client.redirectUris.includes(redirectUri)) {
      res
        .status(400)
        .type("html")
        .send(
          renderErrorPage(
            nonce,
            "Redirect URI não autorizado",
            "O redirect_uri não corresponde ao registado para este cliente.",
          ),
        );
      return;
    }

    if (responseType !== "code") {
      this.redirectWithError(res, redirectUri, "unsupported_response_type", state);
      return;
    }

    if (codeChallengeMethod !== "S256" || !/^[A-Za-z0-9_-]{43,128}$/.test(codeChallenge)) {
      this.redirectWithError(res, redirectUri, "invalid_request", state);
      return;
    }

    if (!isAllowedResource(rawResource, this.config)) {
      this.redirectWithError(res, redirectUri, "invalid_target", state);
      return;
    }

    const requestedScopeRaw = typeof req.query.scope === "string" ? req.query.scope.trim() : "";
    const requestedTokens = requestedScopeRaw
      ? requestedScopeRaw.split(/\s+/).filter((s) => SUPPORTED_SCOPES.includes(s as (typeof SUPPORTED_SCOPES)[number]))
      : [];
    const scopeSet = new Set<string>(requestedTokens.length > 0 ? requestedTokens : ["mcp:read", "agent:write"]);
    scopeSet.add("mcp:read");
    const scope = [...scopeSet].join(" ");
    const csrfToken = randomToken(24);
    const consentPayload: ConsentSessionPayload = {
      clientId,
      clientName: client.name,
      redirectUri,
      state,
      codeChallenge,
      scope,
      resource: rawResource.replace(/\/+$/, ""),
      csrfHash: sha256Hex(csrfToken),
      exp: nowSeconds() + 600,
    };

    const consentToken = this.cipher.seal("consent_session", consentPayload);
    const secureCookie = this.config.nodeEnv === "production" ? "; Secure" : "";
    res.setHeader(
      "Set-Cookie",
      `${CSRF_COOKIE_NAME}=${encodeURIComponent(csrfToken)}; HttpOnly; SameSite=Lax; Path=/oauth; Max-Age=600${secureCookie}`,
    );

    const redirectOrigin = new URL(redirectUri).origin;
    res
      .status(200)
      .type("html")
      .send(
        renderConsentPage({
          nonce,
          clientName: client.name,
          redirectOrigin,
          scope,
          consentToken,
          csrfToken,
          firebaseWebApiKey: this.config.firebaseWebApiKey,
          firebaseAuthDomain: this.config.firebaseAuthDomain,
          firebaseProjectId: this.config.firebaseProjectId,
        }),
      );
  };

  handleAuthorizeApprove = async (req: Request, res: Response): Promise<void> => {
    const nonce = randomToken(16);
    this.setConsentCsp(res, nonce);

    const body = (req.body ?? {}) as Record<string, unknown>;
    const consentToken = typeof body.consent_token === "string" ? body.consent_token : "";
    const csrfToken = typeof body.csrf_token === "string" ? body.csrf_token : "";
    const decision = typeof body.decision === "string" ? body.decision : "";
    const firebaseIdToken = typeof body.firebase_id_token === "string" ? body.firebase_id_token : "";
    const firebaseRefreshToken =
      typeof body.firebase_refresh_token === "string" ? body.firebase_refresh_token : "";

    const consent = this.cipher.unseal<ConsentSessionPayload>("consent_session", consentToken);
    if (!consent || consent.exp <= nowSeconds()) {
      res
        .status(400)
        .type("html")
        .send(renderErrorPage(nonce, "Sessão expirada", "Reinicia o fluxo de ligação no agente."));
      return;
    }

    const cookies = parseCookies(req.header("cookie"));
    const cookieCsrf = cookies[CSRF_COOKIE_NAME] ?? "";
    if (
      !csrfToken ||
      !cookieCsrf ||
      !constantTimeEqual(cookieCsrf, csrfToken) ||
      !constantTimeEqual(sha256Hex(csrfToken), consent.csrfHash)
    ) {
      res
        .status(403)
        .type("html")
        .send(renderErrorPage(nonce, "Verificação falhou", "Pedido CSRF inválido ou expirado."));
      return;
    }

    if (decision !== "allow") {
      this.redirectWithError(res, consent.redirectUri, "access_denied", consent.state);
      return;
    }

    if (!firebaseIdToken || !firebaseRefreshToken) {
      res
        .status(400)
        .type("html")
        .send(
          renderErrorPage(nonce, "Autenticação necessária", "Inicia sessão com Google antes de autorizar."),
        );
      return;
    }

    let verifiedUid: string;
    let verifiedExp: number;
    try {
      const identity = await this.identityVerifier.verifyIdToken(firebaseIdToken);
      verifiedUid = identity.uid;
      verifiedExp = identity.expiresAtSeconds;
    } catch {
      this.logger.warn("OAuth consent rejected invalid Firebase ID token");
      res
        .status(401)
        .type("html")
        .send(
          renderErrorPage(
            nonce,
            "Sessão inválida",
            "Não foi possível confirmar a tua identidade. Tenta novamente.",
          ),
        );
      return;
    }

    const codePayload: AuthCodePayload = {
      jti: randomToken(16),
      clientId: consent.clientId,
      redirectUri: consent.redirectUri,
      codeChallenge: consent.codeChallenge,
      scope: consent.scope,
      resource: consent.resource,
      uid: verifiedUid,
      idToken: firebaseIdToken,
      idTokenExp: verifiedExp,
      firebaseRefreshToken,
      exp: nowSeconds() + this.config.authCodeTtlSeconds,
    };

    const code = this.cipher.seal("auth_code", codePayload);
    this.logger.info("OAuth authorization code issued", {
      scope: consent.scope,
      uidPrefix: verifiedUid.slice(0, 6),
    });

    const target = new URL(consent.redirectUri);
    target.searchParams.set("code", code);
    if (consent.state) {
      target.searchParams.set("state", consent.state);
    }
    res.redirect(302, target.toString());
  };

  handleToken = async (req: Request, res: Response): Promise<void> => {
    res.setHeader("Cache-Control", "no-store");
    res.setHeader("Pragma", "no-cache");

    const body = (req.body ?? {}) as Record<string, unknown>;
    const grantType = typeof body.grant_type === "string" ? body.grant_type : "";
    const creds = parseClientSecretFromRequest(req);
    const clientId = creds.clientId ?? (typeof body.client_id === "string" ? body.client_id : "");

    const client = this.loadClient(clientId);
    if (!client) {
      res.status(401).json({ error: "invalid_client" });
      return;
    }

    if (client.authMethod !== "none") {
      if (
        !creds.clientSecret ||
        !client.secretHash ||
        !constantTimeEqual(sha256Hex(creds.clientSecret), client.secretHash)
      ) {
        res.status(401).json({ error: "invalid_client" });
        return;
      }
    }

    if (grantType === "authorization_code") {
      await this.exchangeAuthorizationCode(body, clientId, res);
      return;
    }
    if (grantType === "refresh_token") {
      await this.exchangeRefreshToken(body, clientId, res);
      return;
    }

    res.status(400).json({ error: "unsupported_grant_type" });
  };

  private async exchangeAuthorizationCode(
    body: Record<string, unknown>,
    clientId: string,
    res: Response,
  ): Promise<void> {
    const code = typeof body.code === "string" ? body.code : "";
    const redirectUri = typeof body.redirect_uri === "string" ? body.redirect_uri : "";
    const codeVerifier = typeof body.code_verifier === "string" ? body.code_verifier : "";
    const requestedResource =
      typeof body.resource === "string" && body.resource.trim().length > 0
        ? body.resource.trim().replace(/\/+$/, "")
        : undefined;

    const payload = this.cipher.unseal<AuthCodePayload>("auth_code", code);
    if (!payload || payload.exp <= nowSeconds()) {
      res.status(400).json({ error: "invalid_grant" });
      return;
    }

    this.pruneMap(this.usedAuthCodes);
    const jtiHash = sha256Hex(payload.jti);
    if (this.usedAuthCodes.has(jtiHash)) {
      this.logger.warn("Replayed OAuth authorization code rejected");
      res.status(400).json({ error: "invalid_grant" });
      return;
    }

    if (payload.clientId !== clientId || payload.redirectUri !== redirectUri) {
      res.status(400).json({ error: "invalid_grant" });
      return;
    }

    if (!verifyPkceS256(codeVerifier, payload.codeChallenge)) {
      res.status(400).json({ error: "invalid_grant" });
      return;
    }

    if (requestedResource && requestedResource !== payload.resource) {
      res.status(400).json({ error: "invalid_target" });
      return;
    }

    const remainingIdTokenTtl = payload.idTokenExp - nowSeconds();
    if (remainingIdTokenTtl <= 30) {
      res.status(400).json({ error: "invalid_grant" });
      return;
    }

    this.usedAuthCodes.set(jtiHash, payload.exp);
    const tokens = this.mintTokenPair(
      payload.uid,
      payload.idToken,
      payload.firebaseRefreshToken,
      payload.scope,
      payload.resource,
      payload.clientId,
      Math.min(this.config.accessTokenTtlSeconds, remainingIdTokenTtl),
    );

    this.logger.info("OAuth token pair issued via authorization_code", {
      scope: payload.scope,
      uidPrefix: payload.uid.slice(0, 6),
    });
    res.status(200).json(tokens);
  }

  private async exchangeRefreshToken(
    body: Record<string, unknown>,
    clientId: string,
    res: Response,
  ): Promise<void> {
    const refreshToken = typeof body.refresh_token === "string" ? body.refresh_token : "";
    const requestedResource =
      typeof body.resource === "string" && body.resource.trim().length > 0
        ? body.resource.trim().replace(/\/+$/, "")
        : undefined;

    const payload = this.cipher.unseal<RefreshTokenPayload>("refresh_token", refreshToken);
    if (!payload || payload.exp <= nowSeconds()) {
      res.status(400).json({ error: "invalid_grant" });
      return;
    }

    this.pruneMap(this.revokedTokenIds);
    const oldHash = sha256Hex(payload.jti);
    if (this.revokedTokenIds.has(oldHash)) {
      this.logger.warn("Revoked or rotated refresh token rejected");
      res.status(400).json({ error: "invalid_grant" });
      return;
    }

    if (payload.clientId !== clientId) {
      res.status(400).json({ error: "invalid_grant" });
      return;
    }

    if (requestedResource && requestedResource !== payload.resource) {
      res.status(400).json({ error: "invalid_target" });
      return;
    }

    let refreshed;
    try {
      refreshed = await this.identityVerifier.refreshIdToken(payload.firebaseRefreshToken);
    } catch {
      this.logger.warn("Firebase session refresh failed");
      res.status(400).json({ error: "invalid_grant" });
      return;
    }

    if (refreshed.uid !== payload.uid) {
      this.logger.error("Mismatched UID during Firebase token refresh");
      res.status(400).json({ error: "invalid_grant" });
      return;
    }

    // Rotate refresh token
    this.revokedTokenIds.set(oldHash, payload.exp);
    const tokens = this.mintTokenPair(
      refreshed.uid,
      refreshed.idToken,
      refreshed.refreshToken,
      payload.scope,
      payload.resource,
      payload.clientId,
      Math.min(this.config.accessTokenTtlSeconds, refreshed.expiresInSeconds),
    );

    this.logger.info("OAuth token pair rotated via refresh_token", {
      scope: payload.scope,
      uidPrefix: refreshed.uid.slice(0, 6),
    });
    res.status(200).json(tokens);
  }

  handleRevoke = (req: Request, res: Response): void => {
    const body = (req.body ?? {}) as Record<string, unknown>;
    const token = typeof body.token === "string" ? body.token : "";
    if (token) {
      this.pruneMap(this.revokedTokenIds);
      const access = this.cipher.unseal<AccessTokenPayload>("access_token", token);
      if (access) {
        this.revokedTokenIds.set(sha256Hex(access.jti), access.exp);
      }
      const refresh = this.cipher.unseal<RefreshTokenPayload>("refresh_token", token);
      if (refresh) {
        this.revokedTokenIds.set(sha256Hex(refresh.jti), refresh.exp);
      }
      this.logger.info("OAuth token revocation processed");
    }
    res.status(200).json({});
  };

  verifyAccessToken(rawToken: string): AccessTokenPayload | null {
    const payload = this.cipher.unseal<AccessTokenPayload>("access_token", rawToken);
    if (!payload || payload.exp <= nowSeconds()) {
      return null;
    }
    this.pruneMap(this.revokedTokenIds);
    if (this.revokedTokenIds.has(sha256Hex(payload.jti))) {
      return null;
    }
    if (!isAllowedResource(payload.resource, this.config)) {
      return null;
    }
    const scopes = payload.scope.split(/\s+/).filter(Boolean);
    if (!scopes.includes("mcp:read")) {
      return null;
    }
    return payload;
  }

  hasScope(payload: AccessTokenPayload, required: "mcp:read" | "agent:write"): boolean {
    return payload.scope.split(/\s+/).includes(required);
  }

  private mintTokenPair(
    uid: string,
    idToken: string,
    firebaseRefreshToken: string,
    scope: string,
    resource: string,
    clientId: string,
    accessTtl = this.config.accessTokenTtlSeconds,
  ): Record<string, unknown> {
    const now = nowSeconds();
    const accessPayload: AccessTokenPayload = {
      jti: randomToken(16),
      uid,
      idToken,
      scope,
      resource,
      clientId,
      exp: now + accessTtl,
    };
    const refreshPayload: RefreshTokenPayload = {
      jti: randomToken(16),
      uid,
      firebaseRefreshToken,
      scope,
      resource,
      clientId,
      exp: now + this.config.refreshTokenTtlSeconds,
    };
    return {
      token_type: "Bearer",
      access_token: this.cipher.seal("access_token", accessPayload),
      expires_in: accessTtl,
      refresh_token: this.cipher.seal("refresh_token", refreshPayload),
      scope,
    };
  }

  private redirectWithError(
    res: Response,
    redirectUri: string,
    errorCode: string,
    state?: string,
  ): void {
    const target = new URL(redirectUri);
    target.searchParams.set("error", errorCode);
    if (state) {
      target.searchParams.set("state", state);
    }
    res.redirect(302, target.toString());
  }
}
