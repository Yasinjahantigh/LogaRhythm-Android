package com.yasinjahantigh.logarhythm.domain.reco

import com.yasinjahantigh.logarhythm.domain.playback.PlayEndReason
import com.yasinjahantigh.logarhythm.domain.playback.PlaySession
import com.yasinjahantigh.logarhythm.domain.playback.PlaySource
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One "listeners who played this also played that" edge, already weighted by the trainer. */
data class CohortNeighbor(val trackKey: String, val weight: Double)

/**
 * Compact, read-only slice of the collective model. Only the keys the device asks for are ever held
 * in memory, which keeps the "light app" promise: no global catalogue, no big matrix in RAM.
 */
data class CohortSignals(
    val version: String = "",
    val generatedAtMs: Long = 0L,
    val items: Map<String, List<CohortNeighbor>> = emptyMap(),
    val popularity: Map<String, Double> = emptyMap(),
    val artistAffinity: Map<String, Double> = emptyMap()
) {
    val isEmpty: Boolean
        get() = items.isEmpty() && popularity.isEmpty() && artistAffinity.isEmpty()

    fun neighborsOf(trackKey: String, limit: Int = 20): List<CohortNeighbor> {
        if (trackKey.isBlank()) return emptyList()
        return items[trackKey].orEmpty().take(limit.coerceAtLeast(0))
    }

    /** Best neighbour weight across several seeds, used to rank a candidate for the current queue. */
    fun scoreFor(seedKeys: Collection<String>, candidateKey: String, popularityWeight: Double = 0.15): Double {
        if (candidateKey.isBlank()) return 0.0
        var best = 0.0
        for (seed in seedKeys) {
            if (seed == candidateKey) continue
            val edge = items[seed]?.firstOrNull { it.trackKey == candidateKey }?.weight ?: continue
            if (edge > best) best = edge
        }
        val popularity = popularity[candidateKey] ?: 0.0
        return best + popularity * popularityWeight
    }

    fun artistBoost(artistKey: String): Double = artistAffinity[artistKey] ?: 0.0

    /** Compact wire/cache form; used for the on-device file cache. */
    fun toJson(): JSONObject = JSONObject().apply {
        put("version", version)
        put("generatedAtMs", generatedAtMs)
        put("items", JSONObject().apply {
            for ((seed, list) in items) {
                put(seed, JSONArray().apply {
                    for (neighbor in list) {
                        put(JSONArray().put(neighbor.trackKey).put(neighbor.weight))
                    }
                })
            }
        })
        put("popularity", JSONObject().apply {
            for ((key, value) in popularity) put(key, value)
        })
        put("artists", JSONObject().apply {
            for ((key, value) in artistAffinity) put(key, value)
        })
    }

    fun toJsonString(): String = toJson().toString()

    companion object {
        val EMPTY = CohortSignals()

        fun parse(raw: String?): CohortSignals? {
            if (raw.isNullOrBlank()) return null
            return runCatching { parse(JSONObject(raw)) }.getOrNull()
        }

        fun parse(json: JSONObject): CohortSignals {
            val itemsObj = json.optJSONObject("items")
            val items = HashMap<String, List<CohortNeighbor>>()
            if (itemsObj != null) {
                for (seed in itemsObj.keys()) {
                    val arr = itemsObj.optJSONArray(seed) ?: continue
                    val list = ArrayList<CohortNeighbor>(arr.length())
                    for (i in 0 until arr.length()) {
                        val pair = arr.optJSONArray(i) ?: continue
                        val key = pair.optString(0).trim()
                        val weight = pair.optDouble(1, 0.0)
                        if (key.isNotEmpty() && weight > 0.0) list.add(CohortNeighbor(key, weight))
                    }
                    if (list.isNotEmpty()) items[seed] = list
                }
            }
            val popularity = parseNumberMap(json.optJSONObject("popularity"))
            val artists = parseNumberMap(json.optJSONObject("artists"))
            return CohortSignals(
                version = json.optString("version").trim(),
                generatedAtMs = json.optLong("generatedAtMs", 0L),
                items = items,
                popularity = popularity,
                artistAffinity = artists
            )
        }

        private fun parseNumberMap(obj: JSONObject?): Map<String, Double> {
            if (obj == null) return emptyMap()
            val out = HashMap<String, Double>(obj.length())
            for (key in obj.keys()) {
                val value = obj.optDouble(key, 0.0)
                if (value > 0.0) out[key] = value
            }
            return out
        }
    }
}

