/**
 * Motor interativo Canvas 2D do mascote Runs (inspirado no AIMO).
 * Suporta os dois estilos: Aura Vítreo (AIMO Pro) e AIMO Flat (contraste automático).
 */
(function () {
  const EMOTIONS = {
    FELIZ: {
      label: "Feliz",
      shapeLabel: "Orbe",
      shape: "CIRCLE",
      body: "#050608",
      ring: "#38BDF8",
      eye: "#FFFFFF",
      darkBody: true,
      bubble: "Tudo sob controle por aqui. Seguimos firmes!"
    },
    CURIOSO: {
      label: "Curioso",
      shapeLabel: "Orbe",
      shape: "CIRCLE",
      body: "#0FB5B0",
      ring: "#5EEAD4",
      eye: "#FFFFFF",
      darkBody: false,
      bubble: "Opa! Qual será o nosso próximo desafio de foco?"
    },
    EMPOLGADO: {
      label: "Empolgado",
      shapeLabel: "Hexágono",
      shape: "HEXAGON",
      body: "#FF9F0A",
      ring: "#FFD60A",
      eye: "#0B0D12",
      darkBody: false,
      bubble: "Que sequência incrível! Estás a voar!"
    },
    CELEBRANDO: {
      label: "Celebrando",
      shapeLabel: "Nuvem",
      shape: "CLOUD",
      body: "#30D158",
      ring: "#4ADE80",
      eye: "#FFFFFF",
      darkBody: false,
      bubble: "Mandaste muito bem! Mais uma conquista registada."
    },
    PENSANDO: {
      label: "Pensando",
      shapeLabel: "Squircle",
      shape: "SQUIRCLE",
      body: "#0A84FF",
      ring: "#60A5FA",
      eye: "#FFFFFF",
      darkBody: false,
      bubble: "A analisar o teu progresso e prioridades do dia..."
    },
    OUVINDO: {
      label: "Ouvindo",
      shapeLabel: "Círculo",
      shape: "CIRCLE",
      body: "#050608",
      ring: "#38BDF8",
      eye: "#5AC8FA",
      darkBody: true,
      bubble: "Foco ativado. Estou a guardar o teu silêncio digital."
    },
    SUSPEITO: {
      label: "Suspeito",
      shapeLabel: "Triângulo",
      shape: "TRIANGLE",
      body: "#FF4D7D",
      ring: "#FF9EBB",
      eye: "#FFFFFF",
      darkBody: false,
      bubble: "Hmm... detetei uma tentativa de acesso bloqueada."
    },
    ALERTA: {
      label: "Alerta",
      shapeLabel: "Estrela",
      shape: "BURST",
      body: "#FF453A",
      ring: "#FF8A80",
      eye: "#FFFFFF",
      darkBody: false,
      bubble: "Atenção: protege o teu foco e fecha distrações."
    },
    DORMINDO: {
      label: "Dormindo",
      shapeLabel: "Nuvem",
      shape: "CLOUD",
      body: "#171A2E",
      ring: "#818CF8",
      eye: "#E0E7FF",
      darkBody: true,
      bubble: "Hora de descansar a mente. Amanhã continuamos."
    }
  };

  function hexToRgba(hex, alpha) {
    const clean = hex.replace("#", "");
    const num = parseInt(clean, 16);
    const r = (num >> 16) & 255;
    const g = (num >> 8) & 255;
    const b = num & 255;
    return `rgba(${r}, ${g}, ${b}, ${alpha})`;
  }

  function contrastEyeColor(hex) {
    const clean = hex.replace("#", "");
    const num = parseInt(clean, 16);
    const r = ((num >> 16) & 255) / 255;
    const g = ((num >> 8) & 255) / 255;
    const b = (num & 255) / 255;
    const lightness = (Math.max(r, g, b) + Math.min(r, g, b)) / 2;
    return lightness > 0.62 ? "#10131A" : "#F6F7FB";
  }

  function roundedPolygonPath(ctx, cx, cy, radius, sides, startDeg) {
    const pts = [];
    for (let i = 0; i < sides; i++) {
      const ang = ((startDeg + i * (360 / sides)) * Math.PI) / 180;
      pts.push([cx + radius * Math.cos(ang), cy + radius * Math.sin(ang)]);
    }
    const smooth = 0.24;
    ctx.beginPath();
    for (let i = 0; i < sides; i++) {
      const prev = pts[(i - 1 + sides) % sides];
      const curr = pts[i];
      const next = pts[(i + 1) % sides];
      const sx = curr[0] + (prev[0] - curr[0]) * smooth;
      const sy = curr[1] + (prev[1] - curr[1]) * smooth;
      const ex = curr[0] + (next[0] - curr[0]) * smooth;
      const ey = curr[1] + (next[1] - curr[1]) * smooth;
      if (i === 0) ctx.moveTo(sx, sy);
      else ctx.lineTo(sx, sy);
      ctx.quadraticCurveTo(curr[0], curr[1], ex, ey);
    }
    ctx.closePath();
  }

  function traceShape(ctx, shape, cx, cy, r) {
    if (shape === "CIRCLE") {
      ctx.beginPath();
      ctx.arc(cx, cy, r, 0, Math.PI * 2);
      ctx.closePath();
      return;
    }
    if (shape === "SQUIRCLE") {
      const w = r * 1.9;
      const h = r * 1.86;
      const cr = r * 0.62;
      const x = cx - w / 2;
      const y = cy - h / 2;
      ctx.beginPath();
      ctx.moveTo(x + cr, y);
      ctx.lineTo(x + w - cr, y);
      ctx.quadraticCurveTo(x + w, y, x + w, y + cr);
      ctx.lineTo(x + w, y + h - cr);
      ctx.quadraticCurveTo(x + w, y + h, x + w - cr, y + h);
      ctx.lineTo(x + cr, y + h);
      ctx.quadraticCurveTo(x, y + h, x, y + h - cr);
      ctx.lineTo(x, y + cr);
      ctx.quadraticCurveTo(x, y, x + cr, y);
      ctx.closePath();
      return;
    }
    if (shape === "CLOUD") {
      const lobes = 8;
      const steps = 96;
      ctx.beginPath();
      for (let i = 0; i <= steps; i++) {
        const theta = (i / steps) * Math.PI * 2;
        const mod = r * (0.93 + 0.13 * Math.cos(lobes * theta));
        const px = cx + mod * Math.cos(theta);
        const py = cy + mod * Math.sin(theta);
        if (i === 0) ctx.moveTo(px, py);
        else ctx.lineTo(px, py);
      }
      ctx.closePath();
      return;
    }
    if (shape === "HEXAGON") {
      roundedPolygonPath(ctx, cx, cy, r * 1.03, 6, -90);
      return;
    }
    if (shape === "TRIANGLE") {
      roundedPolygonPath(ctx, cx, cy + r * 0.08, r * 1.12, 3, -90);
      return;
    }
    if (shape === "BURST") {
      const lobes = 10;
      const steps = 110;
      ctx.beginPath();
      for (let i = 0; i <= steps; i++) {
        const theta = (i / steps) * Math.PI * 2;
        const mod = r * (0.9 + 0.16 * Math.sin(lobes * theta));
        const px = cx + mod * Math.cos(theta);
        const py = cy + mod * Math.sin(theta);
        if (i === 0) ctx.moveTo(px, py);
        else ctx.lineTo(px, py);
      }
      ctx.closePath();
    }
  }

  function drawCurvedEye(ctx, x, y, r, openScale, tiltDeg) {
    const halfLen = Math.max(r * 0.25 * openScale, r * 0.025);
    const curve = -r * 0.085 * openScale;
    ctx.save();
    ctx.translate(x, y);
    ctx.rotate((tiltDeg * Math.PI) / 180);
    ctx.beginPath();
    ctx.moveTo(0, -halfLen);
    ctx.quadraticCurveTo(curve, 0, 0, halfLen);
    ctx.stroke();
    ctx.restore();
  }

  function drawHappyArc(ctx, x, y, halfW) {
    ctx.beginPath();
    ctx.moveTo(x - halfW, y + halfW * 0.26);
    ctx.quadraticCurveTo(x, y - halfW * 0.95, x + halfW, y + halfW * 0.26);
    ctx.stroke();
  }

  function drawClosedArc(ctx, x, y, halfW) {
    ctx.beginPath();
    ctx.moveTo(x - halfW, y - halfW * 0.1);
    ctx.quadraticCurveTo(x, y + halfW * 0.55, x + halfW, y - halfW * 0.1);
    ctx.stroke();
  }

  function initRunsMascot() {
    const canvas = document.getElementById("mascot-canvas");
    if (!canvas || !canvas.getContext) return;
    const ctx = canvas.getContext("2d");

    const bubbleEl = document.getElementById("mascot-bubble");
    const badgeEl = document.getElementById("mascot-emotion-badge");
    const glowEl = document.getElementById("stage-glow");
    const reduceMotion = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;

    let style = "AURA_GLASS";
    let emotionKey = "FELIZ";
    let expression = "NONE";
    let exprStart = 0;
    let exprDuration = 1600;
    let nextBlinkAt = performance.now() + 2000;
    let blinkStart = -1;
    let clock = 0;
    let lastTs = performance.now();

    function resizeForDpr() {
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      const cssSize = 224;
      canvas.width = cssSize * dpr;
      canvas.height = cssSize * dpr;
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    }

    resizeForDpr();

    function updateUiMeta(customBubble) {
      const emo = EMOTIONS[emotionKey] || EMOTIONS.FELIZ;
      if (badgeEl) badgeEl.textContent = `${emo.label} · ${emo.shapeLabel}`;
      if (bubbleEl) bubbleEl.textContent = customBubble || emo.bubble;
      if (glowEl) {
        glowEl.style.background = style === "AURA_GLASS"
          ? `radial-gradient(circle, ${hexToRgba(emo.ring, 0.38)}, transparent 68%)`
          : `radial-gradient(circle, ${hexToRgba(emo.ring, 0.12)}, transparent 66%)`;
      }
    }

    function triggerExpression(expr) {
      const now = performance.now();
      expression = expr;
      exprStart = now;
      if (expr === "blink") {
        exprDuration = 320;
        blinkStart = now;
      } else if (expr === "smile") {
        exprDuration = 1800;
        updateUiMeta("Estou contigo! Vamos manter o foco.");
      } else if (expr === "wink") {
        exprDuration = 1400;
        updateUiMeta("Piscadinha do Runs!");
      } else if (expr === "wave") {
        exprDuration = 1600;
        updateUiMeta("Olá! Pronto quando precisares.");
      } else if (expr === "alert_pulse") {
        exprDuration = 2400;
        updateUiMeta("Atenção! Proteção ativa e vigilante.");
      } else {
        exprDuration = 0;
      }
    }

    function render(now) {
      const dt = Math.min((now - lastTs) / 1000, 0.05);
      lastTs = now;
      clock += reduceMotion ? 0 : dt;

      if (expression !== "NONE" && now - exprStart > exprDuration) {
        expression = "NONE";
      }

      const emo = EMOTIONS[emotionKey] || EMOTIONS.FELIZ;
      const isAura = style === "AURA_GLASS";
      const size = 224;
      const cxBase = size / 2;
      const cyBase = size / 2;
      const breathWave = Math.sin(clock * 2.1);
      const breathScale = reduceMotion ? 1 : 1 + 0.022 * breathWave;
      const bobY = reduceMotion ? 0 : -4.2 * breathWave;
      const r = 68 * breathScale;

      ctx.clearRect(0, 0, size, size);

      // Alert expanding pulse ring
      if (expression === "alert_pulse") {
        const p = ((now - exprStart) % 720) / 720;
        ctx.save();
        ctx.strokeStyle = hexToRgba(emo.ring, (1 - p) * 0.85);
        ctx.lineWidth = 5 * (1 - p * 0.5);
        ctx.beginPath();
        ctx.arc(cxBase, cyBase + bobY, r * (1.06 + p * 0.3), 0, Math.PI * 2);
        ctx.stroke();
        ctx.restore();
      }

      // Soft outer halo in Aura mode
      if (isAura) {
        const halo = ctx.createRadialGradient(cxBase, cyBase + bobY, r * 0.5, cxBase, cyBase + bobY, r * 1.42);
        halo.addColorStop(0, hexToRgba(emo.ring, emo.darkBody ? 0.5 : 0.38));
        halo.addColorStop(1, "rgba(0,0,0,0)");
        ctx.fillStyle = halo;
        ctx.beginPath();
        ctx.arc(cxBase, cyBase + bobY, r * 1.42, 0, Math.PI * 2);
        ctx.fill();
      }

      // Natural cosine blink
      let blinkScale = 1;
      if (emotionKey === "DORMINDO") {
        blinkScale = 0.14;
      } else {
        if (blinkStart < 0 && now >= nextBlinkAt) {
          blinkStart = now;
        }
        if (blinkStart >= 0) {
          const t = (now - blinkStart) / 240;
          if (t >= 1) {
            blinkStart = -1;
            nextBlinkAt = now + 2900 + ((now * 13) % 1500);
          } else {
            blinkScale = Math.max(0.06, Math.abs(Math.cos(t * Math.PI)));
          }
        }
      }

      const tiltDeg = expression === "wave"
        ? Math.sin((now - exprStart) / 85) * 11
        : expression === "alert_pulse"
          ? Math.sin((now - exprStart) / 48) * 5.5
          : Math.sin(clock * 1.15) * 2.4;

      ctx.save();
      ctx.translate(cxBase, cyBase + bobY);
      ctx.rotate((tiltDeg * Math.PI) / 180);

      // Silhouette body
      traceShape(ctx, emo.shape, 0, 0, r);
      ctx.fillStyle = emo.body;
      ctx.fill();

      if (isAura) {
        ctx.save();
        ctx.clip();

        // Vertical gradient ramp
        const ramp = ctx.createLinearGradient(0, -r * 1.15, 0, r * 1.15);
        ramp.addColorStop(0, emo.darkBody ? "rgba(0,0,0,0.22)" : "rgba(0,0,0,0.18)");
        ramp.addColorStop(0.5, "rgba(0,0,0,0)");
        ramp.addColorStop(1, hexToRgba(emo.ring, emo.darkBody ? 0.45 : 0.36));
        ctx.fillStyle = ramp;
        ctx.fillRect(-r * 1.4, -r * 1.4, r * 2.8, r * 2.8);

        // Drifting radial nebula
        const nx = Math.cos(clock * 0.9) * r * 0.14;
        const ny = r * 0.34 + Math.sin(clock * 0.9) * r * 0.08;
        const neb = ctx.createRadialGradient(nx, ny, 0, nx, ny, r * 0.98);
        neb.addColorStop(0, hexToRgba(emo.ring, 0.58));
        neb.addColorStop(1, "rgba(0,0,0,0)");
        ctx.fillStyle = neb;
        ctx.beginPath();
        ctx.arc(nx, ny, r * 0.98, 0, Math.PI * 2);
        ctx.fill();

        // Rotating inner starlight
        ctx.save();
        ctx.rotate(clock * 0.48);
        const star = ctx.createRadialGradient(r * 0.22, -r * 0.18, 0, r * 0.22, -r * 0.18, r * 0.68);
        star.addColorStop(0, hexToRgba(emotionKey === "ALERTA" || emotionKey === "SUSPEITO" ? "#FFA2C4" : "#A8F0FF", 0.34));
        star.addColorStop(1, "rgba(0,0,0,0)");
        ctx.fillStyle = star;
        ctx.beginPath();
        ctx.arc(r * 0.22, -r * 0.18, r * 0.68, 0, Math.PI * 2);
        ctx.fill();
        ctx.restore();

        // Inner rim highlight
        traceShape(ctx, emo.shape, 0, 0, r);
        ctx.strokeStyle = hexToRgba(emo.ring, 0.5);
        ctx.lineWidth = 10;
        ctx.stroke();

        // Top glass specular dome
        const dome = ctx.createLinearGradient(0, -r * 0.96, 0, -r * 0.24);
        dome.addColorStop(0, "rgba(255,255,255,0.34)");
        dome.addColorStop(1, "rgba(255,255,255,0)");
        ctx.fillStyle = dome;
        ctx.beginPath();
        ctx.ellipse(0, -r * 0.66, r * 0.62, r * 0.28, 0, 0, Math.PI * 2);
        ctx.fill();

        ctx.restore();

        // Crisp outer specular rim
        traceShape(ctx, emo.shape, 0, 0, r);
        ctx.strokeStyle = emo.darkBody ? hexToRgba(emo.ring, 0.88) : "rgba(255,255,255,0.48)";
        ctx.lineWidth = 2.4;
        ctx.stroke();
      }

      // Expressive AIMO eyes
      const eyeColor = isAura ? emo.eye : contrastEyeColor(emo.body);
      const gazeX = reduceMotion ? 0 : Math.sin(clock * 0.72) * r * 0.065;
      const gazeY = reduceMotion ? 0 : Math.cos(clock * 0.56) * r * 0.032;
      const spacing = r * 0.3;
      const eyeY = -r * 0.02 + gazeY;
      const leftX = -spacing + gazeX;
      const rightX = spacing + gazeX;

      ctx.strokeStyle = eyeColor;
      ctx.lineWidth = r * 0.185;
      ctx.lineCap = "round";
      ctx.lineJoin = "round";

      if (expression === "smile") {
        drawHappyArc(ctx, leftX, eyeY, r * 0.18);
        drawHappyArc(ctx, rightX, eyeY, r * 0.18);
        ctx.lineWidth = r * 0.085;
        ctx.beginPath();
        ctx.moveTo(-r * 0.22 + gazeX * 0.4, r * 0.26);
        ctx.quadraticCurveTo(gazeX * 0.4, r * 0.42, r * 0.22 + gazeX * 0.4, r * 0.26);
        ctx.stroke();
      } else if (expression === "wink") {
        drawHappyArc(ctx, leftX, eyeY, r * 0.17);
        drawCurvedEye(ctx, rightX, eyeY, r, 1, 13);
      } else if (emotionKey === "DORMINDO") {
        drawClosedArc(ctx, leftX, eyeY + r * 0.06, r * 0.16);
        drawClosedArc(ctx, rightX, eyeY + r * 0.06, r * 0.16);
      } else if (emotionKey === "CELEBRANDO" || emotionKey === "EMPOLGADO") {
        drawHappyArc(ctx, leftX, eyeY, r * 0.18);
        drawHappyArc(ctx, rightX, eyeY, r * 0.18);
      } else if (emotionKey === "SUSPEITO") {
        drawCurvedEye(ctx, leftX, eyeY, r, 0.34 * blinkScale, 18);
        drawCurvedEye(ctx, rightX, eyeY, r, 0.64 * blinkScale, -10);
      } else if (emotionKey === "ALERTA") {
        drawCurvedEye(ctx, leftX, eyeY, r, 0.92 * blinkScale, 20);
        drawCurvedEye(ctx, rightX, eyeY, r, 0.92 * blinkScale, -20);
      } else {
        drawCurvedEye(ctx, leftX, eyeY, r, blinkScale, 13);
        drawCurvedEye(ctx, rightX, eyeY, r, blinkScale, 13);
      }

      ctx.restore();
      requestAnimationFrame(render);
    }

    // Interactions
    canvas.addEventListener("click", function () {
      triggerExpression("smile");
    });

    document.querySelectorAll("[data-style]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        style = btn.getAttribute("data-style") || "AURA_GLASS";
        document.querySelectorAll("[data-style]").forEach(function (b) {
          const active = b === btn;
          b.classList.toggle("active", active);
          b.setAttribute("aria-selected", String(active));
        });
        updateUiMeta(style === "AURA_GLASS"
          ? "Estilo Aura Vítreo (AIMO Pro) ativado!"
          : "Estilo AIMO Flat com contraste automático ativado!");
        triggerExpression("blink");
      });
    });

    document.querySelectorAll("[data-expr]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        triggerExpression(btn.getAttribute("data-expr") || "blink");
      });
    });

    document.querySelectorAll("[data-emotion]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        emotionKey = btn.getAttribute("data-emotion") || "FELIZ";
        document.querySelectorAll("[data-emotion]").forEach(function (b) {
          b.classList.toggle("active", b === btn);
        });
        updateUiMeta();
        expression = "NONE";
        blinkStart = performance.now();
      });
    });

    updateUiMeta();
    requestAnimationFrame(render);
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", initRunsMascot);
  } else {
    initRunsMascot();
  }
})();
