package com.convo.assistant.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.convo.assistant.asr.Assets
import com.convo.assistant.asr.EnrollRecorder
import com.convo.assistant.asr.SpeakerEngine
import com.convo.assistant.data.LlmConfig
import com.convo.assistant.data.Repository
import com.convo.assistant.data.Voiceprint
import com.convo.assistant.data.VoiceprintStore
import com.convo.assistant.service.RecognitionService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = Repository(app)

    val llmConfig: StateFlow<LlmConfig> =
        repo.llmConfig.stateIn(viewModelScope, SharingStarted.Eagerly, LlmConfig())

    private val _voiceprints = MutableStateFlow(repo.loadVoiceprints())
    val voiceprints: StateFlow<VoiceprintStore> = _voiceprints

    private val _enrolling = MutableStateFlow(false)
    val enrolling: StateFlow<Boolean> = _enrolling

    private val _enrollMsg = MutableStateFlow<String?>(null)
    val enrollMsg: StateFlow<String?> = _enrollMsg

    fun start() {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, RecognitionService::class.java)
        androidx.core.content.ContextCompat.startForegroundService(ctx, intent)
    }

    fun stop() {
        val ctx = getApplication<Application>()
        ctx.startService(Intent(ctx, RecognitionService::class.java).apply {
            action = RecognitionService.ACTION_STOP
        })
    }

    fun saveLlmConfig(config: LlmConfig) {
        viewModelScope.launch { repo.saveLlmConfig(config) }
    }

    fun deleteVoiceprint(id: String) {
        repo.removeVoiceprint(id)
        _voiceprints.value = repo.loadVoiceprints()
    }

    /**
     * Records [seconds] of audio, extracts an embedding, and stores it under
     * [name]. The matching enrolled voice will then be muted (no LLM reply).
     */
    fun enroll(name: String, seconds: Int = 4) {
        if (_enrolling.value) return
        val ctx = getApplication<Application>()
        if (!EnrollRecorder.hasMicPermission(ctx)) {
            _enrollMsg.value = "请先授予录音权限"
            return
        }
        _enrolling.value = true
        _enrollMsg.value = "正在录音,请持续说话…"
        viewModelScope.launch(Dispatchers.Default) {
            val result = runCatching {
                val root = Assets.ensureExtracted(ctx)
                val speaker = SpeakerEngine(root)
                @Suppress("MissingPermission")
                val samples = EnrollRecorder.record(seconds)
                val emb = speaker.embed(samples)
                speaker.release()
                emb
            }
            withContext(Dispatchers.Main) {
                result.onSuccess { emb ->
                    val vp = Voiceprint(
                        id = name + "_" + System.currentTimeMillis(),
                        name = name,
                        embedding = emb,
                    )
                    repo.addVoiceprint(vp)
                    _voiceprints.value = repo.loadVoiceprints()
                    _enrollMsg.value = "已添加声纹: $name"
                }.onFailure {
                    _enrollMsg.value = "声纹采集失败: ${it.message}"
                }
                _enrolling.value = false
            }
        }
    }

    fun clearEnrollMsg() { _enrollMsg.value = null }
}
