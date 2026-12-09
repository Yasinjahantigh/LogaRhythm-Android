package com.yasinjahantigh.logarhythm.domain.playback

import com.yasinjahantigh.logarhythm.domain.model.Track
import java.util.UUID

/**
 * Why a listening session ended. Kept separate from [com.yasinjahantigh.logarhythm.domain.stats.ListenPolicy]
 * because statistics (play/skip) and the recommendation contract answer different questions:
 * a "play" may be recorded at 50% while a recommendation session is only `completed` near the real end.
 */
enum class PlayEndReason(val raw: String) {
    /** The player reported a natural end of the track. */
    COMPLETED("completed"),

    /** The listener moved on to another track before the end. */
    SKIPPED("skipped"),

    /** Playback was stopped by the listener (stop button, queue cleared). */
    STOPPED("stopped"),

    /** The player reported a decoding/output error. */
    ERROR("error"),

    /** The app was closed while the track was still loaded. */
    APP_CLOSED("app_closed"),

    /** Still playing; used by the periodic flush so a killed process keeps a recent session. */
    ONGOING("ongoing"),

    UNKNOWN("unknown");

    companion object {
        fun fromRaw(raw: String?): PlayEndReason =
            entries.firstOrNull { it.raw == raw } ?: UNKNOWN
    }
}

/** Where the playing track came from. Auto-played tracks are weaker evidence than an explicit pick. */
enum class PlaySource(val raw: String) {
    MANUAL("manual"),
    PLAYLIST("playlist"),
    SHUFFLE("shuffle"),
    SMART_MIX("smart_mix"),
    RECOMMENDATION("recommendation"),
    JAM("jam"),
    AUTO_QUEUE("auto_queue"),
    UNKNOWN("unknown");

    /** Explicit picks and recommendation plays are stronger taste evidence than auto-filled queue items. */
    val isStrongEvidence: Boolean
        get() = this == MANUAL || this == PLAYLIST || this == SMART_MIX ||
            this == RECOMMENDATION || this == JAM

    companion object {
        fun fromRaw(raw: String?): PlaySource =
            entries.firstOrNull { it.raw == raw } ?: UNKNOWN
    }
}

/**
 * One play of one track, shared by Android and Desktop so both platforms mean the same thing
 * by "listened", "completed" and "ended".
 *
 * [activePlayMs] only counts time while audio actually advanced, so pauses and buffering are excluded.
 * [revision] lets a session be rewritten after a periodic flush without creating a duplicate event.
 * [isLocalOrigin] is false for anything that arrived from another device through Sync; those rows must
 * never be uploaded as this device's contribution.
 */
data class PlaySession(
    val eventId: String,
    val revision: Int = 1,
    val localTrackId: String,
    val trackKey: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val startedAtMs: Long,
    val updatedAtMs: Long,
    val activePlayMs: Long,
    val completed: Boolean = false,
    val endReason: PlayEndReason = PlayEndReason.UNKNOWN,
    val source: PlaySource = PlaySource.UNKNOWN,
    val recommendationId: String? = null,
    val isLocalOrigin: Boolean = true
) {
    /** Completion ratio in 0..1; 0 when the duration is unknown. */
    val completionRatio: Double
        get() = if (durationMs > 0L) (activePlayMs.toDouble() / durationMs.toDouble()).coerceIn(0.0, 1.0) else 0.0
}

/**
 * Completion rules for the recommendation contract. Deliberately stricter than the statistics
 * policy: jumping to the last seconds must not count as a full listen.
 */
object PlaySessionPolicy {
    /** Taps shorter than this are browsing noise, not a listening session. */
    const val MIN_SESSION_ACTIVE_MS = 1_500L

    /** Share of the real duration that must have actually played. */
    const val COMPLETED_MIN_COVERAGE = 0.75

    /** The playhead must also have reached this close to the end. */
    const val COMPLETED_TAIL_WINDOW_MS = 10_000L

    /** A single progress callback can never add more than this; larger jumps are seeks. */
    const val MAX_TICK_DELTA_MS = 2_000L

    /** Forward jumps bigger than this are treated as seeks, not listening. */
    const val SEEK_JUMP_MS = 15_000L

    fun completed(activePlayMs: Long, durationMs: Long, maxPositionMs: Long, endedNaturally: Boolean): Boolean {
        if (!endedNaturally || durationMs <= 0L) return false
        val coverage = activePlayMs.toDouble() / durationMs.toDouble()
        if (coverage < COMPLETED_MIN_COVERAGE) return false
        val tailStart = durationMs - COMPLETED_TAIL_WINDOW_MS.coerceAtMost(durationMs / 10L).coerceAtLeast(1_000L)
        return maxPositionMs >= tailStart
    }

}

/**
 * Stateful but pure-Kotlin tracker. The platform layer only feeds positions and asks for a session
 * when it needs to persist one, which keeps the rules identical on Android and Desktop and testable
 * without a player.
 */
