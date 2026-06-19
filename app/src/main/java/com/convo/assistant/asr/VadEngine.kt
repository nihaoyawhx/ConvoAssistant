package com.convo.assistant.asr

import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.io.File

/**
 * Voice-activity detection (Silero VAD). We use it to cut the audio stream
 * into speech segments: each detected segment is one "sentence" we run
 * speaker recognition on and (if it's someone else) answer.
 */
class VadEngine(modelsRoot: File) {

    private val vad: Vad
    private val windowSize: Int

    init {
        val cfg = VadModelConfig(
            sileroVadModelConfig = SileroVadModelConfig(
                model = modelsRoot.resolve("vad/silero_vad.onnx").absolutePath,
                threshold = 0.5f,
                minSilenceDuration = 0.5f,   // 0.5s silence ends a segment
                minSpeechDuration = 0.25f,
                windowSize = 512,
            ),
            sampleRate = 16000,
            numThreads = 1,
        )
        vad = Vad(config = cfg)
        windowSize = 512
    }

    fun windowSize(): Int = windowSize

    /** Push one window (windowSize samples) of 16 kHz float audio. */
    fun accept(window: FloatArray) = vad.acceptWaveform(window)

    fun isSpeechDetected(): Boolean = vad.isSpeechDetected()

    /** True if a completed speech segment is queued. */
    fun hasSegment(): Boolean = !vad.empty()

    /** Pop the oldest completed segment's samples. */
    fun popSegment(): FloatArray {
        val samples = vad.front().samples
        vad.pop()
        return samples
    }

    fun reset() = vad.reset()

    fun release() = vad.release()
}
