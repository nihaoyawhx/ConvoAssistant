package com.convo.assistant.asr

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.io.File

/**
 * Streaming ASR over a bilingual (zh-en) zipformer transducer.
 *
 * NOTE: sherpa-onnx's Kotlin API has shifted across releases. If the build
 * fails on these constructors, align the field names with the AAR version
 * pinned in the CI workflow (the upstream MainActivity.kt of that release is
 * the reference). The call shape (createStream / acceptWaveform / decode /
 * getResult / isEndpoint / reset) has been stable.
 */
class AsrEngine(modelsRoot: File) {

    private val recognizer: OnlineRecognizer
    private val asrDir = modelsRoot.resolve("asr")

    init {
        val modelConfig = OnlineModelConfig(
            transducer = OnlineTransducerModelConfig(
                encoder = asrDir.resolve("encoder.onnx").absolutePath,
                decoder = asrDir.resolve("decoder.onnx").absolutePath,
                joiner = asrDir.resolve("joiner.onnx").absolutePath,
            ),
            tokens = asrDir.resolve("tokens.txt").absolutePath,
            numThreads = 2,
            modelType = "zipformer2",
        )
        val config = OnlineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
            modelConfig = modelConfig,
            enableEndpoint = true,
            // Endpoint rule defaults give natural sentence breaks; tuned further
            // by the VAD-based segmentation in the pipeline.
        )
        recognizer = OnlineRecognizer(config = config)
    }

    private var current = recognizer.createStream()

    /** Feed 16 kHz mono float samples in [-1,1]. */
    fun accept(samples: FloatArray) {
        current.acceptWaveform(samples, sampleRate = 16000)
        while (recognizer.isReady(current)) recognizer.decode(current)
    }

    /** Current (possibly partial) hypothesis. */
    fun partialText(): String = recognizer.getResult(current).text

    /** True when the recognizer detects a natural sentence boundary. */
    fun isEndpoint(): Boolean = recognizer.isEndpoint(current)

    /** Call after consuming an endpoint result to start the next sentence. */
    fun reset() = recognizer.reset(current)

    fun release() {
        current.release()
        recognizer.release()
    }
}
