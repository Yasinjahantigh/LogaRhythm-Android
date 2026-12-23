package com.yasinjahantigh.logarhythm.domain.repository

import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSourceTestResult
import com.yasinjahantigh.logarhythm.domain.model.Lyrics
import com.yasinjahantigh.logarhythm.domain.model.LyricsCandidate
import com.yasinjahantigh.logarhythm.domain.model.Track
import kotlinx.coroutines.flow.Flow

data class LyricSearchMatch(
    val track: Track,
    val matchedLine: String,
    val timestampMs: Long? = null
)

data class OnlineLyricSearchHit(
    val title: String,
    val artist: String,
    val matchedLine: String,
    val sourceName: String
)

interface LyricsRepository {
    fun getLyrics(track: Track): Flow<Lyrics?>
    suspend fun loadLyrics(track: Track): Lyrics?
    suspend fun saveLyrics(track: Track, content: String, source: String): Boolean

    /**
     * Stores an on-device sync/transcription result together with the plain text it was derived
     * from, so re-running sync never aligns an already truncated transcript. The timed LRC is
     * also embedded in the audio file when its format supports lyrics; the return value reports
     * whether that embedded write succeeded.
     */
    suspend fun saveSyncedLyrics(track: Track, lrcContent: String, originalText: String, source: String): Boolean =
        saveLyrics(track, lrcContent, source)

    /** Text a (re)sync should align: the stored pre-sync original when available. */
    suspend fun loadSyncSourceText(track: Track): String {
        val lyrics = loadLyrics(track) ?: return ""
        return lyrics.plainText?.takeIf { it.isNotBlank() }
            ?: lyrics.lines.joinToString("\n") { it.text }
    }
    /** Saves a picked search result; marks it manual so refreshes never overwrite it. */
    suspend fun saveCandidate(track: Track, candidate: LyricsCandidate): Boolean
    suspend fun deleteLyrics(trackId: String)
    /** Hides lyrics in-app and, when [removeFromFile] is set, strips the copy embedded in the audio file. Returns false only if an embedded copy could not be removed. */
    suspend fun deleteLyrics(track: Track, removeFromFile: Boolean = true): Boolean
    suspend fun resetLyricsToDefault(trackId: String)
    suspend fun fetchOnlineLyrics(track: Track): Lyrics?
    suspend fun searchLyricsCandidates(
        title: String,
        artist: String,
        album: String = "",
        durationMs: Long = 0L
    ): List<LyricsCandidate>
    /** Probes every enabled provider and reports latency/status for the Settings screen. */
    suspend fun testLyricsSources(
        title: String = "Hello",
        artist: String = "Adele"
    ): List<LyricsSourceTestResult>

    /** Per-song timing correction in ms (positive = lyrics appear earlier); 0 when none is set. */
    fun getOffset(trackId: String): Flow<Long>
    suspend fun setOffset(trackId: String, offsetMs: Long)
    /** Ids of songs whose lyrics the user hid; they can be restored with [resetLyricsToDefault]. */
    fun getHiddenTrackIds(): Flow<List<String>>

    /** Searches locally cached lyrics and companion `.lrc` files for a snippet. */
    suspend fun searchTracksByLyrics(query: String, allTracks: List<Track>, limit: Int = 25): List<LyricSearchMatch> =
        emptyList()

    /** Searches online lyrics providers (LRCLIB) by lyric snippet to discover songs. */
    suspend fun searchOnlineByLyrics(query: String, limit: Int = 10): List<OnlineLyricSearchHit> =
        emptyList()
}
