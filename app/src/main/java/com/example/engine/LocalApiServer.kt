package com.example.engine

import android.util.Log
import com.example.data.ApiKeyEntry
import com.example.data.AspectRatioPreset
import com.example.data.CodeFrameRepository
import com.example.data.CryptoUtils
import com.example.data.VideoProject
import com.example.data.VideoStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

private const val TAG = "LocalApiServer"

data class ApiServerStatus(
    val running: Boolean = false,
    val port: Int = 8787,
    val localUrl: String = "http://127.0.0.1:8787",
    val lanUrl: String = "http://127.0.0.1:8787",
    val requireAuth: Boolean = false,
    val localhostOnly: Boolean = false,
    val servedRequests: Int = 0,
    val lastError: String? = null
)

class LocalApiServer(
    private val repository: CodeFrameRepository,
    private val aiCoder: AiVideoCoder,
    private val scope: CoroutineScope,
    private val apiKeysProvider: () -> List<ApiKeyEntry>,
    private val onStatusChanged: (ApiServerStatus) -> Unit
) {
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private var currentStatus = ApiServerStatus()

    fun start(port: Int = 8787, localhostOnly: Boolean = false, requireAuth: Boolean = false) {
        stop()
        serverJob = scope.launch(Dispatchers.IO) {
            try {
                val bindAddr = if (localhostOnly) InetAddress.getByName("127.0.0.1") else InetAddress.getByName("0.0.0.0")
                val socket = ServerSocket(port, 32, bindAddr)
                serverSocket = socket
                val ip = getDeviceLanIp()
                currentStatus = ApiServerStatus(
                    running = true,
                    port = port,
                    localUrl = "http://127.0.0.1:$port",
                    lanUrl = if (localhostOnly) "http://127.0.0.1:$port" else "http://$ip:$port",
                    requireAuth = requireAuth,
                    localhostOnly = localhostOnly,
                    servedRequests = currentStatus.servedRequests,
                    lastError = null
                )
                onStatusChanged(currentStatus)

                while (isActive && !socket.isClosed) {
                    val client = try {
                        socket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    launch(Dispatchers.IO) {
                        handleClient(client)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start local API server", e)
                currentStatus = currentStatus.copy(
                    running = false,
                    lastError = e.localizedMessage ?: "Port $port unavailable"
                )
                onStatusChanged(currentStatus)
            }
        }
    }

    fun updateOptions(requireAuth: Boolean, localhostOnly: Boolean) {
        if (currentStatus.running && localhostOnly != currentStatus.localhostOnly) {
            start(currentStatus.port, localhostOnly, requireAuth)
        } else {
            currentStatus = currentStatus.copy(requireAuth = requireAuth, localhostOnly = localhostOnly)
            onStatusChanged(currentStatus)
        }
    }

    fun stop() {
        serverJob?.cancel()
        serverJob = null
        try {
            serverSocket?.close()
        } catch (_: Exception) {}
        serverSocket = null
        currentStatus = currentStatus.copy(running = false)
        onStatusChanged(currentStatus)
    }

    private suspend fun handleClient(socket: Socket) {
        val startMs = System.currentTimeMillis()
        var method = "GET"
        var path = "/"
        var statusCode = 500
        var summary = "Error"
        try {
            socket.soTimeout = 15_000
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val out = socket.getOutputStream()

            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            method = parts[0].uppercase()
            path = parts[1].substringBefore("?")

            val headers = mutableMapOf<String, String>()
            var contentLength = 0
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val key = line.substring(0, colon).trim().lowercase()
                    val value = line.substring(colon + 1).trim()
                    headers[key] = value
                    if (key == "content-length") {
                        contentLength = value.toIntOrNull()?.coerceIn(0, 262_144) ?: 0
                    }
                }
            }

            val bodyChars = if (contentLength > 0) {
                val buf = CharArray(contentLength)
                var readTotal = 0
                while (readTotal < contentLength) {
                    val read = reader.read(buf, readTotal, contentLength - readTotal)
                    if (read <= 0) break
                    readTotal += read
                }
                String(buf, 0, readTotal)
            } else ""

            if (method == "OPTIONS") {
                statusCode = 204
                summary = "CORS preflight"
                writeResponse(out, 204, "No Content", "text/plain", "")
                return
            }

            // Optional Bearer API key authentication (except /health & /api/v1/status & /api/v1/openapi.json)
            val isPublicEndpoint = path == "/health" || path == "/api/v1/status" || path == "/api/v1/openapi.json"
            if (currentStatus.requireAuth && !isPublicEndpoint) {
                val authHeader = headers["authorization"].orEmpty()
                val token = authHeader.removePrefix("Bearer ").removePrefix("bearer ").trim()
                val matchedKey = validateKey(token)
                if (matchedKey == null) {
                    statusCode = 401
                    summary = "Unauthorized API key"
                    writeJson(out, 401, "Unauthorized", JSONObject().put("error", "Valid Bearer API key required"))
                    return
                } else {
                    repository.incrementApiKeyUsage(matchedKey.id)
                }
            }

            val response = routeRequest(method, path, bodyChars)
            statusCode = response.status
            summary = response.summary
            writeResponse(out, response.status, response.reason, response.contentType, response.body)
        } catch (e: Exception) {
            Log.e(TAG, "API request handling failed", e)
            try {
                writeJson(
                    socket.getOutputStream(),
                    500,
                    "Internal Server Error",
                    JSONObject().put("error", e.localizedMessage ?: "Server error")
                )
            } catch (_: Exception) {}
        } finally {
            try { socket.close() } catch (_: Exception) {}
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            currentStatus = currentStatus.copy(servedRequests = currentStatus.servedRequests + 1)
            onStatusChanged(currentStatus)
            if (path != "/favicon.ico") {
                repository.recordApiLog(method, path, statusCode, latency, summary)
            }
        }
    }

    private fun validateKey(rawToken: String): ApiKeyEntry? {
        if (rawToken.isBlank()) return null
        val hash = CryptoUtils.sha256Hex(rawToken)
        return apiKeysProvider().firstOrNull { it.enabled && it.keyHash == hash }
    }

    private data class HttpResp(
        val status: Int,
        val reason: String,
        val contentType: String,
        val body: String,
        val summary: String
    )

    private suspend fun routeRequest(method: String, path: String, body: String): HttpResp {
        val baseUrl = currentStatus.lanUrl
        return when {
            (method == "GET") && (path == "/health" || path == "/api/v1/status") -> {
                val projectsCount = repository.listProjectsOnce().getOrNull()?.size ?: 0
                val payload = JSONObject().apply {
                    put("engine", "CodeFrame Video Code API")
                    put("status", "ok")
                    put("version", "1.0.0")
                    put("limits", "unlimited")
                    put("maxResolution", "7680x4320")
                    put("maxFps", 120)
                    put("maxDurationSec", 3600)
                    put("projectsCount", projectsCount)
                    put("authRequired", currentStatus.requireAuth)
                    put("baseUrl", baseUrl)
                }
                HttpResp(200, "OK", "application/json", payload.toString(2), "Engine status OK")
            }

            (method == "GET") && (path == "/api/v1/openapi.json") -> {
                val spec = buildOpenApiSpec(baseUrl)
                HttpResp(200, "OK", "application/json", spec, "Served OpenAPI 3.1 schema")
            }

            (method == "GET") && (path == "/api/v1/projects") -> {
                val result = repository.listProjectsOnce()
                val list = result.getOrElse {
                    return HttpResp(500, "Error", "application/json", JSONObject().put("error", it.message).toString(), "List failed")
                }
                val arr = JSONArray()
                list.forEach { arr.put(projectToJson(it, baseUrl, includeCode = false)) }
                val payload = JSONObject().apply {
                    put("count", list.size)
                    put("limits", "unlimited")
                    put("projects", arr)
                }
                HttpResp(200, "OK", "application/json", payload.toString(2), "Listed ${list.size} projects")
            }

            (method == "GET") && path.startsWith("/api/v1/projects/") && path.endsWith("/code") -> {
                val id = path.removePrefix("/api/v1/projects/").removeSuffix("/code").trim('/')
                val project = repository.getProjectOnce(id).getOrNull()
                    ?: return HttpResp(404, "Not Found", "application/json", JSONObject().put("error", "Project not found").toString(), "Not found: $id")
                HttpResp(200, "OK", "text/javascript; charset=utf-8", project.engineCode, "Served JS code for ${project.title}")
            }

            (method == "GET") && path.startsWith("/api/v1/projects/") && path.endsWith("/player") -> {
                val id = path.removePrefix("/api/v1/projects/").removeSuffix("/player").trim('/')
                val project = repository.getProjectOnce(id).getOrNull()
                    ?: return HttpResp(404, "Not Found", "application/json", JSONObject().put("error", "Project not found").toString(), "Not found: $id")
                val html = VideoTemplates.buildStandaloneHtml(project, autoPlay = true, embeddedControls = true)
                HttpResp(200, "OK", "text/html; charset=utf-8", html, "Served HTML5 player for ${project.title}")
            }

            (method == "GET") && path.startsWith("/api/v1/projects/") -> {
                val id = path.removePrefix("/api/v1/projects/").trim('/')
                val project = repository.getProjectOnce(id).getOrNull()
                    ?: return HttpResp(404, "Not Found", "application/json", JSONObject().put("error", "Project not found").toString(), "Not found: $id")
                HttpResp(200, "OK", "application/json", projectToJson(project, baseUrl, includeCode = true).toString(2), "Fetched ${project.title}")
            }

            (method == "DELETE") && path.startsWith("/api/v1/projects/") -> {
                val id = path.removePrefix("/api/v1/projects/").trim('/')
                repository.deleteProject(id).getOrElse {
                    return HttpResp(500, "Error", "application/json", JSONObject().put("error", it.message).toString(), "Delete failed")
                }
                HttpResp(200, "OK", "application/json", JSONObject().put("deleted", id).toString(), "Deleted project $id")
            }

            (method == "POST") && (path == "/api/v1/generate") -> {
                val req = try { JSONObject(body) } catch (_: Exception) {
                    return HttpResp(400, "Bad Request", "application/json", JSONObject().put("error", "Invalid JSON body").toString(), "Bad JSON")
                }
                val prompt = req.optString("prompt").trim()
                if (prompt.isBlank()) {
                    return HttpResp(400, "Bad Request", "application/json", JSONObject().put("error", "Field 'prompt' is required").toString(), "Missing prompt")
                }
                val style = VideoStyle.fromRaw(req.optString("style", VideoStyle.NEON_CYBER.name).uppercase())
                val width = req.optLong("width", 1280L).coerceIn(128L, 7680L)
                val height = req.optLong("height", 720L).coerceIn(128L, 4320L)
                val fps = req.optLong("fps", 60L).coerceIn(1L, 120L)
                val duration = req.optDouble("duration", 10.0).coerceIn(0.5, 3600.0)

                val generated = aiCoder.generateVideoCode(prompt, style, width, height, fps, duration)
                    .getOrElse {
                        return HttpResp(502, "Bad Gateway", "application/json", JSONObject().put("error", it.message ?: "AI generation failed").toString(), "AI generation failed")
                    }

                val saved = repository.createProject(
                    VideoProject(
                        title = generated.title,
                        prompt = prompt,
                        style = generated.suggestedStyle.name,
                        aspectRatio = inferAspectRatio(width, height).name,
                        width = width,
                        height = height,
                        fps = fps,
                        durationSec = duration,
                        engineCode = generated.engineCode,
                        accentHex = generated.accentHex,
                        bgHex = generated.bgHex,
                        sceneCount = 1L,
                        version = 1L
                    )
                ).getOrElse {
                    return HttpResp(500, "Error", "application/json", JSONObject().put("error", it.message).toString(), "Save failed")
                }

                HttpResp(201, "Created", "application/json", projectToJson(saved, baseUrl, includeCode = true).toString(2), "Generated ${saved.title}")
            }

            (method == "POST") && (path == "/api/v1/iterate") -> {
                val req = try { JSONObject(body) } catch (_: Exception) {
                    return HttpResp(400, "Bad Request", "application/json", JSONObject().put("error", "Invalid JSON body").toString(), "Bad JSON")
                }
                val projectId = req.optString("projectId").trim()
                val instruction = req.optString("instruction").trim()
                if (projectId.isBlank() || instruction.isBlank()) {
                    return HttpResp(400, "Bad Request", "application/json", JSONObject().put("error", "'projectId' and 'instruction' are required").toString(), "Missing params")
                }
                val existing = repository.getProjectOnce(projectId).getOrNull()
                    ?: return HttpResp(404, "Not Found", "application/json", JSONObject().put("error", "Project not found").toString(), "Not found")
                val iterated = aiCoder.iterateVideoCode(
                    currentCode = existing.engineCode,
                    instruction = instruction,
                    style = existing.styleEnum(),
                    width = existing.width,
                    height = existing.height,
                    fps = existing.fps,
                    durationSec = existing.durationSec
                ).getOrElse {
                    return HttpResp(502, "Bad Gateway", "application/json", JSONObject().put("error", it.message).toString(), "AI iteration failed")
                }
                val nextVersion = existing.version + 1L
                repository.updateProject(
                    projectId = existing.id,
                    title = iterated.title,
                    engineCode = iterated.engineCode,
                    accentHex = iterated.accentHex,
                    bgHex = iterated.bgHex,
                    version = nextVersion
                )
                val updated = existing.copy(
                    title = iterated.title,
                    engineCode = iterated.engineCode,
                    accentHex = iterated.accentHex,
                    bgHex = iterated.bgHex,
                    version = nextVersion
                )
                HttpResp(200, "OK", "application/json", projectToJson(updated, baseUrl, includeCode = true).toString(2), "Iterated ${updated.title} v$nextVersion")
            }

            else -> HttpResp(404, "Not Found", "application/json", JSONObject().put("error", "Unknown endpoint: $method $path").toString(), "404 $path")
        }
    }

    suspend fun runPlaygroundRequest(method: String, path: String, body: String): Pair<Int, String> {
        val start = System.currentTimeMillis()
        val resp = routeRequest(method.uppercase(), path, body)
        val latency = System.currentTimeMillis() - start
        repository.recordApiLog(method.uppercase(), path, resp.status, latency, "[Playground] ${resp.summary}")
        return resp.status to resp.body
    }

    private fun projectToJson(p: VideoProject, baseUrl: String, includeCode: Boolean): JSONObject =
        JSONObject().apply {
            put("id", p.id)
            put("title", p.title)
            put("prompt", p.prompt)
            put("style", p.style)
            put("width", p.width)
            put("height", p.height)
            put("fps", p.fps)
            put("durationSec", p.durationSec)
            put("accentHex", p.accentHex)
            put("bgHex", p.bgHex)
            put("sceneCount", p.sceneCount)
            put("version", p.version)
            put("codeUrl", "$baseUrl/api/v1/projects/${p.id}/code")
            put("playerUrl", "$baseUrl/api/v1/projects/${p.id}/player")
            if (includeCode) put("engineCode", p.engineCode)
        }

    private fun inferAspectRatio(w: Long, h: Long): AspectRatioPreset = when {
        w == h -> AspectRatioPreset.SQUARE_1_1
        w * 9 == h * 16 -> AspectRatioPreset.LANDSCAPE_16_9
        w * 16 == h * 9 -> AspectRatioPreset.PORTRAIT_9_16
        w * 5 == h * 4 -> AspectRatioPreset.SOCIAL_4_5
        else -> AspectRatioPreset.CUSTOM
    }

    private fun writeJson(out: OutputStream, status: Int, reason: String, json: JSONObject) {
        writeResponse(out, status, reason, "application/json", json.toString(2))
    }

    private fun writeResponse(
        out: OutputStream,
        status: Int,
        reason: String,
        contentType: String,
        body: String
    ) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 $status $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Headers: Content-Type, Authorization\r\n")
            append("Access-Control-Allow-Methods: GET, POST, DELETE, OPTIONS\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(header.toByteArray(Charsets.UTF_8))
        if (bytes.isNotEmpty()) out.write(bytes)
        out.flush()
    }

    fun buildOpenApiSpec(baseUrl: String): String = JSONObject().apply {
        put("openapi", "3.1.0")
        put("info", JSONObject().apply {
            put("title", "CodeFrame Video Code API")
            put("version", "1.0.0")
            put("description", "Unlimited programmatic AI video generation & rendering API running on-device.")
        })
        put("servers", JSONArray().put(JSONObject().put("url", baseUrl)))
        put("paths", JSONObject().apply {
            put("/api/v1/status", JSONObject().put("get", JSONObject().put("summary", "Engine status & unlimited quotas")))
            put("/api/v1/projects", JSONObject().put("get", JSONObject().put("summary", "List all coded video projects")))
            put("/api/v1/projects/{id}", JSONObject().apply {
                put("get", JSONObject().put("summary", "Get project JSON & engineCode"))
                put("delete", JSONObject().put("summary", "Delete project"))
            })
            put("/api/v1/projects/{id}/code", JSONObject().put("get", JSONObject().put("summary", "Download raw JS Canvas module")))
            put("/api/v1/projects/{id}/player", JSONObject().put("get", JSONObject().put("summary", "Open standalone HTML5 player")))
            put("/api/v1/generate", JSONObject().put("post", JSONObject().put("summary", "Generate a brand new coded video via Gemini AI")))
            put("/api/v1/iterate", JSONObject().put("post", JSONObject().put("summary", "Iterate an existing project's code with a prompt")))
        })
    }.toString(2)

    private fun getDeviceLanIp(): String {
        return try {
            NetworkInterface.getNetworkInterfaces()?.toList()
                ?.flatMap { it.inetAddresses.toList() }
                ?.firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
                ?.hostAddress ?: "127.0.0.1"
        } catch (_: Exception) {
            "127.0.0.1"
        }
    }
}
