package com.convo.assistant.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "settings")

/**
 * Persists the LLM config (in DataStore) and the voiceprint library
 * (in a JSON file, since embeddings are bulky float arrays).
 */
class Repository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }
    private val llmKey = stringPreferencesKey("llm_config")
    private val voiceFile get() = context.filesDir.resolve("voiceprints.json")

    val llmConfig: Flow<LlmConfig> = context.dataStore.data.map { prefs ->
        prefs[llmKey]?.let { runCatching { json.decodeFromString<LlmConfig>(it) }.getOrNull() }
            ?: LlmConfig()
    }

    suspend fun saveLlmConfig(config: LlmConfig) {
        context.dataStore.edit { it[llmKey] = json.encodeToString(LlmConfig.serializer(), config) }
    }

    // ---- Voiceprints ----

    fun loadVoiceprints(): VoiceprintStore {
        val f = voiceFile
        if (!f.exists()) return VoiceprintStore()
        return runCatching {
            json.decodeFromString<VoiceprintStore>(f.readText())
        }.getOrDefault(VoiceprintStore())
    }

    fun saveVoiceprints(store: VoiceprintStore) {
        voiceFile.writeText(json.encodeToString(VoiceprintStore.serializer(), store))
    }

    fun addVoiceprint(vp: Voiceprint) {
        val store = loadVoiceprints()
        saveVoiceprints(store.copy(prints = store.prints + vp))
    }

    fun removeVoiceprint(id: String) {
        val store = loadVoiceprints()
        saveVoiceprints(store.copy(prints = store.prints.filterNot { it.id == id }))
    }
}
