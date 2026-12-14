package com.yasinjahantigh.logarhythm.domain.lyrics

data class LyricsSyncPrompt(
    val trackId: String,
    val trackTitle: String,
    val isModelAvailable: Boolean
)

/** Offers the sync prompt at most once per track and app session. */
class LyricsSyncPromptPolicy {
    private val offeredTrackIds = mutableSetOf<String>()

    @Synchronized
    fun shouldOffer(
        trackId: String,
        hasUnsyncedLyrics: Boolean,
        promptsEnabled: Boolean,
        isBusy: Boolean
    ): Boolean {
        if (!hasUnsyncedLyrics || !promptsEnabled || isBusy || trackId.isBlank()) return false
        return offeredTrackIds.add(trackId)
    }
}
