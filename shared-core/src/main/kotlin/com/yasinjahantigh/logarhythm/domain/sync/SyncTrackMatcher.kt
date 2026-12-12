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
    private val TOKEN_SPLIT_REGEX = Regex("""\s*(?:,|&|/|feat\.?|ft\.?|\bx\b|×|و)\s*""", RegexOption.IGNORE_CASE)
    private val SEPARATORS = listOf(" - ", " – ", " — ", " _ ")

    private fun normalizeHalfSpaces(value: String): String =
        if (value.indexOf('\u200C') >= 0 || value.indexOf('\u200D') >= 0) {
            value.replace('\u200C', ' ').replace('\u200D', ' ')
        } else {
            value
        }

    fun trackKey(artist: String, title: String): String =
        TrackKeyNormalizer.titleKey(normalizeHalfSpaces(artist), normalizeHalfSpaces(title))

    internal class IndexedTrackEntry(
        val id: String,
        val normArtist: String,
        val normAlbumArtist: String,
        val durationMs: Long,
        val artistTokens: Set<String>
    )

    fun buildIndexFromRefs(refs: List<SyncedTrackRef>): Index {
        val localByKey = HashMap<String, String>(refs.size * 2)
        val localByTitleOnly = HashMap<String, MutableList<IndexedTrackEntry>>(refs.size)

        refs.forEachIndexed { idx, ref ->
            if (ref.title.isBlank()) return@forEachIndexed
            val normTitle = TrackKeyNormalizer.normalizeTrackTitle(ref.title)
            val normArtist = TrackKeyNormalizer.normalizeArtistKey(ref.artist)
            val tokens = splitArtistTokens(ref.artist)
            val entry = IndexedTrackEntry(
                id = "ref:$idx",
                normArtist = normArtist,
                normAlbumArtist = "",
                durationMs = ref.durationMs,
                artistTokens = tokens
            )
            if (normTitle.isNotBlank()) {
                localByTitleOnly.getOrPut(normTitle) { mutableListOf() }.add(entry)
            }
            if (normArtist.isNotBlank()) {
                localByKey.putIfAbsent(TrackKeyNormalizer.titleKeyNormalized(normArtist, normTitle), entry.id)
                for (tok in tokens) {
                    localByKey.putIfAbsent(TrackKeyNormalizer.titleKeyNormalized(tok, normTitle), entry.id)
                }
            }
        }

        return Index(
            localByKey = localByKey,
            localByTitleOnly = localByTitleOnly,
            folderByKey = emptyMap(),
            folderByNormTitle = emptyMap(),
            folderNormalizedNames = emptyList(),
            activeDownloadKeys = emptySet()
        )
    }

    fun buildIndex(
        localTracks: List<Track>,
        folderFiles: List<FolderFileEntry> = emptyList(),
        activeDownloads: List<DownloadItem> = emptyList()
    ): Index {
        val localByKey = HashMap<String, String>(localTracks.size * 2)
        val localByTitleOnly = HashMap<String, MutableList<IndexedTrackEntry>>(localTracks.size)

        for (track in localTracks) {
            if (track.title.isBlank()) continue
            val normTitle = TrackKeyNormalizer.normalizeTrackTitle(track.title)
            val normArtist = TrackKeyNormalizer.normalizeArtistKey(track.artist)
            val normAlbumArtist = if (track.albumArtist.isNotBlank() && !track.albumArtist.equals(track.artist, ignoreCase = true)) {
                TrackKeyNormalizer.normalizeArtistKey(track.albumArtist)
            } else ""
            val tokens = if (track.artist.isNotBlank()) splitArtistTokens(track.artist) else emptySet()
            val entry = IndexedTrackEntry(
                id = track.id,
                normArtist = normArtist,
                normAlbumArtist = normAlbumArtist,
                durationMs = track.durationMs,
                artistTokens = tokens
            )
            if (normTitle.isNotBlank()) {
                localByTitleOnly.getOrPut(normTitle) { mutableListOf() }.add(entry)
            }
            if (normArtist.isNotBlank()) {
                localByKey.putIfAbsent(TrackKeyNormalizer.titleKeyNormalized(normArtist, normTitle), track.id)
                for (tok in tokens) {
                    localByKey.putIfAbsent(TrackKeyNormalizer.titleKeyNormalized(tok, normTitle), track.id)
                }
            }
            if (normAlbumArtist.isNotBlank()) {
                localByKey.putIfAbsent(TrackKeyNormalizer.titleKeyNormalized(normAlbumArtist, normTitle), track.id)
            }
        }

        val folderByKey = HashMap<String, String>(folderFiles.size * 2)
        val folderByNormTitle = HashMap<String, String>(folderFiles.size)
        val folderNormalizedNames = ArrayList<Pair<String, String>>(folderFiles.size)

        for (entry in folderFiles) {
            val base = stripAudioFileNoise(entry.fileName)
            if (base.isBlank()) continue
            val normFull = TrackKeyNormalizer.normalizeArtistKey(base)
            if (normFull.isNotBlank()) {
                folderNormalizedNames.add(normFull to entry.folderDisplayName)
            }
            val parsed = splitArtistTitleFromFilename(base)
            if (parsed != null) {
                val (artist, title) = parsed
                folderByKey.putIfAbsent(trackKey(artist, title), entry.folderDisplayName)
                // Also support reversed "Title - Artist" filenames safely
                folderByKey.putIfAbsent(trackKey(title, artist), entry.folderDisplayName)
                val nt = TrackKeyNormalizer.normalizeTrackTitle(title)
                if (nt.length >= 4) folderByNormTitle.putIfAbsent(nt, entry.folderDisplayName)
            } else {
                val nt = TrackKeyNormalizer.normalizeTrackTitle(base)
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

    internal fun splitArtistTokens(raw: String): Set<String> {
        if (raw.isBlank()) return emptySet()
        val parts = raw.split(TOKEN_SPLIT_REGEX)
        if (parts.size == 1) {
            val norm = TrackKeyNormalizer.normalizeArtistKey(parts[0])
            return if (norm.length >= 2) setOf(norm) else emptySet()
        }
        val out = HashSet<String>(parts.size * 2)
        for (part in parts) {
            val norm = TrackKeyNormalizer.normalizeArtistKey(part)
            if (norm.length >= 2) out.add(norm)
        }
        return out
    }

    class Index internal constructor(
        private val localByKey: Map<String, String>,
        private val localByTitleOnly: Map<String, List<IndexedTrackEntry>>,
        private val folderByKey: Map<String, String>,
        private val folderByNormTitle: Map<String, String>,
        private val folderNormalizedNames: List<Pair<String, String>>,
        private val activeDownloadKeys: Set<String>
    ) {
        fun match(artist: String, title: String, durationMs: Long = 0L): LocalMatch {
            if (title.isBlank()) return LocalMatch()

            val normTitle = TrackKeyNormalizer.normalizeTrackTitle(title)
            val normArtist = TrackKeyNormalizer.normalizeArtistKey(artist)
            val key = TrackKeyNormalizer.titleKeyNormalized(normArtist, normTitle)

            // 1. Exact normalized artist + title match in local library
            localByKey[key]?.let { return LocalMatch(localTrackId = it) }

            // 2. Split multi-artist / token overlap match in local library
            val candidates = localByTitleOnly[normTitle].orEmpty()
            if (candidates.isNotEmpty()) {
                val targetTokens = if (normArtist.isBlank()) emptySet() else splitArtistTokens(artist)
                val artistMatched = candidates.firstOrNull { cand ->
                    normArtist.isBlank() ||
                        cand.normArtist.isBlank() ||
                        TrackKeyNormalizer.isArtistMatch(cand.normArtist, normArtist) ||
                        (cand.normAlbumArtist.isNotBlank() && TrackKeyNormalizer.isArtistMatch(cand.normAlbumArtist, normArtist)) ||
                        artistsOverlap(cand.artistTokens, targetTokens)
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

        private fun artistsOverlap(a: Set<String>, b: Set<String>): Boolean {
            if (a.isEmpty() || b.isEmpty()) return false
            return a.any { ta -> b.any { tb -> ta == tb || (ta.length >= 4 && tb.contains(ta)) || (tb.length >= 4 && ta.contains(tb)) } }
        }

        fun isDownloading(artist: String, title: String): Boolean =
            trackKey(artist, title) in activeDownloadKeys
    }
}
