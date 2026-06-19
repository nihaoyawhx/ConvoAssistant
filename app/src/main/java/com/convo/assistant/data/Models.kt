package com.convo.assistant.data

import kotlinx.serialization.Serializable

/**
 * User-configurable LLM endpoint. Defaults target an OpenAI-compatible
 * Chat Completions API, which most providers (OpenAI, DeepSeek, Moonshot,
 * local Ollama/LM Studio, etc.) expose, so the same code works across them.
 */
@Serializable
data class LlmConfig(
    val baseUrl: String = "https://api.openai.com/v1",
    val apiKey: String = "",
    val model: String = "gpt-4o-mini",
    // System prompt that frames how replies are generated.
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    // How many prior dialogue turns to send as context.
    val contextTurns: Int = 8,
    val temperature: Double = 0.7,
) {
    companion object {
        const val DEFAULT_SYSTEM_PROMPT =
            "你是我的实时对话参谋。我会把对方说的话发给你,请结合上下文," +
            "用我的口吻给出一句最合适、自然、得体的回应,让我可以直接说出来。" +
            "只输出我应该说的那句话本身,不要解释,不要加引号,不要加前缀。"
    }
}

/** One stored voiceprint: a label plus the averaged speaker embedding. */
@Serializable
data class Voiceprint(
    val id: String,
    val name: String,
    val embedding: FloatArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Voiceprint) return false
        return id == other.id
    }
    override fun hashCode(): Int = id.hashCode()
}

@Serializable
data class VoiceprintStore(
    val prints: List<Voiceprint> = emptyList(),
)
