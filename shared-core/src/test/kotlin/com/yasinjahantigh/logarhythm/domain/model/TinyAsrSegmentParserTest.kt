package com.yasinjahantigh.logarhythm.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TinyAsrSegmentParserTest {

    @Test
    fun `parses the json array returned by tinyasr_file_next`() {
        val json = """[{"text":"hello","start":0.0,"end":1.5},{"text":"world","start":1.8,"end":2.4}]"""

        val segments = TinyAsrSegmentParser.parseAll(json)

        assertEquals(2, segments.size)
        assertEquals("hello", segments[0].text)
        assertEquals(0.0, segments[0].startSec, 1e-9)
        assertEquals(1.5, segments[0].endSec, 1e-9)
        assertEquals("world", segments[1].text)
        assertEquals(1.8, segments[1].startSec, 1e-9)
        assertEquals(2.4, segments[1].endSec, 1e-9)
    }

    @Test
    fun `appends pieces to an existing list`() {
        val target = ArrayList<NativeSegment>()

        TinyAsrSegmentParser.parse("""[{"text":"a","start":0.0,"end":0.5}]""", target)
        TinyAsrSegmentParser.parse("""[{"text":"b","start":0.6,"end":1.0}]""", target)

        assertEquals(listOf("a", "b"), target.map { it.text })
    }

    @Test
    fun `skips malformed entries but keeps the valid ones`() {
        val json = """
            [{"text":"  ","start":0.0,"end":1.0},
             {"text":"ok","start":-1.0,"end":1.0},
             {"text":"bad","start":2.0,"end":1.0},
             {"text":"good","start":3.0,"end":4.0}]
        """.trimIndent()

        val segments = TinyAsrSegmentParser.parseAll(json)

        assertEquals(1, segments.size)
        assertEquals("good", segments[0].text)
    }

    @Test
    fun `non json payload is treated as a native error message`() {
        val segments = TinyAsrSegmentParser.parseAll("model load failed")

        assertTrue(segments.isEmpty())
    }

    @Test
    fun `blank payload yields no segments`() {
        assertTrue(TinyAsrSegmentParser.parseAll("   ").isEmpty())
    }
}
