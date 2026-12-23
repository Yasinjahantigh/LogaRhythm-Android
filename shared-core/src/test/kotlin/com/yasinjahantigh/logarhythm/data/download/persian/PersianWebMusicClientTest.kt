package com.yasinjahantigh.logarhythm.data.download.persian

import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersianWebMusicClientTest {

    private val client = PersianWebMusicClient(OkHttpClient())

    @Test
    fun prefers320kbpsOver128kbpsAndExtractsCoverAndPersianTitle() {
        val html = """
            <html>
              <head>
                <meta property="og:image" content="https://alismusic.ir/wp-content/uploads/2025/11/Lenna-Be-Yade-Ghabl.jpg" />
                <title>دانلود آهنگ به یاد قبل از لنا با لینک مستقیم | آلیس موزیک</title>
              </head>
              <body>
                <h1>دانلود آهنگ به یاد قبل از لنا</h1>
                <a href="https://server1.musicdn.ir/Music/L/Lenna/Be.Yade.Ghabl/Lenna.Be.Yade.Ghabl.128.AlisMusic.mp3">128</a>
                <a href="https://server1.musicdn.ir/Music/L/Lenna/Be.Yade.Ghabl/Lenna.Be.Yade.Ghabl.320.AlisMusic.mp3">320</a>
                <a href="https://server1.musicdn.ir/Music/L/Lenna/Be.Yade.Ghabl/Lenna.Be.Yade.Ghabl.320.AlisMusic.mp3">dup</a>
              </body>
            </html>
        """.trimIndent()

        val results = client.parseSiteHtml(
            html = html,
            siteName = "AlisMusic",
            pageUrl = "https://alismusic.ir/alireza-ag-lenna-be-yade-ghabl-music/"
        )

        assertEquals(1, results.size)
        val track = results.first()
        assertEquals(DownloadSource.PERSIAN_WEB, track.source)
        assertEquals(
            "https://server1.musicdn.ir/Music/L/Lenna/Be.Yade.Ghabl/Lenna.Be.Yade.Ghabl.320.AlisMusic.mp3",
            track.url
        )
        assertEquals("https://alismusic.ir/wp-content/uploads/2025/11/Lenna-Be-Yade-Ghabl.jpg", track.thumbnailUrl)
        assertEquals("لنا", track.artist)
        assertEquals("به یاد قبل", track.title)
        assertTrue(track.hasReadyAudio)
    }

    @Test
    fun cleansFilenameSlugWhenNoHeadingPresent() {
        val (artist, title) = client.cleanTrackTitle(
            rawTitle = "",
            mp3Url = "https://cdn.example.ir/Music/Mohsen%20Chavoshi%20-%20Baroon.320.MusicsFa.mp3"
        )
        assertEquals("Mohsen Chavoshi", artist)
        assertEquals("Baroon", title)
    }

    @Test
    fun deduplicatesIdenticalMp3UrlsAcrossQualities() {
        val picked = client.pickBestQualityMp3s(
            listOf(
                "https://host.ir/song.128.mp3",
                "https://host.ir/song.320.mp3",
                "https://host.ir/other.128.mp3",
                "https://host.ir/other.128.mp3"
            )
        )
        assertEquals(
            listOf("https://host.ir/song.320.mp3", "https://host.ir/other.128.mp3"),
            picked
        )
    }

    @Test
    fun ignoresSidebarLinksAndFiltersIrrelevantResults() {
        val searchHtml = """
            <html><body>
              <aside><a href="https://alismusic.ir/unrelated-sidebar-song/">Latest</a></aside>
              <article><h2><a href="https://alismusic.ir/saaren-havva/" rel="bookmark">Saaren - Havva</a></h2></article>
            </body></html>
        """.trimIndent()
        val urls = client.extractCandidatePostUrls(searchHtml, "alismusic.ir")
        assertEquals(listOf("https://alismusic.ir/saaren-havva/"), urls)
    }

    @Test
    fun parsesBingRssAndFiltersNonMusicHosts() {
        val rss = """
            <rss><channel>
              <item><title>YouTube</title><link>https://www.youtube.com/watch?v=abc</link></item>
              <item><title>دانلود آهنگ دونه دونه محسن ابراهیم زاده</title><link>https://musics-fa.com/download-song/3241/</link></item>
              <item><title>دانلود آهنگ دونه دونه</title><link>https://musicdel.ir/single-tracks/1234/</link></item>
              <item><title>Dup host</title><link>https://www.musics-fa.com/other/</link></item>
              <item><title>Wiki</title><link>https://fa.wikipedia.org/wiki/Test</link></item>
            </channel></rss>
        """.trimIndent()

        val parsed = client.parseBingRssUrls(rss)
        val ranked = client.rankAndFilterWebUrls(parsed, maxCount = 5)
        assertEquals(
            listOf(
                "https://musicdel.ir/single-tracks/1234/",
                "https://musics-fa.com/download-song/3241/"
            ),
            ranked
        )
    }

    @Test
    fun unwrapsDuckDuckGoRedirectLinks() {
        val html = """
            <html><body>
              <a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Frozmusic.com%2Fmohsen-ebrahimzadeh-dooneh-dooneh%2F&amp;rut=abc">Result</a>
            </body></html>
        """.trimIndent()

        val parsed = client.parseDuckDuckGoUrls(html)
        assertEquals(listOf("https://rozmusic.com/mohsen-ebrahimzadeh-dooneh-dooneh/"), parsed)
    }

    @Test
    fun normalizesPersianZwnjAndArabicLettersForRelevance() {
        val result = client.parseSiteHtml(
            html = """
                <html>
                  <head><title>دانلود آهنگ دونه دونه از محسن ابراهیم زاده | موزیک‌فا</title></head>
                  <body><a href="https://dls.musics-fa.com/song/Mohsen.Ebrahimzadeh.Dooneh.320.mp3">320</a></body>
                </html>
            """.trimIndent(),
            siteName = "MusicsFa",
            pageUrl = "https://musics-fa.com/song/1/"
        )
        // Query with ZWNJ + Arabic ي should still match Persian space + ی on page.
        val filtered = client.filterByQueryRelevance("محسن ابراهیم\u200cزاده دونه دونه", result)
        assertEquals(1, filtered.size)
        assertEquals("دونه دونه", filtered.first().title)
        assertEquals("محسن ابراهیم زاده", filtered.first().artist)
    }
}
