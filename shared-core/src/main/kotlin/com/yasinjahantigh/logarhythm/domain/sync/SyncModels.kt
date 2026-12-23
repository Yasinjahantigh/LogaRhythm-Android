package com.yasinjahantigh.logarhythm.domain.sync

import com.yasinjahantigh.logarhythm.domain.model.Lyrics
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

enum class SyncPlatform(val raw: String) {
    ANDROID("android"),
    WINDOWS("windows"),
    MACOS("macos"),
    LINUX("linux"),
    WEB("web"),
    UNKNOWN("unknown");

    val isDesktop: Boolean get() = this == WINDOWS || this == MACOS || this == LINUX

    companion object {
        fun fromRaw(raw: String?): SyncPlatform =
            entries.firstOrNull { it.raw.equals(raw?.trim(), ignoreCase = true) } ?: UNKNOWN
    }
}

/** Preferred metadata catalog when resolving missing peer tracks for download. */
enum class SyncCatalogSource(val raw: String) {
    AUTO_ITUNES_FIRST("auto"),
    ITUNES("itunes"),
    DEEZER("deezer");

    companion object {
        fun fromRaw(raw: String?): SyncCatalogSource =
            entries.firstOrNull { it.raw.equals(raw?.trim(), ignoreCase = true) } ?: AUTO_ITUNES_FIRST
    }
}

data class SyncListeningState(
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val updatedAtMs: Long = 0L,
    val artworkUrl: String = "",
    val queue: List<SyncJamTrack> = emptyList(),
    val queueIndex: Int = 0,
    val queueOffset: Int = 0
) {
    /** Estimates live playback position for an actively playing peer track. */
    fun estimatedPositionMs(nowMs: Long = System.currentTimeMillis()): Long {
        if (!isPlaying || updatedAtMs <= 0L) return positionMs.coerceAtLeast(0L)
        val elapsed = (nowMs - updatedAtMs).coerceIn(0L, 600_000L)
        val estimated = positionMs + elapsed
        return if (durationMs > 0L) estimated.coerceIn(0L, durationMs) else estimated
    }

    /** True if the peer updated this playback state recently (within 20 minutes). */
    fun isRecent(nowMs: Long = System.currentTimeMillis()): Boolean =
        updatedAtMs > 0L && (nowMs - updatedAtMs) in 0L..RECENT_WINDOW_MS

    companion object {
        const val RECENT_WINDOW_MS = 20L * 60L * 1000L
    }
}

data class SyncListeningHistoryEntry(
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val playedAtMs: Long = 0L,
    val artworkUrl: String = ""
)

data class SyncPlayEventDto(
    val sourceDeviceId: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val timestamp: Long,
    val listenedMs: Long,
    val skipped: Boolean = false
)

data class SyncRemoteCommand(
    val commandId: String,
    val fromDeviceId: String,
    val fromDeviceName: String,
    val targetDeviceId: String,
    val command: String,
    val positionMs: Long = 0L,
    val track: SyncJamTrack? = null,
    val createdAtMs: Long = 0L,
    val attemptCount: Int = 0
) {
    val id: String get() = commandId
}

data class SyncedTrackRef(
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val isFavorite: Boolean = false,
    val mood: String = "",
    val vibe: String = "",
    val entityId: String? = null,
    val revision: Long? = null,
    val cursor: Long? = null
)

data class SyncedPlaylistRef(
    val name: String,
    val tracks: List<SyncedTrackRef> = emptyList(),
    val entityId: String? = null,
    val revision: Long? = null,
    val cursor: Long? = null
)

data class SyncDeviceSnapshot(
    val deviceId: String,
    val deviceName: String,
    val platform: SyncPlatform,
    val appVersion: String = "",
    val joinedAtMs: Long = 0L,
    val lastSeenAtMs: Long = 0L,
    val listeningState: SyncListeningState? = null,
    val recentHistory: List<SyncListeningHistoryEntry> = emptyList(),
    val playEvents: List<SyncPlayEventDto> = emptyList(),
    val tracks: List<SyncedTrackRef> = emptyList(),
    val playlists: List<SyncedPlaylistRef> = emptyList(),
    val favorites: List<SyncedTrackRef> = emptyList()
)

data class SyncRoomSnapshot(
    val roomId: String,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val devices: List<SyncDeviceSnapshot> = emptyList()
)

data class ExistingMusicFolder(
    val uri: String,
    val displayName: String
)

