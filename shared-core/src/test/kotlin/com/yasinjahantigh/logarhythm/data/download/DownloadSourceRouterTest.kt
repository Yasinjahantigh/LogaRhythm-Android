package com.yasinjahantigh.logarhythm.data.download

import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DownloadSourceRouterTest {

    private fun createRouter(): DownloadSourceRouter {
        return DownloadSourceRouter(vpnStateProvider = VpnStateProvider { false }, baseClient = OkHttpClient())
    }

    @Test
    fun `when VPN is OFF, RadioJavan is prioritized first`() {
        val router = createRouter()
        val ordered = router.sortByMeasuredSpeed(
            candidates = listOf(
                DownloadSource.PERSIAN_WEB,
                DownloadSource.SAAVN,
                DownloadSource.DEEZER,
                DownloadSource.RADIOJAVAN
            ),
            vpnActive = false
        )
        assertEquals(DownloadSource.RADIOJAVAN, ordered.first())
        assertEquals(DownloadSource.SAAVN, ordered.last())
    }

    @Test
    fun `when VPN is ON, sources are sorted by fastest measured latency`() {
        val router = createRouter()
        router.recordLatency(DownloadSource.SAAVN, elapsedMs = 190L, succeeded = true)
        router.recordLatency(DownloadSource.RADIOJAVAN, elapsedMs = 450L, succeeded = true)
        router.recordLatency(DownloadSource.DEEZER, elapsedMs = 310L, succeeded = true)

        val ordered = router.sortByMeasuredSpeed(
            candidates = listOf(
                DownloadSource.RADIOJAVAN,
                DownloadSource.DEEZER,
                DownloadSource.SAAVN
            ),
            vpnActive = true
        )
        assertEquals(
            listOf(
                DownloadSource.SAAVN,
                DownloadSource.DEEZER,
                DownloadSource.RADIOJAVAN
            ),
            ordered
        )
    }

    @Test
    fun `failed source is pushed to the end when VPN is ON`() {
        val router = createRouter()
        router.recordLatency(DownloadSource.SAAVN, elapsedMs = 5_000L, succeeded = false)
        router.recordLatency(DownloadSource.RADIOJAVAN, elapsedMs = 320L, succeeded = true)
        router.recordLatency(DownloadSource.DEEZER, elapsedMs = 680L, succeeded = true)

        val ordered = router.sortByMeasuredSpeed(
            candidates = listOf(
                DownloadSource.SAAVN,
                DownloadSource.DEEZER,
                DownloadSource.RADIOJAVAN
            ),
            vpnActive = true
        )
        assertEquals(DownloadSource.RADIOJAVAN, ordered.first())
        assertEquals(DownloadSource.SAAVN, ordered.last())
        assertFalse(ordered.first() == DownloadSource.SAAVN)
    }
}
