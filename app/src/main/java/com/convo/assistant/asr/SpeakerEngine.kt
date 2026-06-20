package com.convo.assistant.asr

import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractor
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig
import java.io.File
import kotlin.math.sqrt

/**
 * Extracts a fixed-length speaker embedding from a speech segment, and
 * compares embeddings by cosine similarity. Used both to enroll a voiceprint
 * and to decide, for each incoming segment, whether the speaker is an
 * enrolled (muted) voice — in which case we skip generating a reply.
 */
class SpeakerEngine(modelsRoot: File) {

    private val extractor: SpeakerEmbeddingExtractor

    init {
        val speakerDir = modelsRoot.resolve("speaker")
        val modelFile = speakerDir.listFiles { f -> f.extension == "onnx" }?.firstOrNull()
            ?: error("No speaker .onnx model found in ${speakerDir.absolutePath}")
        extractor = SpeakerEmbeddingExtractor(
            config = SpeakerEmbeddingExtractorConfig(
                model = modelFile.absolutePath,
                numThreads = 1,
            )
        )
    }

    /** Compute a normalized embedding for one segment of 16 kHz float audio. */
    fun embed(samples: FloatArray): FloatArray {
        val stream = extractor.createStream()
        stream.acceptWaveform(samples, sampleRate = 16000)
        stream.inputFinished()
        val emb = extractor.compute(stream)
        stream.release()
        return normalize(emb)
    }

    /** Free the native extractor. Call when the engine is no longer needed. */
    fun release() = extractor.release()

    companion object {
        fun cosine(a: FloatArray, b: FloatArray): Float {
            if (a.size != b.size) return -1f
            var dot = 0f
            for (i in a.indices) dot += a[i] * b[i]
            return dot   // both inputs are L2-normalized, so dot == cosine
        }

        private fun normalize(v: FloatArray): FloatArray {
            var norm = 0f
            for (x in v) norm += x * x
            norm = sqrt(norm)
            if (norm < 1e-9f) return v
            return FloatArray(v.size) { v[it] / norm }
        }
    }
}
