package com.convo.assistant.asr

import android.content.Context
import android.util.Log
import java.io.File

/**
 * sherpa-onnx reads model files from real filesystem paths. We ship the
 * models inside the APK's assets/ and copy them to filesDir on first run.
 *
 * MODEL LAYOUT (place these under app/src/main/assets/ — the CI workflow
 * downloads and unpacks them there before building):
 *
 *   assets/asr/        -> streaming zipformer bilingual zh-en model
 *                         (encoder.onnx, decoder.onnx, joiner.onnx, tokens.txt)
 *   assets/vad/        -> silero_vad.onnx
 *   assets/speaker/    -> a speaker embedding model, e.g.
 *                         3dspeaker_speech_eres2net_*.onnx
 *
 * See README + the CI workflow for exact download URLs.
 */
object Assets {
    private const val TAG = "Assets"

    /** Copies the whole assets/ subtree into filesDir once, returns its root. */
    fun ensureExtracted(context: Context): File {
        val root = context.filesDir.resolve("models")
        val marker = root.resolve(".extracted")
        if (marker.exists()) return root
        root.mkdirs()
        copyDir(context, "asr", root)
        copyDir(context, "vad", root)
        copyDir(context, "speaker", root)
        marker.writeText("ok")
        Log.i(TAG, "Models extracted to $root")
        return root
    }

    private fun copyDir(context: Context, dir: String, destRoot: File) {
        val am = context.assets
        val entries = am.list(dir) ?: return
        val outDir = destRoot.resolve(dir).apply { mkdirs() }
        for (name in entries) {
            val child = "$dir/$name"
            val sub = am.list(child)
            if (sub != null && sub.isNotEmpty()) {
                copyDir(context, child, destRoot)
            } else {
                am.open(child).use { input ->
                    outDir.resolve(name).outputStream().use { input.copyTo(it) }
                }
            }
        }
    }
}
