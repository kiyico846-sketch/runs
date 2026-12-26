export type LogLevel = "INFO" | "WARN" | "ERROR";

const SENSITIVE_KEY_PATTERN =
  /(authorization|token|secret|password|cookie|code_verifier|client_secret|id_token|api_?key|email|credential|auth_code|^code$|bearer)/i;

const BEARER_VALUE_PATTERN = /Bearer\s+[A-Za-z0-9._~+/=-]+/gi;
const JWT_LIKE_PATTERN = /eyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}/g;
const QUERY_SECRET_PATTERN = /([?&](?:token|access_token|refresh_token|id_token|code|key|api_key|apikey|auth)=)[^&\s]+/gi;

export function redactString(input: string): string {
  return input
    .replace(BEARER_VALUE_PATTERN, "Bearer [REDACTED]")
    .replace(JWT_LIKE_PATTERN, "[REDACTED_JWT]")
    .replace(QUERY_SECRET_PATTERN, "$1[REDACTED]");
}

export function redactValue(value: unknown, depth = 0): unknown {
  if (depth > 5) return "[MAX_DEPTH]";
  if (typeof value === "string") return redactString(value);
  if (typeof value === "number" || typeof value === "boolean" || value === null || value === undefined) {
    return value;
  }
  if (Array.isArray(value)) {
    return value.slice(0, 20).map((item) => redactValue(item, depth + 1));
  }
  if (typeof value === "object") {
    const out: Record<string, unknown> = {};
    for (const [k, v] of Object.entries(value as Record<string, unknown>)) {
      if (SENSITIVE_KEY_PATTERN.test(k)) {
        out[k] = "[REDACTED]";
      } else {
        out[k] = redactValue(v, depth + 1);
      }
    }
    return out;
  }
  return "[UNSERIALIZABLE]";
}

export interface Logger {
  info(message: string, meta?: Record<string, unknown>): void;
  warn(message: string, meta?: Record<string, unknown>): void;
  error(message: string, meta?: Record<string, unknown>): void;
}

export function createLogger(sink: (line: string) => void = (line) => console.log(line)): Logger {
  function emit(severity: LogLevel, message: string, meta?: Record<string, unknown>): void {
    const entry: Record<string, unknown> = {
      severity,
      timestamp: new Date().toISOString(),
      message: redactString(message),
    };
    if (meta && Object.keys(meta).length > 0) {
      entry.meta = redactValue(meta);
    }
    sink(JSON.stringify(entry));
  }

  return {
    info: (message, meta) => emit("INFO", message, meta),
    warn: (message, meta) => emit("WARN", message, meta),
    error: (message, meta) => emit("ERROR", message, meta),
  };
}
