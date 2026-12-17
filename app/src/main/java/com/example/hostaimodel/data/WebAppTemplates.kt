package com.example.hostaimodel.data

data class WebAppTemplate(
    val id: String,
    val name: String,
    val category: String,
    val badge: String,
    val modelName: String,
    val modelType: String,
    val endpointFormat: String,
    val description: String,
    val starterPrompt: String,
    val supportsTextToVideo: Boolean = false,
    val supportsImageToVideo: Boolean = false,
    val supportsVideoToVideo: Boolean = false,
    val supportsAudioToVideo: Boolean = false
)

object WebAppTemplates {

    val allTemplates: List<WebAppTemplate> = listOf(
        WebAppTemplate(
            id = "omnivideo_all_in_one",
            name = "OmniVideo-4 All-in-One Studio",
            category = "Multimodal Video",
            badge = "4-in-1 Video",
            modelName = "OmniVideo-4 Multimodal",
            modelType = "Video",
            endpointFormat = "/v1/video/generations",
            description = "Unified AI video suite supporting Text-to-Video, Image-to-Video, Video-to-Video restyling, and Audio-to-Video synthesis with WebM rendering.",
            starterPrompt = "Build an all-in-one OmniVideo-4 multimodal video studio with tabs for Text-to-Video, Image-to-Video, Video-to-Video, and Audio-to-Video, file uploaders, canvas WebM video renderer, player, and API key drawer.",
            supportsTextToVideo = true,
            supportsImageToVideo = true,
            supportsVideoToVideo = true,
            supportsAudioToVideo = true
        ),
        WebAppTemplate(
            id = "text_to_video",
            name = "Text to Video Generator",
            category = "Video Generation",
            badge = "Text -> Video",
            modelName = "OmniVideo-4 Multimodal",
            modelType = "Video",
            endpointFormat = "/v1/video/generations",
            description = "Turn written scripts, scenes, and camera cues into animated multi-scene videos with live WebM export.",
            starterPrompt = "Create a sleek Text-to-Video studio where prompts become directed multi-scene storyboard frames rendered to playable and downloadable WebM video.",
            supportsTextToVideo = true
        ),
        WebAppTemplate(
            id = "image_to_video",
            name = "Image to Video Animator",
            category = "Video Generation",
            badge = "Image -> Video",
            modelName = "OmniVideo-4 Multimodal",
            modelType = "Video",
            endpointFormat = "/v1/video/generations",
            description = "Upload a still photo or artwork and animate it with AI-directed camera pans, parallax motion, and cinematic lighting.",
            starterPrompt = "Build an Image-to-Video animator supporting image uploads, motion presets (zoom, pan, orbit), AI motion direction, and live WebM export.",
            supportsImageToVideo = true
        ),
        WebAppTemplate(
            id = "video_to_video",
            name = "Video to Video Remix",
            category = "Video Generation",
            badge = "Video -> Video",
            modelName = "OmniVideo-4 Multimodal",
            modelType = "Video",
            endpointFormat = "/v1/video/generations",
            description = "Upload an existing clip, let Gemini 4 Hydrogen analyze frames, and restyle color grades, overlays, and pacing into a new WebM video.",
            starterPrompt = "Build a Video-to-Video restyler supporting video clip upload, AI frame analysis, visual filter & style transfer overlays, and WebM export.",
            supportsVideoToVideo = true
        ),
        WebAppTemplate(
            id = "audio_to_video",
            name = "Audio to Video Visualizer",
            category = "Video Generation",
            badge = "Audio -> Video",
            modelName = "OmniVideo-4 Multimodal",
            modelType = "Video",
            endpointFormat = "/v1/video/generations",
            description = "Upload music, voiceover, or soundscapes to generate beat-reactive scenes, dynamic captions, and downloadable WebM music videos.",
            starterPrompt = "Build an Audio-to-Video generator supporting audio upload, AI mood/lyric scene direction, beat-synced canvas animation, and WebM export.",
            supportsAudioToVideo = true
        ),
        WebAppTemplate(
            id = "ai_chat_portal",
            name = "AI Chat & Support Portal",
            category = "Conversational",
            badge = "LLM Chat",
            modelName = "Gemini 4 Hydrogen",
            modelType = "LLM",
            endpointFormat = "/v1/chat/completions",
            description = "Full-stack multi-turn AI chat portal with persona presets, /api/kv thread history, API key manager, and markdown code formatting.",
            starterPrompt = "Build a modern ChatGPT-like AI Chat & Support Portal connected to /v1/chat/completions and /api/kv session history."
        ),
        WebAppTemplate(
            id = "vision_doc_analyzer",
            name = "Vision & Document Analyzer",
            category = "Vision",
            badge = "Multimodal",
            modelName = "Gemini 4 Hydrogen Vision",
            modelType = "Vision",
            endpointFormat = "/v1/chat/completions",
            description = "Upload screenshots, invoices, or diagrams to extract structured insights, JSON payloads, and actionable summaries.",
            starterPrompt = "Build a Vision & Document Analyzer web app with drag-and-drop image upload, JSON inspector, and /api/kv saved reports."
        ),
        WebAppTemplate(
            id = "image_asset_studio",
            name = "AI Image & Asset Studio",
            category = "Image Design",
            badge = "Image Gen",
            modelName = "Nano Banana 2.1 Studio",
            modelType = "Image",
            endpointFormat = "/v1/images/generations",
            description = "Creative prompt builder for marketing banners, product shots, and concept art with style presets and project gallery.",
            starterPrompt = "Build an AI Image & Asset Studio with aspect-ratio controls, style modifiers, prompt library, and gallery saved to /api/kv."
        ),
        WebAppTemplate(
            id = "code_sql_architect",
            name = "Code & SQL Architect",
            category = "Developer Tools",
            badge = "Code Lab",
            modelName = "Gemini 4 Hydrogen Coder",
            modelType = "LLM",
            endpointFormat = "/v1/chat/completions",
            description = "Developer assistant for generating API endpoints, SQL queries, unit tests, and refactors with copy-ready code panes.",
            starterPrompt = "Build a developer Code & SQL Architect IDE web app with language tabs, snippet persistence via /api/kv, and live API tester."
        ),
        WebAppTemplate(
            id = "voice_audio_assistant",
            name = "Voice & Audio Studio",
            category = "Audio",
            badge = "Audio AI",
            modelName = "Gemini 4 Hydrogen Audio",
            modelType = "Audio",
            endpointFormat = "/v1/audio/transcriptions",
            description = "Upload voice memos, podcasts, or meetings for AI transcription, chaptering, action items, and audio Q&A.",
            starterPrompt = "Build a Voice & Audio Studio web app supporting audio uploads, AI transcription, meeting action-item extraction, and /api/kv history."
        )
    )

