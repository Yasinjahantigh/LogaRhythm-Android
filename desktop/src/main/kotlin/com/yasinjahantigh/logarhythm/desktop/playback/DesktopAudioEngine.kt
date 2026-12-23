package com.yasinjahantigh.logarhythm.desktop.playback

import javafx.application.Platform
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import javafx.util.Duration
import org.jflac.FLACDecoder
import org.jflac.PCMProcessor
import org.jflac.metadata.StreamInfo
import org.jflac.util.ByteData
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlin.math.roundToInt

interface DesktopAudioBackend {
    val supportsSpeedControl: Boolean get() = true
    fun play(
        file: File,
        knownDurationMs: Long = 0L,
        volume: Float,
        speed: Float,
        onProgress: (positionMs: Long, durationMs: Long) -> Unit,
        onCompleted: () -> Unit,
        onError: (String) -> Unit
    )
    fun pause()
    fun resume()
    fun seekTo(positionMs: Long)
    fun setVolume(volume: Float)
    fun setSpeed(speed: Float)
    fun setEqualizer(enabled: Boolean, bandsDb: List<Float>) {}
    fun stop()
    fun release()
}

/**
 * Hybrid desktop playback engine:
 * - Uses JavaFX MediaPlayer for MP3, M4A, AAC, and WAV (accurate seek, speed & low CPU).
 * - Uses Java Sound + SPI/jFLAC PCM streaming for FLAC, OGG, Opus, and headless/fallback MP3/WAV.
 */
class HybridDesktopAudioEngine : DesktopAudioBackend {

