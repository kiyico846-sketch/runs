import express, { type NextFunction, type Request, type Response } from "express";
import { StreamableHTTPServerTransport } from "@modelcontextprotocol/sdk/server/streamableHttp.js";
import type { ServerConfig } from "./config.js";
import type { IdentityVerifier } from "./firebaseAuth.js";
import type { RunsDataReader, RunsDataWriter } from "./firestoreClient.js";
import type { Logger } from "./logger.js";
import { createRunsMcpServer } from "./mcpTools.js";
import { OAuthServer, type AccessTokenPayload } from "./oauth.js";
import { createAgentApiRouter } from "./agentApi.js";

const FORBIDDEN_QUERY_CREDENTIAL_KEYS = [
  "token",
  "access_token",
  "refresh_token",
  "id_token",
  "bearer",
  "auth",
  "authorization",
  "api_key",
  "apikey",
  "key",
  "secret",
];

function hasForbiddenQueryCredential(req: Request): boolean {
  for (const rawKey of Object.keys(req.query)) {
    if (FORBIDDEN_QUERY_CREDENTIAL_KEYS.includes(rawKey.toLowerCase())) {
      return true;
    }
  }
  return false;
}

function extractBearerToken(req: Request): string | null {
  const header = req.header("authorization");
  if (!header) return null;
  const match = /^Bearer\s+([^\s]+)$/i.exec(header.trim());
  return match?.[1] ?? null;
}

export interface AppDependencies {
  config: ServerConfig;
  identityVerifier: IdentityVerifier;
  dataReader: RunsDataReader;
  dataWriter: RunsDataWriter;
  logger: Logger;
}

