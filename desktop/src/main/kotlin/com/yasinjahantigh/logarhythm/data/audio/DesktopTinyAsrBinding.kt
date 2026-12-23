package com.yasinjahantigh.logarhythm.data.audio

import com.sun.jna.Function
import com.sun.jna.IntegerType
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Platform
import com.sun.jna.Pointer
import com.yasinjahantigh.logarhythm.domain.model.NATIVE_ENGINE_BUILD_HINT
import com.yasinjahantigh.logarhythm.domain.model.NativeEngineUnavailableException
import com.yasinjahantigh.logarhythm.domain.model.NativeSegment
import com.yasinjahantigh.logarhythm.domain.model.NativeTinyAsr
import com.yasinjahantigh.logarhythm.domain.model.TinyAsrManifest
import com.yasinjahantigh.logarhythm.domain.model.TinyAsrSegmentParser
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Desktop JNA binding for the tinyasr native library.
 *
 * Implements [NativeTinyAsr] for on-device ASR on desktop (Windows/macOS/Linux). Requires the
 * native library (`tinyasr.dll` / `libtinyasr.so` / `libtinyasr.dylib`) as a JNA platform
 * resource in the application JAR. It is built from dkaraush/tinyasr at the pinned model commit.
 *
 * The C API (version 9) is `tinyasr_load` -> `tinyasr_file_new` -> repeated
 * `tinyasr_file_next`, where each `next` returns a JSON array of `{"text","start","end"}`
 * objects and NULL once the audio is exhausted.
 */
class DesktopTinyAsrBinding : NativeTinyAsr {

    class SizeT(value: Long) : IntegerType(Native.SIZE_T_SIZE, value, true) {
        constructor() : this(0)

        override fun toByte(): Byte = toInt().toByte()
        override fun toShort(): Short = toInt().toShort()
        @Suppress("OVERRIDE_DEPRECATION")
        override fun toChar(): Char = toInt().toChar()
    }

