package com.yasinjahantigh.logarhythm.desktop.download

import com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean

class DesktopYtDlpManagerTest {

    private class HangingProcess : Process() {
        private val destroyed = AtomicBoolean(false)
        override fun getOutputStream(): OutputStream = ByteArrayOutputStream()
        override fun getInputStream(): InputStream = ByteArrayInputStream(ByteArray(0))
        override fun getErrorStream(): InputStream = ByteArrayInputStream(ByteArray(0))
        override fun waitFor(): Int = 0
        override fun exitValue(): Int = 0
        override fun destroy() {
            destroyed.set(true)
        }
        override fun destroyForcibly(): Process {
            destroyed.set(true)
            return this
        }
        override fun isAlive(): Boolean = !destroyed.get()
    }

    @Test
    fun processWatchdogKillsChildWhenCoroutineIsCancelled() = runBlocking {
        val temp = Files.createTempDirectory("yt_dlp_watchdog_test").toFile()
        try {
            val paths = DesktopPaths(File(temp, "AppData"), File(temp, "Music"))
            val manager = DesktopYtDlpManager(paths, OkHttpClient())
            val process = HangingProcess()
            val job = Job()
            val watchdogs = manager.watchProcess(process, job, 60_000L, AtomicBoolean(false))

            job.cancel()
            withTimeout(2_000L) {
                while (process.isAlive) delay(10L)
            }

            assertTrue(!process.isAlive)
            watchdogs.forEach { it.cancel(false) }
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test
    fun processWatchdogKillsChildWhenTimeoutExpires() = runBlocking {
        val temp = Files.createTempDirectory("yt_dlp_timeout_test").toFile()
        try {
            val paths = DesktopPaths(File(temp, "AppData"), File(temp, "Music"))
            val manager = DesktopYtDlpManager(paths, OkHttpClient())
            val process = HangingProcess()
            val timedOut = AtomicBoolean(false)
            val watchdogs = manager.watchProcess(process, Job(), 25L, timedOut)

            withTimeout(2_000L) {
                while (process.isAlive) delay(10L)
            }

            assertTrue(timedOut.get())
            watchdogs.forEach { it.cancel(false) }
        } finally {
            temp.deleteRecursively()
        }
    }
}
