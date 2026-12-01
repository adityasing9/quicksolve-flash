package com.example.network

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Singleton ultra-low-latency Gemini SSE streaming client with HTTP/2 connection pooling
 * and zero-budget thinkingConfig to minimize time-to-first-token.
 */
object GeminiStreamClient {

    private enum class Provider { GEMINI, OPENROUTER, GROQ }

    private const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
    private const val OPENROUTER_URL = "https://openrouter.ai/api/v1/chat/completions"
    private const val GROQ_URL = "https://api.groq.com/openai/v1/chat/completions"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private const val SYSTEM_INSTRUCTION =
        "Answer the question shown on screen immediately and concisely. For MCQs, output the exact option letter and answer first, followed by one brief sentence explaining why. No greetings, markdown headers, or filler."

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private fun detectProvider(apiKey: String, modelId: String): Provider {
        val trimmed = apiKey.trim()
        return when {
            trimmed.startsWith("gsk_", ignoreCase = true) -> Provider.GROQ
            trimmed.startsWith("sk-or-", ignoreCase = true) ||
                modelId.endsWith(":free") ||
                modelId == "openrouter/free" -> Provider.OPENROUTER
            else -> Provider.GEMINI
        }
    }

    /**
     * Pre-warms DNS and TLS/HTTP2 socket to the active provider when engine arms.
     */
    fun prewarmConnection(apiKey: String = "") {
        val trimmed = apiKey.trim()
        val url = when {
            trimmed.startsWith("gsk_", ignoreCase = true) -> "https://api.groq.com/"
            trimmed.startsWith("sk-or-", ignoreCase = true) -> "https://openrouter.ai/"
            else -> "https://generativelanguage.googleapis.com/"
        }
        val request = Request.Builder()
            .url(url)
            .head()
            .build()
        okHttpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = Unit
            override fun onResponse(call: Call, response: Response) {
                response.close()
            }
        })
    }

    fun streamFromText(
        apiKey: String,
        modelId: String,
        text: String,
    ): Flow<String> {
        val provider = detectProvider(apiKey, modelId)
        if (provider != Provider.GEMINI) {
            val payload = buildOpenAiCompatiblePayload(
                provider = provider,
                modelId = modelId,
                text = text,
                webpBase64 = null,
            )
            return executeSseStream(
                apiKey = apiKey,
                modelId = modelId,
                jsonBody = payload.toString(),
                provider = provider,
            )
        }
        val userParts = JSONArray().apply {
            put(JSONObject().put("text", text))
        }
        val payload = buildGeminiPayload(modelId = modelId, userParts = userParts)
        return executeSseStream(
            apiKey = apiKey,
            modelId = modelId,
            jsonBody = payload.toString(),
            provider = Provider.GEMINI,
        )
    }

    fun streamFromImage(
        apiKey: String,
        modelId: String,
        webpBytes: ByteArray,
    ): Flow<String> {
        val base64Image = Base64.encodeToString(webpBytes, Base64.NO_WRAP)
        val provider = detectProvider(apiKey, modelId)
        if (provider != Provider.GEMINI) {
            val payload = buildOpenAiCompatiblePayload(
                provider = provider,
                modelId = modelId,
                text = "Solve the question shown in this screen crop.",
                webpBase64 = base64Image,
            )
            return executeSseStream(
                apiKey = apiKey,
                modelId = modelId,
                jsonBody = payload.toString(),
                provider = provider,
            )
        }
        val userParts = JSONArray().apply {
            put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", "image/webp")
                        .put("data", base64Image),
                ),
            )
            put(JSONObject().put("text", "Solve the question shown in this screen crop."))
        }
        val payload = buildGeminiPayload(modelId = modelId, userParts = userParts)
        return executeSseStream(
            apiKey = apiKey,
            modelId = modelId,
            jsonBody = payload.toString(),
            provider = Provider.GEMINI,
        )
    }

    private fun buildOpenAiCompatiblePayload(
        provider: Provider,
        modelId: String,
        text: String,
        webpBase64: String?,
    ): JSONObject {
        val effectiveModel = when (provider) {
            Provider.GROQ -> when {
                webpBase64 != null && !modelId.contains("scout", ignoreCase = true) && !modelId.contains("maverick", ignoreCase = true) ->
                    "meta-llama/llama-4-scout-17b-16e-instruct"
                modelId.isBlank() || modelId.startsWith("gemini") -> "llama-3.1-8b-instant"
                else -> modelId
            }
            Provider.OPENROUTER -> if (modelId.contains("/")) modelId else "openrouter/free"
            Provider.GEMINI -> modelId
        }

        val userContent: Any = if (webpBase64 != null) {
            JSONArray().apply {
                put(
                    JSONObject()
                        .put("type", "image_url")
                        .put(
                            "image_url",
                            JSONObject().put("url", "data:image/webp;base64,$webpBase64"),
                        ),
                )
                put(
                    JSONObject()
                        .put("type", "text")
                        .put("text", text),
                )
            }
        } else {
            text
        }

        val messages = JSONArray().apply {
            put(
                JSONObject()
                    .put("role", "system")
                    .put("content", SYSTEM_INSTRUCTION),
            )
            put(
                JSONObject()
                    .put("role", "user")
                    .put("content", userContent),
            )
        }

        return JSONObject().apply {
            put("model", effectiveModel)
            put("stream", true)
            put("temperature", 0.1)
            put("max_tokens", 96)
            if (provider == Provider.OPENROUTER) {
                put("provider", JSONObject().put("sort", "latency"))
                put("reasoning", JSONObject().put("enabled", false))
            }
            put("messages", messages)
        }
    }

    private fun buildGeminiPayload(
        modelId: String,
        userParts: JSONArray,
    ): JSONObject {
        val systemInstructionObj = JSONObject().put(
            "parts",
            JSONArray().put(JSONObject().put("text", SYSTEM_INSTRUCTION)),
        )

        val generationConfig = JSONObject().apply {
            put("temperature", 0.1)
            put("maxOutputTokens", 96)
            // Zero thinking budget eliminates reasoning latency on Flash / Flash-Lite models.
            if (modelId.contains("flash", ignoreCase = true)) {
                put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
            }
        }

        val contents = JSONArray().put(
            JSONObject()
                .put("role", "user")
                .put("parts", userParts),
        )

        return JSONObject()
            .put("system_instruction", systemInstructionObj)
            .put("contents", contents)
            .put("generationConfig", generationConfig)
    }

    private fun executeSseStream(
        apiKey: String,
        modelId: String,
        jsonBody: String,
        provider: Provider,
    ): Flow<String> = callbackFlow {
        val requestBuilder = Request.Builder()
            .header("Accept", "text/event-stream")
            .header("Cache-Control", "no-cache")
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))

        when (provider) {
            Provider.GROQ -> {
                requestBuilder
                    .url(GROQ_URL)
                    .header("Authorization", "Bearer ${apiKey.trim()}")
            }
            Provider.OPENROUTER -> {
                requestBuilder
                    .url(OPENROUTER_URL)
                    .header("Authorization", "Bearer ${apiKey.trim()}")
                    .header("HTTP-Referer", "https://github.com/adityasing9/quicksolve-flash")
                    .header("X-Title", "QuickSolve Flash")
            }
            Provider.GEMINI -> {
                requestBuilder
                    .url("$GEMINI_BASE_URL/$modelId:streamGenerateContent?alt=sse")
                    .header("x-goog-api-key", apiKey.trim())
            }
        }

        val call = okHttpClient.newCall(requestBuilder.build())
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!call.isCanceled()) {
                    close(e)
                } else {
                    close()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { resp ->
                    if (!resp.isSuccessful) {
                        val errorBody = resp.body?.string().orEmpty()
                        val parsedMessage = extractApiErrorMessage(errorBody, resp.code)
                        close(IOException(parsedMessage))
                        return
                    }

                    val source = resp.body?.source()
                    if (source == null) {
                        close(IOException("Empty streaming response body."))
                        return
                    }

                    try {
                        while (!call.isCanceled() && !source.exhausted()) {
                            val line = source.readUtf8Line() ?: break
                            if (!line.startsWith("data:")) continue

                            val dataPayload = line.removePrefix("data:").trim()
                            if (dataPayload.isEmpty() || dataPayload == "[DONE]") continue

                            val tokenText = extractTokenText(dataPayload)
                            if (tokenText.isNotEmpty()) {
                                trySend(tokenText)
                            }
                        }
                        close()
                    } catch (e: IOException) {
                        if (!call.isCanceled()) {
                            close(e)
                        } else {
                            close()
                        }
                    }
                }
            }
        })

        awaitClose {
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)

    private fun extractTokenText(jsonPayload: String): String {
        return try {
            val root = JSONObject(jsonPayload)
            // OpenRouter / OpenAI SSE format
            val choices = root.optJSONArray("choices")
            if (choices != null && choices.length() > 0) {
                val delta = choices.optJSONObject(0)?.optJSONObject("delta")
                val content = delta?.optString("content").orEmpty()
                if (content.isNotEmpty()) return content
            }

            // Google Gemini SSE format
            val candidates = root.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return ""
            val parts = content.optJSONArray("parts") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val partText = parts.optJSONObject(i)?.optString("text").orEmpty()
                if (partText.isNotEmpty()) {
                    sb.append(partText)
                }
            }
            sb.toString()
        } catch (_: Exception) {
            ""
        }
    }

    private fun extractApiErrorMessage(rawBody: String, httpCode: Int): String {
        return try {
            val errObj = JSONObject(rawBody).optJSONObject("error")
            val message = errObj?.optString("message").orEmpty()
            if (message.isNotBlank()) "Gemini API ($httpCode): $message" else "HTTP $httpCode error"
        } catch (_: Exception) {
            "Gemini API request failed (HTTP $httpCode)."
        }
    }
}