    companion object {
        private const val LIB_NAME = "tinyasr"

        @Volatile
        private var sLoadError: String? = null

        @Volatile
        private var sLib: NativeLibrary? = null
        private var sLoad: Function? = null
        private var sFree: Function? = null
        private var sSetThreads: Function? = null
        private var sFileNew: Function? = null
        private var sFileNext: Function? = null
        private var sFileProgress: Function? = null
        private var sFileFree: Function? = null

        /** True when the native library can be loaded on this platform right now. */
        @JvmStatic
        @Synchronized
        fun isAvailable(): Boolean {
            if (sLib != null) return true
            if (sLoadError != null) return false

            return try {
                val options = mapOf(Library.OPTION_STRING_ENCODING to "UTF-8")
                val fileName = System.mapLibraryName(LIB_NAME)
                val resource = "/${Platform.RESOURCE_PREFIX}/$fileName"
                val hasPackagedLibrary = DesktopTinyAsrBinding::class.java.getResource(resource) != null
                val lib = if (hasPackagedLibrary) {
                    NativeLibrary.getInstance(LIB_NAME, options)
                } else {
                    val systemLibrary = runCatching { NativeLibrary.getInstance(LIB_NAME, options) }
                    systemLibrary.getOrElse { error ->
                        val bundled = findFallbackLibrary(fileName) ?: throw error
                        NativeLibrary.getInstance(bundled.absolutePath, options)
                    }
                }

                val version = lib.getFunction("tinyasr_version").invokeInt(emptyArray())
                if (version != TinyAsrManifest.TINYASR_VERSION) {
                    throw UnsatisfiedLinkError(
                        "Unsupported tinyasr C API $version; expected ${TinyAsrManifest.TINYASR_VERSION}"
                    )
                }

                sLoad = lib.getFunction("tinyasr_load")
                sFree = lib.getFunction("tinyasr_free")
                sSetThreads = runCatching { lib.getFunction("tinyasr_set_threads") }.getOrNull()
                sFileNew = lib.getFunction("tinyasr_file_new")
                sFileNext = lib.getFunction("tinyasr_file_next")
                sFileProgress = runCatching { lib.getFunction("tinyasr_file_progress") }.getOrNull()
                sFileFree = lib.getFunction("tinyasr_file_free")
                sLib = lib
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

        private fun findFallbackLibrary(fileName: String): File? {
            val candidates = ArrayList<File>()
            System.getProperty("user.dir")?.takeIf { it.isNotBlank() }?.let { userDir ->
                candidates.add(File(userDir, "lib/$fileName"))
                candidates.add(File(userDir, fileName))
            }
            System.getProperty("jpackage.app-path")?.takeIf { it.isNotBlank() }?.let { appPath ->
                File(appPath).parentFile?.let { appDir ->
                    candidates.add(File(appDir, fileName))
                    candidates.add(File(appDir, "app/$fileName"))
                    candidates.add(File(appDir, "lib/$fileName"))
                }
            }
            return candidates.firstOrNull { it.isFile }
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

        val asrPtr = directBufferPointer(asr)
        val vadPtr = directBufferPointer(vad)

        // tinyasr_load(asr, asr_len, vad, vad_len, err, err_len)
        val errBuffer = ByteBuffer.allocateDirect(512).order(ByteOrder.nativeOrder())
        val models = try {
            sLoad!!.invokePointer(
                arrayOf(
                    asrPtr,
                    SizeT(asr.size.toLong()),
                    vadPtr,
                    SizeT(vad.size.toLong()),
                    errBuffer,
                    SizeT(512)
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
        val progressDone = java.util.concurrent.atomic.AtomicBoolean(false)
        var progressThread: Thread? = null
        try {
            Runtime.getRuntime().availableProcessors().coerceIn(1, 4).let { threads ->
                runCatching { sSetThreads?.invokeVoid(arrayOf(models, threads)) }
            }

            val pcmMemory = Memory(pcm.size * 4L)
            val pcmBuffer = pcmMemory.getByteBuffer(0, pcmMemory.size())
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
            pcmBuffer.put(pcm)
            pcmBuffer.rewind()

            val langsStr = langs.joinToString(",")
            file = sFileNew!!.invokePointer(
                arrayOf(models, pcmMemory, SizeT(pcm.size.toLong()), langsStr, beam)
            )

            if (file == null || file == Pointer.NULL) {
                throw RuntimeException("tinyasr_file_new returned NULL")
            }

            val activeFile = file!!
            // The C API exposes progress only by polling, so report it from a helper thread
            // while tinyasr_file_next blocks; otherwise the UI bar would not move at all.
            sFileProgress?.let { progressFn ->
                progressThread = Thread {
                    var last = -1f
                    while (!progressDone.get()) {
                        val fraction = runCatching {
                            progressFn.invokeFloat(arrayOf<Any?>(activeFile))
                        }.getOrDefault(-1f)
                        if (fraction in 0f..1f && fraction != last) {
                            last = fraction
                            runCatching { onProgress(fraction) }
                        }
                        try {
                            Thread.sleep(200)
                        } catch (_: InterruptedException) {
                            break
                        }
                    }
                }.apply {
                    isDaemon = true
                    name = "tinyasr-progress"
                    start()
                }
            }

            val segments = ArrayList<NativeSegment>()
            while (true) {
                val jsonPtr = sFileNext!!.invokePointer(arrayOf(file))
                if (jsonPtr == null || jsonPtr == Pointer.NULL) break
                val json = jsonPtr.getString(0, "UTF-8")
                TinyAsrSegmentParser.parse(json, segments)
            }

            onProgress(1f)
            return segments
        } finally {
            progressDone.set(true)
            progressThread?.let { thread -> runCatching { thread.join(1_000) } }
            if (file != null && file != Pointer.NULL) {
                runCatching { sFileFree!!.invokeVoid(arrayOf(file)) }
            }
            runCatching { sFree!!.invokeVoid(arrayOf(models)) }
        }
    }

    /** Copies [bytes] into native memory kept alive by the returned pointer. */
    private fun directBufferPointer(bytes: ByteArray): Pointer =
        Memory(bytes.size.toLong()).apply { write(0, bytes, 0, bytes.size) }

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
