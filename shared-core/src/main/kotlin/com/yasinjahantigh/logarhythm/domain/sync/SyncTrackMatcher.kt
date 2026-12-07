package com.yasinjahantigh.logarhythm.domain.sync

import com.yasinjahantigh.logarhythm.domain.model.DownloadItem
import com.yasinjahantigh.logarhythm.domain.model.Track

/**
 * Matches remote peer track metadata against the local library, custom existing music folders,
 * and active downloads so tracks already on the device are never downloaded twice.
 */
object SyncTrackMatcher {

    data class FolderFileEntry(
        val folderDisplayName: String,
        val fileName: String
    )

    data class LocalMatch(
        val localTrackId: String? = null,
        val folderName: String? = null
    ) {
        val isOwned: Boolean get() = localTrackId != null || folderName != null
    }

    private val AUDIO_EXT_REGEX = Regex("""\.(mp3|m4a|flac|ogg|opus|wav|aac|wma|aiff)$""", RegexOption.IGNORE_CASE)
    private val LEADING_TRACK_NUM = Regex("""^\s*\d{1,3}\s*[-._)]\s*""")
    private val PAREN_NOISE = Regex(
        """\s*[\(\[](?:official|audio|video|lyric|lyrics|hq|hd|320|128|mp3|remaster(?:ed)?|explicit).*?[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val SEPARATORS = listOf(" - ", " – ", " — ", " _ ")

    private fun normalizeHalfSpaces(value: String): String =
        value.replace('\u200C', ' ').replace('\u200D', ' ')

    fun trackKey(artist: String, title: String): String =
        TrackKeyNormalizer.titleKey(normalizeHalfSpaces(artist), normalizeHalfSpaces(title))

    fun buildIndex(
        localTracks: List<Track>,
        folderFiles: List<FolderFileEntry> = emptyList(),
        activeDownloads: List<DownloadItem> = emptyList()
    ): Index {
        val localByKey = HashMap<String, Track>(localTracks.size * 2)
        val localByTitleOnly = HashMap<String, MutableList<Track>>(localTracks.size)

        for (track in localTracks) {
            if (track.title.isBlank()) continue
            val normTitle = TrackKeyNormalizer.normalizeTrackTitle(normalizeHalfSpaces(track.title))
            if (normTitle.isNotBlank()) {
                localByTitleOnly.getOrPut(normTitle) { mutableListOf() }.add(track)
            }
            if (track.artist.isNotBlank()) {
                localByKey.putIfAbsent(trackKey(track.artist, track.title), track)
                track.artist.split(Regex("""\s*(?:,|&|feat\.?|ft\.?|x|×|و)\s*""", RegexOption.IGNORE_CASE))
                    .forEach { part ->
                        if (part.isNotBlank()) localByKey.putIfAbsent(trackKey(part, track.title), track)
                    }
            }
            if (track.albumArtist.isNotBlank()) {
                localByKey.putIfAbsent(trackKey(track.albumArtist, track.title), track)
            }
        }

        val folderByKey = HashMap<String, String>(folderFiles.size * 2)
        val folderByNormTitle = HashMap<String, String>(folderFiles.size)
        val folderNormalizedNames = ArrayList<Pair<String, String>>(folderFiles.size)

        for (entry in folderFiles) {
            val base = stripAudioFileNoise(entry.fileName)
            if (base.isBlank()) continue
            val normFull = TrackKeyNormalizer.normalizeArtistKey(normalizeHalfSpaces(base))
            if (normFull.isNotBlank()) {
                folderNormalizedNames.add(normFull to entry.folderDisplayName)
            }
            val parsed = splitArtistTitleFromFilename(base)
            if (parsed != null) {
                val (artist, title) = parsed
                folderByKey.putIfAbsent(trackKey(artist, title), entry.folderDisplayName)
                // Also support reversed "Title - Artist" filenames safely
                folderByKey.putIfAbsent(trackKey(title, artist), entry.folderDisplayName)
                val nt = TrackKeyNormalizer.normalizeTrackTitle(normalizeHalfSpaces(title))
                if (nt.length >= 4) folderByNormTitle.putIfAbsent(nt, entry.folderDisplayName)
            } else {
                val nt = TrackKeyNormalizer.normalizeTrackTitle(normalizeHalfSpaces(base))
                if (nt.length >= 4) folderByNormTitle.putIfAbsent(nt, entry.folderDisplayName)
            }
        }

        val activeKeys = HashSet<String>(activeDownloads.size * 2)
        for (item in activeDownloads) {
            if (!item.isActive) continue
            activeKeys.add(trackKey(item.artist, item.title))
        }

        return Index(
            localByKey = localByKey,
            localByTitleOnly = localByTitleOnly,
            folderByKey = folderByKey,
            folderByNormTitle = folderByNormTitle,
            folderNormalizedNames = folderNormalizedNames,
            activeDownloadKeys = activeKeys
        )
    }

    fun stripAudioFileNoise(fileName: String): String {
        val noExt = fileName.trim().replace(AUDIO_EXT_REGEX, "")
        val noNum = noExt.replace(LEADING_TRACK_NUM, "")
        return noNum.replace(PAREN_NOISE, "").trim()
    }

    fun splitArtistTitleFromFilename(cleanedName: String): Pair<String, String>? {
        for (sep in SEPARATORS) {
            val idx = cleanedName.indexOf(sep)
            if (idx > 0 && idx + sep.length < cleanedName.length) {
                val left = cleanedName.substring(0, idx).trim()
                val right = cleanedName.substring(idx + sep.length).trim()
                if (left.isNotBlank() && right.isNotBlank()) return left to right
            }
        }
        return null
    }

    class Index(
        private val localByKey: Map<String, Track>,
        private val localByTitleOnly: Map<String, List<Track>>,
        private val folderByKey: Map<String, String>,
        private val folderByNormTitle: Map<String, String>,
        private val folderNormalizedNames: List<Pair<String, String>>,
        private val activeDownloadKeys: Set<String>
    ) {
        fun match(artist: String, title: String, durationMs: Long = 0L): LocalMatch {
            if (title.isBlank()) return LocalMatch()

            // 1. Exact normalized artist + title match in local library
            val key = trackKey(artist, title)
            localByKey[key]?.let { return LocalMatch(localTrackId = it.id) }

            // 2. Split multi-artist / token overlap match in local library
            val normTitle = TrackKeyNormalizer.normalizeTrackTitle(normalizeHalfSpaces(title))
            val candidates = localByTitleOnly[normTitle].orEmpty()
            if (candidates.isNotEmpty()) {
                val cleanArtist = normalizeHalfSpaces(artist)
                val targetTokens = splitArtistTokens(cleanArtist)
                val artistMatched = candidates.firstOrNull { cand ->
                    cleanArtist.isBlank() ||
                        cand.artist.isBlank() ||
                        TrackKeyNormalizer.isArtistMatch(normalizeHalfSpaces(cand.artist), cleanArtist) ||
                        TrackKeyNormalizer.isArtistMatch(normalizeHalfSpaces(cand.albumArtist), cleanArtist) ||
                        artistsOverlap(splitArtistTokens(normalizeHalfSpaces(cand.artist)), targetTokens)
                }
                if (artistMatched != null) {
                    return LocalMatch(localTrackId = artistMatched.id)
                }
                // 2b. Duration-verified title match when artist metadata differs across platforms
                if (durationMs > 15_000L) {
                    val durMatched = candidates.firstOrNull { cand ->
                        cand.durationMs > 0L && kotlin.math.abs(cand.durationMs - durationMs) <= 7_000L
                    }
                    if (durMatched != null) {
                        return LocalMatch(localTrackId = durMatched.id)
                    }
                }
                // 2c. Unique long title match in local library
                if (candidates.size == 1 && normTitle.length >= 8) {
                    return LocalMatch(localTrackId = candidates.first().id)
                }
            }

            // 3. Existing custom music folder exact artist+title match
            folderByKey[key]?.let { return LocalMatch(folderName = it) }

            // 4. Existing folder fuzzy filename check (both artist and title appear in filename)
            val normArtist = TrackKeyNormalizer.normalizeArtistKey(normalizeHalfSpaces(artist))
            if (normTitle.length >= 3 && normArtist.length >= 2) {
                folderNormalizedNames.firstOrNull { (normFile, _) ->
                    normFile.contains(normTitle) && normFile.contains(normArtist)
                }?.let { return LocalMatch(folderName = it.second) }
            }

            // 5. Fallback for single-word / artistless filenames when track artist is empty
            if (normArtist.isBlank() && normTitle.length >= 4) {
                folderByNormTitle[normTitle]?.let { return LocalMatch(folderName = it) }
            }

            return LocalMatch()
        }

        private fun splitArtistTokens(raw: String): Set<String> =
            raw.split(Regex("""\s*(?:,|&|/|feat\.?|ft\.?|x|×|و)\s*""", RegexOption.IGNORE_CASE))
                .map { TrackKeyNormalizer.normalizeArtistKey(it) }
                .filter { it.length >= 2 }
                .toSet()

        private fun artistsOverlap(a: Set<String>, b: Set<String>): Boolean {
            if (a.isEmpty() || b.isEmpty()) return false
            return a.any { ta -> b.any { tb -> ta == tb || (ta.length >= 4 && tb.contains(ta)) || (tb.length >= 4 && ta.contains(tb)) } }
        }

        fun isDownloading(artist: String, title: String): Boolean =
            trackKey(artist, title) in activeDownloadKeys
    }
}
