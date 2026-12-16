package com.yasinjahantigh.logarhythm.domain.lyrics

/** Knobs for the whole-song text <-> speech alignment. Defaults are tuned for Persian/English lyrics. */
data class AlignmentConfig(
    /** Token pairs with similarity below this are not counted as "mapped" for line timing. */
    val matchThreshold: Double = 0.45,
    /** Cost of skipping a text token (it has no speech equivalent). */
    val deletePenalty: Double = 2.0,
    /** Cost of skipping a speech token (it is not part of the text). */
    val insertPenalty: Double = 1.0,
    /** Scale for the similarity-driven match penalty: (1 - sim) * this. */
    val matchPenaltyScale: Double = 2.0,
    /**
     * Weight on the timing guidance term: durationWeight * |mid - expectedMid| / durationMs.
     * This is only a tie-breaker: it must stay well below the similarity/delete costs, because
     * assuming lyric lines are spread uniformly over the whole track is wrong for songs with
     * intros, instrumental breaks, repeated choruses or long outros. When it was too high it
     * pulled matches toward the uniform grid and skipped correctly recognised words in the
     * middle/end of a song.
     */
    val durationWeight: Double = 0.35,
    /**
     * Similarity floor for keeping the monotonic DP's positional hint when a lyric line has no
     * match above [matchThreshold]. The line is still reported as unmatched/review-required,
     * but the hint anchors its LRC timestamp close to the speech that was actually heard
     * instead of spreading it evenly over an unrelated gap (instrumental break / outro).
     */
    val timingFallbackThreshold: Double = 0.25,
    /** Minimum displayed line duration (ms). A matched line with no speech span gets this. */
    val minLineDurationMs: Long = 500L,
    /** Coverage below this fraction marks the result as needing manual review. */
    val reviewCoverageThreshold: Double = 0.5
)
