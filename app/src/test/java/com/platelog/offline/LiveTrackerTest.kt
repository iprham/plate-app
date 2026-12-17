package com.platelog.offline

import com.platelog.offline.live.LiveTracker
import com.platelog.offline.live.LiveTracker.Reading
import com.platelog.offline.util.PlateParts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LiveTrackerTest {
    private val a = PlateParts("27", "م", "324", "38")
    private val aMisread = PlateParts("27", "م", "824", "38")   // one character different
    private val b = PlateParts("12", "ب", "345", "11")
    private var frame = 0L

    private fun read(t: LiveTracker<Int>, p: PlateParts, ms: Long, conf: Float = 0.9f, payload: Int = 0) =
        t.offer(Reading(p, conf, payload, ms, ++frame))

    @Test fun savedOnceAfterTwoFrames() {
        val t = LiveTracker<Int>(stableFrames = 2)
        assertNull(read(t, a, 0))
        assertNotNull(read(t, a, 200))
        assertNull(read(t, a, 400))
        assertNull(read(t, a, 600))
    }

    @Test fun singleGlimpseIsNotSaved() {
        val t = LiveTracker<Int>()
        assertNull(read(t, a, 0))
        assertNull(read(t, a, 10_000))   // the first reading expired after 4 s
    }

    @Test fun plateThatStaysInViewIsSavedOnlyOnce() {
        val t = LiveTracker<Int>(cooldownMs = 60_000)
        var hits = 0
        var ms = 0L
        while (ms <= 300_000) { if (read(t, a, ms) != null) hits++; ms += 1000 }
        assertEquals(1, hits)
    }

    @Test fun samePlateAfterCooldownIsSavedAgain() {
        val t = LiveTracker<Int>(cooldownMs = 60_000)
        read(t, a, 0); assertNotNull(read(t, a, 200))
        assertNull(read(t, a, 30_000)); // refreshes the timer, still suppressed
        read(t, a, 100_000); assertNotNull(read(t, a, 100_200))
    }

    @Test fun oneCharacterMisreadCountsAsSamePlate() {
        val t = LiveTracker<Int>()
        read(t, a, 0); assertNotNull(read(t, aMisread, 200))
        assertNull(read(t, a, 400))
    }

    @Test fun mostFrequentReadingWinsAndSharpestFrameIsKept() {
        val t = LiveTracker<Int>(stableFrames = 3)
        read(t, aMisread, 0, 0.95f, payload = 1)
        read(t, a, 200, 0.70f, payload = 2)
        val hit = read(t, a, 400, 0.80f, payload = 3)
        assertNotNull(hit)
        assertEquals(a, hit!!.parts)
        assertEquals(1, hit.payload)   // payload of the highest-confidence frame
    }

    @Test fun twoDifferentPlatesInOneFrame() {
        val t = LiveTracker<Int>()
        t.offer(Reading(a, 0.9f, 0, 0, 1)); t.offer(Reading(b, 0.9f, 0, 0, 1))
        assertNotNull(t.offer(Reading(a, 0.9f, 0, 200, 2)))
        assertNotNull(t.offer(Reading(b, 0.9f, 0, 200, 2)))
    }

    @Test fun twoSimilarPlatesInOneFrameAreNotMerged() {
        val t = LiveTracker<Int>()
        t.offer(Reading(a, 0.9f, 0, 0, 1)); t.offer(Reading(aMisread, 0.9f, 0, 0, 1))
        assertNotNull(t.offer(Reading(a, 0.9f, 0, 200, 2)))
        assertNotNull(t.offer(Reading(aMisread, 0.9f, 0, 200, 2)))
    }
}
