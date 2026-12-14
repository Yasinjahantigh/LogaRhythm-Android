package com.yasinjahantigh.logarhythm.domain.lyrics

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsSyncPromptPolicyTest {
    private val policy = LyricsSyncPromptPolicy()

    @Test
    fun `offers an unsynced track only once per session`() {
        assertTrue(policy.shouldOffer("one", true, true, false))
        assertFalse(policy.shouldOffer("one", true, true, false))
        assertTrue(policy.shouldOffer("two", true, true, false))
    }

    @Test
    fun `ineligible updates do not consume the offer`() {
        assertFalse(policy.shouldOffer("one", false, true, false))
        assertFalse(policy.shouldOffer("one", true, false, false))
        assertFalse(policy.shouldOffer("one", true, true, true))
        assertFalse(policy.shouldOffer("", true, true, false))
        assertTrue(policy.shouldOffer("one", true, true, false))
    }

    @Test
    fun `dismissing the dialog does not make it reappear on progress updates`() {
        assertTrue(policy.shouldOffer("one", true, true, false))
        repeat(10) {
            assertFalse(policy.shouldOffer("one", true, true, false))
        }
    }
}
