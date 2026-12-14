package com.yasinjahantigh.logarhythm.domain.model

/**
 * One timed segment from the tinyasr native engine: [text], [startSec] and [endSec] in seconds.
 * The native adapter parses the `tinyasr_file_next` JSON array into this typed form; this
 * seam is the only place that knows the C API.
 */
data class NativeSegment(
    val text: String,
    val startSec: Double,
    val endSec: Double
)

/**
 * The thin seam between shared-core and the platform-native tinyasr binding (Android JNI or
 * desktop JNA). It is a synchronous function because the C API is synchronous; [TinyAsrEngine]
 * wraps the call in an IO coroutine context.
 *
 * Implementations must:
 *  - load the pinned raw models and the VAD once per [transcribe] call (the app builds the
 *    adapter once and reuses it);
 *  - copy the model/pcm bytes into native land (the library copies them itself);
 *  - never retain the arrays after the call returns;
 *  - throw [NativeEngineUnavailableException] when the native library is absent, instead of
 *    fabricating a transcript.
 */
fun interface NativeTinyAsr {
    /**
     * Transcribe [pcm] (16 kHz mono float, absolute position 0) with the pinned models.
     * Returns the raw segments in the order the engine produced them.
     */
    fun transcribe(
        asr: ByteArray,
        vad: ByteArray,
        pcm: FloatArray,
        langs: List<String>,
        beam: Int,
        onProgress: (Float) -> Unit
    ): List<NativeSegment>
}

/** Thrown when the native tinyasr library is absent or unloadable on this device. */
class NativeEngineUnavailableException(message: String) : IllegalStateException(message)

/** Shown only if an application build lacks the engine for the current architecture. */
val NATIVE_ENGINE_BUILD_HINT: String =
    "The TinyASR native engine is not available for this device or application build."
