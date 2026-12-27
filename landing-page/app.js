/**
 * Lógica principal da Landing Page do Runs:
 * - Tema claro/escuro OLED persistido em localStorage;
 * - Consulta segura e automática ao GitHub Releases (kiyico846-sketch/runs)
 *   com cache temporário (5 min) e fallback para update.json em main/master;
 * - Renderização segura contra XSS e validação estrita de URLs HTTPS.
 */
(function (root) {
  const REPO_OWNER = "kiyico846-sketch";
  const REPO_NAME = "runs";
  const REPO_URL = `https://github.com/${REPO_OWNER}/${REPO_NAME}`;
  const RELEASES_PAGE_URL = `${REPO_URL}/releases`;
  const CACHE_KEY = "runs_landing_releases_v1";
  const CACHE_TTL_MS = 5 * 60 * 1000;

  function isSafeHttpsUrl(value) {
    if (typeof value !== "string") return false;
    const clean = value.trim();
    if (!clean.toLowerCase().startsWith("https://")) return false;
    if (clean.includes(" ")) return false;
    try {
      const parsed = new URL(clean);
      return parsed.protocol === "https:" && parsed.hostname.includes(".");
    } catch (_) {
      return false;
    }
  }

  function escapeHtml(raw) {
    return String(raw ?? "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  function normalizeVersion(tag) {
    return String(tag ?? "").trim().replace(/^[vV]+/, "").trim();
  }

  function parseVersionSegments(version) {
    const core = normalizeVersion(version).split(/[-+]/)[0];
    const parts = core.match(/\d+/g);
    return parts && parts.length > 0 ? parts.map((n) => parseInt(n, 10)) : [0];
  }

  function compareVersions(a, b) {
    const sa = parseVersionSegments(a);
    const sb = parseVersionSegments(b);
    const len = Math.max(sa.length, sb.length);
    for (let i = 0; i < len; i++) {
      const va = sa[i] ?? 0;
      const vb = sb[i] ?? 0;
      if (va !== vb) return va - vb;
    }
    return 0;
  }

  function formatBytes(bytes) {
    if (!Number.isFinite(bytes) || bytes <= 0) return "—";
    const mb = bytes / (1024 * 1024);
    return `${mb.toFixed(1)} MB`;
  }

  function formatDatePt(isoString) {
    if (!isoString) return "—";
    const d = new Date(isoString);
    if (Number.isNaN(d.getTime())) return "—";
    try {
      return new Intl.DateTimeFormat("pt-PT", {
        day: "2-digit",
        month: "short",
        year: "numeric"
      }).format(d);
    } catch (_) {
      return d.toISOString().slice(0, 10);
    }
  }

  function renderSafeInline(escapedText) {
    return escapedText
      .replace(/\*\*([^*]+)\*\*/g, "<strong>$1</strong>")
      .replace(/`([^`]+)`/g, "<code>$1</code>");
  }

  function renderSafeMarkdown(rawBody) {
    const text = String(rawBody ?? "").trim();
    if (!text) return "<p>Melhorias gerais de estabilidade, foco e proteção.</p>";

    const lines = text.split(/\r?\n/);
    const out = [];
    let inList = false;

    for (const rawLine of lines) {
      const line = rawLine.trim();
      if (!line) {
        if (inList) {
          out.push("</ul>");
          inList = false;
        }
        continue;
      }
      const esc = escapeHtml(line);
      if (/^#{1,3}\s+/.test(line)) {
        if (inList) {
          out.push("</ul>");
          inList = false;
        }
        const heading = esc.replace(/^#{1,3}\s+/, "");
        out.push(`<h4>${renderSafeInline(heading)}</h4>`);
      } else if (/^[-*•]\s+/.test(line)) {
        if (!inList) {
          out.push("<ul>");
          inList = true;
        }
        const item = esc.replace(/^[-*•]\s+/, "");
        out.push(`<li>${renderSafeInline(item)}</li>`);
      } else {
        if (inList) {
          out.push("</ul>");
          inList = false;
        }
        out.push(`<p>${renderSafeInline(esc)}</p>`);
      }
    }
    if (inList) out.push("</ul>");
    return out.join("");
  }

  function normalizeGitHubReleases(payload) {
    if (!Array.isArray(payload)) return [];
    const normalized = payload
      .filter((r) => r && !r.draft && typeof r.tag_name === "string" && r.tag_name.trim().length > 0)
      .map((r) => {
        const assets = Array.isArray(r.assets) ? r.assets : [];
        const apkAssetRaw = assets.find((a) => {
          if (!a || !isSafeHttpsUrl(a.browser_download_url)) return false;
          const name = String(a.name || "");
          const ct = String(a.content_type || "");
          return name.toLowerCase().endsWith(".apk") ||
            ct.toLowerCase() === "application/vnd.android.package-archive";
        });

        const htmlUrl = isSafeHttpsUrl(r.html_url) ? r.html_url.trim() : RELEASES_PAGE_URL;
        return {
          id: String(r.id ?? r.tag_name),
          tagName: r.tag_name.trim(),
          versionLabel: normalizeVersion(r.tag_name),
          name: typeof r.name === "string" && r.name.trim() ? r.name.trim() : `Winners v${normalizeVersion(r.tag_name)}`,
          publishedAt: r.published_at || r.created_at || "",
          isPrerelease: Boolean(r.prerelease),
          notes: typeof r.body === "string" ? r.body.trim().slice(0, 4000) : "",
          htmlUrl,
          apkAsset: apkAssetRaw
            ? {
                name: String(apkAssetRaw.name || "runs.apk"),
                url: apkAssetRaw.browser_download_url.trim(),
                sizeBytes: Number(apkAssetRaw.size) || 0,
                downloadCount: Number(apkAssetRaw.download_count) || 0
              }
            : null
        };
      });

    normalized.sort((a, b) => {
      const cmp = compareVersions(b.versionLabel, a.versionLabel);
      if (cmp !== 0) return cmp;
      return (new Date(b.publishedAt).getTime() || 0) - (new Date(a.publishedAt).getTime() || 0);
    });
    return normalized;
  }

  function normalizeUpdateJsonFallback(payload) {
    if (!payload || typeof payload !== "object") return [];
    const rawVersion = String(payload.versionName || payload.version || "").trim();
    const rawUrl = String(payload.downloadUrl || payload.url || "").trim();
    if (!rawVersion || !isSafeHttpsUrl(rawUrl)) return [];
    const isApk = rawUrl.split(/[?#]/)[0].toLowerCase().endsWith(".apk");
    return [
      {
        id: `json-${rawVersion}`,
        tagName: rawVersion.startsWith("v") ? rawVersion : `v${rawVersion}`,
        versionLabel: normalizeVersion(rawVersion),
        name: `Winners v${normalizeVersion(rawVersion)}`,
        publishedAt: payload.publishedAt || "",
        isPrerelease: false,
        notes: String(payload.notes || payload.changelog || "").trim().slice(0, 4000),
        htmlUrl: isApk ? RELEASES_PAGE_URL : rawUrl,
        apkAsset: isApk
          ? {
              name: `runs-v${normalizeVersion(rawVersion)}.apk`,
              url: rawUrl,
              sizeBytes: Number(payload.sizeBytes) || 0,
              downloadCount: 0
            }
          : null
      }
    ];
  }

  function pickPrimaryRelease(releases) {
    if (!releases || releases.length === 0) return null;
    return releases.find((r) => !r.isPrerelease && r.apkAsset) ||
      releases.find((r) => r.apkAsset) ||
      releases.find((r) => !r.isPrerelease) ||
      releases[0];
  }

  const exportedApi = {
    isSafeHttpsUrl,
    escapeHtml,
    normalizeVersion,
    compareVersions,
    formatBytes,
    renderSafeMarkdown,
    normalizeGitHubReleases,
    normalizeUpdateJsonFallback,
    pickPrimaryRelease
  };

  // Allow Node.js unit tests to import helpers cleanly
  if (typeof module !== "undefined" && module.exports) {
    module.exports = exportedApi;
    return;
  }

  // Browser runtime
  function setupThemeToggle() {
    const btn = document.getElementById("theme-toggle");
    if (!btn) return;
    btn.addEventListener("click", function () {
      const current = document.documentElement.getAttribute("data-theme") || "dark";
      const next = current === "light" ? "dark" : "light";
      document.documentElement.setAttribute("data-theme", next);
      try {
        localStorage.setItem("runs_landing_theme", next);
      } catch (_) {}
      const meta = document.getElementById("meta-theme-color");
      if (meta) meta.setAttribute("content", next === "light" ? "#F5F7FA" : "#05070B");
    });
  }

  function setupScrollReveals() {
    const els = document.querySelectorAll(".reveal");
    if (!("IntersectionObserver" in window)) {
      els.forEach((el) => el.classList.add("is-visible"));
      return;
    }
    const obs = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting) {
            entry.target.classList.add("is-visible");
            obs.unobserve(entry.target);
          }
        });
      },
      { threshold: 0.12 }
    );
    els.forEach((el) => obs.observe(el));
  }

  let allReleases = [];
  let activeFilter = "all";

  function readCachedReleases() {
    try {
      const raw = sessionStorage.getItem(CACHE_KEY);
      if (!raw) return null;
      const parsed = JSON.parse(raw);
      if (!parsed || Date.now() - parsed.ts > CACHE_TTL_MS || !Array.isArray(parsed.releases)) {
        return null;
      }
      return parsed.releases;
    } catch (_) {
      return null;
    }
  }

  function writeCachedReleases(releases) {
    try {
      sessionStorage.setItem(CACHE_KEY, JSON.stringify({ ts: Date.now(), releases }));
    } catch (_) {}
  }

  function updateHeroFromReleases(releases, sourceState, errorMessage) {
    const pillDot = document.getElementById("hero-status-dot");
    const pillText = document.getElementById("hero-status-text");
    const dlBtn = document.getElementById("hero-download-btn");
    const dlLabel = document.getElementById("hero-download-label");
    const navDl = document.getElementById("nav-download-btn");
    const metaVer = document.getElementById("meta-version");
    const metaDate = document.getElementById("meta-date");
    const metaSize = document.getElementById("meta-size");

    if (sourceState === "ready" && releases.length > 0) {
      const primary = pickPrimaryRelease(releases);
      const hasApk = Boolean(primary && primary.apkAsset && isSafeHttpsUrl(primary.apkAsset.url));
      const targetUrl = hasApk ? primary.apkAsset.url : primary.htmlUrl;

      if (pillDot) {
        pillDot.classList.remove("warn");
        pillDot.classList.add("ready");
      }
      if (pillText) {
        pillText.textContent = hasApk
          ? `Nova versão disponível · v${primary.versionLabel}`
          : `Release publicada · v${primary.versionLabel}`;
      }
      if (dlBtn) {
        dlBtn.setAttribute("href", targetUrl);
        if (hasApk) dlBtn.setAttribute("download", primary.apkAsset.name);
        else dlBtn.removeAttribute("download");
      }
      if (dlLabel) {
        dlLabel.textContent = hasApk
          ? `Baixar Winners v${primary.versionLabel} (.apk)`
          : `Abrir Winners v${primary.versionLabel}`;
      }
      if (navDl) {
        navDl.setAttribute("href", targetUrl);
        navDl.textContent = `Baixar v${primary.versionLabel}`;
      }
      if (metaVer) metaVer.textContent = `v${primary.versionLabel}`;
      if (metaDate) metaDate.textContent = formatDatePt(primary.publishedAt);
      if (metaSize) metaSize.textContent = primary.apkAsset ? formatBytes(primary.apkAsset.sizeBytes) : "GitHub";
      return;
    }

    if (pillDot) {
      pillDot.classList.remove("ready");
      pillDot.classList.add("warn");
    }
    if (sourceState === "empty") {
      if (pillText) pillText.textContent = "Aguardando primeira release pública";
      if (dlBtn) {
        dlBtn.setAttribute("href", RELEASES_PAGE_URL);
        dlBtn.removeAttribute("download");
      }
      if (dlLabel) dlLabel.textContent = "Abrir GitHub Releases";
      if (metaVer) metaVer.textContent = "Sem release";
      if (metaDate) metaDate.textContent = "—";
      if (metaSize) metaSize.textContent = "—";
    } else if (sourceState === "error") {
      if (pillText) pillText.textContent = errorMessage || "Não foi possível consultar o GitHub";
      if (dlBtn) {
        dlBtn.setAttribute("href", RELEASES_PAGE_URL);
        dlBtn.removeAttribute("download");
      }
      if (dlLabel) dlLabel.textContent = "Ver Releases no GitHub";
    }
  }

  function renderReleasesList(state, errorMessage) {
    const container = document.getElementById("releases-container");
    if (!container) return;

    if (state === "loading") {
      container.innerHTML = `
        <div class="state-card glass-panel">
          <div class="spinner" aria-hidden="true"></div>
          <p>A carregar versões publicadas no GitHub...</p>
        </div>`;
      return;
    }

    if (state === "error") {
      container.innerHTML = `
        <div class="state-card glass-panel">
          <h3>Não foi possível carregar as versões agora</h3>
          <p>${escapeHtml(errorMessage || "Verifica a tua ligação ou o limite temporário da API do GitHub.")}</p>
          <a class="btn btn-secondary btn-sm" href="${RELEASES_PAGE_URL}" target="_blank" rel="noopener noreferrer">Abrir GitHub Releases</a>
        </div>`;
      return;
    }

    if (allReleases.length === 0) {
      container.innerHTML = `
        <div class="state-card glass-panel">
          <h3>Ainda não existem releases públicas no repositório</h3>
          <p>Assim que publicares uma nova release com ficheiro <code>.apk</code> em <code>${REPO_OWNER}/${REPO_NAME}</code> (ou um <code>update.json</code>), ela aparecerá aqui automaticamente.</p>
          <a class="btn btn-primary btn-sm" href="${RELEASES_PAGE_URL}" target="_blank" rel="noopener noreferrer">Publicar ou ver no GitHub</a>
        </div>`;
      return;
    }

    const primary = pickPrimaryRelease(allReleases);
    const filtered = allReleases.filter((r) => {
      if (activeFilter === "stable") return !r.isPrerelease;
      if (activeFilter === "apk") return Boolean(r.apkAsset);
      return true;
    });

    if (filtered.length === 0) {
      container.innerHTML = `
        <div class="state-card glass-panel">
          <h3>Nenhuma versão neste filtro</h3>
          <p>Altera o filtro acima para ver todas as releases publicadas.</p>
        </div>`;
      return;
    }

    container.innerHTML = filtered
      .map((rel) => {
        const isLatest = primary && rel.id === primary.id;
        const hasApk = Boolean(rel.apkAsset && isSafeHttpsUrl(rel.apkAsset.url));
        const sizeLabel = hasApk && rel.apkAsset.sizeBytes > 0 ? formatBytes(rel.apkAsset.sizeBytes) : "";
        const dlCount = hasApk && rel.apkAsset.downloadCount > 0 ? `${rel.apkAsset.downloadCount} downloads` : "";
        const metaParts = [formatDatePt(rel.publishedAt), sizeLabel, dlCount].filter(Boolean);
        const primaryAction = hasApk
          ? `<a class="btn btn-primary btn-sm" href="${escapeHtml(rel.apkAsset.url)}" download="${escapeHtml(rel.apkAsset.name)}">Baixar APK</a>`
          : "";
        const releaseLink = `<a class="btn btn-secondary btn-sm" href="${escapeHtml(rel.htmlUrl)}" target="_blank" rel="noopener noreferrer">Notas no GitHub</a>`;

        return `
          <article class="release-card glass-panel ${isLatest ? "is-latest" : ""}">
            <div class="release-header">
              <div>
                <div class="release-title-row">
                  <span class="release-version tabular">v${escapeHtml(rel.versionLabel)}</span>
                  ${isLatest ? '<span class="tag-badge latest">Mais recente</span>' : ""}
                  ${rel.isPrerelease ? '<span class="tag-badge prerelease">Pré-release</span>' : ""}
                  ${hasApk ? '<span class="tag-badge">APK direto</span>' : '<span class="tag-badge">Sem APK</span>'}
                </div>
                <div class="release-meta tabular">${escapeHtml(metaParts.join(" · "))}</div>
              </div>
              <div class="release-actions">
                ${primaryAction}
                ${releaseLink}
              </div>
            </div>
            <div class="release-notes">${renderSafeMarkdown(rel.notes)}</div>
          </article>
        `;
      })
      .join("");
  }

  async function fetchReleases(bypassCache) {
    if (!bypassCache) {
      const cached = readCachedReleases();
      if (cached) {
        allReleases = cached;
        const state = cached.length > 0 ? "ready" : "empty";
        updateHeroFromReleases(cached, state);
        renderReleasesList(state);
        return;
      }
    }

    renderReleasesList("loading");
    const apiUrl = `https://api.github.com/repos/${REPO_OWNER}/${REPO_NAME}/releases?per_page=20`;
    try {
      const resp = await fetch(apiUrl, {
        headers: { Accept: "application/vnd.github+json" },
        cache: bypassCache ? "no-store" : "default"
      });
      if (resp.ok) {
        const data = await resp.json();
        const normalized = normalizeGitHubReleases(data);
        if (normalized.length > 0) {
          allReleases = normalized;
          writeCachedReleases(normalized);
          updateHeroFromReleases(normalized, "ready");
          renderReleasesList("ready");
          return;
        }
      } else if (resp.status === 403) {
        // Rate limit: attempt raw update.json fallback before showing error
        const fallback = await tryFetchUpdateJson();
        if (fallback.length > 0) {
          allReleases = fallback;
          updateHeroFromReleases(fallback, "ready");
          renderReleasesList("ready");
          return;
        }
        updateHeroFromReleases([], "error", "Limite temporário da API do GitHub atingido");
        renderReleasesList("error", "Limite temporário da API pública do GitHub atingido (HTTP 403). Tenta novamente daqui a pouco ou abre a página de Releases.");
        return;
      }
    } catch (_) {
      // Network error -> try raw update.json fallback
    }

    const fallback = await tryFetchUpdateJson();
    if (fallback.length > 0) {
      allReleases = fallback;
      writeCachedReleases(fallback);
      updateHeroFromReleases(fallback, "ready");
      renderReleasesList("ready");
      return;
    }

    allReleases = [];
    updateHeroFromReleases([], "empty");
    renderReleasesList("empty");
  }

  async function tryFetchUpdateJson() {
    const branches = ["main", "master"];
    for (const branch of branches) {
      try {
        const url = `https://raw.githubusercontent.com/${REPO_OWNER}/${REPO_NAME}/${branch}/update.json`;
        const resp = await fetch(url, { cache: "no-store" });
        if (!resp.ok) continue;
        const json = await resp.json();
        const parsed = normalizeUpdateJsonFallback(json);
        if (parsed.length > 0) return parsed;
      } catch (_) {}
    }
    return [];
  }

  function setupReleaseControls() {
    document.querySelectorAll("#release-filters .seg-btn").forEach(function (btn) {
      btn.addEventListener("click", function () {
        activeFilter = btn.getAttribute("data-filter") || "all";
        document.querySelectorAll("#release-filters .seg-btn").forEach(function (b) {
          const active = b === btn;
          b.classList.toggle("active", active);
          b.setAttribute("aria-selected", String(active));
        });
        renderReleasesList(allReleases.length > 0 ? "ready" : "empty");
      });
    });

    const refreshBtn = document.getElementById("refresh-releases-btn");
    if (refreshBtn) {
      refreshBtn.addEventListener("click", function () {
        fetchReleases(true);
      });
    }
  }

  function init() {
    setupThemeToggle();
    setupScrollReveals();
    setupReleaseControls();
    fetchReleases(false);
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init);
  } else {
    init();
  }
})(typeof globalThis !== "undefined" ? globalThis : this);
