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
 * Implements [NativeTinyAsr] with the bundled `libtinyasr_jni.so` for each Android ABI.
 *
 * The native side returns the engine's JSON array of `{"text","start","end"}` objects; the
 * parsing happens here so the C++ bridge stays a thin byte mover.
 */
@Singleton
class AndroidTinyAsrBinding @Inject constructor() : NativeTinyAsr {

    companion object {
        private const val TAG = "AndroidTinyAsrBinding"
        private const val LIB_NAME = "tinyasr_jni"

        @Volatile
        private var sLoaded = false

        @Volatile
        private var sLoadError: String? = null

        /** True when the native library can be loaded on this device right now. */
        @JvmStatic
        @Synchronized
        fun isAvailable(): Boolean {
            if (sLoaded) return true
            if (sLoadError != null) return false

            return try {
                System.loadLibrary(LIB_NAME)
                sLoaded = true
                Log.i(TAG, "Loaded libtinyasr_jni.so successfully")
                true
            } catch (e: UnsatisfiedLinkError) {
                sLoadError = "Failed to load libtinyasr_jni.so: ${e.message}. $NATIVE_ENGINE_BUILD_HINT"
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
        threads: Int,
        progressSink: ProgressSink
    ): String

    /** Called from the native progress-polling thread while transcription is running. */
    private fun interface ProgressSink {
        fun onProgress(fraction: Float)
    }

    /**
     * Concrete sink handed to JNI. Kept by name (and `onProgress` kept by name) in
     * proguard-rules.pro because tinyasr_jni.cpp resolves the method reflectively.
     */
    private class ProgressRelay(
        private val onProgress: (Float) -> Unit
    ) : ProgressSink {
        override fun onProgress(fraction: Float) {
            onProgress(fraction)
        }
    }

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
        val threads = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, 3)

        val prevPriority = runCatching { android.os.Process.getThreadPriority(android.os.Process.myTid()) }.getOrNull()
        val json = try {
            runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND) }
            nativeTranscribe(
                asr, vad, pcm, langsArg, beam, threads,
                ProgressRelay { fraction -> onProgress(fraction.coerceIn(0f, 1f)) }
            )
        } catch (e: UnsatisfiedLinkError) {
            val msg = "Native method missing - libtinyasr_jni.so may be outdated: ${e.message}. $NATIVE_ENGINE_BUILD_HINT"
            Log.e(TAG, msg, e)
            throw NativeEngineUnavailableException(msg)
        } catch (e: Exception) {
            val msg = "Native transcription failed: ${e.message}"
            Log.e(TAG, msg, e)
            throw RuntimeException(msg, e)
        } finally {
            if (prevPriority != null) {
                runCatching { android.os.Process.setThreadPriority(prevPriority) }
            }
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
