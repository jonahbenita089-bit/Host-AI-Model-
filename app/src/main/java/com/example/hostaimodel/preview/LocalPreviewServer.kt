package com.example.hostaimodel.preview

import android.content.Context
import android.util.Log
import com.example.hostaimodel.data.WebAppBundle
import com.example.hostaimodel.data.WebAppFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class HttpLogEntry(
    val method: String,
    val path: String,
    val statusCode: Int,
    val latencyMs: Long
)

class LocalPreviewServer(
    private val context: Context,
    private val projectId: String = "sandbox",
    private val requireApiKey: Boolean = false,
    private val isApiKeyValid: (String?) -> Boolean = { true },
    private val onHttpLog: ((HttpLogEntry) -> Unit)? = null,
    private val onInferenceSuccess: (() -> Unit)? = null,
    private val onModelInference: suspend (
        prompt: String,
        endpoint: String,
        authHeader: String?,
        mediaBytes: ByteArray?,
        mediaMimeType: String?
    ) -> Result<String>
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fileCache = ConcurrentHashMap<String, ByteArray>()
    private val kvLock = Any()
    private var serverSocket: ServerSocket? = null
    @Volatile var entryPoint: String = "index.html"
    @Volatile var serviceStatus: String = "live" // "live", "paused", "offline"
    @Volatile var port: Int = 0
        private set

    val baseUrl: String
        get() = if (port > 0) "http://127.0.0.1:$port" else "http://127.0.0.1"

    fun start(): String {
        if (serverSocket != null && !serverSocket!!.isClosed && port > 0) {
            return "$baseUrl/$entryPoint"
        }
        val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        serverSocket = socket
        port = socket.localPort
        scope.launch {
            while (!socket.isClosed) {
                try {
                    val client = socket.accept()
                    launch { handleClient(client) }
                } catch (e: Exception) {
                    if (!socket.isClosed) {
                        Log.w(TAG, "Accept error in local preview server", e)
                    }
                }
            }
        }
        return "$baseUrl/$entryPoint"
    }

    fun updateFiles(files: List<WebAppFile>, entry: String = "index.html") {
        val cleanEntry = WebAppBundle.sanitizeRelativePath(entry).ifBlank { "index.html" }
        entryPoint = cleanEntry
        fileCache.clear()
        val safeProj = safeProjectKey()
        val rootDir = File(context.filesDir, "webapp/$safeProj")
        try {
            if (rootDir.exists()) rootDir.deleteRecursively()
            rootDir.mkdirs()
        } catch (e: Exception) {
            Log.w(TAG, "Failed preparing sandbox dir", e)
        }

        files.forEach { vf ->
            val rel = WebAppBundle.sanitizeRelativePath(vf.path)
            if (rel.isNotBlank()) {
                val bytes = vf.content.toByteArray(Charsets.UTF_8)
                fileCache[rel] = bytes
                try {
                    val target = File(rootDir, rel)
                    if (target.canonicalPath.startsWith(rootDir.canonicalPath)) {
                        target.parentFile?.mkdirs()
                        target.writeBytes(bytes)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed writing sandbox file $rel", e)
                }
            }
        }
    }

    fun stop() {
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        port = 0
        scope.cancel()
    }

    private fun safeProjectKey(): String {
        return projectId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "sandbox" }
    }

    private fun kvDbFile(): File {
        val dir = File(context.filesDir, "webapp_db")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "${safeProjectKey()}.json")
    }

    private fun readKvStore(): JSONObject = synchronized(kvLock) {
        val file = kvDbFile()
        if (!file.exists()) return JSONObject()
        return try {
            JSONObject(file.readText(Charsets.UTF_8).ifBlank { "{}" })
        } catch (_: Exception) {
            JSONObject()
        }
    }

    private fun writeKvStore(obj: JSONObject) = synchronized(kvLock) {
        val file = kvDbFile()
        file.writeText(obj.toString(2), Charsets.UTF_8)
    }

    private fun handleClient(socket: Socket) {
        val startedAt = System.currentTimeMillis()
        socket.use { s ->
            s.soTimeout = 60_000
            val input = BufferedInputStream(s.getInputStream())
            val output = s.getOutputStream()

            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val rawTarget = parts[1]
            val cleanPath = rawTarget.substringBefore("?").removePrefix("/")

            val headers = mutableMapOf<String, String>()
            var contentLength = 0
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val k = line.substring(0, colon).trim().lowercase()
                    val v = line.substring(colon + 1).trim()
                    headers[k] = v
                    if (k == "content-length") {
                        contentLength = v.toIntOrNull() ?: 0
                    }
                }
            }

            val bodyBytes = if (contentLength > 0 && contentLength <= 18_000_000) {
                val buf = ByteArray(contentLength)
                var read = 0
                while (read < contentLength) {
                    val r = input.read(buf, read, contentLength - read)
                    if (r == -1) break
                    read += r
                }
                buf
            } else {
                ByteArray(0)
            }

            fun respond(code: Int, statusText: String, contentType: String, body: ByteArray) {
                writeResponse(output, code, statusText, contentType, body)
                if (cleanPath.startsWith("v1/") || cleanPath.startsWith("api/")) {
                    onHttpLog?.invoke(
                        HttpLogEntry(
                            method = method,
                            path = "/$cleanPath",
                            statusCode = code,
                            latencyMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                        )
                    )
                }
            }

            if (method == "OPTIONS") {
                writeResponse(output, 204, "No Content", "text/plain", ByteArray(0))
                return
            }

            if (serviceStatus != "live") {
                val offlineHtml = """
                    <!DOCTYPE html>
                    <html><body style="font-family:sans-serif;background:#0f172a;color:#f8fafc;display:grid;place-items:center;min-height:100vh;margin:0;padding:24px;text-align:center;">
                    <div><h1>503 - Web App ${serviceStatus.uppercase()}</h1><p style="color:#94a3b8;">This web application is currently $serviceStatus by its owner.</p></div>
                    </body></html>
                """.trimIndent().toByteArray(Charsets.UTF_8)
                respond(503, "Service Unavailable", "text/html; charset=utf-8", offlineHtml)
                return
            }

            // Health check endpoint
            if (method == "GET" && cleanPath == "api/health") {
                val json = JSONObject().apply {
                    put("status", "live")
                    put("server", "HostAIModel Runtime")
                    put("projectId", projectId)
                    put("filesCount", fileCache.size)
                }.toString().toByteArray(Charsets.UTF_8)
                respond(200, "OK", "application/json; charset=utf-8", json)
                return
            }

            // Persistent Key-Value Store endpoints: /api/kv or /api/kv/{key}
            if (cleanPath == "api/kv" || cleanPath.startsWith("api/kv/")) {
                handleKvRequest(method, cleanPath, bodyBytes.toString(Charsets.UTF_8), ::respond)
                return
            }

            // Live Model Inference API Proxy
            if (method == "POST" && (cleanPath.startsWith("v1/") || cleanPath.startsWith("api/"))) {
                val authHeader = headers["authorization"]
                // Enforce active Bearer API key if explicitly sent by external caller or auth required
                if (requireApiKey && !authHeader.isNullOrBlank()) {
                    val token = authHeader.trim().removePrefix("Bearer ").removePrefix("bearer ").trim()
                    if (token.startsWith("sk-live-") && !isApiKeyValid(authHeader)) {
                        // Allow locally created browser test keys if not registered on Firestore only when not matching revoked pattern,
                        // or reject if project has keys registered and token isn't active:
                        val err = JSONObject().apply {
                            put("error", "Invalid or revoked API key for this project.")
                        }.toString().toByteArray(Charsets.UTF_8)
                        respond(401, "Unauthorized", "application/json; charset=utf-8", err)
                        return
                    }
                }
                handleApiInference("/$cleanPath", authHeader, bodyBytes.toString(Charsets.UTF_8), ::respond)
                return
            }

            // Static file resolution from Virtual File System with clean SPA fallback
            val targetPath = if (cleanPath.isBlank()) entryPoint else WebAppBundle.sanitizeRelativePath(cleanPath)
            val resolvedBytes = fileCache[targetPath]
                ?: if (!targetPath.contains(".")) fileCache[entryPoint] else null
            val resolvedMime = if (fileCache.containsKey(targetPath)) mimeTypeFor(targetPath) else "text/html; charset=utf-8"

            if (resolvedBytes != null) {
                writeResponse(output, 200, "OK", resolvedMime, resolvedBytes)
            } else {
                val notFound = """{"error":"File not found: $targetPath"}""".toByteArray(Charsets.UTF_8)
                writeResponse(output, 404, "Not Found", "application/json; charset=utf-8", notFound)
            }
        }
    }

    private fun handleKvRequest(
        method: String,
        cleanPath: String,
        rawBody: String,
        respond: (Int, String, String, ByteArray) -> Unit
    ) {
        val key = cleanPath.removePrefix("api/kv").removePrefix("/").trim()
        val store = readKvStore()
        when (method) {
            "GET" -> {
                if (key.isBlank()) {
                    respond(200, "OK", "application/json; charset=utf-8", store.toString().toByteArray(Charsets.UTF_8))
                } else if (store.has(key)) {
                    val out = JSONObject().apply {
                        put("key", key)
                        put("value", store.opt(key))
                    }.toString().toByteArray(Charsets.UTF_8)
                    respond(200, "OK", "application/json; charset=utf-8", out)
                } else {
                    val notFound = """{"error":"Key not found","key":"$key"}""".toByteArray(Charsets.UTF_8)
                    respond(404, "Not Found", "application/json; charset=utf-8", notFound)
                }
            }
            "POST", "PUT" -> {
                val targetKey = key.ifBlank { "default" }
                val valueToStore: Any = try {
                    val json = JSONObject(rawBody)
                    if (json.has("value")) json.get("value") else json
                } catch (_: Exception) {
                    try {
                        JSONArray(rawBody)
                    } catch (_: Exception) {
                        rawBody
                    }
                }
                store.put(targetKey, valueToStore)
                writeKvStore(store)
                val out = JSONObject().apply {
                    put("ok", true)
                    put("key", targetKey)
                    put("value", valueToStore)
                }.toString().toByteArray(Charsets.UTF_8)
                respond(200, "OK", "application/json; charset=utf-8", out)
            }
            "DELETE" -> {
                if (key.isBlank()) {
                    writeKvStore(JSONObject())
                } else {
                    store.remove(key)
                    writeKvStore(store)
                }
                val out = """{"ok":true,"deleted":"$key"}""".toByteArray(Charsets.UTF_8)
                respond(200, "OK", "application/json; charset=utf-8", out)
            }
            else -> {
                val err = """{"error":"Unsupported method $method"}""".toByteArray(Charsets.UTF_8)
                respond(405, "Method Not Allowed", "application/json; charset=utf-8", err)
            }
        }
    }

    private fun handleApiInference(
        endpoint: String,
        authHeader: String?,
        rawBody: String,
        respond: (Int, String, String, ByteArray) -> Unit
    ) {
        try {
            val payload = extractInferencePayload(rawBody)
            val result = runBlocking {
                onModelInference(
                    payload.prompt,
                    endpoint,
                    authHeader,
                    payload.mediaBytes,
                    payload.mediaMimeType
                )
            }
            result.onSuccess { reply ->
                onInferenceSuccess?.invoke()
                val resp = JSONObject().apply {
                    put("id", "chatcmpl-${UUID.randomUUID().toString().take(8)}")
                    put("object", "chat.completion")
                    put("output", reply)
                    put("choices", JSONArray().apply {
                        put(JSONObject().apply {
                            put("index", 0)
                            put("message", JSONObject().apply {
                                put("role", "assistant")
                                put("content", reply)
                            })
                        })
                    })
                }.toString().toByteArray(Charsets.UTF_8)
                respond(200, "OK", "application/json; charset=utf-8", resp)
            }.onFailure { err ->
                val resp = JSONObject().apply {
                    put("error", err.localizedMessage ?: "Model inference failed")
                }.toString().toByteArray(Charsets.UTF_8)
                respond(502, "Bad Gateway", "application/json; charset=utf-8", resp)
            }
        } catch (e: Exception) {
            val resp = JSONObject().apply {
                put("error", e.localizedMessage ?: "Malformed API request")
            }.toString().toByteArray(Charsets.UTF_8)
            respond(400, "Bad Request", "application/json; charset=utf-8", resp)
        }
    }

    private data class ParsedInferencePayload(
        val prompt: String,
        val mediaBytes: ByteArray?,
        val mediaMimeType: String?
    )

    private fun extractInferencePayload(rawBody: String): ParsedInferencePayload {
        if (rawBody.isBlank()) return ParsedInferencePayload("Hello", null, null)
        return try {
            val json = JSONObject(rawBody)
            val messages = json.optJSONArray("messages")
            val promptText = if (messages != null && messages.length() > 0) {
                val sb = StringBuilder()
                for (i in 0 until messages.length()) {
                    val m = messages.optJSONObject(i) ?: continue
                    val role = m.optString("role", "user")
                    val content = m.optString("content", "")
                    if (content.isNotBlank()) {
                        sb.append("$role: $content\n")
                    }
                }
                sb.toString().trim().ifBlank { json.optString("prompt", rawBody) }
            } else {
                json.optString("prompt").ifBlank { json.optString("input", rawBody) }
            }

            val rawMedia = json.optString("mediaData", "")
            var decodedBytes: ByteArray? = null
            var mime = json.optString("mediaMimeType", "").ifBlank { null }
            if (rawMedia.isNotBlank()) {
                val base64Part = if (rawMedia.startsWith("data:") && rawMedia.contains(",")) {
                    val header = rawMedia.substringAfter("data:").substringBefore(",")
                    if (mime == null && header.contains(";")) {
                        mime = header.substringBefore(";").ifBlank { null }
                    }
                    rawMedia.substringAfter(",")
                } else {
                    rawMedia
                }
                decodedBytes = runCatching {
                    android.util.Base64.decode(base64Part, android.util.Base64.DEFAULT)
                }.getOrNull()?.takeIf { it.isNotEmpty() }
            }
            ParsedInferencePayload(promptText, decodedBytes, mime)
        } catch (_: Exception) {
            ParsedInferencePayload(rawBody, null, null)
        }
    }

    private fun writeResponse(
        output: OutputStream,
        statusCode: Int,
        statusText: String,
        contentType: String,
        body: ByteArray
    ) {
        val header = buildString {
            append("HTTP/1.1 $statusCode $statusText\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Cache-Control: no-store, no-cache, must-revalidate\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Headers: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, PUT, DELETE, OPTIONS\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(Charsets.UTF_8))
        if (body.isNotEmpty()) {
            output.write(body)
        }
        output.flush()
    }

    private fun readLine(input: BufferedInputStream): String? {
        val baos = ByteArrayOutputStream()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (baos.size() == 0) null else baos.toString("UTF-8")
            }
            if (b == '\n'.code) {
                val bytes = baos.toByteArray()
                val len = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, Charsets.UTF_8)
            }
            baos.write(b)
            prev = b
        }
    }

    private fun mimeTypeFor(path: String): String {
        val lower = path.lowercase()
        return when {
            lower.endsWith(".html") || lower.endsWith(".htm") -> "text/html; charset=utf-8"
            lower.endsWith(".css") -> "text/css; charset=utf-8"
            lower.endsWith(".js") || lower.endsWith(".mjs") -> "application/javascript; charset=utf-8"
            lower.endsWith(".json") -> "application/json; charset=utf-8"
            lower.endsWith(".svg") -> "image/svg+xml"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".webp") -> "image/webp"
            lower.endsWith(".ico") -> "image/x-icon"
            lower.endsWith(".woff2") -> "font/woff2"
            else -> "text/plain; charset=utf-8"
        }
    }

    companion object {
        private const val TAG = "LocalPreviewServer"
    }
}
