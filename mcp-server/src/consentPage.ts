import { escapeHtml } from "./crypto.js";

export interface ConsentPageProps {
  nonce: string;
  clientName: string;
  redirectOrigin: string;
  scope: string;
  consentToken: string;
  csrfToken: string;
  firebaseWebApiKey: string;
  firebaseAuthDomain: string;
  firebaseProjectId: string;
}

export function renderConsentPage(props: ConsentPageProps): string {
  const safeClientName = escapeHtml(props.clientName || "Cliente MCP");
  const safeRedirectOrigin = escapeHtml(props.redirectOrigin);
  const safeScope = escapeHtml(props.scope);
  const safeConsentToken = escapeHtml(props.consentToken);
  const safeCsrfToken = escapeHtml(props.csrfToken);

  const firebaseConfigJson = JSON.stringify({
    apiKey: props.firebaseWebApiKey,
    authDomain: props.firebaseAuthDomain,
    projectId: props.firebaseProjectId,
  }).replaceAll("<", "\\u003c");

  return `<!DOCTYPE html>
<html lang="pt">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>Autorizar acesso — Runs MCP</title>
  <style nonce="${escapeHtml(props.nonce)}">
    :root {
      color-scheme: light dark;
      --bg: #eef3f9;
      --surface: #ffffff;
      --surface-subtle: #f5f8fc;
      --text: #0f1b2d;
      --muted: #4b5c74;
      --border: #d5e0ec;
      --primary: #0b6ef3;
      --primary-hover: #0857c5;
      --danger: #b42318;
      --ok: #067647;
    }
    @media (prefers-color-scheme: dark) {
      :root {
        --bg: #0c1524;
        --surface: #132035;
        --surface-subtle: #192942;
        --text: #ecf3fc;
        --muted: #9eb0c9;
        --border: #263954;
        --primary: #3b8ef7;
        --primary-hover: #5aa1fa;
        --danger: #f97066;
        --ok: #32d583;
      }
    }
    * { box-sizing: border-box; }
    body {
      margin: 0;
      font-family: system-ui, -apple-system, "Segoe UI", Roboto, sans-serif;
      background: linear-gradient(160deg, var(--bg) 0%, var(--surface-subtle) 100%);
      color: var(--text);
      min-height: 100vh;
      display: flex;
      align-items: center;
      justify-content: center;
      padding: 20px;
    }
    .card {
      width: 100%;
      max-width: 440px;
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: 20px;
      padding: 28px;
      box-shadow: 0 20px 45px rgba(9, 25, 48, 0.12);
    }
    .badge {
      display: inline-block;
      font-size: 12px;
      font-weight: 600;
      letter-spacing: 0.04em;
      text-transform: uppercase;
      color: var(--primary);
      background: color-mix(in srgb, var(--primary) 12%, transparent);
      padding: 4px 10px;
      border-radius: 999px;
      margin-bottom: 12px;
    }
    h1 {
      font-size: 22px;
      margin: 0 0 8px;
      line-height: 1.25;
    }
    p {
      margin: 0 0 16px;
      font-size: 14px;
      line-height: 1.5;
      color: var(--muted);
    }
    .info-box {
      background: var(--surface-subtle);
      border: 1px solid var(--border);
      border-radius: 14px;
      padding: 14px 16px;
      margin-bottom: 18px;
      font-size: 13px;
    }
    .info-box strong { color: var(--text); }
    ul {
      margin: 8px 0 0;
      padding-left: 18px;
      color: var(--text);
      font-size: 13px;
      line-height: 1.6;
    }
    .btn {
      width: 100%;
      border: none;
      border-radius: 12px;
      padding: 12px 16px;
      font-size: 15px;
      font-weight: 600;
      cursor: pointer;
      transition: background 0.15s ease, opacity 0.15s ease;
    }
    .btn-primary {
      background: var(--primary);
      color: #fff;
      margin-bottom: 10px;
    }
    .btn-primary:hover:not(:disabled) { background: var(--primary-hover); }
    .btn-primary:disabled { opacity: 0.55; cursor: not-allowed; }
    .btn-secondary {
      background: transparent;
      color: var(--muted);
      border: 1px solid var(--border);
    }
    .status {
      margin: 12px 0;
      font-size: 13px;
      min-height: 20px;
    }
    .status.ok { color: var(--ok); }
    .status.err { color: var(--danger); }
    .small {
      font-size: 12px;
      color: var(--muted);
      text-align: center;
      margin-top: 14px;
    }
    .hidden { display: none; }
  </style>
</head>
<body>
  <main class="card">
    <span class="badge">Runs · OAuth 2.1</span>
    <h1>Ligar ${safeClientName} à tua conta Runs</h1>
    <p>Este agente pede acesso aos teus dados sincronizados no Firebase e, quando autorizado com <code>agent:write</code>, controlo do mascote/coach em segundo plano.</p>

    <div class="info-box">
      <div><strong>Cliente:</strong> ${safeClientName}</div>
      <div><strong>Destino OAuth:</strong> ${safeRedirectOrigin}</div>
      <div><strong>Âmbito:</strong> <code>${safeScope}</code></div>
      <ul>
        <li>Perfil, mascote e janela de sono (leitura)</li>
        <li>Metas, hábitos, foco e horários (leitura)</li>
        <li>Mudar humor, piscar/sorrir e mostrar balões no mascote</li>
        <li>Disparar avisos de infração e criar metas/restrições (sem apagar regras)</li>
      </ul>
    </div>

    <button id="google-btn" type="button" class="btn btn-primary">Entrar com Google</button>
    <div id="signed-in-info" class="info-box hidden">
      Sessão iniciada como <strong id="user-label"></strong>.
    </div>
    <div id="status" class="status" role="status" aria-live="polite"></div>

    <form id="consent-form" method="post" action="/oauth/authorize/approve">
      <input type="hidden" name="consent_token" value="${safeConsentToken}">
      <input type="hidden" name="csrf_token" value="${safeCsrfToken}">
      <input type="hidden" id="firebase-id-token" name="firebase_id_token" value="">
      <input type="hidden" id="firebase-refresh-token" name="firebase_refresh_token" value="">
      <button id="allow-btn" type="submit" name="decision" value="allow" class="btn btn-primary hidden" disabled>
        Autorizar acesso de leitura
      </button>
      <button type="submit" name="decision" value="deny" class="btn btn-secondary">
        Cancelar
      </button>
    </form>

    <p class="small">Os teus dados permanecem protegidos pelas regras de segurança do utilizador no Firestore.</p>
  </main>

  <script id="firebase-config" type="application/json" nonce="${escapeHtml(props.nonce)}">${firebaseConfigJson}</script>
  <script type="module" nonce="${escapeHtml(props.nonce)}">
    import { initializeApp } from "https://www.gstatic.com/firebasejs/11.0.1/firebase-app.js";
    import { getAuth, GoogleAuthProvider, signInWithPopup } from "https://www.gstatic.com/firebasejs/11.0.1/firebase-auth.js";

    const statusEl = document.getElementById("status");
    const googleBtn = document.getElementById("google-btn");
    const allowBtn = document.getElementById("allow-btn");
    const signedInInfo = document.getElementById("signed-in-info");
    const userLabel = document.getElementById("user-label");
    const idTokenInput = document.getElementById("firebase-id-token");
    const refreshTokenInput = document.getElementById("firebase-refresh-token");

    function setStatus(text, isError) {
      statusEl.textContent = text;
      statusEl.className = "status " + (isError ? "err" : "ok");
    }

    try {
      const cfg = JSON.parse(document.getElementById("firebase-config").textContent || "{}");
      if (!cfg.apiKey) {
        googleBtn.disabled = true;
        setStatus("Configuração Firebase Web incompleta no servidor.", true);
      } else {
        const app = initializeApp(cfg);
        const auth = getAuth(app);
        const provider = new GoogleAuthProvider();
        provider.setCustomParameters({ prompt: "select_account" });

        googleBtn.addEventListener("click", async () => {
          googleBtn.disabled = true;
          setStatus("A abrir autenticação Google...", false);
          try {
            const cred = await signInWithPopup(auth, provider);
            const idToken = await cred.user.getIdToken(true);
            const refreshToken = cred.user.refreshToken || "";
            if (!idToken || !refreshToken) {
              throw new Error("Não foi possível obter a sessão completa.");
            }
            idTokenInput.value = idToken;
            refreshTokenInput.value = refreshToken;
            userLabel.textContent = cred.user.email || cred.user.displayName || "Conta Google";
            signedInInfo.classList.remove("hidden");
            googleBtn.classList.add("hidden");
            allowBtn.classList.remove("hidden");
            allowBtn.disabled = false;
            setStatus("Sessão verificada. Podes autorizar o acesso apenas de leitura.", false);
          } catch (err) {
            googleBtn.disabled = false;
            setStatus("Falha no início de sessão Google. Tenta novamente.", true);
          }
        });
      }
    } catch {
      googleBtn.disabled = true;
      setStatus("Erro ao inicializar autenticação.", true);
    }
  </script>
</body>
</html>`;
}

export function renderErrorPage(nonce: string, title: string, message: string): string {
  return `<!DOCTYPE html>
<html lang="pt">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>${escapeHtml(title)} — Runs MCP</title>
  <style nonce="${escapeHtml(nonce)}">
    body {
      font-family: system-ui, -apple-system, sans-serif;
      background: #eef3f9;
      color: #0f1b2d;
      display: flex;
      align-items: center;
      justify-content: center;
      min-height: 100vh;
      margin: 0;
      padding: 20px;
    }
    .card {
      max-width: 420px;
      background: #fff;
      border: 1px solid #d5e0ec;
      border-radius: 16px;
      padding: 24px;
    }
    h1 { font-size: 20px; margin: 0 0 8px; }
    p { font-size: 14px; color: #4b5c74; margin: 0; line-height: 1.5; }
  </style>
</head>
<body>
  <main class="card">
    <h1>${escapeHtml(title)}</h1>
    <p>${escapeHtml(message)}</p>
  </main>
</body>
</html>`;
}
