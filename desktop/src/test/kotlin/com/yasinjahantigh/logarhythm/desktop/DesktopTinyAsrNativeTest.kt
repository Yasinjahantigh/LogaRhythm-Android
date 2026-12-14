package com.yasinjahantigh.logarhythm.desktop

import com.sun.jna.Platform
import com.yasinjahantigh.logarhythm.data.audio.DesktopTinyAsrBinding
import com.yasinjahantigh.logarhythm.domain.model.NativeEngineUnavailableException
import org.junit.Assume.assumeTrue
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class DesktopTinyAsrNativeTest {
    @Test
    fun packagedNativeEngineLoadsAndMatchesApiVersion() {
        val fileName = System.mapLibraryName("tinyasr")
        val resource = "/${Platform.RESOURCE_PREFIX}/$fileName"
        assumeTrue("Native engine was not built for this host", javaClass.getResource(resource) != null)

        val available = DesktopTinyAsrBinding.isAvailable()
        assertTrue(
            DesktopTinyAsrBinding.getLoadError() ?: "TinyASR native engine did not load",
            available
        )
    }

    @Test
    fun invalidModelsReturnAnEngineErrorInsteadOfAJnaFailure() {
        assumeTrue("Native engine was not built for this host", DesktopTinyAsrBinding.isAvailable())

        try {
            DesktopTinyAsrBinding().transcribe(
                asr = byteArrayOf(1),
                vad = byteArrayOf(2),
                pcm = floatArrayOf(0f),
                langs = listOf("en"),
                beam = 4,
                onProgress = {}
            )
            fail("Invalid models should be rejected")
        } catch (e: NativeEngineUnavailableException) {
            assertTrue(e.message.orEmpty(), e.message.orEmpty().contains("could not load the model"))
        }
    }
}
