package com.convo.assistant.service

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.convo.assistant.App
import com.convo.assistant.R
import com.convo.assistant.asr.AsrEngine
import com.convo.assistant.asr.Assets
import com.convo.assistant.asr.SpeakerEngine
import com.convo.assistant.asr.VadEngine
import com.convo.assistant.data.LlmConfig
import com.convo.assistant.data.Repository
import com.convo.assistant.llm.LlmClient
import com.convo.assistant.llm.Turn
import com.convo.assistant.pipeline.PipelineState
import com.convo.assistant.pipeline.Segment
import com.convo.assistant.tts.TtsSpeaker
import com.convo.assistant.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Foreground service that owns the microphone and runs the full pipeline:
 *
 *   AudioRecord(16k mono) ──┬─> AsrEngine   (streaming partial text)
 *                           └─> VadEngine   (segment boundaries)
 *                                   │ on completed segment:
 *                                   ├─> SpeakerEngine.embed -> match enrolled?
 *                                   ├─> finalize Segment with ASR text
 *                                   └─> if NOT enrolled: LlmClient -> TtsSpeaker
 *
 * Enrolled (muted) voiceprints are treated as "me": their segments are shown
 * but never sent to the LLM, so the app only suggests replies to other people.
 */
class RecognitionService : android.app.Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var repo: Repository
    private val llm = LlmClient()
    private var tts: TtsSpeaker? = null

    @Volatile private var running = false
    private var segmentCounter = 0L
    private val history = mutableListOf<Turn>()

    // Cosine similarity above which a segment is considered an enrolled voice.
    private val matchThreshold = 0.5f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { stopEverything(); return START_NOT_STICKY }
            else -> start()
        }
        return START_STICKY
    }

    private fun start() {
        if (running) return
        running = true
        repo = Repository(applicationContext)
        tts = TtsSpeaker(applicationContext)
        startForegroundCompat()
        PipelineState.reset()
        PipelineState.running.value = true
        scope.launch { loop() }
    }

    // ---- main audio loop ----
    private suspend fun loop() {
        val modelsRoot = try {
            Assets.ensureExtracted(applicationContext)
        } catch (t: Throwable) {
            fail("模型解压失败: ${t.message}"); return
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            fail("没有录音权限"); return
        }

        val asr: AsrEngine
        val vad: VadEngine
        val speaker: SpeakerEngine
        try {
            asr = AsrEngine(modelsRoot)
            vad = VadEngine(modelsRoot)
            speaker = SpeakerEngine(modelsRoot)
        } catch (t: Throwable) {
            fail("模型加载失败: ${t.message}"); return
        }

        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(sampleRate) // at least ~0.5s

        @Suppress("MissingPermission")
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf * 2
        )

        val win = vad.windowSize()
        val shortBuf = ShortArray(win)
        val pending = ArrayList<Float>(win * 4)

        try {
            recorder.startRecording()
            PipelineState.status.value = "正在监听…"
            while (running && currentScopeActive()) {
                val n = recorder.read(shortBuf, 0, win)
                if (n <= 0) continue
                val f = FloatArray(n) { shortBuf[it] / 32768f }

                // Streaming ASR for live partial text.
                asr.accept(f)
                PipelineState.partial.value = asr.partialText()

                // VAD for segmentation: it needs fixed windows.
                pending.addAll(f.asList())
                while (pending.size >= win) {
                    val window = FloatArray(win) { pending[it] }
                    repeat(win) { pending.removeAt(0) }
                    vad.accept(window)
                }
                PipelineState.speechActive.value = vad.isSpeechDetected()

                while (vad.hasSegment()) {
                    val segSamples = vad.popSegment()
                    handleSegment(segSamples, asr, speaker)
                }
            }
        } catch (t: Throwable) {
            fail("录音循环异常: ${t.message}")
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
            asr.release(); vad.release(); speaker.release()
        }
    }

    private fun handleSegment(samples: FloatArray, asr: AsrEngine, speaker: SpeakerEngine) {
        // Text for this segment = current ASR hypothesis; then reset for next.
        val text = asr.partialText().trim()
        asr.reset()
        PipelineState.partial.value = ""
        if (text.isEmpty()) return

        // Speaker match against enrolled (muted) voiceprints.
        val store = repo.loadVoiceprints()
        val emb = runCatching { speaker.embed(samples) }.getOrNull()
        var matchedName: String? = null
        if (emb != null && store.prints.isNotEmpty()) {
            var best = -1f; var bestName: String? = null
            for (p in store.prints) {
                val s = SpeakerEngine.cosine(emb, p.embedding)
                if (s > best) { best = s; bestName = p.name }
            }
            if (best >= matchThreshold) matchedName = bestName
        }

        val isMe = matchedName != null
        val id = ++segmentCounter
        val seg = Segment(
            id = id,
            text = text,
            isMe = isMe,
            speakerName = matchedName ?: "对方",
            replyPending = !isMe,
        )
        PipelineState.addSegment(seg)
        history.add(Turn(if (isMe) LlmClient.ME else LlmClient.OTHER, text))

        // Only generate + speak a reply for non-enrolled (other people's) speech.
        if (!isMe) scope.launch { generateAndSpeak(id, text) }
    }

    private suspend fun generateAndSpeak(segId: Long, incoming: String) {
        val config: LlmConfig = repo.llmConfig.first()
        if (config.apiKey.isBlank() && !config.baseUrl.contains("localhost")
            && !config.baseUrl.contains("127.0.0.1")) {
            PipelineState.updateSegment(segId) { it.copy(replyPending = false, reply = "(未配置大模型 API Key)") }
            return
        }
        val reply = runCatching {
            llm.generateReply(config, history.dropLast(1), incoming)
        }.getOrElse { e ->
            PipelineState.updateSegment(segId) { it.copy(replyPending = false, reply = "(生成失败: ${e.message})") }
            return
        }
        PipelineState.updateSegment(segId) { it.copy(replyPending = false, reply = reply) }
        history.add(Turn(LlmClient.ME, reply))
        tts?.speak(reply)
    }

    private fun currentScopeActive(): Boolean = scope.isActive

    private fun fail(msg: String) {
        PipelineState.status.value = msg
    }

    private fun stopEverything() {
        running = false
        PipelineState.running.value = false
        PipelineState.speechActive.value = false
        tts?.release(); tts = null
        scope.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        PipelineState.running.value = false
        super.onDestroy()
    }

    private fun startForegroundCompat() {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notif: Notification = NotificationCompat.Builder(this, App.NOTIF_CHANNEL_ID)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this, App.NOTIF_ID, notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(App.NOTIF_ID, notif)
        }
    }

    companion object {
        const val ACTION_STOP = "com.convo.assistant.STOP"
    }
}
