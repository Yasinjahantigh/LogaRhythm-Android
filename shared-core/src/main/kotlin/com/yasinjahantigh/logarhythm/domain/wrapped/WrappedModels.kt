package com.yasinjahantigh.logarhythm.domain.wrapped

data class WrappedEvent(
    val trackKey: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkUri: String? = null,
    val timestamp: Long,
    val listenedMs: Long,
    val skipped: Boolean = false
)

data class WrappedTrackStat(
    val trackKey: String,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUri: String?,
    val plays: Int,
    val listenedMs: Long
) {
    val listenedMinutes: Long get() = listenedMs / 60_000L
}

data class WrappedArtistStat(
    val artist: String,
    val artworkUri: String?,
    val plays: Int,
    val listenedMs: Long
) {
    val listenedMinutes: Long get() = listenedMs / 60_000L
}

data class WrappedAlbumStat(
    val album: String,
    val artist: String,
    val artworkUri: String?,
    val plays: Int,
    val listenedMs: Long
)

data class WrappedBiggestDay(
    val year: Int,
    val month: Int,
    val day: Int,
    val minutes: Long
)

data class WrappedObsessionDay(
    val year: Int,
    val month: Int,
    val day: Int,
    val plays: Int
)

data class WrappedMusicalAct(
    val actIndex: Int, // 0 = months 1..4, 1 = months 5..8, 2 = months 9..12
    val minutes: Long,
    val plays: Int,
    val peakHour: Int,
    val dominantArtist: String,
    val dominantTrack: String,
    val newArtistsCount: Int,
    val skipRate: Float
)

enum class WrappedArchetype {
    NIGHT_OWL,
    EARLY_BIRD,
    LOYALIST,
    EXPLORER,
    MARATHONER,
    STEADY
}

data class CommunityWrappedTrack(
    val artist: String,
    val title: String,
    val plays: Int,
    val rank: Int
)

data class CommunityWrappedArtist(
    val artist: String,
    val plays: Int
)

data class CommunityPercentiles(
    val p50: Long,
    val p75: Long,
    val p90: Long,
    val p95: Long,
    val p99: Long
) {
    /**
     * Interpolates an approximate percentile (1..99) for the user's yearly minutes.
     */
    fun percentileFor(minutes: Long): Int? {
        if (p50 <= 0L && p99 <= 0L) return null
        val m = minutes.toDouble()
        val anchors = listOf(
            0.0 to 10.0,
            p50.toDouble() to 50.0,
            p75.toDouble() to 75.0,
            p90.toDouble() to 90.0,
            p95.toDouble() to 95.0,
            p99.toDouble() to 99.0
        )
        if (m >= p99) return 99
        for (i in 0 until anchors.size - 1) {
            val (x0, y0) = anchors[i]
            val (x1, y1) = anchors[i + 1]
            if (m in x0..x1) {
                if (x1 <= x0) return y1.toInt()
                val frac = (m - x0) / (x1 - x0)
                return (y0 + frac * (y1 - y0)).toInt().coerceIn(1, 99)
            }
        }
        return null
    }
}

data class CommunityWrapped(
    val calendar: String,
    val year: Int,
    val listeners: Int,
    val totalMinutes: Long,
    val totalPlays: Long,
    val monthlyMinutes: List<Long>,
    val topTracks: List<CommunityWrappedTrack>,
    val topArtists: List<CommunityWrappedArtist>,
    val percentiles: CommunityPercentiles?,
    val generatedAtMs: Long
)

data class WrappedReport(
    val year: Int,
    val calendar: WrappedCalendar,
    val isInProgress: Boolean,
    val totalMinutes: Long,
    val totalListenMs: Long,
    val plays: Int,
    val distinctTracks: Int,
    val distinctArtists: Int,
    val topTracks: List<WrappedTrackStat>,
    val topArtists: List<WrappedArtistStat>,
    val topAlbum: WrappedAlbumStat?,
    val monthlyMinutes: List<Long>,
    val peakMonth: Int,
    val hourHistogram: List<Int>,
    val peakHour: Int,
    val weekdayMinutes: List<Long>,
    val longestStreakDays: Int,
    val longestSessionMinutes: Long,
    val biggestDay: WrappedBiggestDay?,
    val firstTrackOfYear: WrappedTrackStat?,
    val newArtistsDiscovered: Int,
    val completionRate: Float,
    val skipRate: Float,
    val archetype: WrappedArchetype,
    val dailyHeatMinutes: List<Long>,
    val hasEnoughData: Boolean,
    val firstTrackTimestamp: Long? = null,
    val seasonTopTracks: List<WrappedTrackStat?> = emptyList(),
    val topTrackObsessionDay: WrappedObsessionDay? = null,
    val topAlbumCompletionRate: Float = 0f,
    val musicalActs: List<WrappedMusicalAct> = emptyList(),
    val unknownArtistShare: Float = 0f
)
