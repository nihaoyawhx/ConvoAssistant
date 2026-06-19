package com.convo.assistant.llm

import com.convo.assistant.data.LlmConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** One dialogue turn we keep for context. */
data class Turn(val speaker: String, val text: String)

/**
 * Minimal OpenAI-compatible Chat Completions client. Works with OpenAI,
 * DeepSeek, Moonshot, local Ollama/LM Studio, etc. — anything exposing
 * POST {baseUrl}/chat/completions.
 */
class LlmClient {

    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    /**
     * Generate a suggested reply to [incoming] (what the other person said),
     * given recent [history]. Returns the reply text, or throws on failure.
     */
    fun generateReply(config: LlmConfig, history: List<Turn>, incoming: String): String {
        val messages = buildJsonArray {
            addJsonObject {
                put("role", "system")
                put("content", config.systemPrompt)
            }
            // Recent context, oldest first.
            history.takeLast(config.contextTurns).forEach { turn ->
                addJsonObject {
                    put("role", if (turn.speaker == ME) "assistant" else "user")
                    put("content", turn.text)
                }
            }
            addJsonObject {
                put("role", "user")
                put("content", incoming)
            }
        }

        val payload = buildJsonObject {
            put("model", config.model)
            put("temperature", config.temperature)
            put("messages", messages)
            put("stream", false)
        }

        val url = config.baseUrl.trimEnd('/') + "/chat/completions"
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer ${config.apiKey}")
            .addHeader("Content-Type", "application/json")
            .post(json.encodeToString(JsonObject.serializer(), payload)
                .toRequestBody("application/json".toMediaType()))
            .build()

        http.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw RuntimeException("LLM HTTP ${resp.code}: ${body.take(300)}")
            }
            val root = json.parseToJsonElement(body).jsonObject
            val choices = root["choices"]?.jsonArray
                ?: throw RuntimeException("LLM 响应缺少 choices: ${body.take(300)}")
            val content = choices.first().jsonObject["message"]
                ?.jsonObject?.get("content")?.jsonPrimitive?.content
                ?: throw RuntimeException("LLM 响应缺少 content")
            return content.trim()
        }
    }

    companion object {
        const val ME = "me"
        const val OTHER = "other"
    }
}