data class SyncPreferences(
    val roomId: String? = null,
    val deviceName: String = "",
    val syncListeningState: Boolean = true,
    val syncLibraryTracks: Boolean = true,
    val syncPlaylists: Boolean = true,
    val autoSyncForeground: Boolean = true,
    val backgroundSyncKeepAlive: Boolean = false,
    val lyricsCrowdsourceEnabled: Boolean = true,
    val preferredCatalog: SyncCatalogSource = SyncCatalogSource.AUTO_ITUNES_FIRST,
    val customServerBaseUrl: String? = null,
    val existingMusicFolders: List<ExistingMusicFolder> = emptyList(),
    val lastSyncedAtMs: Long = 0L,
    val accountId: String? = null,
    val recoveryCodePreview: String? = null,
    val accountEmail: String? = null,
    val lastAccountSyncAtMs: Long = 0L,
    val accountUsername: String? = null,
    val accountDisplayName: String? = null,
    val accountAvatarColor: String? = null,
    val accountBio: String? = null,
    val accountHasPassword: Boolean = false
) {
    val isPaired: Boolean get() = !roomId.isNullOrBlank()
    val hasAccount: Boolean get() = !accountId.isNullOrBlank()
}

enum class SyncConnectionState {
    UNPAIRED,
    CONNECTING,
    CONNECTED,
    DEGRADED,
    DISCONNECTED
}

data class SyncAccountSession(
    val accountId: String,
    val recoveryCode: String = "",
    val authToken: String = "",
    val optionalEmail: String = "",
    val createdAtMs: Long = 0L,
    val username: String = "",
    val displayName: String = "",
    val avatarColor: String = "#D6B36E",
    val bio: String = "",
    val hasPassword: Boolean = false
)

data class SyncAccountDevice(
    val id: String,
    val deviceId: String,
    val deviceName: String,
    val platform: String,
    val createdAtMs: Long = 0L,
    val lastSeenMs: Long = 0L,
    val isCurrent: Boolean = false
)

data class SyncAccountSummary(
    val playlistsCount: Int = 0,
    val favoritesCount: Int = 0,
    val playEventsCount: Int = 0,
    val trackTagsCount: Int = 0,
    val devicesCount: Int = 0
)

data class SyncAccountProfileDetails(
    val session: SyncAccountSession,
    val summary: SyncAccountSummary,
    val devices: List<SyncAccountDevice>
)

data class SyncQuickLoginCode(
    val code: String,
    val expiresAtMs: Long
)

data class SyncTrackTagRef(
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val mood: String = "",
    val vibe: String = "",
    val updatedAtMs: Long = 0L
)

data class SyncAccountDelta(
    val serverTimeMs: Long = 0L,
    val playlists: List<SyncedPlaylistRef> = emptyList(),
    val favorites: List<SyncedTrackRef> = emptyList(),
    val playEvents: List<SyncPlayEventDto> = emptyList(),
    val trackTags: List<SyncTrackTagRef> = emptyList(),
    val deletedPlaylists: List<String> = emptyList(),
    val deletedFavorites: List<String> = emptyList(),
    val hasMoreEvents: Boolean = false,
    val summary: SyncAccountSummary? = null
)

data class CrowdsourcedLyricsEntry(
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val lrcContent: String,
    val synced: Boolean = true,
    val contributorCount: Int = 1
)

data class SyncTrackDiffItem(
    val key: String,
    val track: SyncedTrackRef,
    val fromDeviceName: String,
    val fromPlatform: SyncPlatform,
    val isOwnedLocally: Boolean,
    val matchedLocalTrackId: String? = null,
    val matchedFolderName: String? = null,
    val isDownloading: Boolean = false
)

enum class SyncErrorKind {
    NETWORK,
    ENDPOINT_NOT_DEPLOYED,
    INVALID_CODE,
    UNAUTHORIZED,
    ROOM_FULL,
    REVISION_CONFLICT,
    ENTITY_DELETED,
    INVALID_INPUT,
    SERVER_ERROR
}

/**
 * Cross-platform QR / deep-link pairing payload.
 * Supports:
 * - `logarhythm://sync?v=1&code=K7M9-P4X2` (preferred 10-min single-use code)
 * - `logarhythm://sync?v=1&room=<hex>&token=<secret>`
 * - Raw 8-character pair code (`K7M9-P4X2` or `K7M9P4X2`)
 */
