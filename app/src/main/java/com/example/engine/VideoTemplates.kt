package com.example.engine

import com.example.data.SceneTransition
import com.example.data.VideoProject
import com.example.data.VideoScene
import com.example.data.VideoStyle
import org.json.JSONArray
import org.json.JSONObject

object VideoTemplates {

    val DEFAULT_STARTER_CODE = """
function render(ctx, t, w, h, p) {
  const dur = p.duration || 10;
  const prog = (t % dur) / dur;
  const cx = w * 0.5;
  const cy = h * 0.5;
  const scale = Math.min(w, h) / 720;

  // Deep radial studio backdrop
  const bg = ctx.createRadialGradient(cx, cy, 40 * scale, cx, cy, Math.max(w, h) * 0.72);
  bg.addColorStop(0, '#131A2A');
  bg.addColorStop(0.55, '#0B0D12');
  bg.addColorStop(1, '#06070A');
  ctx.fillStyle = bg;
  ctx.fillRect(0, 0, w, h);

  // Perspective cyber grid floor
  ctx.save();
  ctx.strokeStyle = 'rgba(0, 240, 181, 0.10)';
  ctx.lineWidth = Math.max(1, 1.2 * scale);
  const horizon = h * 0.62;
  const scroll = (t * 48 * scale) % (48 * scale);
  for (let i = -14; i <= 14; i++) {
    const xTop = cx + i * 28 * scale;
    const xBot = cx + i * 160 * scale;
    ctx.beginPath();
    ctx.moveTo(xTop, horizon);
    ctx.lineTo(xBot, h);
    ctx.stroke();
  }
  for (let r = 0; r < 10; r++) {
    const frac = ((r * 48 * scale + scroll) / (480 * scale));
    const y = horizon + Math.pow(frac, 1.9) * (h - horizon);
    ctx.beginPath();
    ctx.moveTo(0, y);
    ctx.lineTo(w, y);
    ctx.stroke();
  }
  ctx.restore();

  // Flowing harmonic sine wave ribbons
  for (let layer = 0; layer < 4; layer++) {
    ctx.save();
    ctx.beginPath();
    const alpha = 0.22 + layer * 0.16;
    ctx.strokeStyle = layer % 2 === 0
      ? `rgba(0, 240, 181, ${'$'}{alpha})`
      : `rgba(139, 110, 255, ${'$'}{alpha})`;
    ctx.lineWidth = (2.2 + layer * 0.9) * scale;
    for (let x = 0; x <= w; x += Math.max(6, Math.floor(8 * scale))) {
      const nx = x / w;
      const wave =
        Math.sin(nx * 6.5 + t * (1.8 + layer * 0.28) + layer) * 52 * scale +
        Math.cos(nx * 3.1 - t * 1.1 + layer * 1.7) * 26 * scale;
      const env = Math.sin(nx * Math.PI);
      const y = cy + wave * env;
      if (x === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
    }
    ctx.stroke();
    ctx.restore();
  }

  // Orbiting glowing particles
  for (let i = 0; i < 42; i++) {
    const seed = i * 137.508;
    const angle = seed * Math.PI / 180 + t * (0.25 + (i % 5) * 0.08);
    const radius = (120 + (i % 9) * 34 + Math.sin(t * 1.4 + i) * 18) * scale;
    const px = cx + Math.cos(angle) * radius * 1.35;
    const py = cy + Math.sin(angle) * radius * 0.62;
    const size = (1.5 + (i % 4) * 1.1) * scale;
    ctx.beginPath();
    ctx.fillStyle = i % 3 === 0 ? '#FFB547' : (i % 2 === 0 ? '#00F0B5' : '#8B6EFF');
    ctx.globalAlpha = 0.4 + 0.55 * (0.5 + 0.5 * Math.sin(t * 3 + i));
    ctx.arc(px, py, size, 0, Math.PI * 2);
    ctx.fill();
  }
  ctx.globalAlpha = 1;

  // Center rotating kinetic viewfinder ring
  ctx.save();
  ctx.translate(cx, cy - 16 * scale);
  ctx.rotate(t * 0.4);
  ctx.strokeStyle = 'rgba(0, 240, 181, 0.55)';
  ctx.lineWidth = 2.5 * scale;
  ctx.setLineDash([28 * scale, 16 * scale]);
  ctx.beginPath();
  ctx.arc(0, 0, 108 * scale, 0, Math.PI * 2);
  ctx.stroke();
  ctx.restore();

  // Pulsing play triangle badge
  const pulse = 1 + Math.sin(t * 3.2) * 0.05;
  ctx.save();
  ctx.translate(cx, cy - 16 * scale);
  ctx.scale(pulse, pulse);
  ctx.fillStyle = '#00F0B5';
  ctx.beginPath();
  ctx.moveTo(-18 * scale, -26 * scale);
  ctx.lineTo(30 * scale, 0);
  ctx.lineTo(-18 * scale, 26 * scale);
  ctx.closePath();
  ctx.fill();
  ctx.restore();

  // Kinetic title
  const enter = Math.min(1, t / 0.8);
  const ease = 1 - Math.pow(1 - enter, 3);
  ctx.save();
  ctx.globalAlpha = ease;
  ctx.textAlign = 'center';
  ctx.fillStyle = '#F2F5FA';
  ctx.font = `700 ${'$'}{Math.round(52 * scale)}px "Space Grotesk", system-ui, sans-serif`;
  ctx.fillText('CODEFRAME', cx, cy + 148 * scale + (1 - ease) * 20 * scale);
  ctx.fillStyle = '#00F0B5';
  ctx.font = `500 ${'$'}{Math.round(18 * scale)}px "JetBrains Mono", monospace`;
  ctx.fillText(`FRAME ${'$'}{String(Math.floor(t * (p.fps || 60))).padStart(5, '0')}  •  ${'$'}{Math.round(prog * 100)}%`, cx, cy + 186 * scale);
  ctx.restore();

  // Top progress hairline
  ctx.fillStyle = 'rgba(255,255,255,0.08)';
  ctx.fillRect(0, 0, w, 4 * scale);
  ctx.fillStyle = '#00F0B5';
  ctx.fillRect(0, 0, w * prog, 4 * scale);
}
""".trimIndent()

