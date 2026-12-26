import { z } from "zod";

const EnvSchema = z.object({
  NODE_ENV: z.enum(["development", "test", "production"]).default("production"),
  PORT: z.coerce.number().int().min(1).max(65535).default(8080),
  PUBLIC_BASE_URL: z.string().trim().default(""),
  FIREBASE_PROJECT_ID: z.string().trim().min(1).default("gen-lang-client-0976029784"),
  FIRESTORE_DATABASE_ID: z
    .string()
    .trim()
    .min(1)
    .default("ai-studio-android-runs-a875f726-0ad8-4506-bfa8-3f585149c38d"),
  FIREBASE_WEB_API_KEY: z.string().trim().default(""),
  FIREBASE_AUTH_DOMAIN: z.string().trim().default(""),
  GOOGLE_WEB_CLIENT_ID: z.string().trim().default(""),
  OAUTH_TOKEN_SECRET: z.string().trim().default(""),
  ALLOWED_CORS_ORIGINS: z.string().trim().default(""),
  ACCESS_TOKEN_TTL_SECONDS: z.coerce.number().int().min(300).max(3600).default(3600),
  REFRESH_TOKEN_TTL_SECONDS: z.coerce.number().int().min(3600).max(7_776_000).default(2_592_000),
  AUTH_CODE_TTL_SECONDS: z.coerce.number().int().min(30).max(300).default(120),
  ALLOW_LOOPBACK_REDIRECT_URIS: z
    .enum(["true", "false"])
    .default("true")
    .transform((v) => v === "true"),
});

export interface ServerConfig {
  nodeEnv: "development" | "test" | "production";
  port: number;
  publicBaseUrl: string;
  mcpResourceUrl: string;
  firebaseProjectId: string;
  firestoreDatabaseId: string;
  firebaseWebApiKey: string;
  firebaseAuthDomain: string;
  googleWebClientId: string;
  oauthTokenSecret: string;
  allowedCorsOrigins: Set<string>;
  accessTokenTtlSeconds: number;
  refreshTokenTtlSeconds: number;
  authCodeTtlSeconds: number;
  allowLoopbackRedirectUris: boolean;
}

export function loadConfig(env: NodeJS.ProcessEnv = process.env): ServerConfig {
  const parsed = EnvSchema.parse(env);
  const isProd = parsed.NODE_ENV === "production";

  let normalizedBase = parsed.PUBLIC_BASE_URL.replace(/\/+$/, "");
  if (isProd) {
    if (!normalizedBase) {
      throw new Error("PUBLIC_BASE_URL must be configured with an HTTPS URL in production.");
    }
    let url: URL;
    try {
      url = new URL(normalizedBase);
    } catch {
      throw new Error("PUBLIC_BASE_URL is not a valid URL.");
    }
    if (url.protocol !== "https:") {
      throw new Error("PUBLIC_BASE_URL must use HTTPS in production.");
    }
    if (url.hostname === "localhost" || url.hostname === "127.0.0.1" || url.hostname === "::1") {
      throw new Error("PUBLIC_BASE_URL must not point to localhost/loopback in production.");
    }
    if (url.search || url.hash) {
      throw new Error("PUBLIC_BASE_URL must not contain query strings or fragments.");
    }
    normalizedBase = url.origin + url.pathname.replace(/\/+$/, "");
  } else if (!normalizedBase) {
    normalizedBase = `http://127.0.0.1:${parsed.PORT}`;
  }

  if (parsed.OAUTH_TOKEN_SECRET.length < 32) {
    throw new Error("OAUTH_TOKEN_SECRET must be set and at least 32 characters long.");
  }

  if (isProd && !parsed.FIREBASE_WEB_API_KEY) {
    throw new Error("FIREBASE_WEB_API_KEY must be set in production for OAuth Google Sign-In and token refresh.");
  }

  const allowedCorsOrigins = new Set(
    parsed.ALLOWED_CORS_ORIGINS.split(",")
      .map((s) => s.trim())
      .filter((s) => s.length > 0)
      .map((origin) => {
        const u = new URL(origin);
        if (isProd && u.protocol !== "https:") {
          throw new Error("ALLOWED_CORS_ORIGINS entries must use HTTPS in production.");
        }
        return u.origin;
      }),
  );

  const authDomain = parsed.FIREBASE_AUTH_DOMAIN || `${parsed.FIREBASE_PROJECT_ID}.firebaseapp.com`;

  return {
    nodeEnv: parsed.NODE_ENV,
    port: parsed.PORT,
    publicBaseUrl: normalizedBase,
    mcpResourceUrl: `${normalizedBase}/mcp`,
    firebaseProjectId: parsed.FIREBASE_PROJECT_ID,
    firestoreDatabaseId: parsed.FIRESTORE_DATABASE_ID,
    firebaseWebApiKey: parsed.FIREBASE_WEB_API_KEY,
    firebaseAuthDomain: authDomain,
    googleWebClientId: parsed.GOOGLE_WEB_CLIENT_ID,
    oauthTokenSecret: parsed.OAUTH_TOKEN_SECRET,
    allowedCorsOrigins,
    accessTokenTtlSeconds: parsed.ACCESS_TOKEN_TTL_SECONDS,
    refreshTokenTtlSeconds: parsed.REFRESH_TOKEN_TTL_SECONDS,
    authCodeTtlSeconds: parsed.AUTH_CODE_TTL_SECONDS,
    allowLoopbackRedirectUris: parsed.ALLOW_LOOPBACK_REDIRECT_URIS,
  };
}
