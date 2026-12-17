package com.example.hostaimodel.data

import org.json.JSONArray
import org.json.JSONObject

data class ParsedWebAppGeneration(
    val files: List<WebAppFile>,
    val entryPoint: String,
    val description: String,
    val diffSummary: String
)

data class WebAppValidationResult(
    val isValid: Boolean,
    val missingFeatures: List<String>
)

object WebAppBundle {

    fun parseAiFileTreeJson(rawInput: String): Result<ParsedWebAppGeneration> {
        val cleaned = stripMarkdownCodeFences(rawInput.trim())
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("AI returned an empty response."))
        }

        // First try delimited multi-file format: <<<FILE:path>>>...<<<END_FILE>>>
        val delimitedResult = parseDelimitedFileBlocks(cleaned)
        if (delimitedResult != null) {
            return Result.success(delimitedResult)
        }

        // Next extract JSON object substring if wrapped in surrounding prose
        val jsonCandidate = extractTopLevelJsonObject(cleaned) ?: cleaned
        return try {
            val json = JSONObject(jsonCandidate)
            val filesArray = json.optJSONArray("files") ?: JSONArray()
            val files = mutableListOf<WebAppFile>()
            for (i in 0 until filesArray.length()) {
                val obj = filesArray.optJSONObject(i) ?: continue
                val path = sanitizeRelativePath(obj.optString("path", ""))
                val content = obj.optString("content", "")
                if (path.isNotBlank() && content.isNotBlank()) {
                    files.add(WebAppFile(path = path, content = content))
                }
            }
            if (files.isEmpty()) {
                return Result.failure(IllegalArgumentException("Generated JSON contains no valid files."))
            }
            val rawEntry = sanitizeRelativePath(json.optString("entryPoint", "index.html"))
                .ifBlank { "index.html" }
            val entryPoint = if (files.any { it.path.equals(rawEntry, ignoreCase = true) }) {
                files.first { it.path.equals(rawEntry, ignoreCase = true) }.path
            } else {
                files.firstOrNull { it.path.endsWith(".html", ignoreCase = true) }?.path
                    ?: return Result.failure(IllegalArgumentException("Entry point '$rawEntry' missing from generated files."))
            }
            val description = json.optString("description", "AI-generated web application")
            val diffSummary = json.optString("diffSummary", description)
            Result.success(
                ParsedWebAppGeneration(
                    files = files,
                    entryPoint = entryPoint,
                    description = description,
                    diffSummary = diffSummary
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Invalid bundle format: ${e.localizedMessage}"))
        }
    }

    private fun stripMarkdownCodeFences(input: String): String {
        var text = input.trim()
        if (text.startsWith("```")) {
            val firstNewline = text.indexOf('\n')
            if (firstNewline != -1) {
                text = text.substring(firstNewline + 1)
            }
            if (text.endsWith("```")) {
                text = text.removeSuffix("```")
            }
        }
        return text.trim()
    }

    private fun extractTopLevelJsonObject(text: String): String? {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start == -1 || end <= start) return null
        return text.substring(start, end + 1)
    }

    private fun parseDelimitedFileBlocks(text: String): ParsedWebAppGeneration? {
        val fileRegex = Regex(
            pattern = """(?:<<<|===)FILE:\s*([^\r\n>=]+?)\s*(?:>>>|===)\s*\r?\n([\s\S]*?)(?:<<<|===)END_FILE(?:>>>|===)""",
            options = setOf(RegexOption.IGNORE_CASE)
        )
        val matches = fileRegex.findAll(text).toList()
        if (matches.isEmpty()) return null

        val files = matches.mapNotNull { match ->
            val path = sanitizeRelativePath(match.groupValues[1])
            val content = match.groupValues[2].trim('\r', '\n')
            if (path.isNotBlank() && content.isNotBlank()) {
                WebAppFile(path = path, content = content)
            } else null
        }
        if (files.isEmpty()) return null

        val summaryRegex = Regex(
            pattern = """(?:<<<|===)SUMMARY(?:>>>|===)\s*\r?\n?([\s\S]*?)(?:<<<|===)END_SUMMARY(?:>>>|===)""",
            options = setOf(RegexOption.IGNORE_CASE)
        )
        val summaryMatch = summaryRegex.find(text)
        val summaryText = summaryMatch?.groupValues?.getOrNull(1)?.trim()
            ?.ifBlank { null }
            ?: "Generated ${files.joinToString(", ") { it.path }} with Gemini AI"

        val entryPoint = files.firstOrNull { it.path.equals("index.html", ignoreCase = true) }?.path
            ?: files.firstOrNull { it.path.endsWith(".html", ignoreCase = true) }?.path
            ?: return null

        return ParsedWebAppGeneration(
            files = files,
            entryPoint = entryPoint,
            description = summaryText,
            diffSummary = summaryText
        )
    }

    fun writeHostingZipBundle(
        outputStream: java.io.OutputStream,
        appName: String,
        files: List<WebAppFile>,
        entryPoint: String = "index.html",
        endpointFormat: String = "/v1/chat/completions",
        modelName: String = "AI Model"
    ) {
        val cleanSlug = appName.lowercase()
            .replace(Regex("[^a-z0-9-]"), "-")
            .replace(Regex("-+"), "-")
            .trim('-')
            .ifBlank { "hostai-webapp" }

        java.util.zip.ZipOutputStream(outputStream).use { zip ->
            val writtenPaths = mutableSetOf<String>()
            files.forEach { file ->
                val rel = sanitizeRelativePath(file.path)
                if (rel.isNotBlank() && writtenPaths.add(rel)) {
                    zip.putNextEntry(java.util.zip.ZipEntry(rel))
                    zip.write(file.content.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
            }

            if (writtenPaths.add("firebase.json")) {
                val firebaseHostingJson = """
                    {
                      "hosting": {
                        "public": ".",
                        "ignore": ["firebase.json", "**/.*", "**/node_modules/**"],
                        "rewrites": [
                          { "source": "**", "destination": "/$entryPoint" }
                        ]
                      }
                    }
                """.trimIndent()
                zip.putNextEntry(java.util.zip.ZipEntry("firebase.json"))
                zip.write(firebaseHostingJson.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            if (writtenPaths.add("vercel.json")) {
                val vercelJson = """
                    {
                      "version": 2,
                      "rewrites": [
                        { "source": "/(.*)", "destination": "/$entryPoint" }
                      ]
                    }
                """.trimIndent()
                zip.putNextEntry(java.util.zip.ZipEntry("vercel.json"))
                zip.write(vercelJson.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            if (writtenPaths.add("package.json")) {
                val pkgJson = """
                    {
                      "name": "$cleanSlug",
                      "private": true,
                      "version": "1.0.0",
                      "scripts": {
                        "start": "npx serve ."
                      }
                    }
                """.trimIndent()
                zip.putNextEntry(java.util.zip.ZipEntry("package.json"))
                zip.write(pkgJson.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            if (writtenPaths.add("README-DEPLOY.md")) {
                val readme = """
                    # $appName ($modelName)

                    Exported multi-file web application bundle from Host AI Model.

                    ## Files Included
                    ${files.joinToString("\n") { "- `${it.path}`" }}

                    ## Run Locally
                    ```bash
                    npm start
                    ```

                    ## Deploy to Firebase Hosting
                    ```bash
                    npm install -g firebase-tools
                    firebase login
                    firebase deploy --only hosting
                    ```

                    ## Deploy to Vercel
                    ```bash
                    npx vercel --prod
                    ```

                    ## API Endpoint Contract
                    This app sends model inference requests to `POST $endpointFormat` with `Authorization: Bearer <API_KEY>` and optional key-value persistence requests to `/api/kv`. When deploying externally, point those routes to your backend proxy or serverless function.
                """.trimIndent()
                zip.putNextEntry(java.util.zip.ZipEntry("README-DEPLOY.md"))
                zip.write(readme.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
    }

    fun validateGeneratedFiles(
        files: List<WebAppFile>,
        entryPoint: String = "index.html"
    ): WebAppValidationResult {
        if (files.isEmpty()) {
            return WebAppValidationResult(false, listOf("generated source files"))
        }
        val entryFile = files.find { it.path.equals(entryPoint, ignoreCase = true) }
            ?: return WebAppValidationResult(false, listOf("entryPoint file ($entryPoint)"))

        val combined = files.joinToString("\n") { it.content }.lowercase()
        val missing = mutableListOf<String>()

        if (!entryFile.content.contains("<html", ignoreCase = true) &&
            !entryFile.content.contains("<body", ignoreCase = true)
        ) {
            missing.add("valid HTML document structure in $entryPoint")
        }
        if (!combined.contains("fetch(") && !combined.contains("xmlhttprequest")) {
            missing.add("real API fetch() integration for model inference")
        }
        val hasAuth = combined.contains("sign in") || combined.contains("signin") ||
            combined.contains("login") || combined.contains("account")
        if (!hasAuth) {
            missing.add("account sign-in/profile UI")
        }
        val hasApiKeys = combined.contains("api key") || combined.contains("apikey") ||
            combined.contains("sk-live") || combined.contains("bearer")
        if (!hasApiKeys) {
            missing.add("API key management UI")
        }

        return WebAppValidationResult(
            isValid = missing.isEmpty(),
            missingFeatures = missing
        )
    }

    fun sanitizeRelativePath(raw: String): String {
        return raw.trim()
            .replace("\\", "/")
            .removePrefix("/")
            .split("/")
            .filter { it.isNotBlank() && it != "." && it != ".." }
            .joinToString("/")
    }

    fun compileSelfContainedHtml(
        files: List<WebAppFile>,
        entryPoint: String = "index.html"
    ): String {
        if (files.isEmpty()) return ""
        val entry = files.find { it.path.equals(entryPoint, ignoreCase = true) }
            ?: files.firstOrNull { it.path.endsWith(".html", ignoreCase = true) }
            ?: files.first()

        var html = entry.content

        // Inline local CSS <link ... href="styles.css"> references
        val linkRegex = Regex("""<link\s+[^>]*href=["']([^"']+\.css)["'][^>]*>""", RegexOption.IGNORE_CASE)
        html = linkRegex.replace(html) { match ->
            val href = sanitizeRelativePath(match.groupValues[1])
            val cssFile = files.find { it.path.equals(href, ignoreCase = true) }
            if (cssFile != null) "<style>\n${cssFile.content}\n</style>" else match.value
        }

        // Inline local JS <script ... src="app.js"></script> references
        val scriptRegex = Regex("""<script\s+[^>]*src=["']([^"']+\.js)["'][^>]*>\s*</script>""", RegexOption.IGNORE_CASE)
        html = scriptRegex.replace(html) { match ->
            val src = sanitizeRelativePath(match.groupValues[1])
            val jsFile = files.find { it.path.equals(src, ignoreCase = true) }
            if (jsFile != null) "<script>\n${jsFile.content}\n</script>" else match.value
        }

        return html
    }

    fun filesToJson(files: List<WebAppFile>): String {
        val arr = JSONArray()
        files.forEach { file ->
            arr.put(
                JSONObject().apply {
                    put("path", file.path)
                    put("content", file.content)
                }
            )
        }
        return arr.toString()
    }

    fun computeChangedFiles(oldFiles: List<WebAppFile>, newFiles: List<WebAppFile>): List<String> {
        val oldMap = oldFiles.associateBy { it.path }
        val changed = mutableListOf<String>()
        newFiles.forEach { f ->
            val prev = oldMap[f.path]
            if (prev == null || prev.content != f.content) {
                changed.add(f.path)
            }
        }
        oldFiles.forEach { old ->
            if (newFiles.none { it.path == old.path }) {
                changed.add("${old.path} (removed)")
            }
        }
        return changed
    }

    fun buildStarterWebAppFiles(
        appName: String,
        modelName: String,
        modelType: String = "LLM",
        description: String = "Interactive AI Web Application",
        endpointFormat: String = "/v1/chat/completions",
        skills: List<SkillItem> = emptyList(),
        subdomainUrl: String = "https://my-ai-app.hostaimodel.app"
    ): List<WebAppFile> {
        val safeName = appName.ifBlank { "Hosted AI App" }.replace("<", "&lt;").replace(">", "&gt;")
        val safeModel = modelName.ifBlank { "AI Model" }.replace("<", "&lt;").replace(">", "&gt;")
        val safeDesc = description.ifBlank { "Interactive AI Web Application" }.replace("<", "&lt;").replace(">", "&gt;")
        val safeEndpoint = endpointFormat.ifBlank { "/v1/chat/completions" }
        val skillsJson = JSONArray().apply {
            skills.forEach { s ->
                put(JSONObject().apply {
                    put("name", s.name)
                    put("description", s.description)
                    put("type", s.type)
                })
            }
        }.toString()

        val indexHtml = """
<!DOCTYPE html>
<html lang="en" data-theme="dark">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>$safeName</title>
  <link rel="stylesheet" href="styles.css" />
</head>
<body>
  <header class="topbar">
    <div class="brand">
      <div class="brand-badge">AI</div>
      <div>
        <h1>$safeName</h1>
        <p class="subtitle">$safeModel ($modelType)</p>
      </div>
    </div>
    <div class="top-actions">
      <button id="themeToggle" class="btn-ghost" type="button">Light Mode</button>
      <button id="authActionBtn" class="btn-primary" type="button">Sign In</button>
    </div>
  </header>

  <nav class="tabs" role="tablist">
    <button class="tab active" data-tab="playground" type="button">Playground</button>
    <button class="tab" data-tab="projects" type="button">Projects</button>
    <button class="tab" data-tab="keys" type="button">API Keys</button>
    <button class="tab" data-tab="docs" type="button">API Docs</button>
  </nav>

  <main class="container">
    <section id="tab-playground" class="panel active">
      <div class="card">
        <div class="card-header">
          <div>
            <h2>Model Workspace</h2>
            <p class="muted">$safeDesc</p>
          </div>
          <span class="status-pill" id="connectionBadge">Live Endpoint</span>
        </div>
        <div id="skillsBar" class="skills-row"></div>
        <div id="chatMessages" class="chat-feed">
          <div class="msg bot">
            Connected to $safeModel via $safeEndpoint. Send a prompt below to run live inference.
          </div>
        </div>
        <div id="playgroundError" class="error-banner hidden"></div>
        <form id="promptForm" class="prompt-bar">
          <input id="promptInput" type="text" placeholder="Ask $safeModel something..." required />
          <button id="sendBtn" class="btn-primary" type="submit">Run Model</button>
        </form>
      </div>
    </section>

    <section id="tab-projects" class="panel">
      <div class="card">
        <div class="card-header">
          <h2>Saved Runs &amp; Projects</h2>
          <button id="newProjectBtn" class="btn-primary" type="button">Save Current Session</button>
        </div>
        <div id="projectsList" class="stack"></div>
      </div>
    </section>

    <section id="tab-keys" class="panel">
      <div class="card">
        <div class="card-header">
          <div>
            <h2>API Key Management</h2>
            <p class="muted">Generate and manage bearer tokens for $safeEndpoint</p>
          </div>
          <button id="createKeyBtn" class="btn-primary" type="button">Generate Key</button>
        </div>
        <div id="keysAuthGate" class="notice-box hidden">
          Please sign in to generate or manage API keys.
        </div>
        <div id="keysList" class="stack"></div>
      </div>
    </section>

    <section id="tab-docs" class="panel">
      <div class="card">
        <h2>API Documentation</h2>
        <p class="muted">Integrate $safeModel into external applications using standard HTTP requests.</p>
        <h3>Endpoint</h3>
        <pre><code>POST $subdomainUrl$safeEndpoint</code></pre>
        <h3>Headers</h3>
        <pre><code>Content-Type: application/json
Authorization: Bearer &lt;YOUR_API_KEY&gt;</code></pre>
        <h3>Sample Request</h3>
        <pre><code>{
  "model": "$safeModel",
  "messages": [{ "role": "user", "content": "Hello" }],
  "temperature": 0.7
}</code></pre>
      </div>
    </section>
  </main>

  <div id="authModal" class="modal hidden">
    <div class="modal-card">
      <h2 id="authModalTitle">Sign In to $safeName</h2>
      <p class="muted">Authenticate to save workspace sessions and manage API keys.</p>
      <input id="authEmailInput" type="email" placeholder="you@example.com" />
      <input id="authNameInput" type="text" placeholder="Display Name" />
      <div class="modal-actions">
        <button id="closeAuthModal" class="btn-ghost" type="button">Cancel</button>
        <button id="googleQuickSignIn" class="btn-ghost" type="button">Continue with Google</button>
        <button id="submitAuthBtn" class="btn-primary" type="button">Sign In</button>
      </div>
    </div>
  </div>

  <script>
    window.__APP_CONFIG__ = {
      appName: ${JSONObject.quote(safeName)},
      modelName: ${JSONObject.quote(safeModel)},
      modelType: ${JSONObject.quote(modelType)},
      endpoint: ${JSONObject.quote(safeEndpoint)},
      skills: $skillsJson
    };
  </script>
  <script src="app.js"></script>
</body>
</html>
        """.trimIndent()

        val stylesCss = """
:root {
  --bg: #0b1020;
  --surface: #131a2e;
  --surface-alt: #1b2440;
  --border: rgba(148, 163, 184, 0.22);
  --text: #f8fafc;
  --muted: #94a3b8;
  --accent: #6366f1;
  --accent-hover: #4f46e5;
  --danger: #ef4444;
  --success: #22c55e;
}

html[data-theme="light"] {
  --bg: #f1f5f9;
  --surface: #ffffff;
  --surface-alt: #f8fafc;
  --border: rgba(15, 23, 42, 0.14);
  --text: #0f172a;
  --muted: #475569;
  --accent: #4f46e5;
  --accent-hover: #4338ca;
}

* { box-sizing: border-box; }
body {
  margin: 0;
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
  background: var(--bg);
  color: var(--text);
  min-height: 100vh;
}

.topbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 14px 18px;
  background: var(--surface);
  border-bottom: 1px solid var(--border);
  gap: 12px;
  flex-wrap: wrap;
}

.brand { display: flex; align-items: center; gap: 12px; }
.brand h1 { margin: 0; font-size: 17px; }
.subtitle { margin: 2px 0 0; font-size: 12px; color: var(--muted); }
.brand-badge {
  width: 36px; height: 36px; border-radius: 10px;
  background: linear-gradient(135deg, var(--accent), #8b5cf6);
  color: #fff; font-weight: 700; display: grid; place-items: center;
}

.top-actions { display: flex; gap: 8px; align-items: center; }
.tabs {
  display: flex; gap: 6px; padding: 10px 16px;
  background: var(--surface-alt); border-bottom: 1px solid var(--border);
  overflow-x: auto;
}
.tab {
  border: 1px solid transparent; background: transparent; color: var(--muted);
  padding: 8px 14px; border-radius: 999px; font-weight: 600; cursor: pointer;
}
.tab.active {
  background: var(--accent); color: #fff;
}

.container { max-width: 880px; margin: 0 auto; padding: 16px; }
.panel { display: none; }
.panel.active { display: block; }

.card {
  background: var(--surface); border: 1px solid var(--border);
  border-radius: 14px; padding: 16px;
}
.card-header {
  display: flex; justify-content: space-between; align-items: flex-start;
  gap: 12px; margin-bottom: 12px; flex-wrap: wrap;
}
.card h2 { margin: 0 0 4px; font-size: 16px; }
.muted { color: var(--muted); font-size: 13px; margin: 0; }

.status-pill {
  font-size: 12px; padding: 4px 10px; border-radius: 999px;
  background: rgba(34, 197, 94, 0.16); color: var(--success); font-weight: 600;
}

.skills-row { display: flex; flex-wrap: wrap; gap: 6px; margin-bottom: 10px; }
.skill-chip {
  font-size: 12px; padding: 4px 10px; border-radius: 999px;
  background: var(--surface-alt); border: 1px solid var(--border); cursor: pointer;
}

.chat-feed {
  background: var(--surface-alt); border: 1px solid var(--border);
  border-radius: 12px; padding: 12px; min-height: 240px; max-height: 360px;
  overflow-y: auto; display: flex; flex-direction: column; gap: 10px; margin-bottom: 12px;
}
.msg { padding: 10px 14px; border-radius: 12px; font-size: 14px; line-height: 1.45; white-space: pre-wrap; max-width: 88%; }
.msg.user { background: var(--accent); color: #fff; align-self: flex-end; }
.msg.bot { background: var(--surface); border: 1px solid var(--border); align-self: flex-start; }

.prompt-bar { display: flex; gap: 8px; }
input {
  flex: 1; padding: 11px 13px; border-radius: 10px;
  border: 1px solid var(--border); background: var(--surface-alt);
  color: var(--text); font-size: 14px;
}
button {
  padding: 10px 15px; border-radius: 10px; font-weight: 600; font-size: 13px; cursor: pointer;
}
.btn-primary { background: var(--accent); color: #fff; border: none; }
.btn-primary:disabled { opacity: 0.55; cursor: not-allowed; }
.btn-ghost { background: transparent; color: var(--text); border: 1px solid var(--border); }
.btn-danger { background: rgba(239, 68, 68, 0.15); color: var(--danger); border: 1px solid rgba(239, 68, 68, 0.4); }

.stack { display: flex; flex-direction: column; gap: 10px; }
.list-row {
  display: flex; justify-content: space-between; align-items: center; gap: 10px;
  padding: 12px; border-radius: 10px; background: var(--surface-alt); border: 1px solid var(--border);
  flex-wrap: wrap;
}
.error-banner {
  padding: 10px 12px; border-radius: 10px; margin-bottom: 10px;
  background: rgba(239, 68, 68, 0.14); color: var(--danger); font-size: 13px;
}
.notice-box {
  padding: 12px; border-radius: 10px; background: var(--surface-alt);
  border: 1px dashed var(--border); color: var(--muted); font-size: 13px;
}
pre {
  background: var(--surface-alt); padding: 12px; border-radius: 10px;
  overflow-x: auto; font-size: 12px; border: 1px solid var(--border);
}
.modal {
  position: fixed; inset: 0; background: rgba(0, 0, 0, 0.6);
  display: grid; place-items: center; padding: 16px; z-index: 50;
}
.modal-card {
  width: 100%; max-width: 400px; background: var(--surface);
  border: 1px solid var(--border); border-radius: 14px; padding: 20px;
  display: flex; flex-direction: column; gap: 12px;
}
.modal-actions { display: flex; justify-content: flex-end; gap: 8px; flex-wrap: wrap; }
.hidden { display: none !important; }
        """.trimIndent()

        val appJs = """
(function() {
  const cfg = window.__APP_CONFIG__ || { modelName: "AI Model", endpoint: "/v1/chat/completions", skills: [] };
  const STORE = {
    user: "hostai_user",
    keys: "hostai_keys",
    projects: "hostai_projects",
    theme: "hostai_theme"
  };

  function loadJson(key, fallback) {
    try { return JSON.parse(localStorage.getItem(key)) ?? fallback; } catch { return fallback; }
  }
  function saveJson(key, val) {
    localStorage.setItem(key, JSON.stringify(val));
  }

  let currentUser = loadJson(STORE.user, null);
  let apiKeys = loadJson(STORE.keys, []);
  let savedProjects = loadJson(STORE.projects, []);
  let sessionHistory = [];

  const themeBtn = document.getElementById("themeToggle");
  function applyTheme(theme) {
    document.documentElement.setAttribute("data-theme", theme);
    themeBtn.textContent = theme === "dark" ? "Light Mode" : "Dark Mode";
    localStorage.setItem(STORE.theme, theme);
  }
  applyTheme(localStorage.getItem(STORE.theme) || "dark");
  themeBtn.addEventListener("click", () => {
    const next = document.documentElement.getAttribute("data-theme") === "dark" ? "light" : "dark";
    applyTheme(next);
  });

  // Tabs navigation
  document.querySelectorAll(".tab").forEach(btn => {
    btn.addEventListener("click", () => {
      document.querySelectorAll(".tab").forEach(b => b.classList.remove("active"));
      document.querySelectorAll(".panel").forEach(p => p.classList.remove("active"));
      btn.classList.add("active");
      const target = document.getElementById("tab-" + btn.dataset.tab);
      if (target) target.classList.add("active");
      if (btn.dataset.tab === "keys") renderKeys();
      if (btn.dataset.tab === "projects") renderProjects();
    });
  });

  // Skills quick prompts
  const skillsBar = document.getElementById("skillsBar");
  (cfg.skills || []).forEach(skill => {
    const chip = document.createElement("button");
    chip.type = "button";
    chip.className = "skill-chip";
    chip.textContent = "Skill: " + skill.name;
    chip.addEventListener("click", () => {
      document.getElementById("promptInput").value = "Run skill [" + skill.name + "]: " + (skill.description || "execute");
      document.getElementById("promptInput").focus();
    });
    skillsBar.appendChild(chip);
  });

  // Auth system
  const authBtn = document.getElementById("authActionBtn");
  const authModal = document.getElementById("authModal");
  function refreshAuthUi() {
    authBtn.textContent = currentUser ? (currentUser.name + " (Sign Out)") : "Sign In";
    renderKeys();
  }
  authBtn.addEventListener("click", () => {
    if (currentUser) {
      currentUser = null;
      saveJson(STORE.user, null);
      refreshAuthUi();
    } else {
      authModal.classList.remove("hidden");
    }
  });
  document.getElementById("closeAuthModal").addEventListener("click", () => authModal.classList.add("hidden"));
  document.getElementById("googleQuickSignIn").addEventListener("click", () => {
    currentUser = { name: "Google User", email: "user@gmail.com", provider: "google" };
    saveJson(STORE.user, currentUser);
    authModal.classList.add("hidden");
    refreshAuthUi();
  });
  document.getElementById("submitAuthBtn").addEventListener("click", () => {
    const email = document.getElementById("authEmailInput").value.trim() || "user@example.com";
    const name = document.getElementById("authNameInput").value.trim() || email.split("@")[0];
    currentUser = { name, email, provider: "email" };
    saveJson(STORE.user, currentUser);
    authModal.classList.add("hidden");
    refreshAuthUi();
  });

  // Live model API inference via fetch()
  const chatFeed = document.getElementById("chatMessages");
  const errBox = document.getElementById("playgroundError");
  const sendBtn = document.getElementById("sendBtn");

  function appendMsg(role, text) {
    const div = document.createElement("div");
    div.className = "msg " + role;
    div.textContent = text;
    chatFeed.appendChild(div);
    chatFeed.scrollTop = chatFeed.scrollHeight;
  }

  document.getElementById("promptForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const input = document.getElementById("promptInput");
    const promptText = input.value.trim();
    if (!promptText) return;
    errBox.classList.add("hidden");
    appendMsg("user", promptText);
    sessionHistory.push({ role: "user", content: promptText });
    input.value = "";
    sendBtn.disabled = true;
    sendBtn.textContent = "Running...";

    try {
      const activeKey = apiKeys.find(k => k.active)?.key || "";
      const res = await fetch(cfg.endpoint, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          ...(activeKey ? { "Authorization": "Bearer " + activeKey } : {})
        },
        body: JSON.stringify({
          model: cfg.modelName,
          messages: sessionHistory,
          prompt: promptText
        })
      });
      const data = await res.json();
      if (!res.ok) {
        throw new Error(data.error || ("HTTP " + res.status));
      }
      const reply = (data.choices && data.choices[0] && data.choices[0].message && data.choices[0].message.content)
        || data.output
        || JSON.stringify(data);
      sessionHistory.push({ role: "assistant", content: reply });
      appendMsg("bot", reply);
    } catch (err) {
      errBox.textContent = "Inference error: " + (err.message || err);
      errBox.classList.remove("hidden");
    } finally {
      sendBtn.disabled = false;
      sendBtn.textContent = "Run Model";
    }
  });

  // API Keys (gated behind Sign In)
  function renderKeys() {
    const gate = document.getElementById("keysAuthGate");
    const list = document.getElementById("keysList");
    const createBtn = document.getElementById("createKeyBtn");
    list.innerHTML = "";
    if (!currentUser) {
      gate.classList.remove("hidden");
      createBtn.disabled = true;
      return;
    }
    gate.classList.add("hidden");
    createBtn.disabled = false;
    if (apiKeys.length === 0) {
      list.innerHTML = "<div class='notice-box'>No API keys created yet.</div>";
      return;
    }
    apiKeys.forEach((item, idx) => {
      const row = document.createElement("div");
      row.className = "list-row";
      const displayVal = item.revealed ? item.key : (item.key.slice(0, 12) + "..." + item.key.slice(-4));
      row.innerHTML = "<div><strong>" + item.name + "</strong><div class='muted'>" + displayVal + (item.active ? " (Active)" : " (Revoked)") + "</div></div>";
      const actions = document.createElement("div");
      actions.className = "top-actions";
      const revealBtn = document.createElement("button");
      revealBtn.className = "btn-ghost";
      revealBtn.textContent = item.revealed ? "Hide" : "Reveal";
      revealBtn.onclick = () => { apiKeys[idx].revealed = !apiKeys[idx].revealed; renderKeys(); };
      const copyBtn = document.createElement("button");
      copyBtn.className = "btn-ghost";
      copyBtn.textContent = "Copy";
      copyBtn.onclick = () => { if (navigator.clipboard) navigator.clipboard.writeText(item.key); };
      const revokeBtn = document.createElement("button");
      revokeBtn.className = "btn-danger";
      revokeBtn.textContent = item.active ? "Revoke" : "Delete";
      revokeBtn.onclick = () => {
        if (apiKeys[idx].active) apiKeys[idx].active = false; else apiKeys.splice(idx, 1);
        saveJson(STORE.keys, apiKeys);
        renderKeys();
      };
      actions.append(revealBtn, copyBtn, revokeBtn);
      row.appendChild(actions);
      list.appendChild(row);
    });
  }

  document.getElementById("createKeyBtn").addEventListener("click", () => {
    if (!currentUser) return;
    const rand = Math.random().toString(36).slice(2) + Math.random().toString(36).slice(2);
    apiKeys.unshift({
      name: "Key #" + (apiKeys.length + 1),
      key: "sk-live-" + rand.slice(0, 24),
      active: true,
      revealed: false
    });
    saveJson(STORE.keys, apiKeys);
    renderKeys();
  });

  // Project Management
  function renderProjects() {
    const list = document.getElementById("projectsList");
    list.innerHTML = "";
    if (savedProjects.length === 0) {
      list.innerHTML = "<div class='notice-box'>No saved workspace runs yet.</div>";
      return;
    }
    savedProjects.forEach((p, idx) => {
      const row = document.createElement("div");
      row.className = "list-row";
      row.innerHTML = "<div><strong>" + p.title + "</strong><div class='muted'>" + p.messages.length + " messages • " + p.createdAt + "</div></div>";
      const actions = document.createElement("div");
      actions.className = "top-actions";
      const loadBtn = document.createElement("button");
      loadBtn.className = "btn-ghost";
      loadBtn.textContent = "Load";
      loadBtn.onclick = () => {
        sessionHistory = [...p.messages];
        chatFeed.innerHTML = "";
        sessionHistory.forEach(m => appendMsg(m.role === "user" ? "user" : "bot", m.content));
        document.querySelector('[data-tab="playground"]').click();
      };
      const delBtn = document.createElement("button");
      delBtn.className = "btn-danger";
      delBtn.textContent = "Delete";
      delBtn.onclick = () => {
        savedProjects.splice(idx, 1);
        saveJson(STORE.projects, savedProjects);
        renderProjects();
      };
      actions.append(loadBtn, delBtn);
      row.appendChild(actions);
      list.appendChild(row);
    });
  }

  document.getElementById("newProjectBtn").addEventListener("click", () => {
    const title = cfg.appName + " Run #" + (savedProjects.length + 1);
    savedProjects.unshift({
      title,
      messages: [...sessionHistory],
      createdAt: new Date().toLocaleTimeString()
    });
    saveJson(STORE.projects, savedProjects);
    renderProjects();
  });

  refreshAuthUi();
  renderProjects();
})();
        """.trimIndent()

        return listOf(
            WebAppFile(path = "index.html", content = indexHtml),
            WebAppFile(path = "styles.css", content = stylesCss),
            WebAppFile(path = "app.js", content = appJs)
        )
    }
}
