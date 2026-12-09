package com.yasinjahantigh.logarhythm.playback

import com.yasinjahantigh.logarhythm.domain.playback.PlaySource
import javax.inject.Inject
import javax.inject.Singleton

/** Where the currently playing queue item came from. */
data class PlayOrigin(val source: PlaySource, val recommendationId: String? = null)

/**
 * Carries "where did this playback come from" from the queue entry points to the scrobbler.
 * The queue API has no notion of origin today, and adding a parameter to every `play(...)`
 * call site would be a much larger change; a tiny volatile holder keeps stage 2 honest without
 * touching playback behaviour.
 */
@Singleton
class PlayOriginTracker @Inject constructor() {

    @Volatile
    private var origin = PlayOrigin(PlaySource.UNKNOWN)

    fun set(source: PlaySource, recommendationId: String? = null) {
        origin = PlayOrigin(source, recommendationId)
    }

    fun current(): PlayOrigin = origin
}
