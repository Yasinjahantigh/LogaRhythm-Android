package com.yasinjahantigh.logarhythm.data.model

import com.yasinjahantigh.logarhythm.domain.model.TinyAsrManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TinyAsrModelStoreTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `file names are derived from the pinned model urls`() {
        val store = FileTinyAsrModelStore(temporaryFolder.newFolder("tinyasr"), TinyAsrManifest.EN_FA)

        assertEquals("en-fa.tzf.gz", store.asrFile().name)
        assertEquals("silero_vad.onnx.gz", store.vadFile().name)
    }

    @Test
    fun `isInstalled is false when the directory is empty`() {
        val store = FileTinyAsrModelStore(temporaryFolder.newFolder("tinyasr"), TinyAsrManifest.EN_FA)

        assertFalse(store.isInstalled())
    }

    @Test
    fun `isInstalled is false when a file is empty`() {
        val dir = temporaryFolder.newFolder("tinyasr")
        val store = FileTinyAsrModelStore(dir, TinyAsrManifest.EN_FA)
        store.asrFile().writeBytes(ByteArray(0))
        store.vadFile().writeBytes(byteArrayOf(1, 2, 3))

        assertFalse(store.isInstalled())
    }

    @Test
    fun `isInstalled is true once both files are present`() {
        val dir = temporaryFolder.newFolder("tinyasr")
        val store = FileTinyAsrModelStore(dir, TinyAsrManifest.EN_FA)
        store.asrFile().writeBytes(byteArrayOf(1, 2, 3))
        store.vadFile().writeBytes(byteArrayOf(4, 5, 6))

        assertTrue(store.isInstalled())
    }
}
