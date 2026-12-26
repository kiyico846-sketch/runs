import { applicationDefault, getApps, initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";

export interface VerifiedIdentity {
  uid: string;
  email?: string;
  name?: string;
  expiresAtSeconds: number;
}

export interface RefreshedFirebaseSession {
  idToken: string;
  refreshToken: string;
  uid: string;
  expiresInSeconds: number;
}

export interface IdentityVerifier {
  verifyIdToken(idToken: string): Promise<VerifiedIdentity>;
  refreshIdToken(refreshToken: string): Promise<RefreshedFirebaseSession>;
}

/**
 * Verificador real usando firebase-admin/auth com Application Default Credentials (Cloud Run).
 * Não utiliza chave privada de service account nem acede ao Firestore com privilégios de admin.
 */
export class FirebaseIdentityVerifier implements IdentityVerifier {
  constructor(
    private readonly projectId: string,
    private readonly webApiKey: string,
    private readonly fetchImpl: typeof fetch = fetch,
  ) {
    if (getApps().length === 0) {
      initializeApp({
        credential: applicationDefault(),
        projectId: this.projectId,
      });
    }
  }

  async verifyIdToken(idToken: string): Promise<VerifiedIdentity> {
    const decoded = await getAuth().verifyIdToken(idToken, true);
    if (!decoded.uid) {
      throw new Error("Token without UID.");
    }
    return {
      uid: decoded.uid,
      email: decoded.email,
      name: typeof decoded.name === "string" ? decoded.name : undefined,
      expiresAtSeconds: decoded.exp,
    };
  }

  async refreshIdToken(refreshToken: string): Promise<RefreshedFirebaseSession> {
    if (!this.webApiKey) {
      throw new Error("FIREBASE_WEB_API_KEY is required to refresh Firebase sessions.");
    }
    const url = `https://securetoken.googleapis.com/v1/token?key=${encodeURIComponent(this.webApiKey)}`;
    const body = new URLSearchParams({
      grant_type: "refresh_token",
      refresh_token: refreshToken,
    });
    const res = await this.fetchImpl(url, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: body.toString(),
    });
    if (!res.ok) {
      throw new Error(`Firebase token refresh rejected (${res.status}).`);
    }
    const json = (await res.json()) as {
      id_token?: string;
      refresh_token?: string;
      user_id?: string;
      expires_in?: string;
    };
    if (!json.id_token || !json.refresh_token || !json.user_id) {
      throw new Error("Incomplete Firebase token refresh response.");
    }
    const expSec = Number.parseInt(json.expires_in ?? "3600", 10);
    return {
      idToken: json.id_token,
      refreshToken: json.refresh_token,
      uid: json.user_id,
      expiresInSeconds: Number.isFinite(expSec) && expSec > 0 ? Math.min(expSec, 3600) : 3600,
    };
  }
}