    val QUICK_PROMPTS = listOf(
        "Neon cyber launch trailer with pulsing synthwave horizon & bold title",
        "Floating luminous particle galaxy orbiting a glowing glass ring",
        "Minimal Swiss geometric morphing shapes with crisp spring easing",
        "Animated data storytelling dashboard with rising glowing bar charts",
        "Golden cinematic dust particles & anamorphic lens flare title card",
        "Hypnotic audio spectrum visualizer with reactive radial frequency bars"
    )

    val REFINE_CHIPS = listOf(
        "Faster motion",
        "More particles",
        "Add glitch FX",
        "Warmer gold palette",
        "Bolder headline",
        "Slower cinematic drift"
    )

    fun starterProject(title: String = "Kinetic Pulse Demo"): VideoProject = VideoProject(
        title = title,
        prompt = "Cyber grid horizon with harmonic sine wave ribbons, orbiting particles, and kinetic typography",
        style = VideoStyle.NEON_CYBER.name,
        aspectRatio = "LANDSCAPE_16_9",
        width = 1280L,
        height = 720L,
        fps = 60L,
        durationSec = 10.0,
        engineCode = DEFAULT_STARTER_CODE,
        accentHex = "#00F0B5",
        bgHex = "#0B0D12",
        sceneCount = 1L,
        version = 1L,
        starred = false
    )