class PlaySessionTracker(
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val lock = Any()

    private var eventId: String? = null
    private var revision: Int = 1
    private var trackId: String = ""
    private var trackKey: String = ""
    private var title: String = ""
    private var artist: String = ""
    private var album: String = ""
    private var durationMs: Long = 0L
    private var startedAtMs: Long = 0L
    private var updatedAtMs: Long = 0L
    private var activePlayMs: Long = 0L
    private var lastPositionMs: Long = -1L
    private var maxPositionMs: Long = 0L
    private var source: PlaySource = PlaySource.UNKNOWN
    private var recommendationId: String? = null
    private var sawError: Boolean = false
    private var persistedEventId: String? = null

    val isActive: Boolean get() = synchronized(lock) { eventId != null }

    val currentTrackId: String? get() = synchronized(lock) { eventId?.let { trackId } }

    /** Live active time, used by the legacy statistics writers without ending the session. */
    val liveActivePlayMs: Long get() = synchronized(lock) { activePlayMs }

    val liveDurationMs: Long get() = synchronized(lock) { durationMs }

    fun begin(
        trackId: String,
        title: String = "",
        artist: String = "",
        album: String = "",
        durationMs: Long = 0L,
        trackKey: String = "",
        source: PlaySource = PlaySource.UNKNOWN,
        recommendationId: String? = null,
        nowMs: Long = clock()
    ) {
        synchronized(lock) {
            eventId = idFactory()
            revision = 1
            this.trackId = trackId
            this.trackKey = trackKey
            this.title = title
            this.artist = artist
            this.album = album
            this.durationMs = durationMs.coerceAtLeast(0L)
            startedAtMs = nowMs
            updatedAtMs = nowMs
            activePlayMs = 0L
            lastPositionMs = -1L
            maxPositionMs = 0L
            this.source = source
            this.recommendationId = recommendationId
            sawError = false
            persistedEventId = null
        }
    }

    fun begin(track: Track, trackKey: String = "", source: PlaySource = PlaySource.UNKNOWN, nowMs: Long = clock()) {
        begin(
            trackId = track.id,
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationMs,
            trackKey = trackKey,
            source = source,
            nowMs = nowMs
        )
    }

    /**
     * Feeds the playhead. Only forward movement while playing accumulates; a jump larger than
     * [PlaySessionPolicy.SEEK_JUMP_MS] is a seek and adds nothing.
     */
    fun onPosition(positionMs: Long, durationMs: Long = 0L, isPlaying: Boolean = true, nowMs: Long = clock()) {
        synchronized(lock) {
            if (eventId == null) return
            if (durationMs > 0L) this.durationMs = durationMs
            if (positionMs < 0L) return
            val previous = lastPositionMs
            if (isPlaying && previous >= 0L && positionMs >= previous) {
                val delta = positionMs - previous
                if (delta in 1..PlaySessionPolicy.SEEK_JUMP_MS) {
                    activePlayMs += delta.coerceAtMost(PlaySessionPolicy.MAX_TICK_DELTA_MS)
                }
            }
            lastPositionMs = positionMs
            if (positionMs > maxPositionMs) maxPositionMs = positionMs
            updatedAtMs = nowMs
        }
    }

    /** Marks a seek so the jump itself never counts as listening. */
    fun onSeek(positionMs: Long, nowMs: Long = clock()) {
        synchronized(lock) {
            if (eventId == null) return
            lastPositionMs = positionMs.coerceAtLeast(0L)
            if (positionMs > maxPositionMs) maxPositionMs = positionMs
            updatedAtMs = nowMs
        }
    }

    fun onError(nowMs: Long = clock()) {
        synchronized(lock) {
            if (eventId == null) return
            sawError = true
            updatedAtMs = nowMs
        }
    }

    fun setDuration(durationMs: Long, nowMs: Long = clock()) {
        synchronized(lock) {
            if (eventId == null || durationMs <= 0L) return
            this.durationMs = durationMs
            updatedAtMs = nowMs
        }
    }

    /** Snapshot for a periodic flush; keeps the session alive for a later, better revision. */
    fun snapshot(nowMs: Long = clock()): PlaySession? = synchronized(lock) {
        buildLocked(PlayEndReason.ONGOING, nowMs)
    }

    /**
     * Ends the current session and returns it once. Returns null for sub-second browsing noise.
     * Repeated calls after a finish return null until [begin] is called again.
     */
    fun finish(reason: PlayEndReason, nowMs: Long = clock()): PlaySession? = synchronized(lock) {
        // How it ended and whether it really counted as a full listen are separate facts.
        val effectiveReason = if (sawError) PlayEndReason.ERROR else reason
        val session = buildLocked(effectiveReason, nowMs)
        eventId = null
        session
    }

    private fun buildLocked(reason: PlayEndReason, nowMs: Long): PlaySession? {
        val id = eventId ?: return null
        val ongoing = reason == PlayEndReason.ONGOING
        val quiet = activePlayMs < PlaySessionPolicy.MIN_SESSION_ACTIVE_MS
        if (quiet && !ongoing) return null
        val completed = reason == PlayEndReason.COMPLETED &&
            PlaySessionPolicy.completed(activePlayMs, durationMs, maxPositionMs, endedNaturally = true)
        if (persistedEventId == id) revision += 1
        persistedEventId = id
        return PlaySession(
            eventId = id,
            revision = revision,
            localTrackId = trackId,
            trackKey = trackKey,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            startedAtMs = startedAtMs,
            updatedAtMs = nowMs,
            activePlayMs = activePlayMs,
            completed = completed,
            endReason = reason,
            source = source,
            recommendationId = recommendationId,
            isLocalOrigin = true
        )
    }
}
