package com.yasinjahantigh.logarhythm.core.utils

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import com.yasinjahantigh.logarhythm.domain.model.LyricLine
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.ui.theme.resolveAppTypefacePair
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.coroutines.coroutineContext
import kotlin.math.min

enum class LyricVideoAspect(val width: Int, val height: Int) {
    STORY_9_16(720, 1280),
    SQUARE_1_1(720, 720)
}

enum class LyricVideoTheme {
    DARK,
    GRADIENT,
    LIGHT
}

data class LyricVideoExportRequest(
    val track: Track,
    val startMs: Long,
    val endMs: Long,
    val syncedLines: List<LyricLine>,
    val fallbackPlainLines: List<String>,
    val aspect: LyricVideoAspect = LyricVideoAspect.STORY_9_16,
    val theme: LyricVideoTheme = LyricVideoTheme.GRADIENT,
    val accentColor: Int = Color.rgb(103, 80, 164),
    val fontKey: String = "vazirmatn",
    val customFontPath: String? = null
)

data class LyricVideoExportResult(
    val cacheFile: File,
    val shareUri: Uri,
    val galleryUri: Uri? = null
)

/**
 * Pure-Android native MP4 lyric story video clip exporter.
 *
 * Supports unrestricted user-selected `[startMs, endMs]` ranges across any track:
 * 1. Decodes & trims the exact audio slice via MediaExtractor + MediaCodec and encodes clean AAC
 *    with smooth fade-in / fade-out into a temporary track file.
 * 2. Renders animated 24 fps H.264 frames onto a MediaCodec input Surface via Canvas
 *    (artwork, dynamic gradient glow, title/artist, real-time synced highlighted lyrics, progress bar).
 * 3. Muxes video + audio into a playable `.mp4`, optionally saving to `Movies/LogaRhythm` via
 *    zero-permission MediaStore (API 29+) and returning a FileProvider URI for instant sharing.
 */
object LyricVideoExporter {

    private const val FPS = 24
    private const val VIDEO_BITRATE = 3_500_000
    private const val AUDIO_BITRATE = 128_000
    private const val TIMEOUT_US = 10_000L
    private const val MAX_CACHED_VIDEOS = 4

    suspend fun exportClip(
        context: Context,
        request: LyricVideoExportRequest,
        saveToGallery: Boolean,
        onProgress: (Float) -> Unit
    ): LyricVideoExportResult = withContext(Dispatchers.Default) {
        val totalDuration = request.track.durationMs.coerceAtLeast(request.endMs)
        val startMs = request.startMs.coerceIn(0L, (totalDuration - 1_500L).coerceAtLeast(0L))
        val endMs = request.endMs.coerceIn(startMs + 1_500L, totalDuration.coerceAtLeast(startMs + 1_500L))
        val mainClipDurationMs = (endMs - startMs).coerceAtLeast(1_500L)
        val totalVideoDurationMs = mainClipDurationMs + LyricVideoMotion.OUTRO_DURATION_MS
        val audioContentEndMs = (endMs + LyricVideoMotion.AUDIO_TAIL_EXTEND_MS).coerceAtMost(totalDuration.coerceAtLeast(endMs))

        val outDir = File(context.cacheDir, "share_videos").apply { mkdirs() }
        outDir.listFiles()
            ?.sortedByDescending { it.lastModified() }
            ?.drop(MAX_CACHED_VIDEOS - 1)
            ?.forEach { it.delete() }

        val timestamp = System.currentTimeMillis()
        val tempAudioFile = File(outDir, "tmp_audio_$timestamp.m4a")
        val finalMp4 = File(outDir, "lyric_clip_$timestamp.mp4")

        val artwork = loadArtworkBitmap(context, request.track.artworkUri)
        val palette = buildVideoPalette(request.theme, request.accentColor)

        try {
            onProgress(0.03f)
            val hasAudio = runCatching {
                extractAndEncodeAudioSlice(
                    context = context,
                    audioUri = Uri.parse(request.track.uri),
                    startMs = startMs,
                    audioEndMs = audioContentEndMs,
                    totalOutputDurationMs = totalVideoDurationMs,
                    outputM4a = tempAudioFile,
                    onAudioProgress = { p -> onProgress(0.03f + p * 0.27f) }
                )
            }.getOrDefault(false)

            coroutineContext.ensureActive()

            encodeVideoAndMux(
                context = context,
                request = request,
                startMs = startMs,
                mainClipDurationMs = mainClipDurationMs,
                totalVideoDurationMs = totalVideoDurationMs,
                artwork = artwork,
                palette = palette,
                audioM4aFile = tempAudioFile.takeIf { hasAudio && it.exists() && it.length() > 0L },
                outputMp4 = finalMp4,
                onVideoProgress = { p -> onProgress(0.30f + p * 0.65f) }
            )

            coroutineContext.ensureActive()

            val galleryUri = if (saveToGallery) {
                saveVideoToMediaStore(context, finalMp4, request.track)
            } else null

            onProgress(1f)
            val shareUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", finalMp4)
            LyricVideoExportResult(
                cacheFile = finalMp4,
                shareUri = shareUri,
                galleryUri = galleryUri
            )
        } finally {
            artwork?.recycle()
            runCatching { tempAudioFile.delete() }
        }
    }

    fun launchShareVideoIntent(context: Context, uri: Uri, chooserTitle: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    // ── Step 1: Decode audio slice -> PCM with gentle fade -> AAC .m4a ──────────────────

    private suspend fun extractAndEncodeAudioSlice(
        context: Context,
        audioUri: Uri,
        startMs: Long,
        audioEndMs: Long,
        totalOutputDurationMs: Long,
        outputM4a: File,
        onAudioProgress: (Float) -> Unit
    ): Boolean {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            extractor.setDataSource(context, audioUri, null)
            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || inputFormat == null) return false

            val inputMime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return false
            val sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channelCount = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)