data class SyncPairingPayload(
    val code: String? = null,
    val roomId: String? = null,
    val token: String? = null,
    val baseUrl: String? = null
) {
    val isValid: Boolean
        get() = !code.isNullOrBlank() || (!roomId.isNullOrBlank() && !token.isNullOrBlank())

    companion object {
        private val CODE_REGEX = Regex("""^[A-Z0-9]{8}$""")
        private val ROOM_REGEX = Regex("""^[0-9a-fA-F]{16,64}$""")

        fun formatCode(raw: String): String {
            val clean = raw.uppercase().replace(Regex("""[^A-Z0-9]"""), "")
            return if (clean.length == 8) "${clean.substring(0, 4)}-${clean.substring(4)}" else clean
        }

        fun buildQrUri(pairCode: String, customBaseUrl: String? = null): String {
            val formatted = formatCode(pairCode)
            val sb = StringBuilder("logarhythm://sync?v=1&code=")
            sb.append(URLEncoder.encode(formatted, "UTF-8"))
            val cleanBase = customBaseUrl?.trim()?.trimEnd('/')
            if (!cleanBase.isNullOrBlank() && cleanBase.startsWith("https://")) {
                sb.append("&base=").append(URLEncoder.encode(cleanBase, "UTF-8"))
            }
            return sb.toString()
        }

        fun parse(rawInput: String): SyncPairingPayload? {
            val trimmed = rawInput.trim()
            if (trimmed.isBlank()) return null

            // Direct URI form: logarhythm://sync?...
            if (trimmed.startsWith("logarhythm://", ignoreCase = true)) {
                val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
                if (!uri.host.equals("sync", ignoreCase = true)) return null
                val params = parseQuery(uri.rawQuery.orEmpty())
                val code = params["code"]?.let(::extractValidCode)
                val room = params["room"]?.trim()?.takeIf { ROOM_REGEX.matches(it) }
                val token = params["token"]?.trim()?.takeIf { it.length in 16..128 }
                val base = params["base"]?.trim()?.trimEnd('/')
                    ?.takeIf { it.startsWith("https://") && it.length <= 200 }
                val payload = SyncPairingPayload(code = code, roomId = room, token = token, baseUrl = base)
                return payload.takeIf { it.isValid }
            }

            // Raw 8-char code (e.g. "K7M9-P4X2" or "k7m9p4x2")
            val code = extractValidCode(trimmed)
            if (code != null) {
                return SyncPairingPayload(code = code)
            }
            return null
        }

        private fun extractValidCode(raw: String): String? {
            val cleaned = raw.uppercase().replace(Regex("""[^A-Z0-9]"""), "")
            return if (CODE_REGEX.matches(cleaned)) formatCode(cleaned) else null
        }

        private fun parseQuery(rawQuery: String): Map<String, String> {
            if (rawQuery.isBlank()) return emptyMap()
            val out = LinkedHashMap<String, String>()
            for (part in rawQuery.split('&')) {
                val eq = part.indexOf('=')
                if (eq <= 0) continue
                val key = runCatching { URLDecoder.decode(part.substring(0, eq), "UTF-8") }.getOrNull() ?: continue
                val value = runCatching { URLDecoder.decode(part.substring(eq + 1), "UTF-8") }.getOrNull() ?: continue
                out[key] = value
            }
            return out
        }
    }
}

enum class SyncJamRole {
    NONE,
    HOST,
    LISTENER
}

data class SyncJamTrack(
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkUrl: String = ""
) {
    fun toTrackRef(): SyncedTrackRef = SyncedTrackRef(
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs
    )
}

/**
 * Shared Live Jam state hosted in Cloudflare KV (`sync_jam:<roomId>`).
 * Listeners estimate the exact current playback position by compensating the clock offset
 * between local device time and Worker `serverTimeMs`.
 */
data class SyncJamSession(
    val roomId: String,
    val hostDeviceId: String,
    val hostDeviceName: String,
    val hostPlatform: SyncPlatform = SyncPlatform.UNKNOWN,
    val track: SyncJamTrack,
    val queue: List<SyncJamTrack> = emptyList(),
    val queueIndex: Int = 0,
    val queueOffset: Int = 0,
    val isPlaying: Boolean,
    val positionMs: Long,
    val playbackSpeed: Float = 1.0f,
    val serverTimeMs: Long,
    val rev: Long = 0L
) {
    fun expectedPositionMs(nowServerMs: Long): Long {
        if (!isPlaying) return positionMs.coerceAtLeast(0L)
        val elapsed = (nowServerMs - serverTimeMs).coerceIn(0L, 10L * 60L * 1000L)
        val speed = playbackSpeed.coerceIn(0.5f, 2.0f)
        val est = positionMs + (elapsed * speed).toLong()
        return if (track.durationMs > 0L) est.coerceIn(0L, track.durationMs) else est.coerceAtLeast(0L)
    }

    fun isActive(nowServerMs: Long, maxAgeMs: Long = 45L * 60L * 1000L): Boolean {
        return serverTimeMs > 0L &&
            nowServerMs >= serverTimeMs &&
            nowServerMs - serverTimeMs <= maxAgeMs
    }
}

/** Cover + synced lyrics display for a Live Jam listener when the host's track is not in local library. */
data class JamFallbackDisplay(
    val track: SyncJamTrack,
    val artworkUrl: String? = null,
    val lyrics: Lyrics? = null,
    val isLoading: Boolean = false
)

data class LyricsRequestResult(
    val status: String,
    val requestCount: Int
)

