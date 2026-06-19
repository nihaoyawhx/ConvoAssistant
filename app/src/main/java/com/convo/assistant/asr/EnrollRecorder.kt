package com.convo.assistant.asr

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.annotation.RequiresPermission
import androidx.core.content.ContextCompat

/**
 * One-shot recorder used during voiceprint enrollment: captures [seconds] of
 * 16 kHz mono audio and returns it as float samples for SpeakerEngine.embed.
 */
object EnrollRecorder {

    fun hasMicPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun record(seconds: Int): FloatArray {
        val sampleRate = 16000
        val total = sampleRate * seconds
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(sampleRate)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf * 2
        )
        val out = FloatArray(total)
        val buf = ShortArray(1024)
        var written = 0
        try {
            recorder.startRecording()
            while (written < total) {
                val n = recorder.read(buf, 0, buf.size)
                if (n <= 0) continue
                val copy = minOf(n, total - written)
                for (i in 0 until copy) out[written + i] = buf[i] / 32768f
                written += copy
            }
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
        }
        return out
    }
}
