package com.yasinjahantigh.logarhythm.desktop.update

import com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DesktopUpdateManagerTest {

    private lateinit var tempRoot: File
    private lateinit var server: MockWebServer
    private lateinit var scope: CoroutineScope
    private val notices = mutableListOf<DesktopUpdateNotice>()
    private var now = 100_000_000L

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("logarhythm_update_test").toFile()
        server = MockWebServer()
        server.start()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        notices.clear()
        now = 100_000_000L
    }

    @After
    fun tearDown() {
        scope.cancel()
        server.shutdown()
        tempRoot.deleteRecursively()
    }

    private fun paths() = DesktopPaths(File(tempRoot, "AppData"), File(tempRoot, "Music"))

    private fun asset(name: String, size: Long, downloads: Long) = Triple(name,
        "https://github.com/Yasinjahantigh/LogaRhythm-Android/releases/download/v3.1.0/$name", size) to downloads

    private fun exeAsset(version: String, size: Long = 1_000_000L, downloads: Long = 10L) =
        asset("LogaRhythm-v$version-windows.exe", size, downloads)

    private fun msiAsset(version: String, size: Long = 2_000_000L, downloads: Long = 20L) =
        asset("LogaRhythm-v$version-windows.msi", size, downloads)

    private fun apkAsset(version: String, downloads: Long = 99L) =
        asset("LogaRhythm-v$version-arm64-v8a.apk", 5_000_000L, downloads)

    private fun releasesJson(version: String, assets: List<Triple<String, String, Long>>, downloads: List<Long>, body: String = "What's new"): String {
        val assetJson = assets.mapIndexed { i, (name, url, size) ->
            """{"name":"$name","browser_download_url":"$url","size":$size,"download_count":${downloads.getOrElse(i) { 1 }}}"""
        }.joinToString(",")
        return """[{"tag_name":"v$version","body":"$body","assets":[$assetJson]}]"""
    }

    private fun enqueueRelease(body: String) {
        server.enqueue(MockResponse().setBody(body).setHeader("Content-Type", "application/json"))
    }

    private fun newManager(
        appVersion: String = "3.0.0",
        isWindows: () -> Boolean = { true },
        launchInstaller: (File) -> Boolean = { true },
        installerFetcher: (DesktopAppRelease, File, File) -> Unit = { _, _, _ -> },
        scope0: CoroutineScope = scope
    ): DesktopUpdateManager {
        val manager = DesktopUpdateManager(
            scope = scope0,
            paths = paths(),
            httpClient = OkHttpClient(),
            appVersion = appVersion,
            apiUrl = server.url("latest").toString(),
            allReleasesUrl = server.url("releases?per_page=100").toString(),
            isWindowsFn = isWindows,
            launchInstaller = launchInstaller,
            installerFetcherOverride = installerFetcher,
            clock = { now }
        )
        // Drain the SharedFlow as it is emitted.
        scope0.launch {
            manager.messages.collect { notices += it }
        }
        return manager
    }

    // --- parseVersionCode ------------------------------------------------------

    @Test
    fun parseVersionCode_handles_prefixed_and_suffixed_tags() {
        assertEquals(3 * 10000 + 1 * 100 + 0, parseVersionCode("v3.1.0"))
        assertEquals(3 * 10000 + 1 * 100 + 0, parseVersionCode("3.1.0"))
        assertEquals(3 * 10000 + 1 * 100 + 0, parseVersionCode("v3.1.0-rc.1"))
        assertEquals(1 * 10000 + 2 * 100 + 3, parseVersionCode("1.2.3"))
        assertEquals(null, parseVersionCode("garbage"))
        assertEquals(null, parseVersionCode("1.2"))
    }

    // --- check -----------------------------------------------------------------

    @Test
    fun check_finds_newer_exe_release_and_reports_downloads() {
        val (exe, exeDl) = exeAsset("3.1.0")
        val (msi, msiDl) = msiAsset("3.1.0")
        val (apk, apkDl) = apkAsset("3.1.0")
        enqueueRelease(releasesJson("3.1.0", listOf(exe, msi, apk), listOf(exeDl, msiDl, apkDl)))

        val manager = newManager()
        manager.check(silent = false)

        val state = manager.state.value
        assertTrue(state is DesktopUpdateState.Available)
        state as DesktopUpdateState.Available
        assertEquals("3.1.0", state.release.versionName)
        assertEquals(3 * 10000 + 100, state.release.versionCode)
        assertEquals("LogaRhythm-v3.1.0-windows.exe", state.release.fileName)
        assertEquals(10 + 20 + 99, state.release.downloads)
        assertEquals(1_000_000L, state.release.fileSizeBytes)
        assertEquals(
            "https://github.com/Yasinjahantigh/LogaRhythm-Android/releases/download/v3.1.0/LogaRhythm-v3.1.0-windows.exe",
            state.release.url
        )
    }

    @Test
    fun check_prefers_msi_when_no_exe() {
        val (msi, msiDl) = msiAsset("3.1.0")
        enqueueRelease(releasesJson("3.1.0", listOf(msi), listOf(msiDl)))

        val manager = newManager()
        manager.check(silent = false)

        val state = manager.state.value
        assertTrue(state is DesktopUpdateState.Available)
        state as DesktopUpdateState.Available
        assertEquals("LogaRhythm-v3.1.0-windows.msi", state.release.fileName)
    }

    @Test
    fun check_up_to_date_when_release_not_newer() {
        val (exe, exeDl) = exeAsset("3.0.0")
        enqueueRelease(releasesJson("3.0.0", listOf(exe), listOf(exeDl)))

        val manager = newManager(appVersion = "3.0.0")
        manager.check(silent = false)

        assertEquals(DesktopUpdateState.Hidden, manager.state.value)
        assertEquals(listOf(DesktopUpdateNotice.UpToDate), notices)
    }

    @Test
    fun check_reports_failed_when_feed_unreachable() {
        server.enqueue(MockResponse().setResponseCode(500))

        val manager = newManager()
        manager.check(silent = false)

        assertEquals(DesktopUpdateState.Hidden, manager.state.value)
        assertEquals(listOf(DesktopUpdateNotice.CheckFailed), notices)
    }

    @Test
    fun check_ignores_assets_hosted_off_github() {
        val (bad, badDl) = asset("LogaRhythm-v3.1.0-windows.exe", 1_000_000L, 5L)
        // Rewrite URL to a non-allowlisted host via JSON edit
        val badJson = """{"name":"${bad.first}","browser_download_url":"https://example.com/${bad.first}","size":1000,"download_count":$badDl}"""
        server.enqueue(
            MockResponse().setBody(
                """[{"tag_name":"v3.1.0","body":"notes","assets":[$badJson]}]"""
            ).setHeader("Content-Type", "application/json")
        )

        val manager = newManager()
        manager.check(silent = false)

        assertEquals(DesktopUpdateState.Hidden, manager.state.value)
        assertEquals(listOf(DesktopUpdateNotice.CheckFailed), notices)
    }

    @Test
    fun check_ignores_assets_without_installable_extensions() {
        val (note, noteDl) = asset("LogaRhythm-v3.1.0-release-notes.txt", 100L, 5L)
        enqueueRelease(releasesJson("3.1.0", listOf(note), listOf(noteDl)))

        val manager = newManager()
        manager.check(silent = false)

        assertEquals(DesktopUpdateState.Hidden, manager.state.value)
        assertEquals(listOf(DesktopUpdateNotice.CheckFailed), notices)
    }

    // --- auto-check / throttle / skip ------------------------------------------

    @Test
    fun autoCheck_throttles_and_skips_dismissed_versions() {
        val (exe, exeDl) = exeAsset("3.1.0")
        enqueueRelease(releasesJson("3.1.0", listOf(exe), listOf(exeDl)))

        val manager = newManager()

        // First auto-check (fresh prefs): requests and surfaces the dialog.
        manager.autoCheck()
        assertEquals(1, server.requestCount)
        assertTrue(manager.state.value is DesktopUpdateState.Available)

        // Throttled: within the interval, no further request.
        now += 60 * 60 * 1000L // 1 hour
        manager.autoCheck()
        assertEquals(1, server.requestCount)
        assertTrue(manager.state.value is DesktopUpdateState.Available)

        // Dismiss (user says "later"); the version is skipped.
        manager.dismiss()
        assertEquals(DesktopUpdateState.Hidden, manager.state.value)

        // Throttle expired: silent check runs and skips the dismissed version.
        now += 13 * 60 * 60 * 1000L
        enqueueRelease(releasesJson("3.1.0", listOf(exe), listOf(exeDl)))
        manager.autoCheck()
        assertEquals(2, server.requestCount)
        assertEquals(DesktopUpdateState.Hidden, manager.state.value)
    }

    @Test
    fun autoCheck_skipped_version_persists_across_manager_instances() {
        val (exe, exeDl) = exeAsset("3.1.0")
        enqueueRelease(releasesJson("3.1.0", listOf(exe), listOf(exeDl)))

        val first = newManager()
        first.autoCheck()
        assertTrue(first.state.value is DesktopUpdateState.Available)
        first.dismiss()
        assertEquals(DesktopUpdateState.Hidden, first.state.value)

        // A fresh manager (same prefs file) still skips the dismissed version.
        now += 13 * 60 * 60 * 1000L
        enqueueRelease(releasesJson("3.1.0", listOf(exe), listOf(exeDl)))
        val second = newManager()
        second.autoCheck()
        assertEquals(DesktopUpdateState.Hidden, second.state.value)
    }

    @Test
    fun autoCheck_disabled_flag_prevents_requests() {
        val (exe, exeDl) = exeAsset("3.1.0")
        val manager = newManager()
        manager.setAutoCheckEnabled(false)

        now += 13 * 60 * 60 * 1000L
        manager.autoCheck()
        assertEquals(0, server.requestCount)

        manager.setAutoCheckEnabled(true)
        enqueueRelease(releasesJson("3.1.0", listOf(exe), listOf(exeDl)))
        manager.autoCheck()
        assertEquals(1, server.requestCount)
    }

    // --- unsupported platform --------------------------------------------------

    @Test
    fun unsupported_platform_emits_check_failed_and_skips_requests() {
        val manager = newManager(isWindows = { false })
        assertFalse(manager.isSupported)

        manager.check(silent = false)
        assertEquals(DesktopUpdateState.Hidden, manager.state.value)
        assertEquals(listOf(DesktopUpdateNotice.CheckFailed), notices)

        manager.autoCheck()
        assertEquals(0, server.requestCount)

        // download() must be a no-op on unsupported platforms.
        manager.download()
        assertEquals(0, server.requestCount)
    }

    // --- download --------------------------------------------------------------

    @Test
    fun download_launches_installer_and_emits_started() {
        val (exe, exeDl) = exeAsset("3.1.0")
        enqueueRelease(releasesJson("3.1.0", listOf(exe), listOf(exeDl)))

        var launchedFile: File? = null
        val manager = newManager(
            launchInstaller = { file -> launchedFile = file; true },
            installerFetcher = { _, _, target -> target.writeText("installer-bytes") }
        )
        manager.check(silent = false)
        manager.download()

        assertEquals(DesktopUpdateState.Hidden, manager.state.value)
        assertTrue(launchedFile != null && launchedFile!!.exists())
        assertEquals(listOf(DesktopUpdateNotice.InstallerStarted), notices)
    }

    @Test
    fun download_failure_removes_target_and_reports_failed() {
        val (exe, exeDl) = exeAsset("3.1.0")
        enqueueRelease(releasesJson("3.1.0", listOf(exe), listOf(exeDl)))

        val manager = newManager(
            installerFetcher = { _, _, target -> target.writeText("broken") },
            launchInstaller = { false }
        )
        manager.check(silent = false)
        manager.download()

        val target = File(paths().dataDir, "updates/LogaRhythm-v3.1.0-windows.exe")
        assertFalse(target.exists())
        val state = manager.state.value
        assertTrue(state is DesktopUpdateState.Failed)
        assertEquals(listOf(DesktopUpdateNotice.InstallFailed), notices)
    }

    @Test
    fun download_fetch_failure_reports_failed() {
        val (exe, exeDl) = exeAsset("3.1.0")
        enqueueRelease(releasesJson("3.1.0", listOf(exe), listOf(exeDl)))

        val manager = newManager(
            installerFetcher = { _, _, _ -> throw java.io.IOException("network down") }
        )
        manager.check(silent = false)
        manager.download()

        val state = manager.state.value
        assertTrue(state is DesktopUpdateState.Failed)
        assertEquals(listOf(DesktopUpdateNotice.InstallFailed), notices)
    }

    @Test
    fun download_with_no_release_is_noop() {
        val manager = newManager()
        manager.download()
        assertEquals(DesktopUpdateState.Hidden, manager.state.value)
        assertEquals(0, server.requestCount)
    }
}
