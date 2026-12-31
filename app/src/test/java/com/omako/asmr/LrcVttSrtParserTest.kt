package com.omako.asmr

import com.omako.asmr.domain.parser.LrcVttSrtParser
import com.omako.asmr.player.mergeLocalTranslatedLyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcVttSrtParserTest {

    @Test
    fun parseLrcWithOffsetAndMultiTimestamps() {
        val raw = """
            [offset:500]
            [00:01.50]First line
            [00:05.250][00:10.00]Repeated line
        """.trimIndent()

        val doc = LrcVttSrtParser.parse(raw, "lrc")
        assertEquals(500, doc.offsetMs)
        assertEquals(3, doc.lines.size)
        assertEquals(1500L, doc.lines[0].timeMs)
        assertEquals("First line", doc.lines[0].text)
        assertEquals(5250L, doc.lines[1].timeMs)
        assertEquals(10000L, doc.lines[2].timeMs)
        assertEquals("Repeated line", doc.lines[2].text)

        // With offset=500ms, at positionMs=1900 adjustedPos=1400 < 1500 -> -1
        assertEquals(-1, doc.findActiveIndex(1900L, 0))
        // At positionMs=2000 adjustedPos=1500 -> index 0
        assertEquals(0, doc.findActiveIndex(2000L, 0))
        // At positionMs=6000 adjustedPos=5500 -> index 1
        assertEquals(1, doc.findActiveIndex(6000L, 0))
        // User offset -500ms -> adjustedPos=5500+500=6000 -> still index 1
        assertEquals(1, doc.findActiveIndex(6000L, -500))
    }

    @Test
    fun parseVttStripsHtmlTags() {
        val raw = """
            WEBVTT

            00:00:02.500 --> 00:00:05.000
            <c.whisper>Hello</c> <b>world</b>

            00:01:01.000 --> 00:01:04.000
            Second cue
        """.trimIndent()

        val doc = LrcVttSrtParser.parse(raw, "vtt")
        assertEquals(2, doc.lines.size)
        assertEquals(2500L, doc.lines[0].timeMs)
        assertEquals("Hello world", doc.lines[0].text)
        assertEquals(61000L, doc.lines[1].timeMs)
    }

    @Test
    fun parseSrtAndSerializeLrc() {
        val raw = """
            1
            00:00:03,200 --> 00:00:06,000
            <i>Whispering</i>

            2
            00:00:07,000 --> 00:00:09,000
            Good night
        """.trimIndent()

        val doc = LrcVttSrtParser.parse(raw, "srt")
        assertEquals(2, doc.lines.size)
        assertEquals(3200L, doc.lines[0].timeMs)
        assertEquals("Whispering", doc.lines[0].text)

        val lrcOut = doc.toLrcString()
        assertTrue(lrcOut.contains("[00:03.20]Whispering"))
        assertTrue(lrcOut.contains("[00:07.00]Good night"))
    }

    @Test
    fun mergeLocalTranslatedLyricsPrefersEditedTranslation() {
        val orig = LrcVttSrtParser.parse("[00:01.00]おはよう\n[00:05.00]おやすみ", "lrc")
        val editedId = LrcVttSrtParser.parse("[00:01.50]Selamat pagi (diedit)\n[00:05.50]Selamat malam", "lrc")

        val merged = mergeLocalTranslatedLyrics(orig, editedId, preferTranslatedTiming = true)
        assertEquals(2, merged.lines.size)
        assertEquals(1500L, merged.lines[0].timeMs)
        assertEquals("おはよう", merged.lines[0].text)
        assertEquals("Selamat pagi (diedit)", merged.lines[0].translatedText)

        val extraLineId = LrcVttSrtParser.parse("[00:01.00]Pagi\n[00:03.00]Baris baru\n[00:05.00]Malam", "lrc")
        val mergedDiff = mergeLocalTranslatedLyrics(orig, extraLineId, preferTranslatedTiming = true)
        assertEquals(3, mergedDiff.lines.size)
        assertEquals("Baris baru", mergedDiff.lines[1].translatedText)
    }

    @Test
    fun vttAndSrtSerializationRoundTrips() {
        val originalLrc = LrcVttSrtParser.parse("[00:02.50]Baris satu\n[00:06.00]Baris dua", "lrc")
        val vttOut = originalLrc.toFormattedString("vtt")
        assertTrue(vttOut.startsWith("WEBVTT"))
        assertTrue(vttOut.contains("00:00:02.500 --> 00:00:06.000"))

        val reparsedFromVtt = LrcVttSrtParser.parse(vttOut, "vtt")
        assertEquals(2, reparsedFromVtt.lines.size)
        assertEquals(2500L, reparsedFromVtt.lines[0].timeMs)
        assertEquals("Baris satu", reparsedFromVtt.lines[0].text)

        val srtOut = originalLrc.toFormattedString("srt")
        assertTrue(srtOut.contains("00:00:02,500 --> 00:00:06,000"))
        val reparsedFromSrt = LrcVttSrtParser.parse(srtOut, "srt")
        assertEquals(2, reparsedFromSrt.lines.size)
        assertEquals(6000L, reparsedFromSrt.lines[1].timeMs)
    }

    @Test
    fun parseFlexibleTimestampFormats() {
        assertEquals(1500L, LrcVttSrtParser.parseFlexibleTimestampMs("00:01.50"))
        assertEquals(1500L, LrcVttSrtParser.parseFlexibleTimestampMs("[00:01.50]"))
        assertEquals(65_250L, LrcVttSrtParser.parseFlexibleTimestampMs("01:05.250"))
        assertEquals(3_661_000L, LrcVttSrtParser.parseFlexibleTimestampMs("01:01:01.000"))
        assertEquals(12_000L, LrcVttSrtParser.parseFlexibleTimestampMs("00:12"))
        assertNull(LrcVttSrtParser.parseFlexibleTimestampMs("00:99.00"))
        assertNull(LrcVttSrtParser.parseFlexibleTimestampMs("invalid"))
    }
}