/** Wire format of one contributed session; shared by both platforms so the server sees one shape. */
object RecoSessionCodec {
    const val CONSENT_VERSION = "2026-12-01"

    fun toJson(session: PlaySession): JSONObject = JSONObject().apply {
        put("eventId", session.eventId)
        put("revision", session.revision)
        put("trackKey", session.trackKey)
        put("title", session.title.take(120))
        put("artist", session.artist.take(120))
        put("album", session.album.take(120))
        put("durationMs", session.durationMs.coerceAtLeast(0L))
        put("startedAtMs", session.startedAtMs)
        put("updatedAtMs", session.updatedAtMs)
        put("activePlayMs", session.activePlayMs.coerceAtLeast(0L))
        put("completed", session.completed)
        put("endReason", session.endReason.raw)
        put("source", session.source.raw)
        session.recommendationId?.takeIf { it.isNotBlank() }?.let { put("recommendationId", it.take(64)) }
        put("isLocalOrigin", session.isLocalOrigin)
    }

    fun fromJson(json: JSONObject): PlaySession? {
        val eventId = json.optString("eventId").trim()
        val title = json.optString("title").trim()
        if (eventId.isEmpty() || title.isEmpty()) return null
        return PlaySession(
            eventId = eventId,
            revision = json.optInt("revision", 1).coerceAtLeast(1),
            localTrackId = json.optString("localTrackId").trim(),
            trackKey = json.optString("trackKey").trim(),
            title = title,
            artist = json.optString("artist").trim(),
            album = json.optString("album").trim(),
            durationMs = json.optLong("durationMs", 0L).coerceAtLeast(0L),
            startedAtMs = json.optLong("startedAtMs", 0L),
            updatedAtMs = json.optLong("updatedAtMs", 0L),
            activePlayMs = json.optLong("activePlayMs", 0L).coerceAtLeast(0L),
            completed = json.optBoolean("completed", false),
            endReason = PlayEndReason.fromRaw(json.optString("endReason")),
            source = PlaySource.fromRaw(json.optString("source")),
            recommendationId = json.optString("recommendationId").takeIf { it.isNotBlank() && !json.isNull("recommendationId") },
            isLocalOrigin = json.optBoolean("isLocalOrigin", true)
        )
    }
}

data class RecoEnrollment(val contributorToken: String, val enrolledAtMs: Long, val serverTimeMs: Long)

sealed class RecoResult<out T> {
    data class Success<T>(val value: T) : RecoResult<T>()
    data class Failure(val message: String, val retryable: Boolean) : RecoResult<Nothing>()
}

/**
 * Minimal anonymous client for the collective-learning endpoints. Deliberately separate from
 * [com.yasinjahantigh.logarhythm.data.sync.SyncApiClient]: participation must never ride on Sync,
 * and this client only ever sends aggregate-safe session rows.
 */