    fun findById(id: String?): WebAppTemplate? {
        if (id.isNullOrBlank()) return null
        return allTemplates.firstOrNull { it.id == id }
    }

    fun buildFilesForTemplate(
        template: WebAppTemplate,
        appName: String = template.name,
        subdomainUrl: String = "https://omnivideo-4-studio.hostaimodel.app"
    ): List<WebAppFile> {
        return if (template.modelType.equals("Video", ignoreCase = true)) {
            buildVideoStudioFiles(
                appName = appName,
                modelName = template.modelName,
                description = template.description,
                endpointFormat = template.endpointFormat,
                defaultMode = when (template.id) {
                    "image_to_video" -> "image-to-video"
                    "video_to_video" -> "video-to-video"
                    "audio_to_video" -> "audio-to-video"
                    else -> "text-to-video"
                },
                subdomainUrl = subdomainUrl
            )
        } else {
            WebAppBundle.buildStarterWebAppFiles(
                appName = appName,
                modelName = template.modelName,
                modelType = template.modelType,
                description = template.description,
                endpointFormat = template.endpointFormat,
                subdomainUrl = subdomainUrl
            )
        }
    }

    fun buildVideoStudioFiles(
        appName: String,
        modelName: String,
        description: String,
        endpointFormat: String = "/v1/video/generations",
        defaultMode: String = "text-to-video",
        subdomainUrl: String = "https://omnivideo-4-studio.hostaimodel.app"
    ): List<WebAppFile> {
        val safeTitle = appName.replace("<", "&lt;").replace(">", "&gt;")
        val safeModel = modelName.replace("<", "&lt;").replace(">", "&gt;")
        val safeDesc = description.replace("<", "&lt;").replace(">", "&gt;")

        val html = """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>$safeTitle</title>
  <link rel="stylesheet" href="styles.css" />
</head>
<body data-theme="dark">
  <div class="shell">
    <header class="topbar">
      <div class="brand">
        <span class="dot"></span>
        <div>
          <strong>$safeTitle</strong>
          <small>$safeModel | Gemini 4 Hydrogen Multimodal</small>
        </div>
      </div>
      <div class="top-actions">
        <button id="themeBtn" class="ghost-btn" type="button">Theme</button>
        <button id="keysBtn" class="ghost-btn" type="button">API Key</button>
      </div>
    </header>

    <main class="workspace">
      <section class="panel controls">
        <p class="subtitle">$safeDesc</p>

        <div class="mode-tabs" role="tablist">
          <button class="mode-tab" data-mode="text-to-video" type="button">Text to Video</button>
          <button class="mode-tab" data-mode="image-to-video" type="button">Image to Video</button>
          <button class="mode-tab" data-mode="video-to-video" type="button">Video to Video</button>
          <button class="mode-tab" data-mode="audio-to-video" type="button">Audio to Video</button>
        </div>

        <div id="uploadZone" class="upload-box hidden">
          <label id="uploadLabel" for="mediaInput">Upload source media (max 15 MB)</label>
          <input id="mediaInput" type="file" />
          <div id="mediaInfo" class="muted">No file selected yet</div>
          <img id="sourceImagePreview" class="media-thumb hidden" alt="Source preview" />
          <video id="sourceVideoPreview" class="media-thumb hidden" controls muted playsinline></video>
          <audio id="sourceAudioPreview" class="audio-thumb hidden" controls></audio>
        </div>

        <label class="field-label" for="promptInput">Creative Prompt / Motion Direction</label>
        <textarea id="promptInput" rows="3" placeholder="Describe scenes, camera motion, lighting, color palette, and pacing..."></textarea>

        <div class="row-2">
          <div>
            <label class="field-label" for="durationSelect">Duration</label>
            <select id="durationSelect">
              <option value="4">4 seconds</option>
              <option value="6" selected>6 seconds</option>
              <option value="8">8 seconds</option>
            </select>
          </div>
          <div>
            <label class="field-label" for="styleSelect">Visual Style</label>
            <select id="styleSelect">
              <option value="cinematic">Cinematic</option>
              <option value="neon">Cyber Neon</option>
              <option value="editorial">Minimal Editorial</option>
              <option value="anime">Stylized Motion</option>
            </select>
          </div>
        </div>

        <button id="generateBtn" class="primary-btn" type="button">Generate Video</button>
        <div id="statusBar" class="status-bar">Ready. Select a mode and press Generate Video.</div>
      </section>

      <section class="panel stage">
        <div class="stage-head">
          <strong>Rendered Video Output</strong>
          <a id="downloadLink" class="ghost-btn hidden" download="omnivideo-output.webm">Download .webm</a>
        </div>
        <div class="player-frame">
          <canvas id="renderCanvas" width="640" height="360"></canvas>
          <video id="outputVideo" class="hidden" controls loop playsinline></video>
        </div>
        <div id="storyboardBox" class="storyboard-box">
          <div class="muted">AI Scene Director & Keyframe Breakdown will appear here after generation.</div>
        </div>
      </section>
    </main>

    <section id="apiPanel" class="panel api-panel hidden">
      <div class="stage-head">
        <strong>API Endpoint & Key Vault</strong>
        <button id="closeApiBtn" class="ghost-btn" type="button">Close</button>
      </div>
      <div class="code-box">POST $endpointFormat | Host: $subdomainUrl</div>
      <div class="row-2">
        <input id="apiKeyInput" type="text" placeholder="Bearer sk-live-..." />
        <button id="saveKeyBtn" class="primary-btn" type="button">Save Key</button>
      </div>
      <div id="savedProjectsList" class="muted">Saved renders load from /api/kv/projects</div>
    </section>
  </div>
  <script src="app.js"></script>
</body>
</html>
        """.trimIndent()

        val css = """
:root {
  --bg: #0b0d12;
  --surface: #131722;
  --surface-2: #1b2131;
  --border: #262e42;
  --text: #f8fafc;
  --muted: #94a3b8;
  --accent: #6366f1;
  --accent-2: #8b5cf6;
}
body[data-theme="light"] {
  --bg: #f4f6fb;
  --surface: #ffffff;
  --surface-2: #eef2ff;
  --border: #d9e0f0;
  --text: #0f172a;
  --muted: #475569;
}
* { box-sizing: border-box; }
body {
  margin: 0;
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
  background: var(--bg);
  color: var(--text);
}
.shell { max-width: 1120px; margin: 0 auto; padding: 14px; display: flex; flex-direction: column; gap: 14px; }
.topbar {
  display: flex; justify-content: space-between; align-items: center; gap: 12px;
  background: var(--surface); border: 1px solid var(--border); border-radius: 16px; padding: 12px 16px;
}
.brand { display: flex; align-items: center; gap: 10px; }
.brand small { display: block; color: var(--muted); font-size: 11px; }
.dot { width: 10px; height: 10px; border-radius: 50%; background: #22c55e; box-shadow: 0 0 10px #22c55e; }
.top-actions { display: flex; gap: 8px; }
.workspace { display: grid; grid-template-columns: 1fr 1.15fr; gap: 14px; }
@media (max-width: 760px) { .workspace { grid-template-columns: 1fr; } }
.panel {
  background: var(--surface); border: 1px solid var(--border); border-radius: 16px; padding: 16px;
  display: flex; flex-direction: column; gap: 12px;
}
.subtitle { margin: 0; font-size: 13px; color: var(--muted); line-height: 1.45; }
.mode-tabs { display: grid; grid-template-columns: repeat(2, 1fr); gap: 8px; }
.mode-tab {
  background: var(--surface-2); color: var(--muted); border: 1px solid var(--border);
  border-radius: 10px; padding: 10px 8px; font-size: 12px; font-weight: 600; cursor: pointer;
}
.mode-tab.active {
  color: #fff; border-color: var(--accent);
  background: linear-gradient(135deg, var(--accent), var(--accent-2));
}
.upload-box {
  border: 1px dashed var(--accent); background: var(--surface-2); border-radius: 12px; padding: 12px;
  display: flex; flex-direction: column; gap: 8px;
}
.media-thumb { width: 100%; max-height: 150px; object-fit: contain; border-radius: 8px; background: #000; }
.audio-thumb { width: 100%; }
.field-label { font-size: 12px; font-weight: 600; color: var(--muted); }
textarea, select, input {
  width: 100%; background: var(--surface-2); color: var(--text); border: 1px solid var(--border);
  border-radius: 10px; padding: 10px 12px; font-size: 14px;
}
.row-2 { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
.primary-btn {
  background: linear-gradient(135deg, var(--accent), var(--accent-2)); color: #fff; border: none;
  border-radius: 12px; padding: 12px 16px; font-weight: 700; font-size: 14px; cursor: pointer;
}
.primary-btn:disabled { opacity: 0.55; cursor: wait; }
.ghost-btn {
  background: var(--surface-2); color: var(--text); border: 1px solid var(--border);
  border-radius: 10px; padding: 8px 12px; font-size: 12px; font-weight: 600; cursor: pointer; text-decoration: none;
}
.status-bar { font-size: 12px; color: var(--muted); padding: 8px 10px; background: var(--surface-2); border-radius: 8px; }
.stage-head { display: flex; justify-content: space-between; align-items: center; }
.player-frame {
  width: 100%; aspect-ratio: 16 / 9; background: #05070b; border-radius: 12px; overflow: hidden;
  border: 1px solid var(--border); display: flex; align-items: center; justify-content: center;
}
.player-frame canvas, .player-frame video { width: 100%; height: 100%; object-fit: cover; display: block; }
.storyboard-box {
  background: var(--surface-2); border: 1px solid var(--border); border-radius: 12px; padding: 12px;
  font-size: 12px; line-height: 1.5; max-height: 200px; overflow-y: auto; white-space: pre-wrap;
}
.code-box {
  font-family: monospace; font-size: 12px; background: #05070b; color: #a5b4fc;
  padding: 10px; border-radius: 10px; border: 1px solid var(--border); word-break: break-all;
}
.muted { font-size: 12px; color: var(--muted); }
.hidden { display: none !important; }
        """.trimIndent()

        val js = """
const ENDPOINT = "$endpointFormat";
const DEFAULT_MODE = "$defaultMode";
let currentMode = DEFAULT_MODE;
let uploadedMediaDataUrl = "";
let uploadedMediaMime = "";
let activeApiKey = localStorage.getItem("omnivideo_api_key") || "";

const modeTabs = document.querySelectorAll(".mode-tab");
const uploadZone = document.getElementById("uploadZone");
const uploadLabel = document.getElementById("uploadLabel");
const mediaInput = document.getElementById("mediaInput");
const mediaInfo = document.getElementById("mediaInfo");
const srcImg = document.getElementById("sourceImagePreview");
const srcVid = document.getElementById("sourceVideoPreview");
const srcAud = document.getElementById("sourceAudioPreview");
const promptInput = document.getElementById("promptInput");
const generateBtn = document.getElementById("generateBtn");
const statusBar = document.getElementById("statusBar");
const renderCanvas = document.getElementById("renderCanvas");
const outputVideo = document.getElementById("outputVideo");
const downloadLink = document.getElementById("downloadLink");
const storyboardBox = document.getElementById("storyboardBox");
const apiPanel = document.getElementById("apiPanel");
const apiKeyInput = document.getElementById("apiKeyInput");

apiKeyInput.value = activeApiKey;

function setMode(mode) {
  currentMode = mode;
  modeTabs.forEach(t => t.classList.toggle("active", t.dataset.mode === mode));
  uploadedMediaDataUrl = "";
  uploadedMediaMime = "";
  srcImg.classList.add("hidden");
  srcVid.classList.add("hidden");
  srcAud.classList.add("hidden");
  mediaInfo.textContent = "No file selected yet";
  mediaInput.value = "";

  if (mode === "text-to-video") {
    uploadZone.classList.add("hidden");
    promptInput.placeholder = "Example: A glowing neon train speeding over a misty ocean bridge at sunset...";
  } else {
    uploadZone.classList.remove("hidden");
    if (mode === "image-to-video") {
      uploadLabel.textContent = "Upload Source Image (PNG/JPG/WebP)";
      mediaInput.accept = "image/*";
      promptInput.placeholder = "Describe how the image should animate (camera zoom, clouds moving, light flare)...";
    } else if (mode === "video-to-video") {
      uploadLabel.textContent = "Upload Source Video (MP4/WebM, max 15 MB)";
      mediaInput.accept = "video/*";
      promptInput.placeholder = "Describe style transfer, pacing, color grade, or remix transformation...";
    } else {
      uploadLabel.textContent = "Upload Source Audio (MP3/WAV/M4A, max 15 MB)";
      mediaInput.accept = "audio/*";
      promptInput.placeholder = "Describe the visual theme, lyric scenes, and energy matching your audio...";
    }
  }
}

modeTabs.forEach(btn => btn.addEventListener("click", () => setMode(btn.dataset.mode)));
setMode(DEFAULT_MODE);

mediaInput.addEventListener("change", () => {
  const file = mediaInput.files && mediaInput.files[0];
  if (!file) return;
  if (file.size > 15 * 1024 * 1024) {
    statusBar.textContent = "File exceeds 15 MB limit. Please choose a smaller file.";
    return;
  }
  uploadedMediaMime = file.type || "application/octet-stream";
  mediaInfo.textContent = file.name + " (" + Math.round(file.size / 1024) + " KB)";
  const reader = new FileReader();
  reader.onload = () => {
    uploadedMediaDataUrl = String(reader.result || "");
    srcImg.classList.add("hidden");
    srcVid.classList.add("hidden");
    srcAud.classList.add("hidden");
    if (uploadedMediaMime.startsWith("image/")) {
      srcImg.src = uploadedMediaDataUrl;
      srcImg.classList.remove("hidden");
    } else if (uploadedMediaMime.startsWith("video/")) {
      srcVid.src = uploadedMediaDataUrl;
      srcVid.classList.remove("hidden");
    } else if (uploadedMediaMime.startsWith("audio/")) {
      srcAud.src = uploadedMediaDataUrl;
      srcAud.classList.remove("hidden");
    }
  };
  reader.readAsDataURL(file);
});

document.getElementById("themeBtn").addEventListener("click", () => {
  const cur = document.body.getAttribute("data-theme") || "dark";
  document.body.setAttribute("data-theme", cur === "dark" ? "light" : "dark");
});
document.getElementById("keysBtn").addEventListener("click", () => apiPanel.classList.toggle("hidden"));
document.getElementById("closeApiBtn").addEventListener("click", () => apiPanel.classList.add("hidden"));
document.getElementById("saveKeyBtn").addEventListener("click", () => {
  activeApiKey = apiKeyInput.value.trim();
  localStorage.setItem("omnivideo_api_key", activeApiKey);
  statusBar.textContent = activeApiKey ? "API key saved." : "API key cleared.";
});

function parseDirectorScenes(aiText, fallbackPrompt) {
  try {
    const start = aiText.indexOf("{");
    const end = aiText.lastIndexOf("}");
    if (start !== -1 && end > start) {
      const parsed = JSON.parse(aiText.slice(start, end + 1));
      if (Array.isArray(parsed.scenes) && parsed.scenes.length > 0) return parsed.scenes;
    }
  } catch (_) {}
  return [
    { caption: fallbackPrompt || "Opening Wide Establishing Shot", palette: ["#0f172a", "#6366f1", "#38bdf8"], motion: "zoom-in" },
    { caption: "Dynamic Mid-Motion Progression", palette: ["#1e1b4b", "#8b5cf6", "#f472b6"], motion: "pan-right" },
    { caption: "Atmospheric Finale", palette: ["#090d16", "#22d3ee", "#818cf8"], motion: "pulse" }
  ];
}

async function renderCanvasToWebM(scenes, durationSec, styleName) {
  const ctx = renderCanvas.getContext("2d");
  const w = renderCanvas.width;
  const h = renderCanvas.height;
  renderCanvas.classList.remove("hidden");
  outputVideo.classList.add("hidden");

  const stream = renderCanvas.captureStream ? renderCanvas.captureStream(30) : null;
  let recorder = null;
  const chunks = [];
  if (stream && typeof MediaRecorder !== "undefined") {
    try {
      recorder = new MediaRecorder(stream, { mimeType: "video/webm" });
    } catch (_) {
      try { recorder = new MediaRecorder(stream); } catch (__) { recorder = null; }
    }
    if (recorder) {
      recorder.ondataavailable = e => { if (e.data && e.data.size > 0) chunks.push(e.data); };
      recorder.start();
    }
  }

  const totalFrames = Math.max(60, durationSec * 30);
  for (let frame = 0; frame < totalFrames; frame++) {
    const progress = frame / totalFrames;
    const sceneIdx = Math.min(scenes.length - 1, Math.floor(progress * scenes.length));
    const scene = scenes[sceneIdx];
    const pal = Array.isArray(scene.palette) && scene.palette.length >= 2 ? scene.palette : ["#0f172a", "#6366f1", "#38bdf8"];

    const grad = ctx.createLinearGradient(0, 0, w, h);
    grad.addColorStop(0, pal[0] || "#0f172a");
    grad.addColorStop(0.55, pal[1] || "#6366f1");
    grad.addColorStop(1, pal[2] || pal[1] || "#38bdf8");
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, w, h);

    if (currentMode === "image-to-video" && srcImg.complete && srcImg.naturalWidth > 0) {
      const scale = 1.0 + progress * 0.16;
      const dw = w * scale;
      const dh = h * scale;
      const dx = (w - dw) * 0.5 + Math.sin(progress * Math.PI * 2) * 14;
      const dy = (h - dh) * 0.5;
      ctx.save();
      ctx.globalAlpha = 0.92;
      ctx.drawImage(srcImg, dx, dy, dw, dh);
      ctx.restore();
    } else if (currentMode === "video-to-video" && srcVid.readyState >= 2) {
      ctx.save();
      ctx.filter = styleName === "neon" ? "contrast(1.3) saturate(1.8)" : "contrast(1.15) hue-rotate(" + Math.round(progress * 90) + "deg)";
      ctx.drawImage(srcVid, 0, 0, w, h);
      ctx.restore();
    }

    // Animated kinetic light particles & waveform bars
    ctx.save();
    for (let i = 0; i < 18; i++) {
      const x = ((i * 47 + frame * 2.2) % (w + 40)) - 20;
      const y = h * 0.5 + Math.sin(frame * 0.08 + i) * 70;
      ctx.fillStyle = "rgba(255,255,255,0.22)";
      ctx.beginPath();
      ctx.arc(x, y, 3 + (i % 4), 0, Math.PI * 2);
      ctx.fill();
    }
    if (currentMode === "audio-to-video") {
      for (let b = 0; b < 32; b++) {
        const bh = 16 + Math.abs(Math.sin(frame * 0.25 + b * 0.6)) * 90;
        ctx.fillStyle = "rgba(255,255,255,0.72)";
        ctx.fillRect(40 + b * 18, h - 56 - bh, 10, bh);
      }
    }
    ctx.restore();

    ctx.fillStyle = "rgba(8,10,16,0.62)";
    ctx.fillRect(20, h - 52, w - 40, 36);
    ctx.fillStyle = "#f8fafc";
    ctx.font = "600 15px sans-serif";
    ctx.fillText((scene.caption || "Scene " + (sceneIdx + 1)).slice(0, 62), 32, h - 29);

    await new Promise(r => setTimeout(r, 33));
  }

  if (recorder && recorder.state !== "inactive") {
    await new Promise(resolve => {
      recorder.onstop = resolve;
      recorder.stop();
    });
    if (chunks.length > 0) {
      const blob = new Blob(chunks, { type: "video/webm" });
      const url = URL.createObjectURL(blob);
      outputVideo.src = url;
      downloadLink.href = url;
      downloadLink.classList.remove("hidden");
      renderCanvas.classList.add("hidden");
      outputVideo.classList.remove("hidden");
      outputVideo.play().catch(() => {});
    }
  }
}

generateBtn.addEventListener("click", async () => {
  const promptText = promptInput.value.trim();
  if (!promptText && !uploadedMediaDataUrl) {
    statusBar.textContent = "Enter a prompt or upload media first.";
    return;
  }
  generateBtn.disabled = true;
  downloadLink.classList.add("hidden");
  statusBar.textContent = "Gemini 4 Hydrogen is directing video scenes (" + currentMode + ")...";

  const durationSec = Number(document.getElementById("durationSelect").value || "6");
  const styleName = document.getElementById("styleSelect").value || "cinematic";

  const directorInstruction = "Mode: " + currentMode + ", Style: " + styleName + ", Duration: " + durationSec + "s. Prompt: " + (promptText || "Transform uploaded media into dynamic video") + ". Respond with concise JSON containing summary and scenes array where each scene has caption, palette (3 hex colors), and motion.";

  try {
    const headers = { "Content-Type": "application/json" };
    if (activeApiKey) headers["Authorization"] = "Bearer " + activeApiKey;

    const res = await fetch(ENDPOINT, {
      method: "POST",
      headers,
      body: JSON.stringify({
        model: "$safeModel",
        mode: currentMode,
        prompt: directorInstruction,
        mediaData: uploadedMediaDataUrl || undefined,
        mediaMimeType: uploadedMediaMime || undefined
      })
    });
    const data = await res.json();
    if (!res.ok) throw new Error(data.error || "API error " + res.status);

    const outputText = data.output || (data.choices && data.choices[0] && data.choices[0].message && data.choices[0].message.content) || "";
    storyboardBox.textContent = outputText;
    const scenes = parseDirectorScenes(outputText, promptText);
    statusBar.textContent = "Rendering playable WebM video (" + durationSec + "s)...";
    if (currentMode === "video-to-video" && srcVid.src) {
      srcVid.play().catch(() => {});
    }
    await renderCanvasToWebM(scenes, durationSec, styleName);
    statusBar.textContent = "Video ready! Play above or tap Download .webm.";

    fetch("/api/kv/projects", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ value: { mode: currentMode, prompt: promptText, ts: Date.now() } })
    }).catch(() => {});
  } catch (err) {
    statusBar.textContent = "Error: " + (err && err.message ? err.message : String(err));
  } finally {
    generateBtn.disabled = false;
  }
});
        """.trimIndent()

        return listOf(
            WebAppFile("index.html", html),
            WebAppFile("styles.css", css),
            WebAppFile("app.js", js)
        )
    }
}
