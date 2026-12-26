package com.example.mcp

import android.util.Log
import com.example.guardian.RunsVpnService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Locale

/**
 * Servidor MCP local 24h em HTTP JSON-RPC 2.0 (loopback 127.0.0.1:8765)
 * para conectar agentes de IA externos diretamente ao Runs em segundo plano.
 */
class LocalMcpHttpServer(
    private val context: android.content.Context,
    private val dispatcher: CoachToolDispatcher,
    private val secretProvider: suspend () -> String,
    private val port: Int = DEFAULT_PORT
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    @Volatile
    var isListening: Boolean = false
        private set

    fun start() {
        if (acceptJob?.isActive == true) return
        acceptJob = scope.launch {
            runCatching {
                val ss = ServerSocket(port, 32, InetAddress.getByName("127.0.0.1")).apply {
                    reuseAddress = true
                }
                serverSocket = ss
                isListening = true
                while (isActive && !ss.isClosed) {
                    val client = runCatching { ss.accept() }.getOrNull() ?: break
                    launch { handleClient(client) }
                }
            }.onFailure { err ->
                Log.w(TAG, "MCP local server stopped: ${err.message}")
            }
            isListening = false
        }
    }

    fun stop() {
        isListening = false
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    fun destroy() {
        stop()
        scope.cancel()
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = 10_000
            val input = BufferedInputStream(sock.getInputStream())
            val output = sock.getOutputStream()

            val headerBytes = ByteArrayOutputStream()
            var prev3 = 0
            var prev2 = 0
            var prev1 = 0
            var headerEnded = false
            while (headerBytes.size() < 16_384) {
                val b = input.read()
                if (b == -1) break
                headerBytes.write(b)
                if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) {
                    headerEnded = true
                    break
                }
                prev3 = prev2
                prev2 = prev1
                prev1 = b
            }
            if (!headerEnded) {
                writeJsonResponse(output, 400, """{"error":"bad_request"}""")
                return
            }

            val headerText = headerBytes.toString(Charsets.UTF_8.name())
            val lines = headerText.split("\r\n")
            val requestLine = lines.firstOrNull().orEmpty().split(" ")
            if (requestLine.size < 2) {
                writeJsonResponse(output, 400, """{"error":"invalid_request_line"}""")
                return
            }

            val method = requestLine[0].uppercase(Locale.US)
            val path = requestLine[1].substringBefore('?')
            val headers = mutableMapOf<String, String>()
            for (line in lines.drop(1)) {
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val name = line.substring(0, colon).trim().lowercase(Locale.US)
                    val value = line.substring(colon + 1).trim()
                    headers[name] = value
                }
            }

            if (method == "OPTIONS") {
                writeCorsPreflight(output)
                return
            }

            if (method == "GET" && path == "/health") {
                val health = JSONObject()
                    .put("ok", true)
                    .put("app", "Runs")
                    .put("service", "24h")
                    .put("protocolVersion", "2024-11-05")
                    .toString()
                writeJsonResponse(output, 200, health)
                return
            }

            if (method != "POST" || (path != "/mcp" && path != "/")) {
                writeJsonResponse(output, 404, """{"error":"not_found"}""")
                return
            }

            val expectedSecret = secretProvider()
            val authHeader = headers["authorization"].orEmpty()
            val token = if (authHeader.startsWith("Bearer ", ignoreCase = true)) {
                authHeader.substring(7).trim()
            } else {
                ""
            }
            if (expectedSecret.isNotBlank() && !constantTimeEquals(token, expectedSecret)) {
                writeJsonResponse(output, 401, """{"error":"unauthorized"}""")
                return
            }

            val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 262_144) ?: 0
            val bodyBuf = ByteArray(contentLength)
            var offset = 0
            while (offset < contentLength) {
                val read = input.read(bodyBuf, offset, contentLength - offset)
                if (read <= 0) break
                offset += read
            }
            val bodyStr = String(bodyBuf, 0, offset, Charsets.UTF_8)
            val req = runCatching { JSONObject(bodyStr) }.getOrNull()
            if (req == null) {
                writeJsonResponse(output, 400, """{"jsonrpc":"2.0","error":{"code":-32700,"message":"Invalid JSON"}}""")
                return
            }

            val rpcId = req.opt("id")
            val rpcMethod = req.optString("method")
            val params = req.optJSONObject("params") ?: JSONObject()

            val response = when (rpcMethod) {
                "initialize" -> jsonRpcResult(
                    rpcId,
                    JSONObject()
                        .put("protocolVersion", "2024-11-05")
                        .put("capabilities", JSONObject().put("tools", JSONObject()))
                        .put(
                            "serverInfo",
                            JSONObject()
                                .put("name", "Runs Coach 24h")
                                .put("version", "1.0.0")
                        )
                )
                "notifications/initialized" -> jsonRpcResult(rpcId, JSONObject().put("ok", true))
                "tools/list" -> jsonRpcResult(rpcId, JSONObject().put("tools", buildToolList()))
                "tools/call" -> {
                    val toolName = params.optString("name")
                    val args = params.optJSONObject("arguments") ?: JSONObject()
                    val resultObj = dispatcher.dispatchToolCall(toolName, args)
                    if (toolName == "manage_protection") {
                        RunsVpnService.reloadRules(context)
                    }
                    jsonRpcResult(
                        rpcId,
                        JSONObject().put(
                            "content",
                            JSONArray().put(
                                JSONObject()
                                    .put("type", "text")
                                    .put("text", resultObj.toString())
                            )
                        )
                    )
                }
                else -> JSONObject()
                    .put("jsonrpc", "2.0")
                    .put("id", rpcId ?: JSONObject.NULL)
                    .put(
                        "error",
                        JSONObject()
                            .put("code", -32601)
                            .put("message", "Method not found: $rpcMethod")
                    )
            }

            writeJsonResponse(output, 200, response.toString())
        }
    }

    private fun jsonRpcResult(id: Any?, result: JSONObject): JSONObject {
        return JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", id ?: JSONObject.NULL)
            .put("result", result)
    }

    private fun buildToolList(): JSONArray {
        val defs = listOf(
            "get_user_context" to "Lê metas, hábitos e métricas de foco autorizadas do usuário.",
            "get_progress" to "Consulta progresso recente de foco e bloqueios.",
            "get_activity_summary" to "Resumo das últimas 24h de disciplina.",
            "get_recent_events" to "Lista os últimos eventos registrados no Runs.",
            "send_coaching_message" to "Envia mensagem direta ao chat do Coach e ao mascote.",
            "manage_goals" to "Cria meta diária ou semanal.",
            "manage_habits" to "Cria hábito para acompanhamento diário.",
            "manage_protection" to "Propõe bloqueio de domínio para proteção."
        )
        return JSONArray().apply {
            defs.forEach { (name, desc) ->
                put(
                    JSONObject()
                        .put("name", name)
                        .put("description", desc)
                        .put(
                            "inputSchema",
                            JSONObject()
                                .put("type", "object")
                                .put("properties", JSONObject())
                        )
                )
            }
        }
    }

    private fun writeJsonResponse(output: java.io.OutputStream, statusCode: Int, jsonBody: String) {
        val bytes = jsonBody.toByteArray(Charsets.UTF_8)
        val statusText = when (statusCode) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            404 -> "Not Found"
            else -> "Error"
        }
        val header = buildString {
            append("HTTP/1.1 $statusCode $statusText\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(Charsets.US_ASCII)
        runCatching {
            output.write(header)
            output.write(bytes)
            output.flush()
        }
    }

    private fun writeCorsPreflight(output: java.io.OutputStream) {
        val header = buildString {
            append("HTTP/1.1 204 No Content\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type, Authorization\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(Charsets.US_ASCII)
        runCatching {
            output.write(header)
            output.flush()
        }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
    }

    companion object {
        private const val TAG = "RunsLocalMcpServer"
        const val DEFAULT_PORT = 8765
        const val LOCAL_ENDPOINT_URL = "http://127.0.0.1:$DEFAULT_PORT/mcp"

        fun buildAgentLinkUri(bridgeId: String, secret: String): String {
            val safeId = bridgeId.ifBlank { "runs-local" }
            return "runs://mcp/$safeId?endpoint=$LOCAL_ENDPOINT_URL&token=$secret"
        }

        fun buildAgentJsonConfig(bridgeId: String, secret: String): String {
            return JSONObject().apply {
                put(
                    "mcpServers",
                    JSONObject().put(
                        "runs-coach-24h",
                        JSONObject()
                            .put("type", "http")
                            .put("bridgeId", bridgeId.ifBlank { "runs-local" })
                            .put("url", LOCAL_ENDPOINT_URL)
                            .put(
                                "headers",
                                JSONObject().put("Authorization", "Bearer $secret")
                            )
                    )
                )
            }.toString(2)
        }
    }
}
