package com.yasinjahantigh.logarhythm.domain.model

data class TrackStat(
    val track: Track,
    val playCount: Int,
    val totalListenTimeMs: Long,
    val completedCount: Int = 0,
    val skippedCount: Int = 0,
    val lastPlayedAt: Long = 0L
) {
    val completionRatePercent: Int
        get() {
            val totalAttempts = completedCount + skippedCount
            if (totalAttempts <= 0) {
                return if (playCount > 0) 100 else 0
            }
            return ((completedCount * 100.0) / totalAttempts).toInt().coerceIn(0, 100)
        }
}