    fun buildStandaloneHtml(
        project: VideoProject,
        scenes: List<VideoScene> = emptyList(),
        autoPlay: Boolean = true,
        embeddedControls: Boolean = false
    ): String {
        val safeW = project.width.coerceIn(128L, 7680L)
        val safeH = project.height.coerceIn(128L, 4320L)
        val safeFps = project.fps.coerceIn(1L, 120L)
        val safeTitle = JSONObject.quote(project.title)
        val safeAccent = JSONObject.quote(project.accentHex.ifBlank { "#00F0B5" })
        val safeBg = JSONObject.quote(project.bgHex.ifBlank { "#0B0D12" })

        val effectiveDuration = if (scenes.isNotEmpty()) {
            scenes.sumOf { it.durationSec.coerceAtLeast(0.5) }
        } else {
            project.durationSec.coerceAtLeast(0.5)
        }

        val scenesJsonArray = JSONArray()
        if (scenes.isNotEmpty()) {
            scenes.sortedBy { it.orderIndex }.forEach { s ->
                scenesJsonArray.put(
                    JSONObject().apply {
                        put("title", s.title)
                        put("duration", s.durationSec.coerceAtLeast(0.5))
                        put("transition", SceneTransition.fromRaw(s.transition).name)
                        put("code", s.code)
                    }
                )
            }
        }

        val sanitizedMainCode = sanitizeScriptClosing(project.engineCode)
        val scenesJsonString = sanitizeScriptClosing(scenesJsonArray.toString())

        val controlsMarkup = if (embeddedControls) {
            """
            <div class="hud">
              <button id="btnPlay">Pause</button>
              <input id="scrub" type="range" min="0" max="1000" value="0"/>
              <span id="tc">00:00.00</span>
            </div>
            """.trimIndent()
        } else ""

        return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no"/>
<title>CodeFrame Player</title>
<style>
  * { box-sizing: border-box; margin: 0; padding: 0; }
  html, body {
    width: 100%; height: 100%;
    background: #06070A;
    display: flex; align-items: center; justify-content: center;
    overflow: hidden;
    font-family: system-ui, -apple-system, sans-serif;
  }
  canvas {
    max-width: 100%;
    max-height: 100%;
    width: auto;
    height: auto;
    aspect-ratio: ${safeW} / ${safeH};
    background: ${project.bgHex.ifBlank { "#0B0D12" }};
    display: block;
  }
  .hud {
    position: fixed; left: 16px; right: 16px; bottom: 16px;
    display: flex; gap: 10px; align-items: center;
    background: rgba(11,13,18,0.82); backdrop-filter: blur(12px);
    padding: 10px 14px; border-radius: 14px; border: 1px solid #2B3448;
    color: #F2F5FA; font-family: monospace; font-size: 12px;
  }
  .hud button {
    background: #00F0B5; color: #042119; border: 0; border-radius: 8px;
    padding: 6px 12px; font-weight: 700; cursor: pointer;
  }
  .hud input { flex: 1; accent-color: #00F0B5; }
</style>
</head>
<body>
<canvas id="cfCanvas" width="${safeW}" height="${safeH}"></canvas>
$controlsMarkup
<script>
(function() {
  const canvas = document.getElementById('cfCanvas');
  const ctx = canvas.getContext('2d');
  const W = $safeW;
  const H = $safeH;
  const FPS = $safeFps;
  const DURATION = $effectiveDuration;
  const PARAMS = {
    title: $safeTitle,
    accent: $safeAccent,
    bg: $safeBg,
    width: W,
    height: H,
    fps: FPS,
    duration: DURATION
  };

  let runtimeError = null;
  let playing = ${if (autoPlay) "true" else "false"};
  let loop = true;
  let speed = 1.0;
  let currentTime = 0;
  let lastTs = null;
  let lastBridgeMs = 0;

  // Offscreen buffers for multi-scene transitions
  const bufA = document.createElement('canvas');
  bufA.width = W; bufA.height = H;
  const ctxA = bufA.getContext('2d');
  const bufB = document.createElement('canvas');
  bufB.width = W; bufB.height = H;
  const ctxB = bufB.getContext('2d');

  // Compile main render function safely
  let mainRender = null;
  try {
    $sanitizedMainCode
    if (typeof render === 'function') {
      mainRender = render;
    } else if (window.CODEFRAME && typeof window.CODEFRAME.render === 'function') {
      mainRender = window.CODEFRAME.render;
    }
  } catch (err) {
    runtimeError = String(err);
  }

  // Compile optional multi-scene sequence
  const rawScenes = $scenesJsonString;
  const compiledScenes = [];
  for (let i = 0; i < rawScenes.length; i++) {
    const s = rawScenes[i];
    let fn = null;
    try {
      fn = new Function('ctx', 't', 'w', 'h', 'p', s.code + '\nif (typeof render === "function") { render(ctx, t, w, h, p); }');
    } catch (err) {
      runtimeError = 'Scene ' + (i + 1) + ': ' + String(err);
    }
    compiledScenes.push({
      title: s.title,
      duration: s.duration,
      transition: s.transition,
      fn: fn
    });
  }

  function drawError(targetCtx, msg) {
    targetCtx.fillStyle = '#180B0F';
    targetCtx.fillRect(0, 0, W, H);
    targetCtx.strokeStyle = '#FF5A6E';
    targetCtx.lineWidth = 4;
    targetCtx.strokeRect(24, 24, W - 48, H - 48);
    targetCtx.fillStyle = '#FF5A6E';
    targetCtx.font = 'bold ' + Math.round(Math.min(W, H) * 0.045) + 'px monospace';
    targetCtx.textAlign = 'center';
    targetCtx.fillText('CODE RUNTIME ERROR', W / 2, H * 0.42);
    targetCtx.fillStyle = '#F2F5FA';
    targetCtx.font = Math.round(Math.min(W, H) * 0.028) + 'px monospace';
    const clipped = msg.length > 90 ? msg.slice(0, 90) + '...' : msg;
    targetCtx.fillText(clipped, W / 2, H * 0.52);
  }

  function renderAtTime(t) {
    const clampedT = Math.max(0, Math.min(DURATION, t));
    if (runtimeError) {
      drawError(ctx, runtimeError);
      return;
    }
    try {
      ctx.save();
      ctx.setTransform(1, 0, 0, 1, 0, 0);
      ctx.globalAlpha = 1;
      if (compiledScenes.length > 1) {
        renderMultiScene(clampedT);
      } else if (compiledScenes.length === 1 && compiledScenes[0].fn) {
        compiledScenes[0].fn(ctx, clampedT, W, H, Object.assign({}, PARAMS, { duration: compiledScenes[0].duration }));
      } else if (mainRender) {
        mainRender(ctx, clampedT, W, H, PARAMS);
      } else {
        drawError(ctx, 'Define function render(ctx, t, w, h, p) { ... }');
      }
      ctx.restore();
    } catch (err) {
      ctx.restore();
      runtimeError = String(err);
      drawError(ctx, runtimeError);
      if (window.CodeFrameBridge && window.CodeFrameBridge.onError) {
        window.CodeFrameBridge.onError(runtimeError);
      }
    }
  }

  function renderMultiScene(t) {
    let cursor = 0;
    let activeIdx = compiledScenes.length - 1;
    let localT = 0;
    for (let i = 0; i < compiledScenes.length; i++) {
      const s = compiledScenes[i];
      if (t < cursor + s.duration || i === compiledScenes.length - 1) {
        activeIdx = i;
        localT = t - cursor;
        break;
      }
      cursor += s.duration;
    }
    const active = compiledScenes[activeIdx];
    const transDur = Math.min(0.6, active.duration * 0.28);
    if (activeIdx > 0 && localT < transDur && active.transition !== 'CUT') {
      const prev = compiledScenes[activeIdx - 1];
      const frac = localT / transDur;
      ctxA.save();
      ctxA.setTransform(1, 0, 0, 1, 0, 0);
      ctxA.clearRect(0, 0, W, H);
      if (prev.fn) prev.fn(ctxA, prev.duration, W, H, Object.assign({}, PARAMS, { duration: prev.duration }));
      ctxA.restore();

      ctxB.save();
      ctxB.setTransform(1, 0, 0, 1, 0, 0);
      ctxB.clearRect(0, 0, W, H);
      if (active.fn) active.fn(ctxB, localT, W, H, Object.assign({}, PARAMS, { duration: active.duration }));
      ctxB.restore();

      ctx.drawImage(bufA, 0, 0);
      if (active.transition === 'CROSSFADE') {
        ctx.globalAlpha = frac;
        ctx.drawImage(bufB, 0, 0);
        ctx.globalAlpha = 1;
      } else if (active.transition === 'SLIDE_LEFT') {
        const ease = 1 - Math.pow(1 - frac, 3);
        ctx.drawImage(bufA, -W * ease, 0);
        ctx.drawImage(bufB, W * (1 - ease), 0);
      } else if (active.transition === 'ZOOM_IN') {
        const s = 1.25 - 0.25 * frac;
        ctx.globalAlpha = frac;
        ctx.save();
        ctx.translate(W / 2, H / 2);
        ctx.scale(s, s);
        ctx.drawImage(bufB, -W / 2, -H / 2);
        ctx.restore();
        ctx.globalAlpha = 1;
      } else if (active.transition === 'WIPE') {
        ctx.save();
        ctx.beginPath();
        ctx.rect(0, 0, W * frac, H);
        ctx.clip();
        ctx.drawImage(bufB, 0, 0);
        ctx.restore();
      } else if (active.transition === 'GLITCH') {
        ctx.drawImage(bufB, 0, 0);
        const slices = 8;
        const sh = H / slices;
        for (let k = 0; k < slices; k++) {
          const shift = Math.sin(frac * 40 + k * 7) * (1 - frac) * 60;
          ctx.drawImage(k % 2 === 0 ? bufA : bufB, 0, k * sh, W, sh, shift, k * sh, W, sh);
        }
      } else {
        ctx.drawImage(bufB, 0, 0);
      }
    } else if (active.fn) {
      active.fn(ctx, localT, W, H, Object.assign({}, PARAMS, { duration: active.duration }));
    }
  }

  function tick(ts) {
    if (lastTs === null) lastTs = ts;
    const dt = Math.min(0.1, (ts - lastTs) / 1000);
    lastTs = ts;
    if (playing) {
      currentTime += dt * speed;
      if (currentTime >= DURATION) {
        if (loop) currentTime = currentTime % DURATION;
        else { currentTime = DURATION; playing = false; }
      }
    }
    renderAtTime(currentTime);
    if (ts - lastBridgeMs > 60) {
      lastBridgeMs = ts;
      if (window.CodeFrameBridge && window.CodeFrameBridge.onProgress) {
        window.CodeFrameBridge.onProgress(currentTime, DURATION, playing);
      }
      const scrub = document.getElementById('scrub');
      const tc = document.getElementById('tc');
      if (scrub) scrub.value = Math.round((currentTime / DURATION) * 1000);
      if (tc) tc.textContent = currentTime.toFixed(2) + 's';
    }
    requestAnimationFrame(tick);
  }

  // Deterministic export & control API
  window.__cfPlay = function() { playing = true; lastTs = null; };
  window.__cfPause = function() { playing = false; };
  window.__cfSeek = function(sec) {
    currentTime = Math.max(0, Math.min(DURATION, Number(sec) || 0));
    renderAtTime(currentTime);
    if (window.CodeFrameBridge && window.CodeFrameBridge.onProgress) {
      window.CodeFrameBridge.onProgress(currentTime, DURATION, playing);
    }
  };
  window.__cfSetSpeed = function(s) { speed = Math.max(0.1, Math.min(4.0, Number(s) || 1.0)); };
  window.__cfSetLoop = function(l) { loop = Boolean(l); };
  window.__cfCaptureFrame = function(sec, outW, outH) {
    try {
      playing = false;
      currentTime = Math.max(0, Math.min(DURATION, Number(sec) || 0));
      renderAtTime(currentTime);
      if (outW && outH && (outW !== W || outH !== H)) {
        const tmp = document.createElement('canvas');
        tmp.width = outW; tmp.height = outH;
        const tctx = tmp.getContext('2d');
        tctx.drawImage(canvas, 0, 0, outW, outH);
        return tmp.toDataURL('image/jpeg', 0.9);
      }
      return canvas.toDataURL('image/jpeg', 0.9);
    } catch (e) {
      return '';
    }
  };

  const btnPlay = document.getElementById('btnPlay');
  const scrub = document.getElementById('scrub');
  if (btnPlay) {
    btnPlay.addEventListener('click', function() {
      playing = !playing;
      btnPlay.textContent = playing ? 'Pause' : 'Play';
    });
  }
  if (scrub) {
    scrub.addEventListener('input', function() {
      playing = false;
      currentTime = (Number(scrub.value) / 1000) * DURATION;
      renderAtTime(currentTime);
    });
  }

  renderAtTime(0);
  requestAnimationFrame(tick);
})();
</script>
</body>
</html>
""".trimIndent()
    }

    private fun sanitizeScriptClosing(input: String): String =
        input.replace("</script", "<\\/script", ignoreCase = true)
}
