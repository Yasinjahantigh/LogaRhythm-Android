package com.yasinjahantigh.logarhythm.domain.lyrics

import com.yasinjahantigh.logarhythm.domain.model.Track
import kotlinx.coroutines.flow.Flow

/**
 * Manager for on-device lyrics synchronization using TinyASR.
 * Provides:
 * 1. syncExistingLyrics - Align plain text lyrics with audio timestamps
 * 2. generateLyricsFromAudio - Fallback: generate timed lyrics from audio when no lyrics exist
 * 3. Model management (download status, path)
 */
interface LyricsSyncManager {

    /**
     * Synchronize existing plain-text lyrics with audio using TinyASR.
     * Returns [LyricsSyncResult.Success] with the LRC content and per-line timings.
     */
    suspend fun syncExistingLyrics(
        track: Track,
        plainTextLyrics: String,
        onProgress: (Float) -> Unit = {}
    ): LyricsSyncResult

    /**
     * Generate timed lyrics from audio when no lyrics exist (fallback path).
     * Returns a draft with transcript that can be edited and re-aligned.
     */
    suspend fun generateLyricsFromAudio(
        track: Track,
        onProgress: (Float) -> Unit = {}
    ): LyricsDraftResult

    /**
     * Re-align an edited draft against its kept transcript (no engine call needed).
     */
    suspend fun reAlignDraft(
        track: Track,
        draft: LyricsDraft,
        onProgress: (Float) -> Unit = {}
    ): LyricsSyncResult

    /** True when the TinyASR model files are present on disk. */
    val isModelAvailable: Boolean

    /** True when the native tinyasr library is loadable on this platform. */
    val isNativeEngineAvailable: Boolean

    /**
     * Download the TinyASR model if not already downloaded.
     * @return true when the model is present and verified after the call.
     */
    suspend fun downloadModel(onProgress: (Float) -> Unit = {}): Boolean

    /** Absolute path of the directory holding the downloaded model files. */
    val modelPath: String?

    /** Flow of model download progress (0.0 to 1.0). */
    val downloadProgress: Flow<Float>

    /** Flow of model availability. */
    val modelAvailability: Flow<Boolean>
}

/** Stable failure codes returned in [LyricsSyncResult.Failure.error] and [LyricsDraftResult.Failure.error]. */
object LyricsSyncErrors {
    const val NO_TEXT = "no_text"
    const val DECODE_FAILED = "decode_failed"
    const val NO_ALIGNMENT = "no_alignment"
    const val LOW_CONFIDENCE = "low_confidence"
}

/**
 * Result of syncing existing lyrics with audio.
 */
sealed interface LyricsSyncResult {
    data class Success(
        /** Generated LRC content containing every input line; unmatched lines get estimated timestamps. */
        val lrcContent: String,
        /** Full alignment report, including lines that stayed untimed. */
        val result: SyncedLyricsResult,
        /**
         * True when the alignment did not clear the strict confidence gate but still had enough
         * anchored/transcript-guided placements to produce a usable approximate sync. Callers
         * should tell the user that the timestamps are approximate and can be refined manually.
         */
        val approximate: Boolean = false
    ) : LyricsSyncResult

    data class Failure(val error: String) : LyricsSyncResult
}

/**
 * Result of generating lyrics from audio (fallback).
 */
sealed interface LyricsDraftResult {
    data class Success(
        val draft: LyricsDraft,
        /** Raw transcript text, for previewing before the user edits the draft. */
        val transcriptText: String
    ) : LyricsDraftResult

    data class Failure(val error: String) : LyricsDraftResult
}