    private val lock = Any()
    private var activeJavaFxPlayer: MediaPlayer? = null
    private var activePcmRunner: PcmStreamRunner? = null
    private var progressTask: ScheduledFuture<*>? = null
    private val scheduler = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "LogaRhythm-AudioProgress").apply { isDaemon = true }
    }
    private val playGeneration = AtomicInteger(0)
    private val javaFxReady = AtomicBoolean(false)
    private val pendingJavaFxSeekMs = AtomicLong(-1L)
    private val pendingJavaFxPaused = AtomicBoolean(false)

    @Volatile
    private var currentVolume: Float = 0.85f

    @Volatile
    private var currentSpeed: Float = 1.0f

    @Volatile
    private var eqEnabled: Boolean = false

    @Volatile
    private var eqBandsDb: FloatArray = FloatArray(10)

    @Volatile
    private var activeUsesJavaFx: Boolean = false

    override val supportsSpeedControl: Boolean
        get() = activeUsesJavaFx

    override fun setEqualizer(enabled: Boolean, bandsDb: List<Float>) {
        eqEnabled = enabled
        val next = FloatArray(10) { i -> bandsDb.getOrNull(i)?.coerceIn(-12f, 12f) ?: 0f }
        eqBandsDb = next
        val fx = synchronized(lock) { activeJavaFxPlayer } ?: return
        runCatching { Platform.runLater { applyJavaFxEqualizer(fx) } }
    }

    private fun applyJavaFxEqualizer(player: MediaPlayer) {
        runCatching {
            val eq = player.audioEqualizer
            eq.isEnabled = eqEnabled
            val bands = eq.bands
            val gains = eqBandsDb
            val count = minOf(bands.size, gains.size)
            for (i in 0 until count) {
                bands[i].gain = gains[i].toDouble().coerceIn(-12.0, 12.0)
            }
        }
    }

    override fun play(
        file: File,
        knownDurationMs: Long,
        volume: Float,
        speed: Float,
        onProgress: (positionMs: Long, durationMs: Long) -> Unit,
        onCompleted: () -> Unit,
        onError: (String) -> Unit
    ) {
        stopInternal()
        val gen = playGeneration.incrementAndGet()
        currentVolume = volume.coerceIn(0f, 1f)
        currentSpeed = speed.coerceIn(0.5f, 2.0f)

        if (!file.isFile) {
            onError("File not found: ${file.name}")
            return
        }

        val ext = file.extension.lowercase()
        val preferJavaFx = ext in JAVAFX_EXTENSIONS && ensureJavaFxReady()
        if (preferJavaFx) {
            activeUsesJavaFx = true
            playWithJavaFx(file, knownDurationMs, gen, onProgress, onCompleted, onError)
        } else {
            activeUsesJavaFx = false
            playWithJavaSound(file, knownDurationMs, gen, onProgress, onCompleted, onError)
        }
    }

    private fun playWithJavaFx(
        file: File,
        knownDurationMs: Long,
        gen: Int,
        onProgress: (Long, Long) -> Unit,
        onCompleted: () -> Unit,
        onError: (String) -> Unit
    ) {
        javaFxReady.set(false)
        pendingJavaFxSeekMs.set(-1L)
        pendingJavaFxPaused.set(false)
        runCatching {
            val media = Media(file.toURI().toASCIIString())
            val player = MediaPlayer(media).apply {
                volume = currentVolume.toDouble()
                rate = currentSpeed.toDouble()
                setOnReady {
                    if (playGeneration.get() != gen) return@setOnReady
                    javaFxReady.set(true)
                    volume = currentVolume.toDouble()
                    rate = currentSpeed.toDouble()
                    applyJavaFxEqualizer(this)
                    val pendingSeek = pendingJavaFxSeekMs.getAndSet(-1L)
                    if (pendingSeek >= 0L) {
                        seek(Duration.millis(pendingSeek.toDouble()))
                    }
                    if (pendingJavaFxPaused.get()) {
                        pause()
                    } else {
                        play()
                    }
                    val dur = totalDuration.toMillis().takeIf { !it.isNaN() && it > 0 }?.toLong() ?: knownDurationMs
                    val shownPos = if (pendingSeek >= 0L) pendingSeek else currentTime.toMillis().toLong().coerceAtLeast(0L)
                    onProgress(shownPos, dur)
                }
                setOnEndOfMedia {
                    if (playGeneration.get() == gen) onCompleted()
                }
                setOnError {
                    if (playGeneration.get() != gen) return@setOnError
                    val msg = error?.message ?: "MediaPlayer error"
                    // Fallback to JavaSound if JavaFX failed to decode MP3/WAV
                    if (file.extension.lowercase() in JAVASOUND_FALLBACK_EXTENSIONS) {
                        synchronized(lock) {
                            progressTask?.cancel(false)
                            progressTask = null
                            activeJavaFxPlayer = null
                        }
                        activeUsesJavaFx = false
                        runCatching { dispose() }
                        playWithJavaSound(file, knownDurationMs, gen, onProgress, onCompleted, onError)
                    } else {
                        onError(msg)
                    }
                }
            }
            synchronized(lock) {
                if (playGeneration.get() != gen) {
                    runCatching { Platform.runLater { player.dispose() } }
                    return
                }
                activeJavaFxPlayer = player
            }
            Platform.runLater {
                if (playGeneration.get() == gen && !pendingJavaFxPaused.get()) {
                    player.play()
                }
            }
            progressTask = scheduler.scheduleAtFixedRate({
                if (playGeneration.get() != gen) return@scheduleAtFixedRate
                val p = synchronized(lock) { activeJavaFxPlayer } ?: return@scheduleAtFixedRate
                Platform.runLater {
                    if (playGeneration.get() != gen) return@runLater
                    if (!javaFxReady.get()) return@runLater
                    val pos = p.currentTime.toMillis().takeIf { !it.isNaN() }?.toLong()?.coerceAtLeast(0L) ?: 0L
                    val dur = p.totalDuration.toMillis().takeIf { !it.isNaN() && it > 0 }?.toLong() ?: knownDurationMs
                    onProgress(pos, dur)
                }
            }, 120L, 160L, TimeUnit.MILLISECONDS)
        }.onFailure {
            synchronized(lock) {
                progressTask?.cancel(false)
                progressTask = null
            }
            if (file.extension.lowercase() in JAVASOUND_FALLBACK_EXTENSIONS) {
                activeUsesJavaFx = false
                playWithJavaSound(file, knownDurationMs, gen, onProgress, onCompleted, onError)
            } else {
                onError(it.message ?: "Unable to play ${file.name}")
            }
        }
    }

    private fun playWithJavaSound(
        file: File,
        knownDurationMs: Long,
        gen: Int,
        onProgress: (Long, Long) -> Unit,
        onCompleted: () -> Unit,
        onError: (String) -> Unit
    ) {
        val runner = PcmStreamRunner(
            file = file,
            knownDurationMs = knownDurationMs,
            initialVolume = currentVolume,
            isActive = { playGeneration.get() == gen },
            onProgress = onProgress,
            onCompleted = { if (playGeneration.get() == gen) onCompleted() },
            onError = { msg -> if (playGeneration.get() == gen) onError(msg) }
        )
        synchronized(lock) {
            if (playGeneration.get() != gen) return
            activePcmRunner = runner
        }
        runner.start()
    }

    override fun pause() {
        pendingJavaFxPaused.set(true)
        val fx = synchronized(lock) { activeJavaFxPlayer }
        if (fx != null) {
            runCatching { Platform.runLater { fx.pause() } }
        }
        synchronized(lock) { activePcmRunner }?.pause()
    }

    override fun resume() {
        pendingJavaFxPaused.set(false)
        val fx = synchronized(lock) { activeJavaFxPlayer }
        if (fx != null) {
            runCatching { Platform.runLater { fx.play() } }
        }
        synchronized(lock) { activePcmRunner }?.resume()
    }

    override fun seekTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        val fx = synchronized(lock) { activeJavaFxPlayer }
        if (fx != null) {
            if (!javaFxReady.get()) {
                pendingJavaFxSeekMs.set(target)
            } else {
                runCatching { Platform.runLater { fx.seek(Duration.millis(target.toDouble())) } }
            }
        }
        synchronized(lock) { activePcmRunner }?.seekTo(target)
    }

    override fun setVolume(volume: Float) {
        val v = volume.coerceIn(0f, 1f)
        currentVolume = v
        val fx = synchronized(lock) { activeJavaFxPlayer }
        if (fx != null) {
            runCatching { Platform.runLater { fx.volume = v.toDouble() } }
        }
        synchronized(lock) { activePcmRunner }?.setVolume(v)
    }

    override fun setSpeed(speed: Float) {
        val s = speed.coerceIn(0.5f, 2.0f)
        currentSpeed = s
        val fx = synchronized(lock) { activeJavaFxPlayer }
        if (fx != null) {
            runCatching { Platform.runLater { fx.rate = s.toDouble() } }
        }
    }

    override fun stop() {
        playGeneration.incrementAndGet()
        stopInternal()
    }

    override fun release() {
        stop()
        scheduler.shutdownNow()
    }

    private fun stopInternal() {
        activeUsesJavaFx = false
        synchronized(lock) {
            progressTask?.cancel(false)
            progressTask = null
            activeJavaFxPlayer?.let { p ->
                runCatching {
                    Platform.runLater {
                        runCatching { p.stop() }
                        runCatching { p.dispose() }
                    }
                }
            }
            activeJavaFxPlayer = null
            activePcmRunner?.stop()
            activePcmRunner = null
        }
    }

    private class PcmStreamRunner(
        private val file: File,
        private val knownDurationMs: Long,
        initialVolume: Float,
        private val isActive: () -> Boolean,
        private val onProgress: (Long, Long) -> Unit,
        private val onCompleted: () -> Unit,
        private val onError: (String) -> Unit
    ) {
        private val stopped = AtomicBoolean(false)
        private val paused = AtomicBoolean(false)
        private val pauseLock = Object()
        private val pendingSeekMs = AtomicLong(-1L)

        @Volatile
        private var volume: Float = initialVolume.coerceIn(0f, 1f)

        @Volatile
        private var currentLine: SourceDataLine? = null

        private var workerThread: Thread? = null

        fun start() {
            workerThread = Thread({
                runLoop()
            }, "LogaRhythm-PcmPlayer").apply {
                isDaemon = true
                start()
            }
        }

        fun pause() {
            paused.set(true)
            runCatching { currentLine?.stop() }
        }

        fun resume() {
            paused.set(false)
            runCatching { currentLine?.start() }
            synchronized(pauseLock) { pauseLock.notifyAll() }
        }

        fun seekTo(positionMs: Long) {
            pendingSeekMs.set(positionMs.coerceAtLeast(0L))
            synchronized(pauseLock) { pauseLock.notifyAll() }
        }

        fun setVolume(v: Float) {
            volume = v.coerceIn(0f, 1f)
        }

        fun stop() {
            stopped.set(true)
            paused.set(false)
            synchronized(pauseLock) { pauseLock.notifyAll() }
            runCatching {
                currentLine?.stop()
                currentLine?.flush()
                currentLine?.close()
            }
            workerThread?.interrupt()
        }

        private fun waitWhilePaused() {
            synchronized(pauseLock) {
                while (paused.get() && !stopped.get() && isActive()) {
                    if (pendingSeekMs.get() >= 0L) break
                    pauseLock.wait(100L)
                }
            }
        }

        private fun runLoop() {
            var startOffsetMs = 0L
            while (!stopped.get() && isActive()) {
                val seekReq = pendingSeekMs.getAndSet(-1L)
                if (seekReq >= 0L) startOffsetMs = seekReq

                val outcome = runCatching {
                    if (file.extension.equals("flac", ignoreCase = true)) {
                        streamFlac(startOffsetMs)
                    } else {
                        streamViaAudioSystem(startOffsetMs)
                    }
                }
                val err = outcome.exceptionOrNull()
                if (err != null && !stopped.get() && isActive()) {
                    onError(err.message ?: "Playback error")
                    return
                }
                if (stopped.get() || !isActive()) return
                if (pendingSeekMs.get() >= 0L) continue
                onCompleted()
                return
            }
        }

        private fun streamViaAudioSystem(skipMs: Long) {
            AudioSystem.getAudioInputStream(file).use { rawStream ->
                val baseFormat = rawStream.format
                val targetRate = if (baseFormat.sampleRate > 0f) baseFormat.sampleRate else 44100f
                val targetChannels = if (baseFormat.channels > 0) baseFormat.channels else 2
                val decodedFormat = AudioFormat(
                    AudioFormat.Encoding.PCM_SIGNED,
                    targetRate,
                    16,
                    targetChannels,
                    targetChannels * 2,
                    targetRate,
                    false
                )
                AudioSystem.getAudioInputStream(decodedFormat, rawStream).use { pcmStream ->
                    val lineInfo = DataLine.Info(SourceDataLine::class.java, decodedFormat)
                    val line = (AudioSystem.getLine(lineInfo) as SourceDataLine).apply {
                        open(decodedFormat, 16384)
                        if (!paused.get()) start()
                    }
                    currentLine = line
                    val bytesPerSecond = (targetRate * targetChannels * 2).toLong().coerceAtLeast(1L)
                    var skippedBytes = 0L
                    if (skipMs > 0L) {
                        val toSkip = (skipMs * bytesPerSecond) / 1000L
                        val skipBuf = ByteArray(32_768)
                        while (skippedBytes < toSkip && !stopped.get() && isActive() && pendingSeekMs.get() < 0L) {
                            val remaining = toSkip - skippedBytes
                            val skipped = runCatching { pcmStream.skip(remaining) }.getOrDefault(0L)
                            if (skipped > 0L) {
                                skippedBytes += skipped
                                continue
                            }
                            val need = minOf(skipBuf.size.toLong(), remaining).toInt()
                            val n = pcmStream.read(skipBuf, 0, need)
                            if (n <= 0) break
                            skippedBytes += n
                        }
                    }

                    var bytesPlayed = 0L
                    var lastReportMs = 0L
                    val buf = ByteArray(4096)
                    try {
                        while (!stopped.get() && isActive()) {
                            if (pendingSeekMs.get() >= 0L) break
                            waitWhilePaused()
                            if (stopped.get() || !isActive() || pendingSeekMs.get() >= 0L) break
                            val read = pcmStream.read(buf, 0, buf.size)
                            if (read < 0) break
                            if (read > 0) {
                                applyPcm16Volume(buf, read, volume)
                                line.write(buf, 0, read)
                                bytesPlayed += read
                                val posMs = skipMs + (bytesPlayed * 1000L) / bytesPerSecond
                                val now = System.currentTimeMillis()
                                if (now - lastReportMs >= 200L) {
                                    lastReportMs = now
                                    onProgress(posMs, knownDurationMs)
                                }
                            }
                        }
                        if (!stopped.get() && isActive() && pendingSeekMs.get() < 0L) {
                            line.drain()
                        }
                    } finally {
                        currentLine = null
                        runCatching {
                            line.stop()
                            line.flush()
                            line.close()
                        }
                    }
                }
            }
        }

        private fun streamFlac(skipMs: Long) {
            runCatching {
                var line: SourceDataLine? = null
                file.inputStream().use { input ->
                    val decoder = FLACDecoder(input)
                    var sourceBytesPerSecond = 44100L * 4L
                    var totalDurationMs = knownDurationMs
                    var decodedBytes = 0L
                    var skipTargetBytes = 0L
                    var lastReportMs = 0L
                    var sourceBitsPerSample = 16
                    var outputBitsPerSample = 16
                    var sourceFrameBytes = 4

                    val processor = object : PCMProcessor {
                        override fun processStreamInfo(streamInfo: StreamInfo) {
                            val sr = streamInfo.sampleRate.toFloat().coerceAtLeast(8000f)
                            val ch = streamInfo.channels.coerceIn(1, 8)
                            val bps = streamInfo.bitsPerSample.coerceIn(8, 24)
                            val targetBps = if (bps == 8) 8 else 16
                            sourceBitsPerSample = bps
                            outputBitsPerSample = targetBps
                            val sourceBytesPerSample = (bps / 8).coerceAtLeast(1)
                            sourceFrameBytes = sourceBytesPerSample * ch
                            sourceBytesPerSecond = (sr * sourceFrameBytes).toLong().coerceAtLeast(1L)
                            val format = AudioFormat(
                                AudioFormat.Encoding.PCM_SIGNED,
                                sr,
                                targetBps,
                                ch,
                                (targetBps / 8) * ch,
                                sr,
                                false
                            )
                            if (streamInfo.totalSamples > 0L && streamInfo.sampleRate > 0) {
                                totalDurationMs = (streamInfo.totalSamples * 1000L) / streamInfo.sampleRate
                            }
                            skipTargetBytes = if (skipMs > 0L) (skipMs * sourceBytesPerSecond) / 1000L else 0L
                            val info = DataLine.Info(SourceDataLine::class.java, format)
                            line = (AudioSystem.getLine(info) as SourceDataLine).apply {
                                open(format, 16384)
                                if (!paused.get()) start()
                            }
                            currentLine = line
                        }

                        override fun processPCM(pcm: ByteData) {
                            if (stopped.get() || !isActive() || pendingSeekMs.get() >= 0L) {
                                throw SeekOrStopSignal()
                            }
                            waitWhilePaused()
                            if (stopped.get() || !isActive() || pendingSeekMs.get() >= 0L) {
                                throw SeekOrStopSignal()
                            }
                            val data = pcm.data
                            val len = pcm.len
                            if (len <= 0) return

                            if (decodedBytes + len <= skipTargetBytes) {
                                decodedBytes += len
                                return
                            }
                            val offset = if (decodedBytes < skipTargetBytes) {
                                val diff = (skipTargetBytes - decodedBytes).toInt()
                                val fb = sourceFrameBytes.coerceAtLeast(1)
                                (diff / fb) * fb
                            } else {
                                0
                            }
                            decodedBytes += len
                            val activeLen = (len - offset).coerceAtLeast(0)
                            if (activeLen <= 0) return

                            val outBytes = if (sourceBitsPerSample == 24) {
                                val samples = activeLen / 3
                                ByteArray(samples * 2).also { out ->
                                    var src = offset
                                    var dst = 0
                                    repeat(samples) {
                                        // Convert 24-bit LE to 16-bit LE by keeping the upper 2 bytes.
                                        out[dst] = data[src + 1]
                                        out[dst + 1] = data[src + 2]
                                        src += 3
                                        dst += 2
                                    }
                                }
                            } else {
                                data.copyOfRange(offset, offset + activeLen)
                            }
                            applyPcmVolume(outBytes, outBytes.size, outputBitsPerSample, volume)
                            line?.write(outBytes, 0, outBytes.size)
                            val posMs = (decodedBytes * 1000L) / sourceBytesPerSecond
                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 200L) {
                                lastReportMs = now
                                onProgress(posMs, totalDurationMs)
                            }
                        }
                    }

                    decoder.addPCMProcessor(processor)
                    try {
                        decoder.decode()
                        if (!stopped.get() && isActive() && pendingSeekMs.get() < 0L) {
                            line?.drain()
                        }
                    } catch (_: SeekOrStopSignal) {
                        // Normal interruption for seek or stop
                    } finally {
                        currentLine = null
                        runCatching {
                            line?.stop()
                            line?.flush()
                            line?.close()
                        }
                    }
                }
            }.getOrThrow()
        }

        private class SeekOrStopSignal : RuntimeException()

        private fun applyPcm16Volume(buf: ByteArray, len: Int, vol: Float) =
            applyPcmVolume(buf, len, 16, vol)

        private fun applyPcmVolume(buf: ByteArray, len: Int, bitsPerSample: Int, vol: Float) {
            if (vol >= 0.999f) return
            val factor = vol * vol // perceptual curve
            if (bitsPerSample == 8) {
                for (i in 0 until len) {
                    val sample = buf[i].toInt()
                    buf[i] = (sample * factor).roundToInt().coerceIn(-128, 127).toByte()
                }
                return
            }
            var i = 0
            while (i + 1 < len) {
                val lo = buf[i].toInt() and 0xFF
                val hi = buf[i + 1].toInt()
                val sample = (hi shl 8) or lo
                val scaled = (sample * factor).roundToInt().coerceIn(-32768, 32767)
                buf[i] = (scaled and 0xFF).toByte()
                buf[i + 1] = ((scaled shr 8) and 0xFF).toByte()
                i += 2
            }
        }
    }

    companion object {
        private val JAVAFX_EXTENSIONS = setOf("m4a", "aac", "mp3", "wav")
        private val JAVASOUND_FALLBACK_EXTENSIONS = setOf("mp3", "wav")

        private val fxInitAttempted = AtomicBoolean(false)

        @Volatile
        private var fxAvailable = false

        fun ensureJavaFxReady(): Boolean {
            if (fxInitAttempted.get()) return fxAvailable
            if (!fxInitAttempted.compareAndSet(false, true)) return fxAvailable
            fxAvailable = runCatching {
                try {
                    Platform.startup {
                        Platform.setImplicitExit(false)
                    }
                } catch (_: IllegalStateException) {
                    // Toolkit already initialized
                }
                runCatching { Platform.setImplicitExit(false) }
                true
            }.getOrDefault(false)
            return fxAvailable
        }
    }
}
