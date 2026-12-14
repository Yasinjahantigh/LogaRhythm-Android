package com.yasinjahantigh.logarhythm.data.audio

import android.util.Log
import com.yasinjahantigh.logarhythm.domain.model.NATIVE_ENGINE_BUILD_HINT
import com.yasinjahantigh.logarhythm.domain.model.NativeEngineUnavailableException
import com.yasinjahantigh.logarhythm.domain.model.NativeSegment
import com.yasinjahantigh.logarhythm.domain.model.NativeTinyAsr
import com.yasinjahantigh.logarhythm.domain.model.TinyAsrSegmentParser
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android JNI binding for the tinyasr native library.
 *
 * Implements [NativeTinyAsr] for on-device ASR. Requires `libtinyasr.so` to be bundled in
 * `jniLibs/` for each supported ABI. The native library must be built from
 * dkaraush/tinyasr @ 525b2b7746dc7d08d89227741956cae111c31232 with
 * `cargo build --release --features c-api`.
 *
 * The native side returns the engine's JSON array of `{"text","start","end"}` objects; the
 * parsing happens here so the C++ bridge stays a thin byte mover.
 */
@Singleton
class AndroidTinyAsrBinding @Inject constructor() : NativeTinyAsr {

    companion object {
        private const val TAG = "AndroidTinyAsrBinding"
        private const val LIB_NAME = "tinyasr"

        @Volatile
        private var sLoaded = false

        @Volatile
        private var sLoadError: String? = null

        /** True when the native library can be loaded on this device right now. */
        @JvmStatic
        fun isAvailable(): Boolean {
            if (sLoaded) return true
            if (sLoadError != null) return false

            return try {
                System.loadLibrary(LIB_NAME)
                sLoaded = true
                Log.i(TAG, "Loaded libtinyasr.so successfully")
                true
            } catch (e: UnsatisfiedLinkError) {
                sLoadError = "Failed to load libtinyasr.so: ${e.message}. $NATIVE_ENGINE_BUILD_HINT"
                Log.e(TAG, sLoadError!!, e)
                false
            }
        }

        /** The last load failure, for surfacing an actionable message in the UI. */
        @JvmStatic
        fun getLoadError(): String? = sLoadError
    }

    /** Matches the JNI signature in `tinyasr_jni.cpp`; returns the engine's JSON array. */
    private external fun nativeTranscribe(
        asrModel: ByteArray,
        vadModel: ByteArray,
        pcm: FloatArray,
        langs: String,
        beam: Int,
        threads: Int
    ): String

    override fun transcribe(
        asr: ByteArray,
        vad: ByteArray,
        pcm: FloatArray,
        langs: List<String>,
        beam: Int,
        onProgress: (Float) -> Unit
    ): List<NativeSegment> {
        if (!isAvailable()) {
            throw NativeEngineUnavailableException(sLoadError ?: NATIVE_ENGINE_BUILD_HINT)
        }

        if (asr.isEmpty() || vad.isEmpty()) {
            throw NativeEngineUnavailableException(
                "Tinyasr model bytes are missing; download the pinned en-fa model first."
            )
        }

        if (pcm.isEmpty()) return emptyList()

        val langsArg = langs.joinToString(",")
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)

        val json = try {
            nativeTranscribe(asr, vad, pcm, langsArg, beam, threads)
        } catch (e: UnsatisfiedLinkError) {
            val msg = "Native method missing - libtinyasr.so may be outdated: ${e.message}. $NATIVE_ENGINE_BUILD_HINT"
            Log.e(TAG, msg, e)
            throw NativeEngineUnavailableException(msg)
        } catch (e: Exception) {
            val msg = "Native transcription failed: ${e.message}"
            Log.e(TAG, msg, e)
            throw RuntimeException(msg, e)
        }

        // The engine reports load/transcription failures as a plain message, not as JSON.
        val trimmed = json.trim()
        if (!trimmed.startsWith("[")) {
            throw NativeEngineUnavailableException("tinyasr could not load the model: $trimmed")
        }

        onProgress(1f)
        return TinyAsrSegmentParser.parseAll(trimmed)
    }
}
