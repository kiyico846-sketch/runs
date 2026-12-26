import crypto from "node:crypto";

export type TokenPurpose =
  | "access_token"
  | "refresh_token"
  | "auth_code"
  | "client_id"
  | "consent_session"
  | "csrf";

export function deriveKey(masterSecret: string, purpose: TokenPurpose): Buffer {
  const key = crypto.hkdfSync(
    "sha256",
    Buffer.from(masterSecret, "utf8"),
    Buffer.from("runs-mcp-oauth-v1", "utf8"),
    Buffer.from(purpose, "utf8"),
    32,
  );
  return Buffer.from(key);
}

export function constantTimeEqual(a: string, b: string): boolean {
  const bufA = Buffer.from(a, "utf8");
  const bufB = Buffer.from(b, "utf8");
  if (bufA.length !== bufB.length) {
    return false;
  }
  return crypto.timingSafeEqual(bufA, bufB);
}

export function sha256Hex(value: string): string {
  return crypto.createHash("sha256").update(value, "utf8").digest("hex");
}

export function randomToken(bytes = 24): string {
  return crypto.randomBytes(bytes).toString("base64url");
}

export function verifyPkceS256(codeVerifier: string, codeChallenge: string): boolean {
  // RFC 7636: code_verifier must be 43..128 chars from unreserved set
  if (!/^[A-Za-z0-9._~-]{43,128}$/.test(codeVerifier)) {
    return false;
  }
  if (!/^[A-Za-z0-9_-]{43,128}$/.test(codeChallenge)) {
    return false;
  }
  const computed = crypto.createHash("sha256").update(codeVerifier, "ascii").digest("base64url");
  return constantTimeEqual(computed, codeChallenge);
}

export class TokenCipher {
  private readonly keys = new Map<TokenPurpose, Buffer>();

  constructor(private readonly masterSecret: string) {
    if (masterSecret.length < 32) {
      throw new Error("TokenCipher requires a secret of at least 32 characters.");
    }
  }

  private getKey(purpose: TokenPurpose): Buffer {
    let existing = this.keys.get(purpose);
    if (!existing) {
      existing = deriveKey(this.masterSecret, purpose);
      this.keys.set(purpose, existing);
    }
    return existing;
  }

  seal<T extends object>(purpose: TokenPurpose, payload: T): string {
    const iv = crypto.randomBytes(12);
    const cipher = crypto.createCipheriv("aes-256-gcm", this.getKey(purpose), iv);
    cipher.setAAD(Buffer.from(purpose, "utf8"));
    const plaintext = Buffer.from(JSON.stringify(payload), "utf8");
    const ciphertext = Buffer.concat([cipher.update(plaintext), cipher.final()]);
    const tag = cipher.getAuthTag();
    return `${iv.toString("base64url")}.${ciphertext.toString("base64url")}.${tag.toString("base64url")}`;
  }

  unseal<T>(purpose: TokenPurpose, token: string): T | null {
    if (!token || token.length > 16_384) return null;
    const parts = token.split(".");
    if (parts.length !== 3) return null;
    const [ivB64, ctB64, tagB64] = parts;
    if (!ivB64 || !ctB64 || !tagB64) return null;
    try {
      const iv = Buffer.from(ivB64, "base64url");
      const ct = Buffer.from(ctB64, "base64url");
      const tag = Buffer.from(tagB64, "base64url");
      if (iv.length !== 12 || tag.length !== 16) return null;
      const decipher = crypto.createDecipheriv("aes-256-gcm", this.getKey(purpose), iv);
      decipher.setAAD(Buffer.from(purpose, "utf8"));
      decipher.setAuthTag(tag);
      const plaintext = Buffer.concat([decipher.update(ct), decipher.final()]);
      return JSON.parse(plaintext.toString("utf8")) as T;
    } catch {
      return null;
    }
  }
}

export function escapeHtml(input: string): string {
  return input
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#39;");
}
