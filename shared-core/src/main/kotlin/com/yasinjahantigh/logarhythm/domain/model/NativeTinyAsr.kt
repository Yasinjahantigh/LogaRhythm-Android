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

/** Exact build instructions surfaced to the user when the native engine is missing. */
val NATIVE_ENGINE_BUILD_HINT: String =
    "tinyasr native engine is not available on this device.\n" +
    "Build the native library from dkaraush/tinyasr @ " +
    TinyAsrManifest.TINYASR_COMMIT_SHA + " (no tags; pin the commit):\n" +
    "  git clone https://github.com/dkaraush/tinyasr.git\n" +
    "  cd tinyasr\n" +
    "  cargo build --release --features c-api\n" +
    "  # produces target/release/libtinyasr.a + include/tinyasr.h\n" +
    "Bundle the archive and header with the app, then load the raw (gunzipped) en-fa.tzf and " +
    "silero_vad.onnx bytes at runtime (tinyasr_load takes raw bytes, never .gz).\n" +
    "The app needs 16 kHz mono float PCM; the in-app downloader must fetch the pinned model " +
    "bytes before the engine can be used. All processing stays on-device."
