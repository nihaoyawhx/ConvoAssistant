package com.convo.assistant.pipeline

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A finalized utterance shown in the transcript. */
data class Segment(
    val id: Long,
    val text: String,
    val isMe: Boolean,        // true => matched an enrolled (muted) voiceprint
    val speakerName: String,  // "我" / enrolled name / "对方"
    val reply: String? = null,
    val replyPending: Boolean = false,
)

/**
 * Live state bridge between the RecognitionService and the UI. The service is
 * the sole writer; the UI collects these flows. Kept as a process-wide
 * singleton so the Activity and Service share one instance.
 */
object PipelineState {
    val running = MutableStateFlow(false)
    val partial = MutableStateFlow("")            // current in-progress hypothesis
    val segments = MutableStateFlow<List<Segment>>(emptyList())
    val status = MutableStateFlow("")             // human-readable status / errors
    val speechActive = MutableStateFlow(false)    // VAD: is someone talking now

    fun reset() {
        partial.value = ""
        segments.value = emptyList()
        status.value = ""
        speechActive.value = false
    }

    fun addSegment(seg: Segment) {
        segments.value = segments.value + seg
    }

    fun updateSegment(id: Long, transform: (Segment) -> Segment) {
        segments.value = segments.value.map { if (it.id == id) transform(it) else it }
    }
}
