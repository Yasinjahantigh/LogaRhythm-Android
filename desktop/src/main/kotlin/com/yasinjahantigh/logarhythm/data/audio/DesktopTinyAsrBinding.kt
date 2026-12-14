package com.yasinjahantigh.logarhythm.data.audio

import com.sun.jna.Function
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.yasinjahantigh.logarhythm.domain.model.NATIVE_ENGINE_BUILD_HINT
import com.yasinjahantigh.logarhythm.domain.model.NativeEngineUnavailableException
import com.yasinjahantigh.logarhythm.domain.model.NativeSegment
import com.yasinjahantigh.logarhythm.domain.model.NativeTinyAsr
import com.yasinjahantigh.logarhythm.domain.model.TinyAsrSegmentParser
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Desktop JNA binding for the tinyasr native library.
 *
 * Implements [NativeTinyAsr] for on-device ASR on desktop (Windows/macOS/Linux). Requires the
 * native library (`tinyasr.dll` / `libtinyasr.so` / `libtinyasr.dylib`) on the library path or
 * bundled in `lib/` next to the app. The native library must be built from
 * dkaraush/tinyasr @ 525b2b7746dc7d08d89227741956cae111c31232 with
 * `cargo build --release --features c-api`.
 *
 * The C API (version 8) is `tinyasr_load` -> `tinyasr_file_new` -> repeated
 * `tinyasr_file_next`, where each `next` returns a JSON array of `{"text","start","end"}`
 * objects and NULL once the audio is exhausted.
 */
class DesktopTinyAsrBinding : NativeTinyAsr {

    companion object {
        private const val LIB_NAME = "tinyasr"

        @Volatile
        private var sLoaded = false

        @Volatile
        private var sLoadError: String? = null

        private var sLib: NativeLibrary? = null
        private var sLoad: Function? = null
        private var sFree: Function? = null
        private var sSetThreads: Function? = null
        private var sFileNew: Function? = null
        private var sFileNext: Function? = null
        private var sFileFree: Function? = null

        /** True when the native library can be loaded on this platform right now. */
        @JvmStatic
        fun isAvailable(): Boolean {
            if (sLoaded) return true
            if (sLoadError != null) return false

            return try {
                var lib = runCatching { NativeLibrary.getInstance(LIB_NAME) }.getOrNull()
                if (lib == null) {
                    val osName = System.getProperty("os.name").lowercase()
                    val libFileName = when {
                        osName.contains("win") -> "tinyasr.dll"
                        osName.contains("mac") -> "libtinyasr.dylib"
                        else -> "libtinyasr.so"
                    }
                    val bundled = File(System.getProperty("user.dir"), "lib/$libFileName")
                    if (bundled.isFile) {
                        lib = runCatching { NativeLibrary.getInstance(bundled.absolutePath) }.getOrNull()
                    }
                }

                if (lib == null) {
                    throw UnsatisfiedLinkError("Could not load $LIB_NAME")
                }
                sLib = lib

                sLoad = lib.getFunction("tinyasr_load")
                sFree = lib.getFunction("tinyasr_free")
                sSetThreads = runCatching { lib.getFunction("tinyasr_set_threads") }.getOrNull()
                sFileNew = lib.getFunction("tinyasr_file_new")
                sFileNext = lib.getFunction("tinyasr_file_next")
                sFileFree = lib.getFunction("tinyasr_file_free")

                if (sLoad == null || sFree == null || sFileNew == null || sFileNext == null || sFileFree == null) {
                    throw UnsatisfiedLinkError("Missing required tinyasr C API functions")
                }

                sLoaded = true
                true
            } catch (e: UnsatisfiedLinkError) {
                sLoadError = "Failed to load $LIB_NAME: ${e.message}. $NATIVE_ENGINE_BUILD_HINT"
                false
            } catch (e: Exception) {
                sLoadError = "Failed to initialize $LIB_NAME: ${e.message}. $NATIVE_ENGINE_BUILD_HINT"
                false
            }
        }

        /** The last load failure, for surfacing an actionable message in the UI. */
        @JvmStatic
        fun getLoadError(): String? = sLoadError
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

        val asrPtr = directBufferPointer(asr)
        val vadPtr = directBufferPointer(vad)

        // tinyasr_load(asr, asr_len, vad, vad_len, err, err_len)
        val errBuffer = ByteBuffer.allocateDirect(512).order(ByteOrder.nativeOrder())
        val models = try {
            sLoad!!.invokePointer(
                arrayOf(
                    asrPtr,
                    asr.size.toLong(),
                    vadPtr,
                    vad.size.toLong(),
                    errBuffer,
                    512L
                )
            )
        } catch (e: Exception) {
            throw RuntimeException("tinyasr_load failed: ${e.message}", e)
        }

        if (models == null || models == Pointer.NULL) {
            val err = readCString(errBuffer)
            throw NativeEngineUnavailableException(
                "tinyasr could not load the model: ${err.ifBlank { "unknown error" }}"
            )
        }

        var file: Pointer? = null
        try {
            Runtime.getRuntime().availableProcessors().coerceIn(1, 4).let { threads ->
                runCatching { sSetThreads?.invokeVoid(arrayOf(models, threads.toLong())) }
            }

            val pcmBuffer = ByteBuffer.allocateDirect(pcm.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
            pcmBuffer.put(pcm)
            pcmBuffer.rewind()
            val pcmPtr = Native.getDirectBufferPointer(pcmBuffer)

            val langsStr = langs.joinToString(",")
            file = sFileNew!!.invokePointer(
                arrayOf(models, pcmPtr, pcm.size.toLong(), langsStr, beam.toLong())
            )

            if (file == null || file == Pointer.NULL) {
                throw RuntimeException("tinyasr_file_new returned NULL")
            }

            val segments = ArrayList<NativeSegment>()
            while (true) {
                val jsonPtr = sFileNext!!.invokePointer(arrayOf(file))
                if (jsonPtr == null || jsonPtr == Pointer.NULL) break
                val json = jsonPtr.getString(0) ?: break
                TinyAsrSegmentParser.parse(json, segments)
            }

            onProgress(1f)
            return segments
        } finally {
            if (file != null && file != Pointer.NULL) {
                runCatching { sFileFree!!.invokeVoid(arrayOf(file)) }
            }
            runCatching { sFree!!.invokeVoid(arrayOf(models)) }
        }
    }

    /** Copies [bytes] into a direct native buffer and returns its pointer. */
    private fun directBufferPointer(bytes: ByteArray): Pointer {
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        buffer.put(bytes)
        buffer.rewind()
        return Native.getDirectBufferPointer(buffer)
    }

    /** Reads a NUL-terminated UTF-8 string out of a native buffer. */
    private fun readCString(buffer: ByteBuffer): String {
        val bytes = ArrayList<Byte>(256)
        var index = buffer.position()
        while (index < buffer.capacity()) {
            val b = buffer.get(index)
            if (b == 0.toByte()) break
            bytes.add(b)
            index++
        }
        return String(bytes.toByteArray(), Charsets.UTF_8)
    }
}
