package com.yasinjahantigh.logarhythm.data.analytics

import com.yasinjahantigh.logarhythm.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class InboxMessage(
    val id: Long,
    val sender: String,
    val body: String,
    val createdMs: Long,
    val read: Boolean
)

data class InboxBroadcast(
    val id: Long,
    val title: String,
    val body: String,
    val kind: String,
    val pinned: Boolean,
    val allowReply: Boolean,
    val targeted: Boolean,
    val ctaLabel: String,
    val ctaUrl: String,
    val pollOptions: List<String>,
    val pollCounts: List<Int>,
    val totalVotes: Int,
    val myVote: Int?,
    val createdMs: Long,
    val replies: List<InboxMessage>,
    val unreadAdmin: Int
)

data class InboxThread(
    val id: Long,
    val kind: String,
    val category: String,
    val body: String,
    val status: String,
    val version: String,
    val createdMs: Long,
    val updatedMs: Long,
    val messages: List<InboxMessage>,
    val unreadAdmin: Int
)

data class InboxSnapshot(
    val anonHandle: String = "",
    val unreadCount: Int = 0,
    val broadcasts: List<InboxBroadcast> = emptyList(),
    val threads: List<InboxThread> = emptyList(),
    val directMessages: List<InboxMessage> = emptyList()
)

@Singleton
class InboxRepository @Inject constructor(
    private val installReporter: InstallReporter,
    baseClient: OkHttpClient
) {
    private val client by lazy {
        baseClient.newBuilder()
            .callTimeout(18, TimeUnit.SECONDS)
            .build()
    }

    private val _snapshot = MutableStateFlow(InboxSnapshot())
    val snapshot: StateFlow<InboxSnapshot> = _snapshot.asStateFlow()

    private val _unreadCount = MutableStateFlow(0)
    val unreadCount: StateFlow<Int> = _unreadCount.asStateFlow()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun endpointFor(path: String): String =
        installReporter.hitEndpoint.replace(Regex("""/hit/?$"""), "/$path")

    suspend fun fetchInbox(): Result<InboxSnapshot> = withContext(Dispatchers.IO) {
        if (!installReporter.isConfigured) {
            return@withContext Result.failure(IllegalStateException("Endpoint not configured"))
        }
        val installId = URLEncoder.encode(installReporter.getOrCreateInstallId(), "UTF-8")
        val url = "${endpointFor("inbox")}?installId=$installId&platform=android&code=${BuildConfig.VERSION_CODE}"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()
        try {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${resp.code}"))
                }
                val raw = resp.body?.string().orEmpty()
                val parsed = parseSnapshot(JSONObject(raw))
                _snapshot.value = parsed
                _unreadCount.value = parsed.unreadCount
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendReply(
        threadType: String,
        threadId: String,
        body: String
    ): Result<InboxMessage> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("installId", installReporter.getOrCreateInstallId())
            put("threadType", threadType)
            put("threadId", threadId)
            put("body", body.trim().take(2000))
        }
        val request = Request.Builder()
            .url(endpointFor("inbox/reply"))
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        try {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${resp.code}"))
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val msg = parseMessage(json.getJSONObject("message"))
                Result.success(msg)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun votePoll(
        broadcastId: Long,
        optionIdx: Int
    ): Result<Pair<List<Int>, Int>> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("installId", installReporter.getOrCreateInstallId())
            put("broadcastId", broadcastId)
            put("optionIdx", optionIdx)
        }
        val request = Request.Builder()
            .url(endpointFor("inbox/vote"))
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        try {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${resp.code}"))
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val arr = json.optJSONArray("pollCounts")
                val counts = buildList {
                    if (arr != null) {
                        for (i in 0 until arr.length()) add(arr.optInt(i, 0))
                    }
                }
                val total = json.optInt("totalVotes", counts.sum())
                Result.success(counts to total)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markAllRead(): Unit = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("installId", installReporter.getOrCreateInstallId())
                put("threadType", "all")
            }
            val request = Request.Builder()
                .url(endpointFor("inbox/read"))
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    _unreadCount.value = 0
                }
            }
        } catch (_: Exception) {
            // Non-fatal
        }
    }

    private fun parseSnapshot(obj: JSONObject): InboxSnapshot {
        val broadcasts = buildList {
            val arr = obj.optJSONArray("broadcasts") ?: return@buildList
            for (i in 0 until arr.length()) {
                val b = arr.optJSONObject(i) ?: continue
                val opts = buildList {
                    val oa = b.optJSONArray("pollOptions")
                    if (oa != null) for (j in 0 until oa.length()) add(oa.optString(j))
                }
                val counts = buildList {
                    val ca = b.optJSONArray("pollCounts")
                    if (ca != null) for (j in 0 until ca.length()) add(ca.optInt(j, 0))
                }
                val myVote = if (b.isNull("myVote")) null else b.optInt("myVote")
                val replies = buildList {
                    val ra = b.optJSONArray("replies")
                    if (ra != null) for (j in 0 until ra.length()) {
                        ra.optJSONObject(j)?.let { add(parseMessage(it)) }
                    }
                }
                add(
                    InboxBroadcast(
                        id = b.optLong("id"),
                        title = b.optString("title"),
                        body = b.optString("body"),
                        kind = b.optString("kind", "announcement"),
                        pinned = b.optBoolean("pinned", false),
                        allowReply = b.optBoolean("allowReply", true),
                        targeted = b.optBoolean("targeted", false),
                        ctaLabel = b.optString("ctaLabel"),
                        ctaUrl = b.optString("ctaUrl"),
                        pollOptions = opts,
                        pollCounts = counts,
                        totalVotes = b.optInt("totalVotes", counts.sum()),
                        myVote = myVote,
                        createdMs = b.optLong("createdMs"),
                        replies = replies,
                        unreadAdmin = b.optInt("unreadAdmin", 0)
                    )
                )
            }
        }

        val threads = buildList {
            val arr = obj.optJSONArray("threads") ?: return@buildList
            for (i in 0 until arr.length()) {
                val t = arr.optJSONObject(i) ?: continue
                val messages = buildList {
                    val ma = t.optJSONArray("messages")
                    if (ma != null) for (j in 0 until ma.length()) {
                        ma.optJSONObject(j)?.let { add(parseMessage(it)) }
                    }
                }
                add(
                    InboxThread(
                        id = t.optLong("id"),
                        kind = t.optString("kind", "report"),
                        category = t.optString("category"),
                        body = t.optString("body"),
                        status = t.optString("status", "new"),
                        version = t.optString("version"),
                        createdMs = t.optLong("createdMs"),
                        updatedMs = t.optLong("updatedMs"),
                        messages = messages,
                        unreadAdmin = t.optInt("unreadAdmin", 0)
                    )
                )
            }
        }

        val directMessages = buildList {
            val arr = obj.optJSONArray("directMessages") ?: return@buildList
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { add(parseMessage(it)) }
            }
        }

        return InboxSnapshot(
            anonHandle = obj.optString("anonHandle"),
            unreadCount = obj.optInt("unreadCount", 0),
            broadcasts = broadcasts,
            threads = threads,
            directMessages = directMessages
        )
    }

    private fun parseMessage(obj: JSONObject): InboxMessage = InboxMessage(
        id = obj.optLong("id"),
        sender = obj.optString("sender", "user"),
        body = obj.optString("body"),
        createdMs = obj.optLong("createdMs"),
        read = obj.optBoolean("read", true)
    )
}
