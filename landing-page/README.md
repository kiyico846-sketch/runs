# Landing Page — Runs

Página de destino oficial para descarregar o **Runs** (Android), explorar o mascote interativo **AIMO**, conhecer o **Coach IA 24h / API REST** e consultar o histórico automático de versões a partir do GitHub Releases (`kiyico846-sketch/runs`).

## Funcionalidades incluídas
- **Duplo tema persistente:** OLED Escuro (Liquid Glass + brilho AIMO) e Claro minimalista estilo Apple com acentos azuis.
- **Releases e APK automáticos:** Consulta direta à API pública do GitHub Releases (`kiyico846-sketch/runs`) com cache temporário (5 min em `sessionStorage`) e *fallback* para `update.json` nas branches `main` e `master`.
- **Mascote interativo:** Prévia em Canvas 2D com os estilos **Aura Vítreo** e **AIMO Flat**, emoções e ações (piscar, sorrir, piscadela, acenar, alerta).
- **Segurança:** Validação estrita de URLs `https://` e sanitização completa de notas de lançamento contra XSS.
- **Guia de instalação:** Passo a passo para instalar o `.apk` diretamente no Android.

## Como funciona o carregamento de versões
1. Consulta `https://api.github.com/repos/kiyico846-sketch/runs/releases?per_page=20`.
2. Seleciona automaticamente a versão estável mais recente que tenha ficheiro `.apk`.
3. Se a API não devolver releases ou atingir o limite temporário, tenta ler `update.json` na raiz de `main` ou `master`.
4. Se ainda não existir nenhuma release pública, mostra um estado informativo honesto com ligação para o repositório no GitHub.

## 1. Pré-visualização local
A página não precisa de build (`npm install` nem bundler):
```bash
python3 -m http.server 8080 --directory landing-page
```
Depois abre `http://localhost:8080` no navegador.

## 2. Publicar no GitHub Pages
1. Envia a pasta `landing-page/` para o repositório `kiyico846-sketch/runs`.
2. Em **Settings → Pages**, escolhe **GitHub Actions** (ou uma branch dedicada com o conteúdo de `landing-page/` na raiz).
3. Exemplo de workflow `.github/workflows/pages.yml`:
```yaml
name: Deploy Landing Page
on:
  push:
    branches: ["main"]
    paths: ["landing-page/**"]
permissions:
  contents: read
  pages: write
  id-token: write
jobs:
  deploy:
    environment:
      name: github-pages
      url: ${{ steps.deployment.outputs.page_url }}
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/upload-pages-artifact@v3
        with:
          path: landing-page
      - id: deployment
        uses: actions/deploy-pages@v4
```

## 3. Publicar no Google Cloud Run (`europe-west2`)
> **Nota:** O serviço ainda **não** foi publicado porque o `gcloud` CLI não está instalado neste ambiente. Executa o comando abaixo no teu terminal autenticado com o Google Cloud SDK:

```bash
gcloud run deploy runs-landing \
  --source landing-page \
  --region europe-west2 \
  --allow-unauthenticated \
  --port 8080
```

## 4. Verificar testes unitários
```bash
node --check landing-page/app.js && node --check landing-page/mascot.js
node --test landing-page/test.mjs
```
