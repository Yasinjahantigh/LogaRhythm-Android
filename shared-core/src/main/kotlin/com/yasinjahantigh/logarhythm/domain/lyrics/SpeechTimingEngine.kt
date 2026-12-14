package com.yasinjahantigh.logarhythm.domain.lyrics

/**
 * Local engine that produces timed speech from 16 kHz mono float PCM.
 *
 * Implementations run entirely on-device: the engine never uploads audio or text, and it is
 * invoked only from user-triggered flows. [transcribe] must be safe to call from a single
 * coroutine at a time; implementations may block internally (the facade wraps calls in IO).
 */
interface SpeechTimingEngine {
    val engineName: String

    /**
     * Transcribe [pcm] (16 kHz mono float, absolute position 0) into a transcript.
     *
     * [languageHint] is an optional BCP-47-ish code (e.g. "en", "fa", "auto"); implementations
     * that only support a pinned model may ignore it and transcribe with the model's own langs.
     * [onProgress] reports 0.0..1.0 of the audio processed (best-effort, in no guaranteed order).
     */
    suspend fun transcribe(
        pcm: FloatArray,
        languageHint: String? = null,
        onProgress: (Float) -> Unit = {}
    ): SpeechTranscript
}
