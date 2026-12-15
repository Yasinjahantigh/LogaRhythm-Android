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
     * Smaller than match costs, but large enough to break ties between similar-similarity alignments.
     */
    val durationWeight: Double = 2.5,
    /** Minimum displayed line duration (ms). A matched line with no speech span gets this. */
    val minLineDurationMs: Long = 500L,
    /** Coverage below this fraction marks the result as needing manual review. */
    val reviewCoverageThreshold: Double = 0.5
)
