package com.example.mcp

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

sealed interface McpResult<out T> {
    data class Success<T>(val data: T) : McpResult<T>
    data class Error(val message: String, val code: String = "NETWORK_ERROR") : McpResult<Nothing>
}

data class McpHandshake(
    val serverName: String,
    val protocolVersion: String,
    val discoveredTools: List<String>
)

/**
 * Cliente real para servidores MCP remotos usando JSON-RPC 2.0 sobre HTTPS.
 * Tokens são fornecidos pelo usuário em tempo de execução e nunca ficam fixos no código.
 */
class McpClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val requestId = AtomicInteger(1)
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun isValidEndpointUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false
        return trimmed.startsWith("https://") ||
            trimmed.startsWith("http://localhost") ||
            trimmed.startsWith("http://10.0.2.2") ||
            trimmed.startsWith("http://127.0.0.1")
    }

    suspend fun initializeAndDiscover(endpointUrl: String, bearerToken: String): McpResult<McpHandshake> {
        if (!isValidEndpointUrl(endpointUrl)) {
            return McpResult.Error("Informe uma URL HTTPS válida (ou localhost para testes locais).", "INVALID_URL")
        }

        val initParams = JSONObject().apply {
            put("protocolVersion", "2024-11-05")
            put("capabilities", JSONObject().apply { put("tools", JSONObject()) })
            put("clientInfo", JSONObject().apply {
                put("name", "Runs Android")
                put("version", "1.0.0")
            })
        }

        val initResult = sendJsonRpc(endpointUrl, bearerToken, "initialize", initParams)
        if (initResult is McpResult.Error) return initResult

        val initJson = (initResult as McpResult.Success).data
        val serverInfo = initJson.optJSONObject("serverInfo")
        val serverName = serverInfo?.optString("name")?.takeIf { it.isNotBlank() } ?: "Servidor MCP"
        val protocolVersion = initJson.optString("protocolVersion", "2024-11-05")

        val toolsList = mutableListOf<String>()
        val toolsResult = sendJsonRpc(endpointUrl, bearerToken, "tools/list", JSONObject())
        if (toolsResult is McpResult.Success) {
            val arr = toolsResult.data.optJSONArray("tools") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val t = arr.optJSONObject(i)?.optString("name").orEmpty()
                if (t.isNotBlank()) toolsList.add(t)
            }
        }

        return McpResult.Success(
            McpHandshake(
                serverName = serverName,
                protocolVersion = protocolVersion,
                discoveredTools = toolsList
            )
        )
    }

    suspend fun callTool(
        endpointUrl: String,
        bearerToken: String,
        toolName: String,
        arguments: JSONObject
    ): McpResult<JSONObject> {
        if (!isValidEndpointUrl(endpointUrl)) {
            return McpResult.Error("Endpoint MCP inválido ou não configurado.", "INVALID_URL")
        }
        val params = JSONObject().apply {
            put("name", toolName)
            put("arguments", arguments)
        }
        return sendJsonRpc(endpointUrl, bearerToken, "tools/call", params)
    }

    private suspend fun sendJsonRpc(
        endpointUrl: String,
        bearerToken: String,
        method: String,
        params: JSONObject
    ): McpResult<JSONObject> = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", requestId.getAndIncrement())
            put("method", method)
            put("params", params)
        }

        val reqBuilder = Request.Builder()
            .url(endpointUrl.trim())
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .header("Accept", "application/json, text/event-stream")
            .header("Content-Type", "application/json")

        if (bearerToken.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${bearerToken.trim()}")
        }

        runCatching {
            client.newCall(reqBuilder.build()).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val msg = when (response.code) {
                        401, 403 -> "Credencial MCP recusada (HTTP ${response.code}). Verifique o token."
                        404 -> "Endpoint não encontrado (HTTP 404). Confira a URL MCP."
                        else -> "Servidor MCP respondeu HTTP ${response.code}."
                    }
                    return@withContext McpResult.Error(msg, "HTTP_${response.code}")
                }
                val cleanJson = extractJsonFromBody(raw)
                val parsed = JSONObject(cleanJson)
                val rpcError = parsed.optJSONObject("error")
                if (rpcError != null) {
                    val errMsg = rpcError.optString("message", "Erro retornado pelo servidor MCP.")
                    return@withContext McpResult.Error(errMsg, "RPC_${rpcError.optInt("code", -1)}")
                }
                val resultObj = parsed.optJSONObject("result") ?: JSONObject()
                McpResult.Success(resultObj)
            }
        }.getOrElse { ex ->
            val friendly = ex.localizedMessage?.take(120) ?: "Falha de conexão com o servidor MCP."
            McpResult.Error(friendly, "NETWORK_ERROR")
        }
    }

    private fun extractJsonFromBody(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("{")) return trimmed
        // Suporte básico a resposta SSE (text/event-stream) contendo linha data: {...}
        val dataLine = trimmed.lines().firstOrNull { it.startsWith("data:") }?.removePrefix("data:")?.trim()
        return dataLine?.takeIf { it.startsWith("{") } ?: "{}"
    }
}
