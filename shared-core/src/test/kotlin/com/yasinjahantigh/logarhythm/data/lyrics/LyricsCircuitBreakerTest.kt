package com.yasinjahantigh.logarhythm.data.lyrics

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsCircuitBreakerTest {

    @Test
    fun `only one half open probe is allowed after cooldown`() {
        val breaker = LyricsCircuitBreaker()
        repeat(3) { breaker.recordFailure("lrclib", now = 1_000L) }

        assertTrue(breaker.isOpen("lrclib", now = 2_000L))
        assertFalse(breaker.isOpen("lrclib", now = 700_000L))
        assertTrue(breaker.isOpen("lrclib", now = 700_000L))
    }

    @Test
    fun `cancelled half open probe releases the probe slot`() {
        val breaker = LyricsCircuitBreaker()
        repeat(3) { breaker.recordFailure("lrclib", now = 1_000L) }

        assertFalse(breaker.isOpen("lrclib", now = 700_000L))
        breaker.recordCancellation("lrclib")
        assertFalse(breaker.isOpen("lrclib", now = 700_000L))
    }
}
