package com.yasinjahantigh.logarhythm.desktop

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import kotlin.concurrent.thread

/**
 * Keeps a single LogaRhythm process per user and hands later "Open with" requests to it.
 *
 * A second launch only drops the requested file in `open-requests/` and exits, so two copies never
 * scan the same library or write the same SQLite file. The running copy picks the request up with a
 * cheap directory poll (no sockets, so Windows never shows a firewall prompt).
 */
class DesktopSingleInstance(private val dataDir: File) : Closeable {

    private val lockFile = File(dataDir, "instance.lock")
    private val requestDir = File(dataDir, "open-requests").apply { mkdirs() }

    private var lockHandle: RandomAccessFile? = null
    private var lock: FileLock? = null
    private var watcher: Thread? = null

    @Volatile
    private var running = true

    /** Returns false when another copy already owns the lock. */
    fun acquire(): Boolean {
        return runCatching {
            val handle = RandomAccessFile(lockFile, "rw")
            val acquired = try {
                handle.channel.tryLock()
            } catch (_: OverlappingFileLockException) {
                null
            }
            if (acquired == null) {
                handle.close()
                false
            } else {
                lockHandle = handle
                lock = acquired
                true
            }
        }.getOrDefault(false)
    }

    /** Drops a request for the running copy; it is picked up within a few hundred milliseconds. */
    fun sendToRunningInstance(file: File?) {
        runCatching {
            val name = "req-${System.currentTimeMillis()}-${System.nanoTime()}"
            val temp = File(requestDir, "$name.tmp")
            temp.writeText(file?.absolutePath.orEmpty(), Charsets.UTF_8)
            temp.renameTo(File(requestDir, "$name.txt"))
        }
    }

    /** Blocking loop; call it from a background thread (or `withContext(Dispatchers.IO)`). */
    fun watch(onRequest: (File?) -> Unit) {
        watcher = thread(isDaemon = true, name = "logarhythm-open-requests") {
            while (running) {
                val requests = requestDir
                    .listFiles { file -> file.isFile && file.name.endsWith(".txt") }
                    .orEmpty()
                    .sortedBy { it.name }
                for (request in requests) {
                    val path = runCatching { request.readText(Charsets.UTF_8).trim() }.getOrNull()
                    runCatching { request.delete() }
                    onRequest(path?.takeIf { it.isNotEmpty() }?.let(::File))
                }
                runCatching { Thread.sleep(400L) }
            }
        }
    }

    override fun close() {
        running = false
        runCatching { watcher?.interrupt() }
        runCatching { lock?.release() }
        runCatching { lockHandle?.close() }
    }
}