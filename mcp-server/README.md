# Runs Remote MCP Server (Cloud Run + OAuth 2.1)

Servidor MCP remoto compatível com **Streamable HTTP** (`/mcp`), alojável no **Google Cloud Run** (`europe-west2`), protegido por **OAuth 2.1 multi-utilizador** (RFC 9728, RFC 8414, RFC 7591, RFC 8707 e PKCE `S256`) e com ferramentas **apenas de leitura** baseadas no esquema real do Firestore da app **Runs**.

> **Estado de publicação:** O serviço ainda **não** foi publicado no Google Cloud Run a partir deste ambiente porque o CLI `gcloud` não está instalado aqui. Execute os comandos abaixo para publicar e obter a URL HTTPS real.

---

## Segurança e Isolamento de Dados

- **Sem bypass de `firestore.rules`:** `firebase-admin/auth` (via Application Default Credentials do Cloud Run, sem chave privada JSON) é usado apenas para verificar criptograficamente os Firebase ID Tokens. As leituras no Firestore usam a **Firestore REST API** com o próprio ID Token do utilizador autenticado contra a base nomeada `ai-studio-android-runs-a875f726-0ad8-4506-bfa8-3f585149c38d`, garantindo cumprimento nativo de `request.auth.uid == userId`.
- **Sem tokens na URL:** Tokens na query string (`?token=`, `?access_token=`, etc.) são rejeitados com HTTP `400`.
- **Encriptação autenticada:** Códigos e tokens OAuth usam `AES-256-GCM` com chave lida de `OAUTH_TOKEN_SECRET` (Google Secret Manager).
- **Apenas leitura no `/mcp` e escrita protegida no `/v1/agent`:** O endpoint `/mcp` mantém todas as 10 ferramentas apenas de leitura (`mcp:read`). O controlo em segundo plano do mascote e ações do Coach estão disponíveis na API REST `/v1/agent/...` com escopo dedicado `agent:write`, continuando a respeitar integralmente as `firestore.rules` (sem apagar restrições).
- **Registos limpos:** O logger oculta automaticamente tokens, cabeçalhos `Authorization`, segredos e e-mails.

---

## Ferramentas MCP Disponíveis (10 — Apenas Leitura, escopo `mcp:read`)

| Ferramenta | Fonte no Firestore (`/users/{uid}/...`) |
| :--- | :--- |
| `get_user_profile` | Documento `/users/{uid}` |
| `get_user_context` | Agregação (`profile`, `goals`, `habits`, `focus_sessions`, `restrictions`, `schedules`) |
| `list_goals` | `goals` |
| `list_habits` | `habits` |
| `list_habit_checkins` | `habit_checkins` |
| `list_focus_sessions` | `focus_sessions` |
| `get_progress_summary` | Agregação (`goals`, `habits`, `habit_checkins`, `focus_sessions`) |
| `list_restrictions` | `restrictions` |
| `list_schedules` | `schedules` |
| `list_mcp_activity` | `mcp_messages` e/ou `coach_commands` |

---

## API REST Direta do Agente Coach (`/v1/agent/...`)

Permite que um agente externo assuma o papel do Coach Runs em segundo plano através do mascote sobreposto (acordando-o automaticamente mesmo quando oculto em outros apps):

| Método | Endpoint | Escopo | Descrição |
| :--- | :--- | :--- | :--- |
| `GET` | `/v1/agent/context?recentDays=7` | `mcp:read` | Lê perfil, metas, hábitos, foco, restrições e horários |
| `GET` | `/v1/agent/mascot` | `mcp:read` | Lê estado e últimas mensagens/comandos do mascote |
| `POST` | `/v1/agent/mascot/mood` | `agent:write` | Muda humor (`11` emoções) e expressão (`none`, `blink`, `smile`, `wink`, `wave`, `alert_pulse`), com balão opcional |
| `POST` | `/v1/agent/mascot/message` | `agent:write` | Grava em `mcp_messages` e exibe balão curto no mascote sobreposto |
| `POST` | `/v1/agent/mascot/alert` | `agent:write` | Dispara aviso (`TRIGGER_WARNING`) ou bloqueio imediato (`BLOCK_NOW`) com pulso de alerta |
| `POST` | `/v1/agent/actions` | `agent:write` | Executa ações: `START_FOCUS`, `TRIGGER_SLEEP`, `ADD_GOAL`, `ADD_RESTRICTION` |

> Todas as chamadas exigem `Authorization: Bearer <access_token>`. Tokens apenas com `mcp:read` recebem `403 insufficient_scope` nos endpoints `POST`.

---

## Como Executar Testes Localmente

```bash
npm --prefix mcp-server ci
npm --prefix mcp-server test
```

---

## Como Publicar no Google Cloud Run (`europe-west2`)

1. **Defina as variáveis do projeto:**
   ```bash
   PROJECT_ID="gen-lang-client-0976029784"
   REGION="europe-west2"
   SERVICE="runs-mcp-server"
   SA_NAME="runs-mcp-runner"
   ```

2. **Ative as APIs necessárias:**
   ```bash
   gcloud services enable run.googleapis.com secretmanager.googleapis.com cloudbuild.googleapis.com artifactregistry.googleapis.com --project="$PROJECT_ID"
   ```

