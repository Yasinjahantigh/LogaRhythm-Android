package com.yasinjahantigh.logarhythm.domain.sync

import com.yasinjahantigh.logarhythm.data.lyrics.LyricsCircuitBreaker
import com.yasinjahantigh.logarhythm.data.lyrics.LyricsSearchResult
import com.yasinjahantigh.logarhythm.data.lyrics.OnlineLyricsSearchEngine
import com.yasinjahantigh.logarhythm.data.lyrics.OnlineLyricsSource
import com.yasinjahantigh.logarhythm.data.sync.SyncApiClient
import com.yasinjahantigh.logarhythm.data.sync.SyncApiResult
import com.yasinjahantigh.logarhythm.domain.lyrics.LrcParser
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsQuery
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSourceStatus
import com.yasinjahantigh.logarhythm.domain.model.LyricLine
import com.yasinjahantigh.logarhythm.domain.model.LyricWord
import com.yasinjahantigh.logarhythm.domain.model.Lyrics
import com.yasinjahantigh.logarhythm.domain.model.LyricsCandidate
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamSession
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack
import com.yasinjahantigh.logarhythm.domain.playback.QueueOrder
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedCoreSyncTest {

    @Test
    fun `SyncApiClient resolves Windows platform and custom worker URL`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse().setBody(
                    """
                    {
                      "roomId": "abcdef1234567890",
                      "roomSecret": "secret-token-value-1234",
                      "pairCode": "K7M9-P4X2",
                      "pairCodeExpiresAtMs": 9999999999999,
                      "serverTimeMs": 1700000000000,
                      "room": {
                        "roomId": "abcdef1234567890",
                        "createdAtMs": 1700000000000,
                        "updatedAtMs": 1700000000000,
                        "devices": []
                      }
                    }
                    """.trimIndent()
                )
            )
            val api = SyncApiClient(
                baseClient = OkHttpClient(),
                platform = SyncPlatform.WINDOWS,
                defaultAppVersion = "2.2.0",
                defaultHitEndpoint = "https://logarhythm-installs.yasinjahantigh.workers.dev/hit"
            )
            assertEquals(
                "https://logarhythm-installs.yasinjahantigh.workers.dev",
                api.resolveBaseUrl(null)
            )
            val res = api.createRoom(
                baseUrl = server.url("/").toString().trimEnd('/'),
                deviceId = "win-dev-1",
                deviceName = "My Windows PC",
                appVersion = "2.2.0"
            )
            assertTrue(res is SyncApiResult.Success)
            val recorded = server.takeRequest()
            val sentBody = recorded.body.readUtf8()
            assertTrue(sentBody.contains("\"platform\":\"windows\""))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `SyncTrackMatcher and TrackKeyNormalizer match Persian half-spaces and artists`() {
        val owned = listOf(
            Track(
                id = "desktop:1",
                title = "گل یخ",
                artist = "کورش یغمایی",
                album = "آلبوم",
                durationMs = 240_000L,
                artworkUri = null,
                sourceType = SourceType.LOCAL,
                uri = "file:///music/gole_yakh.mp3"
            )
        )
        val index = SyncTrackMatcher.buildIndex(owned)
        val matched = index.match(artist = "کورش یغمایی", title = "گل\u200Cیخ")
        assertTrue(matched.isOwned)
        assertEquals("desktop:1", matched.localTrackId)
    }

    @Test
    fun `SyncTrackMatcher buildIndexFromRefs matches multi-artist and duration`() {
        val refs = listOf(
            SyncedTrackRef(title = "Blinding Lights", artist = "The Weeknd feat. Daft Punk", durationMs = 200_000L)
        )
        val idx = SyncTrackMatcher.buildIndexFromRefs(refs)
        assertTrue(idx.match("The Weeknd", "Blinding Lights", 201_000L).isOwned)
        assertTrue(idx.match("Different Artist", "Blinding Lights", 202_000L).isOwned)
        assertFalse(idx.match("Other", "Other Song", 200_000L).isOwned)
    }

    @Test
    fun `artist tokenization splits standalone x but not x inside a name`() {
        assertEquals(setOf("alex turner"), SyncTrackMatcher.splitArtistTokens("Alex Turner"))
        assertEquals(setOf("artist a", "artist b"), SyncTrackMatcher.splitArtistTokens("Artist A x Artist B"))
    }

    @Test
    fun `Jam session rejects timestamps too far in future`() {
        val jam = SyncJamSession(
            roomId = "room",
            hostDeviceId = "host",
            hostDeviceName = "Host",
            track = SyncJamTrack(title = "Song", artist = "Artist"),
            isPlaying = true,
            positionMs = 1_000L,
            serverTimeMs = 10_000_000L
        )
        assertFalse(jam.isActive(nowServerMs = 9_000_000L))
        assertFalse(jam.isActive(nowServerMs = 9_300_000L))
        assertTrue(jam.isActive(nowServerMs = 10_000_000L))
        assertTrue(jam.isActive(nowServerMs = 10_060_000L))
    }

    @Test
    fun `SyncRoomDiff resolveTrackTagMerge is non-destructive and respects newer timestamps`() {
        // Blank local fields get filled regardless of timestamp
        val filled = SyncRoomDiff.resolveTrackTagMerge(
            localMood = "",
            localVibe = "Chill",
            localDateModified = 5000L,
            incoming = SyncTrackTagRef(title = "T", artist = "A", mood = "Melancholic", vibe = "Upbeat", updatedAtMs = 1000L)
        )
        assertEquals("Melancholic" to "Chill", filled)

        // Newer timestamp overwrites existing non-blank field
        val overwritten = SyncRoomDiff.resolveTrackTagMerge(
            localMood = "Happy",
            localVibe = "Chill",
            localDateModified = 1000L,
            incoming = SyncTrackTagRef(title = "T", artist = "A", mood = "Energetic", vibe = "", updatedAtMs = 5000L)
        )
        assertEquals("Energetic" to "Chill", overwritten)

        // Older timestamp does NOT overwrite existing non-blank field
        val skipped = SyncRoomDiff.resolveTrackTagMerge(
            localMood = "Happy",
            localVibe = "Chill",
            localDateModified = 5000L,
            incoming = SyncTrackTagRef(title = "T", artist = "A", mood = "Sad", vibe = "Dark", updatedAtMs = 1000L)
        )
        assertNull(skipped)
    }

    @Test
    fun `LrcParser fast path and enhanced word formatting round-trip`() {
        val raw = "[00:10.50]First line\n[01:05.20]Second line"
        val parsed = LrcParser.parse(raw)
        assertTrue(parsed.isSynced)
        assertEquals(2, parsed.lines.size)
        assertEquals(10_500L, parsed.lines[0].timestampMs)
        assertEquals(65_200L, parsed.lines[1].timestampMs)
        assertEquals(raw, LrcParser.format(parsed))

        val withWords = Lyrics(
            lines = listOf(
                LyricLine(
                    timestampMs = 12_000L,
                    text = "Hello world",
                    words = listOf(LyricWord(12_000L, "Hello "), LyricWord(12_500L, "world"))
                )
            ),
            isSynced = true
        )
        val formattedWords = LrcParser.format(withWords)
        assertEquals("[00:12.00]<00:12.00>Hello <00:12.50>world", formattedWords)
        val reparsed = LrcParser.parse(formattedWords)
        assertEquals(2, reparsed.lines.single().words.size)
        assertEquals("Hello world", reparsed.lines.single().text)
    }

    @Test
    fun `OnlineLyricsSearchEngine filters mismatched durations and respects circuit breaker`() = runTest {
        val breaker = LyricsCircuitBreaker()
        val engine = OnlineLyricsSearchEngine(breaker)
        val badDurationSource = object : OnlineLyricsSource {
            override val id = "bad"
            override val displayName = "Bad"
            override suspend fun search(query: LyricsQuery): LyricsSearchResult {
                val lines = listOf(
                    LyricLine(10_000L, "a"),
                    LyricLine(20_000L, "b"),
                    LyricLine(400_000L, "c") // way past 180s song
                )
                return LyricsSearchResult(
                    candidates = listOf(
                        LyricsCandidate(
                            id = "1",
                            trackName = "Song",
                            artistName = "Artist",
                            albumName = "",
                            durationMs = 400_000L,
                            isSynced = true,
                            sourceName = "Bad",
                            lyrics = Lyrics(lines = lines, isSynced = true),
                            providerId = "bad"
                        )
                    )
                )
            }
        }
        val goodSource = object : OnlineLyricsSource {
            override val id = "good"
            override val displayName = "Good"
            override suspend fun search(query: LyricsQuery): LyricsSearchResult {
                val lines = listOf(
                    LyricLine(10_000L, "a"),
                    LyricLine(50_000L, "b"),
                    LyricLine(150_000L, "c")
                )
                return LyricsSearchResult(
                    candidates = listOf(
                        LyricsCandidate(
                            id = "2",
                            trackName = "Song",
                            artistName = "Artist",
                            albumName = "",
                            durationMs = 180_000L,
                            isSynced = true,
                            sourceName = "Good",
                            lyrics = Lyrics(lines = lines, isSynced = true),
                            providerId = "good"
                        )
                    )
                )
            }
        }
        val best = engine.findBestMatch(
            providers = listOf(badDurationSource, goodSource),
            query = LyricsQuery("Song", "Artist", durationMs = 180_000L)
        )
        assertEquals("good", best?.providerId)
    }

    @Test
    fun `OnlineLyricsSearchEngine prefers confident provider synced lyrics over community synced`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            // Both the best-match lookup and the candidate search hit the worker, so queue one
            // response per request instead of letting the second call wait for its read timeout.
            val communityBody = """
                {"found":true,"title":"Song","artist":"Artist","album":"","durationMs":180000,
                 "lrcContent":"[00:10.00]Community line one\n[00:20.00]Community line two",
                 "synced":true,"contributorCount":2}
            """.trimIndent()
            server.enqueue(MockResponse().setBody(communityBody))
            server.enqueue(MockResponse().setBody(communityBody))
            val api = SyncApiClient(
                baseClient = OkHttpClient(),
                platform = SyncPlatform.ANDROID,
                defaultAppVersion = "3.0.0",
                defaultHitEndpoint = server.url("/").toString()
            )
            val engine = OnlineLyricsSearchEngine(LyricsCircuitBreaker(), api)
            val providerSource = object : OnlineLyricsSource {
                override val id = "lrclib"
                override val displayName = "LRCLIB"
                override suspend fun search(query: LyricsQuery) = LyricsSearchResult(
                    candidates = listOf(
                        LyricsCandidate(
                            id = "p1",
                            trackName = "Song",
                            artistName = "Artist",
                            durationMs = 180_000L,
                            isSynced = true,
                            sourceName = "LRCLIB",
                            lyrics = Lyrics(
                                lines = listOf(
                                    LyricLine(10_000L, "Provider line one"),
                                    LyricLine(20_000L, "Provider line two")
                                ),
                                isSynced = true
                            ),
                            providerId = "lrclib"
                        )
                    )
                )
            }

            val best = engine.findBestMatch(
                providers = listOf(providerSource),
                query = LyricsQuery("Song", "Artist", durationMs = 180_000L),
                crowdsourceBaseUrl = server.url("/").toString().trimEnd('/')
            )
            assertEquals("lrclib", best?.providerId)
            assertEquals(listOf("Provider line one", "Provider line two"), best?.lyrics?.lines?.map { it.text })
            assertEquals("lrclib", best?.candidates?.firstOrNull()?.providerId)
            assertTrue(best?.candidates?.any { it.providerId == "community" } == true)

            val candidates = engine.searchCandidates(
                providers = listOf(providerSource),
                query = LyricsQuery("Song", "Artist", durationMs = 180_000L),
                crowdsourceBaseUrl = server.url("/").toString().trimEnd('/')
            )
            assertEquals("lrclib", candidates.firstOrNull()?.providerId)
            assertEquals(listOf("lrclib", "community"), candidates.take(2).map { it.providerId })
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `OnlineLyricsSearchEngine keeps synced provider lyrics over plain community text`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            val communityBody = """
                {"found":true,"title":"Song","artist":"Artist","album":"","durationMs":180000,
                 "lrcContent":"Community line one\nCommunity line two",
                 "synced":false,"contributorCount":1}
            """.trimIndent()
            server.enqueue(MockResponse().setBody(communityBody))
            val api = SyncApiClient(
                baseClient = OkHttpClient(),
                platform = SyncPlatform.ANDROID,
                defaultAppVersion = "3.0.0",
                defaultHitEndpoint = server.url("/").toString()
            )
            val engine = OnlineLyricsSearchEngine(LyricsCircuitBreaker(), api)
            val providerSource = object : OnlineLyricsSource {
                override val id = "lrclib"
                override val displayName = "LRCLIB"
                override suspend fun search(query: LyricsQuery) = LyricsSearchResult(
                    candidates = listOf(
                        LyricsCandidate(
                            id = "p1",
                            trackName = "Song",
                            artistName = "Artist",
                            durationMs = 180_000L,
                            isSynced = true,
                            sourceName = "LRCLIB",
                            lyrics = Lyrics(
                                lines = listOf(
                                    LyricLine(10_000L, "Provider line one"),
                                    LyricLine(20_000L, "Provider line two")
                                ),
                                isSynced = true
                            ),
                            providerId = "lrclib"
                        )
                    )
                )
            }

            val best = engine.findBestMatch(
                providers = listOf(providerSource),
                query = LyricsQuery("Song", "Artist", durationMs = 180_000L),
                crowdsourceBaseUrl = server.url("/").toString().trimEnd('/')
            )
            assertEquals("lrclib", best?.providerId)
            assertTrue(best?.lyrics?.isSynced == true)
            assertTrue(best?.candidates?.any { it.providerId == "community" } == true)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `OnlineLyricsSearchEngine rejects mismatched community lyrics and keeps provider result`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse().setBody(
                    """
                    {"found":true,"title":"Completely Different","artist":"Someone Else","album":"","durationMs":180000,
                     "lrcContent":"[00:10.00]Wrong line one\n[00:20.00]Wrong line two","synced":true,"contributorCount":9}
                    """.trimIndent()
                )
            )
            val api = SyncApiClient(
                baseClient = OkHttpClient(),
                platform = SyncPlatform.ANDROID,
                defaultAppVersion = "3.0.0",
                defaultHitEndpoint = server.url("/").toString()
            )
            val engine = OnlineLyricsSearchEngine(LyricsCircuitBreaker(), api)
            val providerSource = object : OnlineLyricsSource {
                override val id = "lrclib"
                override val displayName = "LRCLIB"
                override suspend fun search(query: LyricsQuery) = LyricsSearchResult(
                    candidates = listOf(
                        LyricsCandidate(
                            id = "p1",
                            trackName = "Song",
                            artistName = "Artist",
                            durationMs = 180_000L,
                            isSynced = true,
                            sourceName = "LRCLIB",
                            lyrics = Lyrics(
                                lines = listOf(
                                    LyricLine(10_000L, "Provider line one"),
                                    LyricLine(20_000L, "Provider line two")
                                ),
                                isSynced = true
                            ),
                            providerId = "lrclib"
                        )
                    )
                )
            }

            val best = engine.findBestMatch(
                providers = listOf(providerSource),
                query = LyricsQuery("Song", "Artist", durationMs = 180_000L),
                crowdsourceBaseUrl = server.url("/").toString().trimEnd('/')
            )
            assertEquals("lrclib", best?.providerId)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `QueueOrder shuffleUpcoming preserves played prefix`() {
        val visible = listOf("a", "b", "c", "d", "e")
        val original = listOf("a", "b", "c", "d", "e")
        val shuffled = QueueOrder.shuffleUpcoming(visible, original, "b", 1, shuffle = true)
        assertEquals(listOf("a", "b"), shuffled.take(2))
        assertEquals(original.sorted(), shuffled.sorted())
    }
}