export function createApp(deps: AppDependencies) {
  const { config, identityVerifier, dataReader, dataWriter, logger } = deps;
  const oauthServer = new OAuthServer(config, identityVerifier, logger);
  const app = express();

  app.disable("x-powered-by");
  app.set("trust proxy", true);

  // Baseline security headers & strict CORS allowlist (never wildcard on authenticated endpoints)
  app.use((req: Request, res: Response, next: NextFunction) => {
    res.setHeader("X-Content-Type-Options", "nosniff");
    res.setHeader("Referrer-Policy", "no-referrer");

    const origin = req.header("origin");
    if (origin && config.allowedCorsOrigins.has(origin)) {
      res.setHeader("Access-Control-Allow-Origin", origin);
      res.setHeader("Vary", "Origin");
      res.setHeader("Access-Control-Allow-Headers", "Content-Type, Authorization, Accept, MCP-Protocol-Version");
      res.setHeader("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS");
      if (req.method === "OPTIONS") {
        res.status(204).end();
        return;
      }
    }
    next();
  });

  // Safe request logging without query strings, bodies, headers, or tokens
  app.use((req: Request, res: Response, next: NextFunction) => {
    const start = Date.now();
    res.on("finish", () => {
      if (req.path === "/healthz") return;
      logger.info("HTTP request", {
        method: req.method,
        path: req.path,
        status: res.statusCode,
        durationMs: Date.now() - start,
      });
    });
    next();
  });

  app.use(express.json({ limit: "256kb" }));
  app.use(express.urlencoded({ extended: false, limit: "64kb" }));

  // Health check for Google Cloud Run
  app.get("/healthz", (_req: Request, res: Response) => {
    res.status(200).json({ ok: true, service: "runs-mcp-server" });
  });

  // RFC 9728 Protected Resource Metadata
  const handleProtectedMetadata = (_req: Request, res: Response) => {
    res.setHeader("Cache-Control", "public, max-age=300");
    res.status(200).json(oauthServer.getProtectedResourceMetadata());
  };
  app.get("/.well-known/oauth-protected-resource", handleProtectedMetadata);
  app.get("/.well-known/oauth-protected-resource/mcp", handleProtectedMetadata);

  // RFC 8414 Authorization Server Metadata
  app.get("/.well-known/oauth-authorization-server", (_req: Request, res: Response) => {
    res.setHeader("Cache-Control", "public, max-age=300");
    res.status(200).json(oauthServer.getAuthorizationServerMetadata());
  });

  // OAuth 2.1 Endpoints
  app.post("/oauth/register", oauthServer.handleRegisterClient);
  app.get("/oauth/authorize", oauthServer.handleAuthorizeGet);
  app.post("/oauth/authorize/approve", (req: Request, res: Response, next: NextFunction) => {
    oauthServer.handleAuthorizeApprove(req, res).catch(next);
  });
  app.post("/oauth/token", (req: Request, res: Response, next: NextFunction) => {
    if (hasForbiddenQueryCredential(req)) {
      res.status(400).json({
        error: "invalid_request",
        error_description: "Tokens e credenciais nunca são aceites na query string.",
      });
      return;
    }
    oauthServer.handleToken(req, res).catch(next);
  });
  app.post("/oauth/revoke", (req: Request, res: Response) => {
    if (hasForbiddenQueryCredential(req)) {
      res.status(400).json({
        error: "invalid_request",
        error_description: "Tokens nunca são aceites na query string.",
      });
      return;
    }
    oauthServer.handleRevoke(req, res);
  });

  const buildWwwAuthenticate = (error?: "invalid_token" | "insufficient_scope", scope = "mcp:read"): string => {
    const metadataUrl = `${config.publicBaseUrl}/.well-known/oauth-protected-resource`;
    const parts = [
      `Bearer realm="runs-mcp"`,
      `resource_metadata="${metadataUrl}"`,
      `scope="${scope}"`,
    ];
    if (error) {
      parts.push(`error="${error}"`);
    }
    return parts.join(", ");
  };

  const authenticateBearer = (
    req: Request,
    res: Response,
    requiredScope: "mcp:read" | "agent:write",
  ): AccessTokenPayload | null => {
    if (hasForbiddenQueryCredential(req)) {
      res.setHeader("WWW-Authenticate", buildWwwAuthenticate("invalid_token", requiredScope));
      res.status(400).json({
        error: "invalid_request",
        error_description: "Tokens não são permitidos na query string. Usa Authorization: Bearer.",
      });
      return null;
    }
    const rawToken = extractBearerToken(req);
    if (!rawToken) {
      res.setHeader("WWW-Authenticate", buildWwwAuthenticate(undefined, requiredScope));
      res.status(401).json({
        error: "unauthorized",
        error_description: "Autenticação OAuth 2.1 necessária via Authorization: Bearer.",
      });
      return null;
    }
    const access = oauthServer.verifyAccessToken(rawToken);
    if (!access) {
      res.setHeader("WWW-Authenticate", buildWwwAuthenticate("invalid_token", requiredScope));
      res.status(401).json({
        error: "invalid_token",
        error_description: "Token inválido, expirado ou revogado.",
      });
      return null;
    }
    if (!oauthServer.hasScope(access, requiredScope)) {
      res.setHeader("WWW-Authenticate", buildWwwAuthenticate("insufficient_scope", requiredScope));
      res.status(403).json({
        error: "insufficient_scope",
        error_description: `Escopo necessário: ${requiredScope}.`,
      });
      return null;
    }
    return access;
  };

  // Direct External Agent REST API (/v1/agent/...)
  app.use(
    "/v1/agent",
    createAgentApiRouter({
      dataReader,
      dataWriter,
      logger,
      authenticate: authenticateBearer,
    }),
  );

  // Remote Streamable HTTP MCP Endpoint (/mcp)
  app.all("/mcp", async (req: Request, res: Response, next: NextFunction) => {
    try {
      if (hasForbiddenQueryCredential(req)) {
        res.setHeader("WWW-Authenticate", buildWwwAuthenticate("invalid_token"));
        res.status(400).json({
          jsonrpc: "2.0",
          error: {
            code: -32600,
            message: "Tokens não são permitidos na query string. Usa o cabeçalho Authorization: Bearer.",
          },
          id: null,
        });
        return;
      }

      const rawToken = extractBearerToken(req);
      if (!rawToken) {
        res.setHeader("WWW-Authenticate", buildWwwAuthenticate());
        res.status(401).json({
          error: "unauthorized",
          error_description: "Autenticação OAuth 2.1 necessária via Authorization: Bearer.",
        });
        return;
      }

      const access = oauthServer.verifyAccessToken(rawToken);
      if (!access) {
        res.setHeader("WWW-Authenticate", buildWwwAuthenticate("invalid_token"));
        res.status(401).json({
          error: "invalid_token",
          error_description: "Token inválido, expirado ou revogado.",
        });
        return;
      }

      if (req.method !== "POST") {
        // Stateless Streamable HTTP server does not keep SSE sessions open on GET/DELETE
        res.setHeader("Allow", "POST");
        res.status(405).json({
          jsonrpc: "2.0",
          error: { code: -32000, message: "Método não suportado neste servidor stateless. Usa POST /mcp." },
          id: null,
        });
        return;
      }

      const server = createRunsMcpServer(
        dataReader,
        { uid: access.uid, firebaseIdToken: access.idToken },
        logger,
      );
      const transport = new StreamableHTTPServerTransport({
        sessionIdGenerator: undefined,
        enableJsonResponse: true,
      });

      res.on("close", () => {
        void transport.close();
        void server.close();
      });

      await server.connect(transport);
      await transport.handleRequest(req, res, req.body);
    } catch (err) {
      next(err);
    }
  });

  // 404 fallback
  app.use((_req: Request, res: Response) => {
    res.status(404).json({ error: "not_found" });
  });

  // Global safe error handler (no stack traces or internal details leaked)
  app.use((err: unknown, _req: Request, res: Response, _next: NextFunction) => {
    if (err instanceof SyntaxError && "body" in err) {
      res.status(400).json({ error: "invalid_json" });
      return;
    }
    logger.error("Unhandled request error", {
      errorName: err instanceof Error ? err.name : "UnknownError",
    });
    if (!res.headersSent) {
      res.status(500).json({ error: "internal_error" });
    }
  });

  return { app, oauthServer };
}
