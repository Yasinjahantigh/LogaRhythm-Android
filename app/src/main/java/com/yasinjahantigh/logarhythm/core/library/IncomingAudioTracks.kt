package com.yasinjahantigh.logarhythm.core.library

import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track

/**
 * Pure mapping from an "opened with LogaRhythm" audio reference to a playable [Track].
 *
 * Kept free of Android types so the id and title rules stay unit-testable without Robolectric.
 */
internal object IncomingAudioTracks {

    const val LOCAL_ID_PREFIX = "local:"
    const val FILE_ID_PREFIX = "file:"

    /**
     * MediaStore rows keep the library id shape so playback, stats and sync treat the opened file
     * like any other library entry. Foreign uris get a stable file id instead.
     */
    fun trackId(uri: String, mediaStoreId: Long?): String =
        if (mediaStoreId != null && mediaStoreId > 0L) {
            LOCAL_ID_PREFIX + mediaStoreId
        } else {
            FILE_ID_PREFIX + uri
        }

    /** Embedded title first, then the file name without its extension, then the caller's fallback. */
    fun title(rawTitle: String?, displayName: String?, unknownTitle: String): String {
        rawTitle?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        displayName?.substringBeforeLast('.')?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        return unknownTitle
    }

    fun build(
        uri: String,
        mediaStoreId: Long?,
        rawTitle: String?,
        rawArtist: String?,
        rawAlbum: String?,
        displayName: String?,
        durationMs: Long,
        artworkUri: String?,
        unknownTitle: String
    ): Track = Track(
        id = trackId(uri, mediaStoreId),
        title = title(rawTitle, displayName, unknownTitle),
        artist = rawArtist?.trim().orEmpty(),
        album = rawAlbum?.trim().orEmpty(),
        durationMs = durationMs.coerceAtLeast(0L),
        artworkUri = artworkUri,
        sourceType = SourceType.LOCAL,
        uri = uri
    )
}