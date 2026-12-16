package com.yasinjahantigh.logarhythm.desktop.update

import com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Checks the public GitHub release feed for a newer Windows installer and downloads it.
 *
 * Mirrors the Android [UpdateManager] semantics (throttled silent auto-check, skip-version
 * suppression, HTTPS + host allowlist) without any Android-only machinery. On Windows the
 * installer is launched directly (exe via ProcessBuilder, msi via msiexec).
 */
class DesktopUpdateManager(
    private val scope: CoroutineScope,
    private val paths: DesktopPaths,
    private val httpClient: OkHttpClient,
    private val appVersion: String,
    private val apiUrl: String = Companion.API_URL,
    private val allReleasesUrl: String = Companion.ALL_RELEASES_URL,
    private val isWindowsFn: () -> Boolean = { DesktopPaths.isWindows() },
    private val launchInstaller: (File) -> Boolean = ::defaultLauncher,
    installerFetcherOverride: ((DesktopAppRelease, File, File) -> Unit)? = null,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val installerFetcher: (DesktopAppRelease, File, File) -> Unit =
        installerFetcherOverride ?: { release, dir, target -> fetchInstaller(release, dir, target) }
    private companion object {
        const val API_URL =
            "https://api.github.com/repos/Yasinjahantigh/LogaRhythm-Android/releases/latest"
        const val ALL_RELEASES_URL =
            "https://api.github.com/repos/Yasinjahantigh/LogaRhythm-Android/releases?per_page=100"
        const val PREFS_FILE = "update_prefs.json"
        const val UPDATE_DIR_NAME = "updates"
        const val KEY_SKIPPED_VERSION = "skipped_version"
        const val KEY_LAST_AUTO_CHECK = "last_auto_check"
        const val KEY_AUTO_CHECK_ENABLED = "auto_check_enabled"
        const val AUTO_CHECK_INTERVAL_MS = 12 * 60 * 60 * 1000L
        val ALLOWED_DOWNLOAD_HOSTS = setOf(
            "github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com",
            "github-releases.githubusercontent.com"
        )
    }

    private val prefs = Prefs(File(paths.dataDir, PREFS_FILE))
    private val checking = AtomicBoolean(false)
    private val downloading = AtomicBoolean(false)

    val installedVersion: String = appVersion
    val installedVersionCode: Int = parseVersionCode(appVersion) ?: 0

    val isSupported: Boolean get() = isWindowsFn()

    private val _state = MutableStateFlow<DesktopUpdateState>(DesktopUpdateState.Hidden)
    val state: StateFlow<DesktopUpdateState> = _state.asStateFlow()

    private val _lastRelease = MutableStateFlow<DesktopAppRelease?>(null)
    val lastRelease: StateFlow<DesktopAppRelease?> = _lastRelease.asStateFlow()

    private val _messages = MutableSharedFlow<DesktopUpdateNotice>(extraBufferCapacity = 1)
    val messages: SharedFlow<DesktopUpdateNotice> = _messages.asSharedFlow()

    private val _autoCheckEnabled = MutableStateFlow(prefs.getBoolean(KEY_AUTO_CHECK_ENABLED, true))
    val autoCheckEnabled: StateFlow<Boolean> = _autoCheckEnabled.asStateFlow()

    fun setAutoCheckEnabled(enabled: Boolean) {
        prefs.putBoolean(KEY_AUTO_CHECK_ENABLED, enabled)
        _autoCheckEnabled.value = enabled
    }

    /** Throttled check that runs when the app opens. */
    fun autoCheck() {
        if (!isSupported || !_autoCheckEnabled.value) return
        val last = prefs.getLong(KEY_LAST_AUTO_CHECK, 0L)
        if (clock() - last < AUTO_CHECK_INTERVAL_MS) return
        check(silent = true)
    }

    fun check(silent: Boolean = false) {
        if (!isSupported) {
            if (!silent) _messages.tryEmit(DesktopUpdateNotice.CheckFailed)
            return
        }
        if (!checking.compareAndSet(false, true)) return
        if (!silent) _state.value = DesktopUpdateState.Checking
        scope.launch {
            try {
                val release = runCatching { fetchLatestRelease() }.getOrNull()
                if (release == null) {
                    _state.value = DesktopUpdateState.Hidden
                    if (!silent) _messages.tryEmit(DesktopUpdateNotice.CheckFailed)
                    return@launch
                }
                _lastRelease.value = release
                if (silent) {
                    prefs.putLong(KEY_LAST_AUTO_CHECK, clock())
                }
                when {
                    release.versionCode <= installedVersionCode -> {
                        _state.value = DesktopUpdateState.Hidden
                        if (!silent) _messages.tryEmit(DesktopUpdateNotice.UpToDate)
                    }
                    silent && prefs.getString(KEY_SKIPPED_VERSION) == release.versionName -> {
                        _state.value = DesktopUpdateState.Hidden
                    }
                    else -> _state.value = DesktopUpdateState.Available(release)
                }
            } finally {
                checking.set(false)
            }
        }
    }

    fun download() {
        if (!isSupported) return
        val release = when (val current = _state.value) {
            is DesktopUpdateState.Available -> current.release
            is DesktopUpdateState.Failed -> current.release
            else -> null
        } ?: return
        if (!isAllowedDownloadUrl(release.url)) {
            _state.value = DesktopUpdateState.Failed(release)
            scope.launch { _messages.tryEmit(DesktopUpdateNotice.InstallFailed) }
            return
        }
        if (!downloading.compareAndSet(false, true)) return
        _state.value = DesktopUpdateState.Downloading(release, -1f)
        scope.launch {
            val dir = File(paths.dataDir, UPDATE_DIR_NAME).apply { mkdirs() }
            val target = File(dir, release.fileName)
            try {
                installerFetcher(release, dir, target)
                val launched = launchInstaller(target)
                if (!launched) {
                    target.delete()
                    _state.value = DesktopUpdateState.Failed(release)
                    _messages.tryEmit(DesktopUpdateNotice.InstallFailed)
                    return@launch
                }
                _state.value = DesktopUpdateState.Hidden
                _messages.tryEmit(DesktopUpdateNotice.InstallerStarted)
            } catch (_: Exception) {
                target.delete()
                _state.value = DesktopUpdateState.Failed(release)
                _messages.tryEmit(DesktopUpdateNotice.InstallFailed)
            } finally {
                downloading.set(false)
            }
        }
    }

    fun dismiss() {
        val available = _state.value as? DesktopUpdateState.Available
        if (available != null) {
            prefs.putString(KEY_SKIPPED_VERSION, available.release.versionName)
        }
        _state.value = DesktopUpdateState.Hidden
    }

    private fun isAllowedDownloadUrl(raw: String): Boolean {
        val httpUrl = raw.toHttpUrlOrNull() ?: return false
        if (!httpUrl.isHttps) return false
        val host = httpUrl.host.lowercase()
        return host in ALLOWED_DOWNLOAD_HOSTS || host.endsWith(".githubusercontent.com")
    }

    private fun fetchInstaller(release: DesktopAppRelease, dir: File, target: File) {
        val response = httpClient.newCall(Request.Builder().url(release.url).build()).execute()
        response.use {
            if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
            if (!it.request.url.isHttps) throw SecurityException("Non-HTTPS installer redirect rejected")
            val finalHost = it.request.url.host.lowercase()
            if (finalHost !in ALLOWED_DOWNLOAD_HOSTS && !finalHost.endsWith(".githubusercontent.com")) {
                throw SecurityException("Untrusted installer host: $finalHost")
            }
            val body = it.body ?: throw IOException("empty body")
            val total = body.contentLength().takeIf { length -> length > 0 } ?: release.fileSizeBytes
            dir.listFiles()?.forEach { old -> if (old != target) old.delete() }
            body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var copied = 0L
                    var lastPercent = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        val percent = if (total > 0) (copied * 100 / total).toInt() else -1
                        if (percent != lastPercent && percent % 2 == 0) {
                            lastPercent = percent
                            _state.value = DesktopUpdateState.Downloading(
                                release,
                                if (percent >= 0) percent / 100f else -1f
                            )
                        }
                    }
                }
            }
            if (total > 0 && target.length() != total) throw IOException("truncated download")
        }
    }

    private fun fetchLatestRelease(): DesktopAppRelease? {
        val pair = runCatching {
            val allReleasesRequest = Request.Builder()
                .url(allReleasesUrl)
                .header("Accept", "application/vnd.github+json")
                .build()
            httpClient.newCall(allReleasesRequest).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                val array = JSONArray(body)
                if (array.length() == 0) return null
                var totalDownloads = 0L
                for (i in 0 until array.length()) {
                    val rel = array.optJSONObject(i) ?: continue
                    val relAssets = rel.optJSONArray("assets") ?: continue
                    for (j in 0 until relAssets.length()) {
                        totalDownloads += relAssets.optJSONObject(j)?.optLong("download_count") ?: 0L
                    }
                }
                Pair(array.optJSONObject(0), totalDownloads)
            }
        }.getOrNull()

        val (json, downloads) = pair ?: run {
            val singleRequest = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/vnd.github+json")
                .build()
            httpClient.newCall(singleRequest).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                val singleObj = JSONObject(body)
                var singleDownloads = 0L
                val singleAssets = singleObj.optJSONArray("assets") ?: JSONArray()
                for (i in 0 until singleAssets.length()) {
                    singleDownloads += singleAssets.optJSONObject(i)?.optLong("download_count") ?: 0L
                }
                Pair(singleObj, singleDownloads)
            }
        } ?: return null

        val tag = json.optString("tag_name")
        val versionCode = parseVersionCode(tag) ?: return null
        val versionName = tag.trim().removePrefix("v")

        val assets = json.optJSONArray("assets") ?: JSONArray()
        val candidates = ArrayList<DesktopReleaseAsset>()
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name")
            val url = asset.optString("browser_download_url")
            if (!name.endsWith(".exe", ignoreCase = true) && !name.endsWith(".msi", ignoreCase = true)) continue
            if (url.isBlank() || !isAllowedDownloadUrl(url)) continue
            candidates += DesktopReleaseAsset(name, url, asset.optLong("size"), asset.optLong("download_count"))
        }
        if (candidates.isEmpty()) return null

        val chosen = candidates.firstOrNull { it.name.endsWith(".exe", ignoreCase = true) }
            ?: candidates.first()

        return DesktopAppRelease(
            versionName = versionName,
            versionCode = versionCode,
            notes = json.optString("body").trim(),
            url = chosen.browserDownloadUrl,
            fileName = chosen.name,
            fileSizeBytes = chosen.sizeBytes,
            downloads = downloads
        )
    }

    private class Prefs(private val file: File) {
        private val lock = Any()
        private val values = JSONObject()

        init {
            runCatching { JSONObject(file.readText()).also { loaded ->
                loaded.keys().forEach { key -> values.put(key, loaded.opt(key)) }
            } }
        }

        fun getString(key: String, fallback: String? = null): String? = synchronized(lock) {
            values.optString(key, fallback ?: "").takeIf { it.isNotEmpty() } ?: fallback
        }

        fun getLong(key: String, fallback: Long): Long = synchronized(lock) {
            values.optLong(key, fallback).takeIf { it != 0L } ?: fallback
        }

        fun getBoolean(key: String, fallback: Boolean): Boolean = synchronized(lock) {
            if (values.has(key)) values.getBoolean(key) else fallback
        }

        fun putString(key: String, value: String) = synchronized(lock) {
            if (value == "") values.remove(key) else values.put(key, value)
            persist()
        }

        fun putLong(key: String, value: Long) = synchronized(lock) {
            if (value > 0L) { values.put(key, value); persist() }
        }

        fun putBoolean(key: String, value: Boolean) = synchronized(lock) {
            values.put(key, value)
            persist()
        }

        private fun persist() {
            runCatching {
                file.parentFile?.mkdirs()
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(values.toString())
                if (file.exists()) file.delete()
                tmp.renameTo(file)
            }
        }
    }

}

/** Launches the installer directly: exe via ProcessBuilder, msi via msiexec. */
private fun defaultLauncher(file: File): Boolean {
    val cmd = when {
        file.name.endsWith(".exe", ignoreCase = true) -> listOf(file.absolutePath)
        file.name.endsWith(".msi", ignoreCase = true) ->
            listOf("msiexec", "/i", file.absolutePath)
        else -> return false
    }
    return runCatching { ProcessBuilder(cmd).start() }.isSuccess
}
