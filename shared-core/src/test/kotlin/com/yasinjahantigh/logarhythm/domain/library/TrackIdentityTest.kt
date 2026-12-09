package com.yasinjahantigh.logarhythm.domain.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackIdentityTest {

    @Test
    fun `arabic and persian letter variants collapse to one key`() {
        val persian = TrackIdentity.trackKey("کاوه یغمایی", "شب")
        val arabic = TrackIdentity.trackKey("كاوه يغمائي", "شب")
        assertEquals(persian, arabic)
    }

    @Test
    fun `zero width non joiner and diacritics are ignored`() {
        val plain = TrackIdentity.trackKey("حامد", "خونه")
        val decorated = TrackIdentity.trackKey("حامد", "خونه‌ی من")
        assertNotEquals(plain, decorated)
        assertEquals("خونه ی من", TrackIdentity.normalize("خونه‌ی من"))
        assertEquals("ها", TrackIdentity.normalize("هَا"))
    }

    @Test
    fun `download noise is stripped from the key and the title`() {
        val noisy = TrackIdentity.trackKey("Artist", "[320] Song Name (Official Audio)")
        val clean = TrackIdentity.trackKey("Artist", "Song Name")
        assertEquals(clean, noisy)
        assertEquals("Song Name", TrackIdentity.cleanTitle("[320] Song Name (Official Audio)"))
    }

    @Test
    fun `version keywords stay in the key`() {
        val studio = TrackIdentity.trackKey("Artist", "Song")
        val live = TrackIdentity.trackKey("Artist", "Song (Live at Wembley)")
        val remix = TrackIdentity.trackKey("Artist", "Song - Remix")
        assertNotEquals(studio, live)
        assertNotEquals(studio, remix)
        assertTrue(live.endsWith("::live"))
        assertTrue(remix.endsWith("::remix"))
    }

    @Test
    fun `persian version keywords are recognised`() {
        val studio = TrackIdentity.trackKey("خواننده", "آهنگ")
        val live = TrackIdentity.trackKey("خواننده", "آهنگ (زنده)")
        assertNotEquals(studio, live)
        assertEquals("live", TrackIdentity.versionTag("آهنگ (زنده)"))
    }

    @Test
    fun `featuring credit is ignored`() {
        val solo = TrackIdentity.trackKey("Artist", "Song")
        val feat = TrackIdentity.trackKey("Artist", "Song (feat. Other)")
        assertEquals(solo, feat)
    }

    @Test
    fun `blank titles produce no key`() {
        assertEquals("", TrackIdentity.trackKey("Artist", "   "))
    }

    @Test
    fun `digits are normalised across scripts`() {
        assertEquals("track 128", TrackIdentity.normalize("Track ۱۲۸"))
        assertEquals("2019", TrackIdentity.normalize("٢٠١٩"))
    }
}