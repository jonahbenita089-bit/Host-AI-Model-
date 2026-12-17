package com.example.hostaimodel.data

fun buildDefaultWebAppHtml(
    appName: String,
    modelName: String,
    modelType: String = "LLM",
    description: String = "Interactive AI Web Application",
    subdomainUrl: String = "https://app.hostaimodel.app"
): String {
    val safeName = appName.replace("<", "&lt;").replace(">", "&gt;")
    val safeModel = modelName.replace("<", "&lt;").replace(">", "&gt;")
    val safeDesc = description.replace("<", "&lt;").replace(">", "&gt;")
    return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0" />
<title>$safeName</title>
<style>
  :root { --bg:#0f172a; --card:#1e293b; --accent:#6366f1; --text:#f8fafc; --muted:#94a3b8; }
  * { box-sizing: border-box; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; }
  body { margin:0; background:var(--bg); color:var(--text); min-height:100vh; display:flex; flex-direction:column; }
  header { padding:16px 20px; background:linear-gradient(135deg,#1e3a8a,#7c3aed); display:flex; justify-content:space-between; align-items:center; }
  header h1 { margin:0; font-size:18px; }
  .badge { background:rgba(255,255,255,0.18); padding:4px 10px; border-radius:999px; font-size:12px; }
  main { padding:16px; max-width:720px; width:100%; margin:0 auto; flex:1; display:flex; flex-direction:column; gap:14px; }
  .card { background:var(--card); border-radius:14px; padding:16px; border:1px solid rgba(255,255,255,0.08); }
  .muted { color:var(--muted); font-size:13px; margin:4px 0 0; }
  .chat-box { min-height:160px; max-height:260px; overflow-y:auto; display:flex; flex-direction:column; gap:8px; margin-bottom:12px; }
  .msg { padding:10px 12px; border-radius:10px; font-size:14px; line-height:1.4; }
  .msg.user { background:var(--accent); align-self:flex-end; max-width:85%; }
  .msg.bot { background:#334155; align-self:flex-start; max-width:85%; }
  .row { display:flex; gap:8px; }
  input { flex:1; padding:12px; border-radius:10px; border:1px solid #475569; background:#0f172a; color:var(--text); }
  button { padding:12px 16px; border:none; border-radius:10px; background:var(--accent); color:white; font-weight:600; cursor:pointer; }
  code { display:block; background:#020617; padding:10px; border-radius:8px; font-size:12px; color:#a5b4fc; overflow-x:auto; }
</style>
</head>
<body>
<header>
  <div>
    <h1>$safeName</h1>
    <div style="font-size:12px;opacity:0.85;">Model: $safeModel ($modelType)</div>
  </div>
  <span class="badge">LIVE</span>
</header>
<main>
  <div class="card">
    <strong>About this AI App</strong>
    <p class="muted">$safeDesc</p>
  </div>
  <div class="card">
    <strong style="display:block;margin-bottom:8px;">Interactive Playground</strong>
    <div class="chat-box" id="chat">
      <div class="msg bot">Hello! I am $safeName powered by $safeModel. Send a prompt below to test the model endpoint.</div>
    </div>
    <div class="row">
      <input id="prompt" type="text" placeholder="Ask $safeModel anything..." />
      <button onclick="sendPrompt()">Run</button>
    </div>
  </div>
  <div class="card">
    <strong style="display:block;margin-bottom:8px;">API Endpoint &amp; Key</strong>
    <code>POST $subdomainUrl/v1/chat/completions
Authorization: Bearer sk-live-••••••••</code>
  </div>
</main>
<script>
function sendPrompt() {
  var input = document.getElementById('prompt');
  var val = input.value.trim();
  if (!val) return;
  var chat = document.getElementById('chat');
  var u = document.createElement('div');
  u.className = 'msg user';
  u.textContent = val;
  chat.appendChild(u);
  input.value = '';
  setTimeout(function() {
    var b = document.createElement('div');
    b.className = 'msg bot';
    b.textContent = '[$safeModel] Processed prompt ("' + val + '") via $subdomainUrl/v1/chat/completions.';
    chat.appendChild(b);
    chat.scrollTop = chat.scrollHeight;
  }, 350);
}
</script>
</body>
</html>
""".trimIndent()
}