            extractor.selectTrack(audioTrackIndex)
            val startUs = startMs * 1_000L
            val endUs = audioEndMs * 1_000L
            val contentClipUs = (endUs - startUs).coerceAtLeast(1_000_000L)
            val totalVideoUs = (totalOutputDurationMs * 1_000L).coerceAtLeast(contentClipUs)
            extractor.seekTo((startUs - 500_000L).coerceAtLeast(0L), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            decoder = MediaCodec.createDecoderByType(inputMime).apply {
                configure(inputFormat, null, null, 0)
                start()
            }

            val aacFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channelCount).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITRATE)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(aacFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }

            muxer = MediaMuxer(outputM4a.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var muxerTrackIdx = -1

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            var extractorDone = false
            var decoderDone = false
            var silenceAppended = false
            var encoderInputDone = false
            var encoderDone = false
            var totalSamplesEncoded = 0L
            var encoderSamplesSent = 0L
            val audioContentSamples = ((contentClipUs / 1_000_000.0) * sampleRate).toLong().coerceAtLeast(1L)
            val targetVideoSamples = ((totalVideoUs / 1_000_000.0) * sampleRate).toLong().coerceAtLeast(audioContentSamples)
            val fadeInSamples = (sampleRate * (LyricVideoMotion.AUDIO_FADE_IN_MS / 1000.0)).toLong()
                .coerceAtMost(audioContentSamples / 4L)
            val fadeOutSamples = (sampleRate * (LyricVideoMotion.AUDIO_FADE_OUT_MS / 1000.0)).toLong()
                .coerceAtMost((audioContentSamples * 2L) / 3L)
            val bytesPerFrame = channelCount * 2

            val pcmPending = ArrayDeque<ByteArray>()
            var pcmHeadOffset = 0

            while (!encoderDone) {
                coroutineContext.ensureActive()

                if (!extractorDone) {
                    val inIdx = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        val sampleTimeUs = extractor.sampleTime
                        if (sampleSize < 0 || sampleTimeUs > endUs + 300_000L) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            extractorDone = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, sampleSize, sampleTimeUs, 0)
                            extractor.advance()
                        }
                    }
                }

                if (!decoderDone) {
                    val outIdx = decoder.dequeueOutputBuffer(decInfo, TIMEOUT_US)
                    if (outIdx >= 0) {
                        val outBuf = decoder.getOutputBuffer(outIdx)
                        if (outBuf != null && decInfo.size > 0 && decInfo.presentationTimeUs >= startUs) {
                            val chunkEndUs = decInfo.presentationTimeUs
                            if (chunkEndUs <= endUs + 50_000L) {
                                val raw = ByteArray(decInfo.size)
                                outBuf.position(decInfo.offset)
                                outBuf.limit(decInfo.offset + decInfo.size)
                                outBuf.get(raw)
                                val trimmed = applyFadeAndCapSamples(
                                    pcmBytes = raw,
                                    bytesPerFrame = bytesPerFrame,
                                    samplesEncodedSoFar = totalSamplesEncoded,
                                    audioContentSamples = audioContentSamples,
                                    fadeInSamples = fadeInSamples,
                                    fadeOutSamples = fadeOutSamples
                                )
                                if (trimmed.isNotEmpty()) {
                                    pcmPending.addLast(trimmed)
                                    totalSamplesEncoded += trimmed.size / bytesPerFrame
                                    onAudioProgress((totalSamplesEncoded.toFloat() / targetVideoSamples.toFloat()).coerceIn(0f, 1f))
                                }
                            }
                        }
                        decoder.releaseOutputBuffer(outIdx, false)
                        if ((decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 || totalSamplesEncoded >= audioContentSamples) {
                            decoderDone = true
                        }
                    }
                }

                if (decoderDone && !silenceAppended) {
                    var remainingSilence = (targetVideoSamples - totalSamplesEncoded).coerceAtLeast(0L)
                    while (remainingSilence > 0L) {
                        val chunkFrames = min(remainingSilence, 2048L).toInt()
                        pcmPending.addLast(ByteArray(chunkFrames * bytesPerFrame))
                        totalSamplesEncoded += chunkFrames
                        remainingSilence -= chunkFrames
                    }
                    silenceAppended = true
                    onAudioProgress(1f)
                }

                if (!encoderInputDone && (pcmPending.isNotEmpty() || (decoderDone && silenceAppended))) {
                    val encInIdx = encoder.dequeueInputBuffer(TIMEOUT_US)
                    if (encInIdx >= 0) {
                        val encBuf = encoder.getInputBuffer(encInIdx)!!
                        encBuf.clear()
                        var copied = 0
                        while (pcmPending.isNotEmpty() && copied < encBuf.capacity()) {
                            val head = pcmPending.first()
                            val avail = head.size - pcmHeadOffset
                            val toCopy = min(avail, encBuf.capacity() - copied)
                            encBuf.put(head, pcmHeadOffset, toCopy)
                            copied += toCopy
                            pcmHeadOffset += toCopy
                            if (pcmHeadOffset >= head.size) {
                                pcmPending.removeFirst()
                                pcmHeadOffset = 0
                            }
                        }
                        if (copied > 0) {
                            val framesSentNow = (copied / bytesPerFrame).toLong()
                            val ptsUs = (encoderSamplesSent * 1_000_000L) / sampleRate
                            encoderSamplesSent += framesSentNow
                            encoder.queueInputBuffer(encInIdx, 0, copied, ptsUs, 0)
                        } else {
                            val eosPtsUs = (encoderSamplesSent * 1_000_000L) / sampleRate
                            encoder.queueInputBuffer(encInIdx, 0, 0, eosPtsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            encoderInputDone = true
                        }
                    }
                }

                val encOutIdx = encoder.dequeueOutputBuffer(encInfo, TIMEOUT_US)
                when {
                    encOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            muxerTrackIdx = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    encOutIdx >= 0 -> {
                        val encodedBuf = encoder.getOutputBuffer(encOutIdx)
                        if (encodedBuf != null && encInfo.size > 0 && muxerStarted && (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            encodedBuf.position(encInfo.offset)
                            encodedBuf.limit(encInfo.offset + encInfo.size)
                            muxer.writeSampleData(muxerTrackIdx, encodedBuf, encInfo)
                        }
                        encoder.releaseOutputBuffer(encOutIdx, false)
                        if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            encoderDone = true
                        }
                    }
                }
            }
            return muxerStarted
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            if (muxerStarted) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun applyFadeAndCapSamples(
        pcmBytes: ByteArray,
        bytesPerFrame: Int,
        samplesEncodedSoFar: Long,
        audioContentSamples: Long,
        fadeInSamples: Long,
        fadeOutSamples: Long
    ): ByteArray {
        val remainingFrames = (audioContentSamples - samplesEncodedSoFar).coerceAtLeast(0L)
        if (remainingFrames <= 0L) return ByteArray(0)
        val inputFrames = pcmBytes.size / bytesPerFrame
        val framesToKeep = min(inputFrames.toLong(), remainingFrames).toInt()
        val outLen = framesToKeep * bytesPerFrame
        val out = if (outLen == pcmBytes.size) pcmBytes else pcmBytes.copyOf(outLen)
        if (fadeInSamples <= 0L && fadeOutSamples <= 0L) return out

        val shortBuf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val channels = bytesPerFrame / 2
        for (f in 0 until framesToKeep) {
            val globalSample = samplesEncodedSoFar + f
            val gain = LyricVideoMotion.smoothFadeGain(
                sampleIndex = globalSample,
                audioFadeInSamples = fadeInSamples,
                audioFadeOutSamples = fadeOutSamples,
                audioContentSamples = audioContentSamples
            )
            if (gain < 0.999f) {
                for (c in 0 until channels) {
                    val idx = f * channels + c
                    val sample = (shortBuf.get(idx) * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    shortBuf.put(idx, sample.toShort())
                }
            }
        }
        return out
    }

    // ── Step 2: Render 24fps H.264 Canvas via EGL14 + GLES20 + Mux audio into MP4 ─────

    fun renderPreviewFrame(
        context: Context,
        request: LyricVideoExportRequest,
        songPosMs: Long,
        outroPreviewProgress: Float = 0f
    ): Bitmap {
        val previewW = (request.aspect.width / 2).coerceAtLeast(360)
        val previewH = (request.aspect.height / 2).coerceAtLeast(360)
        val bmp = Bitmap.createBitmap(previewW, previewH, Bitmap.Config.ARGB_8888)
        val artwork = loadArtworkBitmap(context, request.track.artworkUri, maxDim = 256)
        val palette = buildVideoPalette(request.theme, request.accentColor)
        val (regularTf, boldTf) = resolveAppTypefacePair(request.fontKey, context, request.customFontPath)
        val fullBmp = Bitmap.createBitmap(request.aspect.width, request.aspect.height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(fullBmp)
            val span = (request.endMs - request.startMs).coerceAtLeast(1_500L)
            val prog = ((songPosMs - request.startMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
            drawVideoFrame(
                canvas = canvas,
                w = request.aspect.width,
                h = request.aspect.height,
                request = request,
                artwork = artwork,
                palette = palette,
                songPosMs = songPosMs,
                clipProgress = prog,
                outroProgress = outroPreviewProgress.coerceIn(0f, 1f),
                boldTf = boldTf,
                regularTf = regularTf
            )
            val previewCanvas = Canvas(bmp)
            previewCanvas.drawBitmap(
                fullBmp,
                null,
                RectF(0f, 0f, previewW.toFloat(), previewH.toFloat()),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
            return bmp
        } finally {
            fullBmp.recycle()
            artwork?.recycle()
        }
    }

    private suspend fun encodeVideoAndMux(
        context: Context,
        request: LyricVideoExportRequest,
        startMs: Long,
        mainClipDurationMs: Long,
        totalVideoDurationMs: Long,
        artwork: Bitmap?,
        palette: VideoPalette,
        audioM4aFile: File?,
        outputMp4: File,
        onVideoProgress: (Float) -> Unit
    ) {
        val w = request.aspect.width
        val h = request.aspect.height
        val totalFrames = ((totalVideoDurationMs * FPS) / 1000L).toInt().coerceAtLeast(FPS)

        val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, VIDEO_BITRATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val muxer = MediaMuxer(outputMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var audioExtractor: MediaExtractor? = null
        var videoTrackIdx = -1
        var audioTrackIdx = -1
        var muxerStarted = false
        var inputSurface: android.view.Surface? = null
        var glSurface: GlBitmapSurfaceRenderer? = null
        var frameBitmap: Bitmap? = null

        try {
            encoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            glSurface = GlBitmapSurfaceRenderer(inputSurface, w, h)
            encoder.start()

            // Prepare optional AAC audio extractor so both tracks are added before muxer.start()
            var pendingAudioFormat: MediaFormat? = null
            if (audioM4aFile != null) {
                val ex = MediaExtractor()
                audioExtractor = ex
                ex.setDataSource(audioM4aFile.absolutePath)
                for (i in 0 until ex.trackCount) {
                    val fmt = ex.getTrackFormat(i)
                    if (fmt.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                        ex.selectTrack(i)
                        pendingAudioFormat = fmt
                        break
                    }
                }
                if (pendingAudioFormat == null) {
                    audioExtractor = null
                    ex.release()
                }
            }

            val (regularTf, boldTf) = resolveAppTypefacePair(request.fontKey, context, request.customFontPath)
            val bufferInfo = MediaCodec.BufferInfo()
            val frameBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            frameBitmap = frameBmp
            val frameCanvas = Canvas(frameBmp)

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) encoder.signalEndOfInputStream()
                var eosRetries = 0
                while (true) {
                    val status = encoder.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                    when {
                        status == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream || eosRetries++ > 80) break
                        }
                        status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                videoTrackIdx = muxer.addTrack(encoder.outputFormat)
                                if (pendingAudioFormat != null) {
                                    audioTrackIdx = muxer.addTrack(pendingAudioFormat!!)
                                }
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        status >= 0 -> {
                            val outBuf = encoder.getOutputBuffer(status)
                            if (outBuf != null && bufferInfo.size > 0 && muxerStarted && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(videoTrackIdx, outBuf, bufferInfo)
                            }
                            encoder.releaseOutputBuffer(status, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            for (frameIdx in 0 until totalFrames) {
                coroutineContext.ensureActive()
                val elapsedMs = (frameIdx * 1_000L) / FPS
                val songPosMs = (startMs + elapsedMs).coerceAtMost(startMs + mainClipDurationMs)
                val clipProgress = (elapsedMs.toFloat() / mainClipDurationMs.toFloat()).coerceIn(0f, 1f)
                val outroProgress = LyricVideoMotion.outroProgress(elapsedMs, mainClipDurationMs)
                val encodeFraction = (frameIdx.toFloat() / totalFrames.toFloat()).coerceIn(0f, 1f)

                frameCanvas.drawColor(Color.BLACK)
                drawVideoFrame(
                    canvas = frameCanvas,
                    w = w,
                    h = h,
                    request = request,
                    artwork = artwork,
                    palette = palette,
                    songPosMs = songPosMs,
                    clipProgress = clipProgress,
                    outroProgress = outroProgress,
                    boldTf = boldTf,
                    regularTf = regularTf
                )
                val ptsNs = (frameIdx.toLong() * 1_000_000_000L) / FPS.toLong()
                glSurface.renderBitmap(frameBmp, ptsNs)

                drainEncoder(endOfStream = false)
                if (frameIdx % 4 == 0) {
                    onVideoProgress(encodeFraction * 0.92f)
                }
            }

            drainEncoder(endOfStream = true)

            // Copy encoded AAC samples into muxer
            val ex = audioExtractor
            if (muxerStarted && audioTrackIdx >= 0 && ex != null) {
                val copyBuf = ByteBuffer.allocate(64 * 1024)
                val audioInfo = MediaCodec.BufferInfo()
                while (true) {
                    coroutineContext.ensureActive()
                    val size = ex.readSampleData(copyBuf, 0)
                    if (size < 0) break
                    audioInfo.offset = 0
                    audioInfo.size = size
                    audioInfo.presentationTimeUs = ex.sampleTime.coerceAtLeast(0L)
                    val exFlags = ex.sampleFlags
                    var codecFlags = 0
                    if ((exFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
                    }
                    if ((exFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
                        codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
                    }
                    audioInfo.flags = codecFlags
                    muxer.writeSampleData(audioTrackIdx, copyBuf, audioInfo)
                    ex.advance()
                }
            }
            onVideoProgress(1f)
        } finally {
            runCatching { frameBitmap?.recycle() }
            runCatching { glSurface?.release() }
            runCatching { audioExtractor?.release() }
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            runCatching { inputSurface?.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    /**
     * Minimal EGL14 + GLES20 quad renderer allowing explicit presentation timestamps via
     * EGLExt.eglPresentationTimeANDROID and zero HWUI/BufferQueue contention on MediaCodec surfaces.
     */
    private class GlBitmapSurfaceRenderer(
        surface: android.view.Surface,
        private val width: Int,
        private val height: Int
    ) {
        private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        private var program = 0
        private var textureId = 0
        private var texInitialized = false
        private val vertexBuf: FloatBuffer

        init {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            require(display != EGL14.EGL_NO_DISPLAY) { "EGL display unavailable" }
            val version = IntArray(2)
            require(EGL14.eglInitialize(display, version, 0, version, 1)) { "EGL init failed" }

            val config = chooseEglConfig(display)
            eglContext = EGL14.eglCreateContext(
                display,
                config,
                EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE),
                0
            )
            require(eglContext != EGL14.EGL_NO_CONTEXT) { "EGL context creation failed" }

            eglSurface = EGL14.eglCreateWindowSurface(
                display,
                config,
                surface,
                intArrayOf(EGL14.EGL_NONE),
                0
            )
            require(eglSurface != EGL14.EGL_NO_SURFACE) { "EGL window surface failed" }
            require(EGL14.eglMakeCurrent(display, eglSurface, eglSurface, eglContext)) { "eglMakeCurrent failed" }

            val quad = floatArrayOf(
                -1f, -1f, 0f, 1f,
                 1f, -1f, 1f, 1f,
                -1f,  1f, 0f, 0f,
                 1f,  1f, 1f, 0f
            )
            vertexBuf = ByteBuffer.allocateDirect(quad.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .put(quad).apply { position(0) }

            val vs = compileShader(
                GLES20.GL_VERTEX_SHADER,
                "attribute vec2 aPos; attribute vec2 aTex; varying vec2 vTex; " +
                    "void main(){ gl_Position=vec4(aPos,0.0,1.0); vTex=aTex; }"
            )
            val fs = compileShader(
                GLES20.GL_FRAGMENT_SHADER,
                "precision mediump float; varying vec2 vTex; uniform sampler2D uTex; " +
                    "void main(){ gl_FragColor=texture2D(uTex,vTex); }"
            )
            program = GLES20.glCreateProgram().also { prog ->
                GLES20.glAttachShader(prog, vs)
                GLES20.glAttachShader(prog, fs)
                GLES20.glLinkProgram(prog)
                GLES20.glDeleteShader(vs)
                GLES20.glDeleteShader(fs)
            }
            val tex = IntArray(1)
            GLES20.glGenTextures(1, tex, 0)
            textureId = tex[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        }

        fun renderBitmap(bitmap: Bitmap, presentationTimeNs: Long) {
            EGL14.eglMakeCurrent(display, eglSurface, eglSurface, eglContext)
            GLES20.glViewport(0, 0, width, height)
            GLES20.glUseProgram(program)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            if (!texInitialized) {
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
                texInitialized = true
            } else {
                GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bitmap)
            }
            val posLoc = GLES20.glGetAttribLocation(program, "aPos")
            val texLoc = GLES20.glGetAttribLocation(program, "aTex")
            val samplerLoc = GLES20.glGetUniformLocation(program, "uTex")
            GLES20.glUniform1i(samplerLoc, 0)

            vertexBuf.position(0)
            GLES20.glEnableVertexAttribArray(posLoc)
            GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 16, vertexBuf)
            vertexBuf.position(2)
            GLES20.glEnableVertexAttribArray(texLoc)
            GLES20.glVertexAttribPointer(texLoc, 2, GLES20.GL_FLOAT, false, 16, vertexBuf)

            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            EGLExt.eglPresentationTimeANDROID(display, eglSurface, presentationTimeNs)
            EGL14.eglSwapBuffers(display, eglSurface)
        }

        fun release() {
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            }
            if (textureId != 0) GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
            if (program != 0) GLES20.glDeleteProgram(program)
            if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, eglSurface)
            if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, eglContext)
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglReleaseThread()
                EGL14.eglTerminate(display)
            }
            textureId = 0
            program = 0
            eglSurface = EGL14.EGL_NO_SURFACE
            eglContext = EGL14.EGL_NO_CONTEXT
            display = EGL14.EGL_NO_DISPLAY
        }

        private fun chooseEglConfig(display: EGLDisplay): EGLConfig {
            val attribsRecordable = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                0x3142, 1,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (EGL14.eglChooseConfig(display, attribsRecordable, 0, configs, 0, 1, numConfigs, 0) && configs[0] != null) {
                return configs[0]!!
            }
            val attribsFallback = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_NONE
            )
            require(EGL14.eglChooseConfig(display, attribsFallback, 0, configs, 0, 1, numConfigs, 0) && configs[0] != null) {
                "No suitable EGLConfig found"
            }
            return configs[0]!!
        }

        private fun compileShader(type: Int, src: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, src)
            GLES20.glCompileShader(shader)
            return shader
        }
    }

    // ── Canvas Frame Renderer ───────────────────────────────────────────────────────────

    private data class VideoPalette(
        val bgTop: Int,
        val bgBottom: Int,
        val glowColor: Int,
        val primaryText: Int,
        val secondaryText: Int,
        val dimLyricText: Int,
        val trackBarBg: Int,
        val accent: Int
    )

    private fun buildVideoPalette(theme: LyricVideoTheme, accent: Int): VideoPalette = when (theme) {
        LyricVideoTheme.DARK -> VideoPalette(
            bgTop = blendDark(accent, 0.24f),
            bgBottom = Color.rgb(10, 11, 16),
            glowColor = accent,
            primaryText = Color.WHITE,
            secondaryText = 0xB8FFFFFF.toInt(),
            dimLyricText = 0x55FFFFFF,
            trackBarBg = 0x33FFFFFF,
            accent = accent
        )
        LyricVideoTheme.GRADIENT -> VideoPalette(
            bgTop = blendDark(accent, 0.72f),
            bgBottom = blendDark(accent, 0.20f),
            glowColor = blendLight(accent, 0.25f),
            primaryText = Color.WHITE,
            secondaryText = 0xCCFFFFFF.toInt(),
            dimLyricText = 0x62FFFFFF,
            trackBarBg = 0x38FFFFFF,
            accent = blendLight(accent, 0.35f)
        )
        LyricVideoTheme.LIGHT -> VideoPalette(
            bgTop = blendLight(accent, 0.90f),
            bgBottom = Color.rgb(245, 245, 248),
            glowColor = accent,
            primaryText = Color.rgb(20, 20, 26),
            secondaryText = Color.rgb(92, 92, 104),
            dimLyricText = 0x5514141A,
            trackBarBg = 0x2214141A,
            accent = accent
        )
    }

    private fun drawVideoFrame(
        canvas: Canvas,
        w: Int,
        h: Int,
        request: LyricVideoExportRequest,
        artwork: Bitmap?,
        palette: VideoPalette,
        songPosMs: Long,
        clipProgress: Float,
        outroProgress: Float = 0f,
        boldTf: Typeface,
        regularTf: Typeface
    ) {
        val isStory = h > w
        val pad = w * 0.085f

        // 1. Background gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w * 0.4f, h.toFloat(), palette.bgTop, palette.bgBottom, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // 2. Subtle animated ambient radial glow (centers gracefully during outro)
        val baseGlowX = w * (0.35f + 0.30f * kotlin.math.sin(clipProgress * Math.PI * 2.0).toFloat())
        val baseGlowY = h * (0.28f + 0.10f * kotlin.math.cos(clipProgress * Math.PI * 2.0).toFloat())
        val outroEase = LyricVideoMotion.easeOutCubic((outroProgress / 0.35f).coerceIn(0f, 1f))
        val driftX = LyricVideoMotion.lerp(baseGlowX, w * 0.5f, outroEase)
        val driftY = LyricVideoMotion.lerp(baseGlowY, h * 0.45f, outroEase)
        val glowAlpha = LyricVideoMotion.lerp(64f, 108f, outroEase).toInt().coerceIn(0, 255)
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                driftX, driftY, w * LyricVideoMotion.lerp(0.85f, 1.05f, outroEase),
                Color.argb(glowAlpha, Color.red(palette.glowColor), Color.green(palette.glowColor), Color.blue(palette.glowColor)),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), glowPaint)

        val mainContentAlpha = (1f - LyricVideoMotion.easeOutCubic((outroProgress / 0.25f).coerceIn(0f, 1f))).coerceIn(0f, 1f)
        if (mainContentAlpha > 0.01f) {
            val mainScale = LyricVideoMotion.lerp(1f, 0.94f, 1f - mainContentAlpha)
            canvas.save()
            canvas.scale(mainScale, mainScale, w / 2f, h / 2f)

            // 3. Top Header: Cover art + Title + Artist
            val topY = if (isStory) h * 0.10f else h * 0.08f
            val artSize = if (isStory) 108f else 88f
            val artRect = RectF(pad, topY, pad + artSize, topY + artSize)
            if (artwork != null) {
                drawRoundedBitmap(canvas, artwork, artRect, 22f, (mainContentAlpha * 255f).toInt())
            } else {
                val phPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = scaleAlpha(palette.accent, mainContentAlpha) }
                canvas.drawRoundRect(artRect, 22f, 22f, phPaint)
            }

            val metaLeft = artRect.right + 22f
            val metaWidth = (w - pad - metaLeft).toInt().coerceAtLeast(120)
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = scaleAlpha(palette.primaryText, mainContentAlpha)
                textSize = if (isStory) 34f else 29f
                typeface = boldTf
            }
            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = scaleAlpha(palette.secondaryText, mainContentAlpha)
                textSize = if (isStory) 26f else 22f
                typeface = regularTf
            }
            val titleLayout = buildStaticLayout(request.track.title, titlePaint, metaWidth, maxLines = 1)
            val artistLayout = buildStaticLayout(request.track.artist, artistPaint, metaWidth, maxLines = 1)
            canvas.save()
            canvas.translate(metaLeft, topY + (artSize - titleLayout.height - artistLayout.height - 6f) / 2f)
            titleLayout.draw(canvas)
            canvas.translate(0f, titleLayout.height + 6f)
            artistLayout.draw(canvas)
            canvas.restore()

            // 4. Center Lyrics Stage with smooth vertical glide + size/alpha crossfade
            val contentWidth = (w - pad * 2).toInt().coerceAtLeast(160)
            val stageTop = artRect.bottom + (if (isStory) 72f else 32f)
            val stageBottom = h - (if (isStory) 204f else 130f)
            val stageCenterY = (stageTop + stageBottom) / 2f

            canvas.save()
            canvas.clipRect(pad - 8f, stageTop, w - pad + 8f, stageBottom)

            val synced = request.syncedLines
            if (synced.isNotEmpty()) {
                val transition = LyricVideoMotion.computeLineTransition(synced, songPosMs, request.startMs)
                val activeIdx = transition.activeIdx
                val t = transition.progress
                val activeSize = if (isStory) 50f else 40f
                val dimSize = if (isStory) 33f else 27f
                val stepY = if (isStory) 128f else 98f

                if (activeIdx >= 0) {
                    // Draw previous exiting, outgoing-to-top, incoming-to-center, and previewing-next lines smoothly
                    val slots = listOf(activeIdx - 2, activeIdx - 1, activeIdx, activeIdx + 1)
                    for (idx in slots) {
                        val lineText = synced.getOrNull(idx)?.text?.trim().orEmpty()
                        if (lineText.isBlank()) continue

                        val relSlot = idx - activeIdx
                        val yOffset = when (relSlot) {
                            -2 -> LyricVideoMotion.lerp(-stepY, -stepY * 2f, t)
                            -1 -> LyricVideoMotion.lerp(0f, -stepY, t)
                            0 -> LyricVideoMotion.lerp(stepY, 0f, t)
                            1 -> LyricVideoMotion.lerp(stepY * 2f, stepY, t)
                            else -> 0f
                        }
                        val size = when (relSlot) {
                            -1 -> LyricVideoMotion.lerp(activeSize, dimSize, t)
                            0 -> LyricVideoMotion.lerp(dimSize, activeSize, t)
                            else -> dimSize
                        }
                        val baseAlpha = when (relSlot) {
                            -2 -> LyricVideoMotion.lerp(0.40f, 0f, t)
                            -1 -> LyricVideoMotion.lerp(1.0f, 0.40f, t)
                            0 -> LyricVideoMotion.lerp(0.40f, 1.0f, t)
                            1 -> LyricVideoMotion.lerp(0f, 0.40f, t)
                            else -> 0f
                        } * mainContentAlpha
                        if (baseAlpha <= 0.02f) continue

                        val baseColor = if (relSlot == 0 || (relSlot == -1 && t < 0.5f)) palette.primaryText else palette.dimLyricText
                        val linePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = scaleAlpha(
                                if (relSlot == 0 || relSlot == -1) palette.primaryText else baseColor,
                                baseAlpha
                            )
                            textSize = size
                            typeface = if (relSlot == 0 || (relSlot == -1 && t < 0.45f)) boldTf else regularTf
                        }
                        val maxL = if (relSlot == 0) 4 else 2
                        val layout = buildStaticLayout(lineText, linePaint, contentWidth, maxLines = maxL, alignment = Layout.Alignment.ALIGN_CENTER)
                        val top = stageCenterY + yOffset - layout.height / 2f
                        canvas.save()
                        canvas.translate(pad, top)
                        layout.draw(canvas)
                        canvas.restore()
                    }
                } else {
                    // Before the first timestamp: softly show upcoming first line
                    val firstText = synced.first().text.trim()
                    if (firstText.isNotBlank()) {
                        val introPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = scaleAlpha(palette.dimLyricText, 0.65f * mainContentAlpha)
                            textSize = dimSize
                            typeface = regularTf
                        }
                        val layout = buildStaticLayout(firstText, introPaint, contentWidth, maxLines = 2, alignment = Layout.Alignment.ALIGN_CENTER)
                        canvas.save()
                        canvas.translate(pad, stageCenterY - layout.height / 2f)
                        layout.draw(canvas)
                        canvas.restore()
                    }
                }
            } else {
                val block = request.fallbackPlainLines.joinToString("\n").ifBlank { request.track.title }
                val plainPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = scaleAlpha(palette.primaryText, mainContentAlpha)
                    textSize = if (isStory) 42f else 34f
                    typeface = boldTf
                }
                val layout = buildStaticLayout(block, plainPaint, contentWidth, maxLines = 8, alignment = Layout.Alignment.ALIGN_CENTER)
                canvas.save()
                canvas.translate(pad, stageCenterY - layout.height / 2f)
                layout.draw(canvas)
                canvas.restore()
            }
            canvas.restore()

            // 5. Bottom Progress Bar + Timestamps + Wordmark
            val barY = h - (if (isStory) 136f else 84f)
            val barHeight = 8f
            val barRect = RectF(pad, barY, w - pad, barY + barHeight)
            val bgBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = scaleAlpha(palette.trackBarBg, mainContentAlpha) }
            canvas.drawRoundRect(barRect, 4f, 4f, bgBarPaint)

            val fillWidth = (barRect.width() * clipProgress).coerceIn(8f, barRect.width())
            val fillRect = RectF(barRect.left, barRect.top, barRect.left + fillWidth, barRect.bottom)
            val fillBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = scaleAlpha(palette.accent, mainContentAlpha) }
            canvas.drawRoundRect(fillRect, 4f, 4f, fillBarPaint)

            val timePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = scaleAlpha(palette.secondaryText, mainContentAlpha)
                textSize = 22f
                typeface = regularTf
            }
            canvas.drawText(TimeUtils.formatDuration(songPosMs), pad, barY + 34f, timePaint)
            val endStr = TimeUtils.formatDuration(request.endMs)
            canvas.drawText(endStr, w - pad - timePaint.measureText(endStr), barY + 34f, timePaint)

            val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = scaleAlpha(palette.dimLyricText, mainContentAlpha)
                textSize = 20f
                letterSpacing = 0f
                typeface = boldTf
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("لوگاریتم · LogaRhythm", w / 2f, h - (if (isStory) 48f else 28f), brandPaint)
            canvas.restore()
        }

        // 6. Animated LogaRhythm End Card Outro ("لوگاریتم · LogaRhythm")
        if (outroProgress > 0.05f) {
            drawOutroCard(
                canvas = canvas,
                w = w,
                h = h,
                request = request,
                palette = palette,
                outroProgress = outroProgress,
                boldTf = boldTf,
                regularTf = regularTf
            )
        }
    }

    private fun drawOutroCard(
        canvas: Canvas,
        w: Int,
        h: Int,
        request: LyricVideoExportRequest,
        palette: VideoPalette,
        outroProgress: Float,
        boldTf: Typeface,
        regularTf: Typeface
    ) {
        val enterT = LyricVideoMotion.easeOutCubic(((outroProgress - 0.06f) / 0.34f).coerceIn(0f, 1f))
        val exitT = if (outroProgress > 0.84f) ((outroProgress - 0.84f) / 0.16f).coerceIn(0f, 1f) else 0f
        val masterAlpha = (enterT * (1f - exitT * 0.85f)).coerceIn(0f, 1f)
        if (masterAlpha <= 0.01f) return

        val isStory = h > w
        val cx = w / 2f
        val cy = h * (if (isStory) 0.47f else 0.46f)
        val scale = LyricVideoMotion.lerp(0.86f, 1.0f, enterT)
        val glideY = LyricVideoMotion.lerp(28f, 0f, enterT)

        canvas.save()
        canvas.translate(0f, glideY)
        canvas.scale(scale, scale, cx, cy)

        // Glowing emblem pill with animated 5-bar equalizer waveform
        val badgeSize = if (isStory) 112f else 92f
        val badgeRect = RectF(cx - badgeSize / 2f, cy - badgeSize - 18f, cx + badgeSize / 2f, cy - 18f)
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = scaleAlpha(palette.accent, 0.22f * masterAlpha)
        }
        canvas.drawRoundRect(badgeRect, badgeSize * 0.28f, badgeSize * 0.28f, badgePaint)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = scaleAlpha(palette.accent, 0.65f * masterAlpha)
        }
        canvas.drawRoundRect(badgeRect, badgeSize * 0.28f, badgeSize * 0.28f, borderPaint)

        val barCount = 5
        val barWidth = if (isStory) 7f else 6f
        val barGap = if (isStory) 7f else 5.5f
        val totalBarsW = barCount * barWidth + (barCount - 1) * barGap
        val barsLeft = cx - totalBarsW / 2f
        val maxBarH = badgeSize * 0.50f
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = scaleAlpha(palette.primaryText, masterAlpha)
        }
        val phase = outroProgress * Math.PI * 3.0
        for (i in 0 until barCount) {
            val wave = kotlin.math.sin(phase * (1.0 + i * 0.28) + i * 1.1).toFloat()
            val factor = ((wave + 1f) / 2f).coerceIn(0.28f, 0.96f)
            val bh = maxBarH * factor
            val left = barsLeft + i * (barWidth + barGap)
            val top = badgeRect.centerY() - bh / 2f
            canvas.drawRoundRect(RectF(left, top, left + barWidth, top + bh), barWidth / 2f, barWidth / 2f, barPaint)
        }

        // Bilingual brand title: "لوگاریتم · LogaRhythm"
        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = scaleAlpha(palette.primaryText, masterAlpha)
            textSize = if (isStory) 48f else 38f
            typeface = boldTf
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("لوگاریتم  ·  LogaRhythm", cx, cy + 44f, brandPaint)

        // Expanding accent line
        val lineReveal = LyricVideoMotion.easeOutCubic(((outroProgress - 0.16f) / 0.30f).coerceIn(0f, 1f))
        val lineHalfW = (if (isStory) 110f else 90f) * lineReveal
        if (lineHalfW > 2f) {
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = scaleAlpha(palette.accent, 0.9f * masterAlpha)
                strokeWidth = 4f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(cx - lineHalfW, cy + 68f, cx + lineHalfW, cy + 68f, linePaint)
        }

        // Subtle track & artist credit below
        val creditReveal = LyricVideoMotion.easeOutCubic(((outroProgress - 0.24f) / 0.32f).coerceIn(0f, 1f))
        val creditText = listOf(request.track.title, request.track.artist)
            .filter { it.isNotBlank() }
            .joinToString(" — ")
        if (creditText.isNotBlank() && creditReveal > 0.02f) {
            val creditPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = scaleAlpha(palette.secondaryText, 0.85f * masterAlpha * creditReveal)
                textSize = if (isStory) 24f else 20f
                typeface = regularTf
            }
            val creditLayout = buildStaticLayout(
                creditText,
                creditPaint,
                (w * 0.78f).toInt().coerceAtLeast(160),
                maxLines = 1,
                alignment = Layout.Alignment.ALIGN_CENTER
            )
            canvas.save()
            canvas.translate((w - creditLayout.width) / 2f, cy + 88f)
            creditLayout.draw(canvas)
            canvas.restore()
        }
        canvas.restore()
    }

    private fun scaleAlpha(color: Int, factor: Float): Int {
        val a = (Color.alpha(color) * factor.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun buildStaticLayout(
        text: String,
        paint: TextPaint,
        width: Int,
        maxLines: Int,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ): StaticLayout {
        val rtl = text.any { ch ->
            val dir = Character.getDirectionality(ch)
            dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT || dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(80))
            .setAlignment(alignment)
            .setMaxLines(maxLines)
            .setLineSpacing(6f, 1.12f)
            .setIncludePad(true)
            .setTextDirection(if (rtl) TextDirectionHeuristics.FIRSTSTRONG_RTL else TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    }

    private fun drawRoundedBitmap(canvas: Canvas, bmp: Bitmap, dst: RectF, radius: Float, alpha: Int = 255) {
        val path = Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(path)
        canvas.drawBitmap(
            bmp,
            null,
            dst,
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { this.alpha = alpha.coerceIn(0, 255) }
        )
        canvas.restore()
    }

    private fun loadArtworkBitmap(context: Context, artworkUri: String?, maxDim: Int = 512): Bitmap? {
        if (artworkUri.isNullOrBlank()) return null
        val uri = runCatching { Uri.parse(artworkUri) }.getOrNull() ?: return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val raw = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= maxDim && bounds.outHeight / (sample * 2) >= maxDim) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                }
            } else {
                MediaMetadataRetriever().let { mmr ->
                    try {
                        mmr.setDataSource(context, uri)
                        mmr.embeddedPicture?.let { bytes ->
                            val picBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, picBounds)
                            var sample = 1
                            while (picBounds.outWidth / (sample * 2) >= maxDim && picBounds.outHeight / (sample * 2) >= maxDim) {
                                sample *= 2
                            }
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                        }
                    } finally {
                        runCatching { mmr.release() }
                    }
                }
            }
            raw?.let { bmp ->
                val largest = maxOf(bmp.width, bmp.height)
                if (largest > maxDim) {
                    val scale = maxDim.toFloat() / largest.toFloat()
                    val scaled = Bitmap.createScaledBitmap(
                        bmp,
                        (bmp.width * scale).toInt().coerceAtLeast(1),
                        (bmp.height * scale).toInt().coerceAtLeast(1),
                        true
                    )
                    if (scaled !== bmp) bmp.recycle()
                    scaled
                } else {
                    bmp
                }
            }
        }.getOrNull()
    }

    private fun saveVideoToMediaStore(context: Context, mp4File: File, track: Track): Uri? {
        val safeTitle = track.title.replace(Regex("""[^\p{L}\p{N}\s_-]"""), "").trim().take(36).ifBlank { "Clip" }
        val fileName = "${safeTitle}_LogaRhythm_${System.currentTimeMillis()}.mp4"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/LogaRhythm")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(mp4File).use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } catch (_: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                null
            }
        } else {
            val moviesDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                "LogaRhythm"
            ).apply { mkdirs() }
            val dest = File(moviesDir, fileName)
            runCatching {
                FileInputStream(mp4File).use { input ->
                    FileOutputStream(dest).use { out -> input.copyTo(out) }
                }
                Uri.fromFile(dest)
            }.getOrNull()
        }
    }

    private fun blendDark(color: Int, factor: Float): Int = Color.rgb(
        (Color.red(color) * factor).toInt().coerceIn(0, 255),
        (Color.green(color) * factor).toInt().coerceIn(0, 255),
        (Color.blue(color) * factor).toInt().coerceIn(0, 255)
    )

    private fun blendLight(color: Int, factor: Float): Int = Color.rgb(
        (Color.red(color) + (255 - Color.red(color)) * factor).toInt().coerceIn(0, 255),
        (Color.green(color) + (255 - Color.green(color)) * factor).toInt().coerceIn(0, 255),
        (Color.blue(color) + (255 - Color.blue(color)) * factor).toInt().coerceIn(0, 255)
    )
}
