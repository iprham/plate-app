package com.platelog.offline

import com.platelog.offline.util.PlateParts
import com.platelog.offline.voice.SpeechSegmenter
import com.platelog.offline.voice.VoiceParser
import com.platelog.offline.voice.VoiceVocab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

class VoiceParserTest {
    private val parser: VoiceParser by lazy {
        val json = File("src/main/assets/voice/words.json").readText(Charsets.UTF_8)
        VoiceParser(VoiceVocab.fromJson(json))
    }

    private fun check(text: String, first: String, letter: String, last: String, region: String) {
        assertEquals(text, PlateParts(first, letter, last, region), parser.parse(text).parts)
    }

    @Test fun fullNumbers() {
        check("بیست و هفت میم سیصد و بیست و چهار سی و هشت", "27", "م", "324", "38")
        check("بیست و هفت میم سیصد و بیست و چهار ایران سی و هشت", "27", "م", "324", "38")
        check("بیست و هفت ب صد و پنج ده", "27", "ب", "105", "10")
        check("بیست و هفت سین سیصد سی و هشت", "27", "س", "300", "38")
    }

    @Test fun digitByDigit() {
        check("دو هفت میم سه دو چهار سه هشت", "27", "م", "324", "38")
        check("دو هفت میم سه دو چهار ایران سه هشت", "27", "م", "324", "38")
        check("صفر دو الف صفر صفر یک شصت و یک", "02", "الف", "001", "61")
    }

    @Test fun mixed() {
        check("بیست و هفت میم سه دو چهار سی و هشت", "27", "م", "324", "38")
        check("دو هفت میم سیصد و بیست و چهار سه هشت", "27", "م", "324", "38")
    }

    @Test fun extraLetters() {
        check("دو هفت چ سه دو چهار سه هشت", "27", "چ", "324", "38")
        check("دو هفت حا سه دو چهار سه هشت", "27", "ح", "324", "38")
        check("دو هفت خا سه دو چهار سه هشت", "27", "خ", "324", "38")
    }

    @Test fun digitsAsNumerals() {
        check("27 م 324 ایران 38", "27", "م", "324", "38")
    }

    @Test fun incompleteKeepsUnknownMarkers() {
        val p = parser.parse("بیست و هفت میم سه دو چهار")
        assertEquals(PlateParts("27", "م", "324", "??"), p.parts)
        assertFalse(p.isComplete)
        assertTrue(p.needsReview)
        assertEquals(5, p.digitCount)
        val nothing = parser.parse("")
        assertEquals(PlateParts("??", "?", "???", "??"), nothing.parts)
        assertFalse(nothing.letterKnown)
    }

    @Test fun completeIsNotFlagged() {
        val p = parser.parse("دو هفت میم سه دو چهار سه هشت")
        assertTrue(p.isComplete)
        assertFalse(p.needsReview)
    }

    @Test fun similarSoundingLettersOfferAlternatives() {
        val p = parser.parse("بیست و هفت سین سه دو چهار سه هشت")
        assertTrue(p.letterAlternatives.contains("ث"))
    }
}

class SpeechSegmenterTest {
    private fun frame(amp: Double, n: Int): ShortArray =
        ShortArray(n) { (amp * sin(2 * PI * 200 * it / 16000.0)).toInt().toShort() }

    @Test fun segmentHasOneAndHalfSecondBeforeAndAfter() {
        val seg = SpeechSegmenter()
        val n = seg.frameSamples
        var out: ShortArray? = null
        repeat(40) { assertNull(seg.push(frame(60.0, n))) }      // 2 s of quiet
        repeat(20) { seg.push(frame(5000.0, n))?.let { out = it } }  // 1 s of speech
        repeat(40) { seg.push(frame(60.0, n))?.let { out = it } }    // 2 s of quiet
        val o = out
        assertNotNull(o)
        // 1.65 s before the trigger (incl. 150 ms detection) + 0.85 s rest of speech + 1.5 s after = 4.0 s
        assertEquals(80 * n, o!!.size)
    }

    @Test fun silenceNeverProducesASegment() {
        val seg = SpeechSegmenter()
        repeat(400) { assertNull(seg.push(frame(60.0, seg.frameSamples))) }
    }
}