class RecoApiClient(
    baseClient: OkHttpClient = OkHttpClient()
) {
    private val client: OkHttpClient = baseClient.newBuilder()
        .callTimeout(20, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun resolveBaseUrl(customBaseUrl: String?): String {
        val custom = customBaseUrl?.trim()?.trimEnd('/')
        if (!custom.isNullOrBlank() && custom.startsWith("https://")) return custom
        return DEFAULT_BASE_URL
    }

    suspend fun enroll(
        baseUrl: String,
        platform: String,
        consentVersion: String = RecoSessionCodec.CONSENT_VERSION
    ): RecoResult<RecoEnrollment> = request(
        build = {
            Request.Builder()
                .url("${baseUrl.trimEnd('/')}/reco/enroll")
                .post(
                    JSONObject().apply {
                        put("platform", platform.take(24))
                        put("consentVersion", consentVersion.take(32))
                    }.toString().toRequestBody(JSON_MEDIA_TYPE)
                )
                .build()
        },
        parse = { json ->
            val token = json.optString("contributorToken").trim()
            if (token.length < 16) null
            else RecoEnrollment(
                contributorToken = token,
                enrolledAtMs = json.optLong("enrolledAtMs", System.currentTimeMillis()),
                serverTimeMs = json.optLong("serverTimeMs", System.currentTimeMillis())
            )
        }
    )

    suspend fun contribute(
        baseUrl: String,
        contributorToken: String,
        sessions: List<PlaySession>
    ): RecoResult<Int> {
        if (sessions.isEmpty()) return RecoResult.Success(0)
        val payload = JSONObject().apply {
            put("consentVersion", RecoSessionCodec.CONSENT_VERSION)
            put("events", JSONArray().apply {
                sessions.take(MAX_BATCH).filter { it.isLocalOrigin }.forEach { put(RecoSessionCodec.toJson(it)) }
            })
        }
        return request(
            build = {
                Request.Builder()
                    .url("${baseUrl.trimEnd('/')}/reco/contribute")
                    .header("Authorization", "Bearer $contributorToken")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()
            },
            parse = { json -> json.optInt("accepted", 0).coerceAtLeast(0) }
        )
    }

    suspend fun optOut(baseUrl: String, contributorToken: String): RecoResult<Boolean> = request(
        build = {
            Request.Builder()
                .url("${baseUrl.trimEnd('/')}/reco/optout")
                .header("Authorization", "Bearer $contributorToken")
                .post(JSONObject().put("delete", true).toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
        },
        parse = { json -> json.optBoolean("ok", true) }
    )

    suspend fun fetchNeighbors(
        baseUrl: String,
        trackKeys: List<String>,
        version: String? = null
    ): RecoResult<CohortSignals> {
        if (trackKeys.isEmpty()) return RecoResult.Success(CohortSignals.EMPTY)
        val keys = trackKeys.take(MAX_KEY_QUERY).joinToString(",") { it.replace(",", " ") }
        val versionQuery = version?.takeIf { it.isNotBlank() }?.let { "&v=${it.take(32)}" }.orEmpty()
        return request(
            build = {
                Request.Builder()
                    .url("${baseUrl.trimEnd('/')}/reco/neighbors?keys=${java.net.URLEncoder.encode(keys, "UTF-8")}$versionQuery")
                    .get()
                    .build()
            },
            parse = { json -> CohortSignals.parse(json) }
        )
    }

    private suspend fun <T> request(build: () -> Request, parse: (JSONObject) -> T?): RecoResult<T> =
        withContext(Dispatchers.IO) {
            try {
                client.newCall(build()).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val message = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                            ?.takeIf { it.isNotBlank() } ?: "HTTP ${response.code}"
                        val retryable = response.code == 429 || response.code >= 500
                        return@withContext RecoResult.Failure(message, retryable)
                    }
                    val json = runCatching { JSONObject(raw) }.getOrNull()
                        ?: return@withContext RecoResult.Failure("bad json", retryable = true)
                    val value = parse(json) ?: return@withContext RecoResult.Failure("bad payload", retryable = false)
                    RecoResult.Success(value)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                RecoResult.Failure(error.message ?: "network error", retryable = true)
            }
        }

    companion object {
        const val DEFAULT_BASE_URL = "https://logarhythm-installs.yasinjahantigh.workers.dev"
        const val MAX_BATCH = 120
        const val MAX_KEY_QUERY = 60
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}