3. **Crie uma conta de serviço dedicada com permissões mínimas (sem chave privada):**
   ```bash
   gcloud iam service-accounts create "$SA_NAME" \
     --display-name="Runs MCP Server Runner" \
     --project="$PROJECT_ID"
   ```

4. **Guarde `OAUTH_TOKEN_SECRET` no Secret Manager e conceda acesso apenas a esta conta:**
   ```bash
   openssl rand -base64 48 | tr -d '\n' | gcloud secrets create runs-mcp-oauth-secret \
     --data-file=- \
     --replication-policy="automatic" \
     --project="$PROJECT_ID"

   gcloud secrets add-iam-policy-binding runs-mcp-oauth-secret \
     --member="serviceAccount:${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com" \
     --role="roles/secretmanager.secretAccessor" \
     --project="$PROJECT_ID"
   ```

5. **Guarde a chave Web pública do Firebase (obtenha em Firebase Console → Project Settings → General → Web API Key):**
   ```bash
   read -r -s -p "FIREBASE_WEB_API_KEY: " FIREBASE_WEB_API_KEY; echo
   ```

6. **Faça o deploy inicial no Cloud Run:**
   ```bash
   gcloud run deploy "$SERVICE" \
     --source ./mcp-server \
     --region "$REGION" \
     --project "$PROJECT_ID" \
     --service-account="${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com" \
     --allow-unauthenticated \
     --max-instances=1 \
     --set-secrets="OAUTH_TOKEN_SECRET=runs-mcp-oauth-secret:latest" \
     --set-env-vars="NODE_ENV=production,FIREBASE_PROJECT_ID=${PROJECT_ID},FIRESTORE_DATABASE_ID=ai-studio-android-runs-a875f726-0ad8-4506-bfa8-3f585149c38d,FIREBASE_AUTH_DOMAIN=${PROJECT_ID}.firebaseapp.com,FIREBASE_WEB_API_KEY=${FIREBASE_WEB_API_KEY},PUBLIC_BASE_URL=https://placeholder-replace-after-first-deploy.invalid"
   ```
   *(Nota: `--allow-unauthenticated` no Cloud Run permite apenas que o tráfego HTTPS chegue ao contentor; o endpoint `/mcp` exige sempre autenticação OAuth 2.1 válida e devolve `401 Unauthorized` sem token.)*

7. **Atualize `PUBLIC_BASE_URL` com a URL HTTPS real atribuída pelo Cloud Run:**
   ```bash
   SERVICE_URL=$(gcloud run services describe "$SERVICE" --region="$REGION" --project="$PROJECT_ID" --format="value(status.url)")
   gcloud run services update "$SERVICE" \
     --region="$REGION" \
     --project="$PROJECT_ID" \
     --update-env-vars="PUBLIC_BASE_URL=${SERVICE_URL}"
   echo "Endpoint MCP: ${SERVICE_URL}/mcp"
   ```

8. **Autorize o domínio no Firebase Console:**
   - Abra **Firebase Console → Authentication → Settings → Authorized domains**.
   - Adicione o hostname da `SERVICE_URL` (sem `https://` nem `/mcp`).

---

## Como Ligar no Manus Agent (OAuth 2.1)

1. No Manus, abra **Connectors / Add Connectors → Create / Custom MCP**.
2. Preencha o nome (ex.: `Runs Coach Read-Only`).
3. Em **MCP Server URL**, introduza exatamente:
   ```text
   https://<SEU_SERVICO_CLOUD_RUN>.run.app/mcp
   ```
   *(Sem tokens ou query strings na URL.)*
4. Como o servidor implementa **OAuth 2.1 com descoberta automática (RFC 9728 / RFC 8414) e Dynamic Client Registration (RFC 7591)**, deixe `Client ID`, `Client Secret` e cabeçalhos `Authorization` manuais em branco.
5. Guarde e clique em **Connect**. Na janela do navegador, inicie sessão com a sua conta Google associada ao **Runs** e clique em **Autorizar acesso de leitura**.
6. A partir desse momento, o Manus enviará automaticamente `Authorization: Bearer <access_token>` em cada chamada e renovará a sessão com `refresh_token`.

---

## Limitações Conhecidas

- **Eventos locais do dispositivo Android:** Bloqueios em tempo real da VPN (`DOMAIN_BLOCKED` / `APP_BLOCKED`) estão guardados localmente em Room no telemóvel e não são sincronizados no Firestore, por isso não aparecem neste servidor remoto.
- **Cache em memória para códigos de uso único e revogação:** Para garantir proteção estrita contra reutilização de códigos e revogação imediata sem alterar as regras do Firestore, o deploy inicial recomenda `--max-instances=1`. Para escalar para múltiplas instâncias, ligue um armazenamento partilhado server-side (ex.: Memorystore/Redis).
- **Fluxo `GET /mcp`:** Como o servidor Streamable HTTP é stateless, pedidos `GET` sem autenticação devolvem `401` com `WWW-Authenticate` (descoberta OAuth), e `GET`/`DELETE` autenticados devolvem `405 Method Not Allowed` (`Allow: POST`).
