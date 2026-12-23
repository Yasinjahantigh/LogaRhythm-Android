package com.yasinjahantigh.logarhythm.data.download.persian

import com.yasinjahantigh.logarhythm.core.logging.SharedLog
import com.yasinjahantigh.logarhythm.domain.model.DownloadResultKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Clean concurrent client for curated Iranian music websites (WordPress-based).
 * Discovers full-length MP3 downloads (preferring 320kbps over 128kbps), extracts cover art
 * from `og:image`/`twitter:image`, and strips Persian boilerplate from titles.
 */
@Singleton
class PersianWebMusicClient @Inject constructor(
    baseClient: OkHttpClient
) {
    private val client = baseClient.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun search(query: String, limit: Int = 15): List<DownloadSearchResult> =
        withContext(Dispatchers.IO) {
            val term = query.trim()
            if (term.isBlank()) return@withContext emptyList()
            val encoded = URLEncoder.encode(term, Charsets.UTF_8.name())

            val (curatedResults, webResults) = coroutineScope {
                val curatedDeferred = async {
                    coroutineScope {
                        SITES.map { site ->
                            async {
                                withTimeoutOrNull(SITE_TIMEOUT_MS) {
                                    searchSite(site, encoded)
                                }.orEmpty()
                            }
                        }.awaitAll().flatten()
                    }
                }
                val webDeferred = async {
                    withTimeoutOrNull(WEB_TOTAL_TIMEOUT_MS) {
                        searchOpenWeb(term)
                    }.orEmpty()
                }
                curatedDeferred.await() to webDeferred.await()
            }

            // Combine curated + open-web discovered MP3s, deduplicating by normalized URL
            val flattened = (curatedResults + webResults)
                .distinctBy { normalizeUrlKey(it.url) }
            filterByQueryRelevance(term, flattened)
                .take(limit.coerceIn(1, 40))
        }

    /**
     * Searches the open web (Bing RSS + DuckDuckGo HTML concurrently) for download pages,
     * filters & ranks promising music hosts, opens the top pages in parallel, and extracts
     * direct MP3 download URLs using the same quality-aware parser as curated sites.
     */
    private suspend fun searchOpenWeb(term: String): List<DownloadSearchResult> {
        val searchQuery = buildWebSearchQuery(term)
        val encodedWebQuery = URLEncoder.encode(searchQuery, Charsets.UTF_8.name())

        val rawUrls = coroutineScope {
            val bingDeferred = async {
                withTimeoutOrNull(WEB_SEARCH_TIMEOUT_MS) {
                    val xml = fetchHtml("https://www.bing.com/search?format=rss&count=12&q=$encodedWebQuery")
                        ?: return@withTimeoutOrNull emptyList()
                    parseBingRssUrls(xml)
                }.orEmpty()
            }
            val ddgDeferred = async {
                withTimeoutOrNull(WEB_SEARCH_TIMEOUT_MS) {
                    val html = fetchHtml("https://html.duckduckgo.com/html/?q=$encodedWebQuery")
                        ?: return@withTimeoutOrNull emptyList()
                    parseDuckDuckGoUrls(html)
                }.orEmpty()
            }
            (bingDeferred.await() + ddgDeferred.await()).distinct()
        }

        val candidatePages = rankAndFilterWebUrls(rawUrls, maxCount = MAX_WEB_PAGES)
        if (candidatePages.isEmpty()) return emptyList()

        return coroutineScope {
            candidatePages.map { pageUrl ->
                async {
                    withTimeoutOrNull(WEB_PAGE_TIMEOUT_MS) {
                        // Direct MP3 link returned by search engine
                        if (pageUrl.substringBefore('?').endsWith(".mp3", ignoreCase = true)) {
                            val (artist, title) = cleanTrackTitle("", pageUrl)
                            val siteName = extractSiteName(pageUrl)
                            val safeId = "pw_${pageUrl.lowercase(Locale.ROOT).hashCode().toUInt()}"
                            return@withTimeoutOrNull listOf(
                                DownloadSearchResult(
                                    id = safeId,
                                    title = title,
                                    artist = artist,
                                    source = DownloadSource.PERSIAN_WEB,
                                    url = pageUrl,
                                    durationMs = 0L,
                                    thumbnailUrl = null,
                                    kind = DownloadResultKind.TRACK,
                                    album = siteName,
                                    hasReadyAudio = true
                                )
                            )
                        }
                        val html = fetchHtml(pageUrl) ?: return@withTimeoutOrNull emptyList()
                        parseSiteHtml(html, extractSiteName(pageUrl), pageUrl)
                    }.orEmpty()
                }
            }.awaitAll().flatten()
        }
    }

    internal fun buildWebSearchQuery(term: String): String {
        val cleaned = term.trim()
        val hasPersian = cleaned.any { it in '\u0600'..'\u06FF' }
        val lower = cleaned.lowercase(Locale.ROOT)
        return if (hasPersian) {
            val prefix = if (lower.contains("دانلود") || lower.contains("آهنگ") || lower.contains("موزیک")) "" else "دانلود آهنگ "
            val suffix = if (lower.contains("mp3")) "" else " mp3"
            "$prefix$cleaned$suffix".trim()
        } else {
            val suffix = if (lower.contains("mp3")) "" else " download mp3"
            "$cleaned$suffix".trim()
        }
    }

    internal fun parseBingRssUrls(xml: String): List<String> {
        val seen = linkedSetOf<String>()
        for (itemMatch in RSS_ITEM_REGEX.findAll(xml)) {
            val link = RSS_LINK_REGEX.find(itemMatch.groupValues[1])
                ?.groupValues?.getOrNull(1)
                ?.let(::decodeEntities)
                ?.trim()
            if (!link.isNullOrBlank() && link.startsWith("http", ignoreCase = true)) {
                seen += link
            }
        }
        return seen.toList()
    }

    internal fun parseDuckDuckGoUrls(html: String): List<String> {
        val seen = linkedSetOf<String>()
        for (match in DDG_LINK_REGEX.findAll(html)) {
            val raw = decodeEntities(match.groupValues[1])
            val resolved = if (raw.contains("uddg=")) {
                val encoded = raw.substringAfter("uddg=").substringBefore('&')
                runCatching { URLDecoder.decode(encoded, Charsets.UTF_8.name()) }.getOrNull().orEmpty()
            } else {
                raw
            }
            if (resolved.startsWith("http", ignoreCase = true)) {
                seen += resolved
            }
        }
        return seen.toList()
    }

    internal fun rankAndFilterWebUrls(urls: List<String>, maxCount: Int = MAX_WEB_PAGES): List<String> {
        val scored = urls.mapNotNull { url ->
            val host = extractHost(url) ?: return@mapNotNull null
            if (BLOCKED_WEB_HOSTS.any { blocked -> host == blocked || host.endsWith(".$blocked") }) {
                return@mapNotNull null
            }
            if (url.contains("duckduckgo.com", ignoreCase = true) || url.contains("bing.com", ignoreCase = true)) {
                return@mapNotNull null
            }
            if (NON_AUDIO_DOC_REGEX.containsMatchIn(url)) return@mapNotNull null

            val score = scoreMusicHost(host, url)
            Triple(url, host, score)
        }.sortedByDescending { it.third }

        // Keep at most one page per host so we cover diverse music sites quickly.
        val perHost = linkedMapOf<String, String>()
        for ((url, host, _) in scored) {
            if (!perHost.containsKey(host)) {
                perHost[host] = url
                if (perHost.size >= maxCount) break
            }
        }
        return perHost.values.toList()
    }

    private fun scoreMusicHost(host: String, url: String): Int {
        var score = 0
        if (url.substringBefore('?').endsWith(".mp3", ignoreCase = true)) score += 10
        if (PREFERRED_MUSIC_HINTS.any { host.contains(it) }) score += 5
        if (host.endsWith(".ir")) score += 3
        if (url.contains("download", ignoreCase = true) || url.contains("music", ignoreCase = true) || url.contains("ahang", ignoreCase = true)) {
            score += 2
        }
        return score
    }

    private fun extractHost(url: String): String? {
        val match = HOST_ONLY_REGEX.find(url) ?: return null
        return match.groupValues[1].lowercase(Locale.ROOT).removePrefix("www.")
    }

    private fun extractSiteName(url: String): String {
        val host = extractHost(url) ?: return "Web"
        val base = host.substringBefore('.')
        return base.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
    }

    private suspend fun searchSite(site: MusicSite, encodedQuery: String): List<DownloadSearchResult> {
        val searchUrl = "https://${site.host}/?s=$encodedQuery"
        val searchHtml = fetchHtml(searchUrl) ?: return emptyList()

        val direct = parseSiteHtml(searchHtml, site.name, searchUrl)
        if (direct.isNotEmpty()) return direct

        val postUrls = extractCandidatePostUrls(searchHtml, site.host).take(2)
        if (postUrls.isEmpty()) return emptyList()

        return coroutineScope {
            postUrls.map { postUrl ->
                async {
                    withTimeoutOrNull(POST_TIMEOUT_MS) {
                        val postHtml = fetchHtml(postUrl) ?: return@withTimeoutOrNull emptyList()
                        parseSiteHtml(postHtml, site.name, postUrl)
                    }.orEmpty()
                }
            }.awaitAll().flatten()
        }
    }

    private fun fetchHtml(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
            .build()
        return try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    null
                } else {
                    val ct = resp.header("Content-Type")?.lowercase(Locale.ROOT).orEmpty()
                    if (ct.isNotEmpty() && !ct.contains("html") && !ct.contains("text")) return null
                    resp.body?.string()?.takeIf { it.isNotBlank() }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (err: Exception) {
            SharedLog.w("PersianWeb", "Fetch failed $url: ${err.message}")
            null
        }
    }

    internal data class MusicSite(val host: String, val name: String)

    internal fun parseSiteHtml(
        html: String,
        siteName: String,
        pageUrl: String
    ): List<DownloadSearchResult> {
        val mp3Urls = extractMp3Urls(html)
        if (mp3Urls.isEmpty()) return emptyList()

        val picked = pickBestQualityMp3s(mp3Urls)
        val rawTitle = extractHeadingTitle(html)
        val coverUrl = extractCoverImage(html)

        return picked.map { mp3Url ->
            val (parsedArtist, parsedTitle) = if (picked.size == 1 && rawTitle.isNotBlank()) {
                cleanTrackTitle(rawTitle, mp3Url)
            } else {
                cleanTrackTitle("", mp3Url)
            }
            val safeId = "pw_${mp3Url.lowercase(Locale.ROOT).hashCode().toUInt()}"
            DownloadSearchResult(
                id = safeId,
                title = parsedTitle,
                artist = parsedArtist,
                source = DownloadSource.PERSIAN_WEB,
                url = mp3Url,
                durationMs = 0L,
                thumbnailUrl = coverUrl,
                kind = DownloadResultKind.TRACK,
                album = siteName,
                hasReadyAudio = true
            )
        }
    }

    internal fun extractMp3Urls(html: String): List<String> {
        val seen = linkedSetOf<String>()
        for (match in MP3_URL_REGEX.findAll(html)) {
            val cleaned = decodeEntities(match.value).trimEnd(',', ')', ';', '"', '\'')
            if (cleaned.startsWith("http", ignoreCase = true)) {
                seen += cleaned
            }
        }
        return seen.toList()
    }

    /**
     * Groups 320kbps and 128kbps variants of the same track and keeps the highest quality (320 > 128 > other).
     */
    internal fun pickBestQualityMp3s(urls: List<String>): List<String> {
        data class Group(var u320: String? = null, var u128: String? = null, var other: String? = null)
        val groups = linkedMapOf<String, Group>()
        for (url in urls) {
            val lower = url.lowercase(Locale.ROOT)
            val is320 = QUALITY_320_REGEX.containsMatchIn(lower)
            val is128 = QUALITY_128_REGEX.containsMatchIn(lower)
            val key = lower
                .replace(QUALITY_NORM_REGEX, "$1Q")
                .substringBefore('?')
            val g = groups.getOrPut(key) { Group() }
            when {
                is320 && g.u320 == null -> g.u320 = url
                is128 && g.u128 == null -> g.u128 = url
                g.other == null -> g.other = url
            }
        }
        return groups.values.mapNotNull { it.u320 ?: it.u128 ?: it.other }
    }

    internal fun extractCoverImage(html: String): String? {
        for (regex in COVER_META_REGEXES) {
            val found = regex.find(html)?.groupValues?.getOrNull(1)?.let(::decodeEntities)?.trim()
            if (!found.isNullOrBlank() && found.startsWith("http", ignoreCase = true)) {
                return found
            }
        }
        return null
    }

    internal fun cleanTrackTitle(rawTitle: String, mp3Url: String): Pair<String, String> {
        val cleanedRaw = rawTitle
            .replace(SITE_SUFFIX_REGEX, "")
            .replace(PERSIAN_PREFIX_REGEX, "")
            .replace(PERSIAN_SUFFIX_REGEX, "")
            .replace(WHITESPACE_REGEX, " ")
            .trim(' ', '-', '–', '|', '•', ':')

        if (cleanedRaw.isNotBlank()) {
            // Pattern: "آهنگ <title> از <artist>"
            val persianByMatch = PERSIAN_AZ_REGEX.matchEntire(cleanedRaw)
            if (persianByMatch != null) {
                val title = persianByMatch.groupValues[1].trim()
                val artist = persianByMatch.groupValues[2].trim()
                if (title.isNotBlank() && artist.isNotBlank()) return artist to title
            }
            // Pattern: "Artist - Title" or "Artist – Title"
            val dashParts = cleanedRaw.split(DASH_SPLIT_REGEX, limit = 2).map { it.trim() }
            if (dashParts.size == 2 && dashParts[0].isNotBlank() && dashParts[1].isNotBlank()) {
                return dashParts[0] to dashParts[1]
            }
            return "" to cleanedRaw
        }

        // Fallback: derive artist/title cleanly from MP3 filename slug
        val fileName = runCatching {
            URLDecoder.decode(mp3Url.substringAfterLast('/').substringBefore('?'), Charsets.UTF_8.name())
        }.getOrElse { mp3Url.substringAfterLast('/').substringBefore('?') }
            .replace(MP3_EXT_REGEX, "")
            .replace(FILE_NOISE_REGEX, " ")
            .replace(SEPARATOR_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()

        val slugDash = fileName.split(DASH_SPLIT_REGEX, limit = 2).map { it.trim() }
        return if (slugDash.size == 2 && slugDash[0].isNotBlank() && slugDash[1].isNotBlank()) {
            slugDash[0] to slugDash[1]
        } else {
            "" to fileName.ifBlank { "Persian Track" }
        }
    }

    private fun extractHeadingTitle(html: String): String {
        val h1 = H1_REGEX.find(html)?.groupValues?.getOrNull(1)
        val title = TITLE_TAG_REGEX.find(html)?.groupValues?.getOrNull(1)
        val raw = (h1 ?: title).orEmpty()
            .replace(HTML_TAG_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
        return decodeEntities(raw)
    }

    internal fun extractCandidatePostUrls(html: String, host: String): List<String> {
        val escaped = Regex.escape(host)
        val seen = linkedSetOf<String>()
        val urlRegex = Regex("""href=["'](https?://(?:www\.)?$escaped/[^"'#\s]+)["']""", RegexOption.IGNORE_CASE)

        // 1. Prefer links inside headings, entry-title blocks, or rel="bookmark" (actual search results, not sidebar widgets).
        val priorityBlockRegexes = listOf(
            Regex("""<a[^>]+rel=["'][^"']*bookmark[^"']*["'][^>]+href=["'](https?://(?:www\.)?$escaped/[^"'#\s]+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<h[23][^>]*>[\s\S]{0,400}?href=["'](https?://(?:www\.)?$escaped/[^"'#\s]+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<article[^>]*>[\s\S]{0,1200}?href=["'](https?://(?:www\.)?$escaped/[^"'#\s]+)["']""", RegexOption.IGNORE_CASE)
        )
        for (re in priorityBlockRegexes) {
            for (m in re.findAll(html)) {
                val url = decodeEntities(m.groupValues[1])
                if (SKIP_POST_URL_REGEX.containsMatchIn(url)) continue
                val path = url.replace(HOST_PREFIX_REGEX, "")
                if (path.length < 4) continue
                seen += url
                if (seen.size >= 3) return seen.toList()
            }
        }

        // Only return empty rather than crawling random sidebar/menu links when WordPress had zero search hits.
        return seen.toList()
    }

    internal fun filterByQueryRelevance(query: String, results: List<DownloadSearchResult>): List<DownloadSearchResult> {
        if (results.isEmpty()) return results
        val tokens = normalizePersian(query).lowercase(Locale.ROOT)
            .split(NON_WORD_SPLIT_REGEX)
            .map { it.trim() }
            .filter { it.length >= 2 && it !in QUERY_STOPWORDS }
            .distinct()
        if (tokens.isEmpty()) return results

        val scored = results.mapNotNull { item ->
            val haystack = normalizePersian("${item.title} ${item.artist} ${item.url}").lowercase(Locale.ROOT)
            val hits = tokens.count { tok -> haystack.contains(tok) }
            if (hits == 0) null else item to hits
        }
        if (scored.isEmpty()) return emptyList()
        val maxHits = scored.maxOf { it.second }
        val minRequired = if (tokens.size >= 2 && maxHits >= 2) 2 else 1
        return scored
            .filter { it.second >= minRequired }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    internal fun normalizePersian(text: String): String = text
        .replace('ي', 'ی')
        .replace('ى', 'ی')
        .replace('ك', 'ک')
        .replace('\u200c', ' ')
        .replace(PERSIAN_DIACRITICS_REGEX, "")

    private fun normalizeUrlKey(url: String): String =
        url.lowercase(Locale.ROOT).substringBefore('?').trimEnd('/')

    private fun decodeEntities(text: String): String = text
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#039;", "'")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")
        .trim()

    companion object {
        private const val SITE_TIMEOUT_MS = 5_000L
        private const val POST_TIMEOUT_MS = 4_000L
        private const val WEB_SEARCH_TIMEOUT_MS = 4_000L
        private const val WEB_PAGE_TIMEOUT_MS = 4_500L
        private const val WEB_TOTAL_TIMEOUT_MS = 9_000L
        private const val MAX_WEB_PAGES = 6
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        internal val SITES = listOf(
            MusicSite("alismusic.ir", "AlisMusic"),
            MusicSite("sahand-music.ir", "SahandMusic"),
            MusicSite("musics-fa.com", "MusicsFa"),
            MusicSite("upmusics.com", "UpMusics"),
            MusicSite("rozmusic.com", "RozMusic"),
            MusicSite("melonmusic.ir", "MelonMusic"),
            MusicSite("golsarmusic.ir", "GolsarMusic")
        )

        private val MP3_URL_REGEX = Regex("""https?://[^\s"'<>]+\.mp3(?:\?[^\s"'<>]*)?""", RegexOption.IGNORE_CASE)
        private val QUALITY_320_REGEX = Regex("""(?:^|[^0-9])320(?:[^0-9]|$)""")
        private val QUALITY_128_REGEX = Regex("""(?:^|[^0-9])128(?:[^0-9]|$)""")
        private val QUALITY_NORM_REGEX = Regex("""([._\-/])(?:128|320)(?=[._\-/]|$)""")
        private val COVER_META_REGEXES = listOf(
            Regex("""<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:image["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]+name=["']twitter:image["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        )
        private val H1_REGEX = Regex("""<h1[^>]*>([\s\S]*?)</h1>""", RegexOption.IGNORE_CASE)
        private val TITLE_TAG_REGEX = Regex("""<title[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)
        private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
        private val WHITESPACE_REGEX = Regex("""\s+""")
        private val SITE_SUFFIX_REGEX = Regex("""\s*[|•]\s*.*$""")
        private val PERSIAN_PREFIX_REGEX = Regex("""^\s*(?:دانلود\s+(?:آهنگ|موزیک|ترک|تک\s*آهنگ)(?:\s+جدید)?\s*)""", RegexOption.IGNORE_CASE)
        private val PERSIAN_SUFFIX_REGEX = Regex("""\s*(?:با\s+(?:لینک\s+مستقیم|متن\s+کامل|کیفیت\s+(?:عالی|۳۲۰|320|128))|و\s+متن\s+آهنگ|لینک\s+مستقیم).*$""", RegexOption.IGNORE_CASE)
        private val PERSIAN_AZ_REGEX = Regex("""^(.+?)\s+از\s+(.+)$""")
        private val DASH_SPLIT_REGEX = Regex("""\s+[-–—]\s+""")
        private val MP3_EXT_REGEX = Regex("""\.mp3$""", RegexOption.IGNORE_CASE)
        private val FILE_NOISE_REGEX = Regex("""\b(?:128|320|kbps|alismusic|musicsfa|musics-fa|upmusics|rozmusic|melonmusic|golsarmusic|sahandmusic|nex1music|music)\b""", RegexOption.IGNORE_CASE)
        private val SEPARATOR_REGEX = Regex("""[._+]+""")
        private val SKIP_POST_URL_REGEX = Regex(
            """/(?:category|tag|page|wp-content|wp-json|wp-includes|feed|author|comments|contact|about)/|[?&]s=|\.(?:jpg|jpeg|png|webp|gif|svg|css|js|mp3|zip|rar|pdf)(?:\?|$)""",
            RegexOption.IGNORE_CASE
        )
        private val HOST_PREFIX_REGEX = Regex("""^https?://[^/]+/?""", RegexOption.IGNORE_CASE)
        private val HOST_ONLY_REGEX = Regex("""^https?://([^/:?#]+)""", RegexOption.IGNORE_CASE)
        private val NON_WORD_SPLIT_REGEX = Regex("""[^\p{L}\p{N}]+""")
        private val PERSIAN_DIACRITICS_REGEX = Regex("""[\u064B-\u0652\u0670]""")
        private val RSS_ITEM_REGEX = Regex("""<item>([\s\S]*?)</item>""", RegexOption.IGNORE_CASE)
        private val RSS_LINK_REGEX = Regex("""<link>([^<]+)</link>""", RegexOption.IGNORE_CASE)
        private val DDG_LINK_REGEX = Regex("""<a[^>]+class=["'][^"']*result__a[^"']*["'][^>]+href=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        private val NON_AUDIO_DOC_REGEX = Regex("""\.(?:jpg|jpeg|png|webp|gif|svg|css|js|zip|rar|pdf|apk|exe)(?:\?|$)""", RegexOption.IGNORE_CASE)
        private val BLOCKED_WEB_HOSTS = setOf(
            "youtube.com", "youtu.be", "instagram.com", "t.me", "telegram.me", "telegram.org",
            "aparat.com", "wikipedia.org", "spotify.com", "music.apple.com", "twitter.com",
            "x.com", "facebook.com", "tiktok.com", "pinterest.com", "reddit.com",
            "soundcloud.com", "shazam.com", "genius.com", "imdb.com", "google.com",
            "digikala.com", "varzesh3.com", "namasha.com", "dalfak.com", "linkedin.com"
        )
        private val PREFERRED_MUSIC_HINTS = listOf(
            "music", "musics", "ahang", "song", "mp3", "melody", "javan", "bia2",
            "nex1", "roz", "upmusic", "alismusic", "sahand", "melon", "golsar",
            "nicmusic", "navahang", "ganja2", "ritmo", "seda", "pop-music"
        )
        private val QUERY_STOPWORDS = setOf("the", "and", "feat", "ft", "by", "from", "song", "music", "mp3", "دانلود", "آهنگ", "موزیک", "از", "جدید", "ترک")
    }
}
