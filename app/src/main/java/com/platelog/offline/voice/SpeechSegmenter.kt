package com.platelog.offline.voice

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Energy-based speech segmenter. Feed it 50 ms frames. When speech starts it returns a segment that
 * contains [preMs] of audio BEFORE the speech, the whole speech, and [postMs] of silence AFTER it.
 * Pure Kotlin (no Android classes), so it can be unit-tested on the JVM.
 */
class SpeechSegmenter(
    private val sampleRate: Int = 16000,
    private val preMs: Int = 1500,
    private val postMs: Int = 1500,
    private val maxMs: Int = 25000
) {
    companion object {
        const val FRAME_MS = 50
        private const val START_FRAMES = 3          // 150 ms of loud frames to start
        private const val MIN_HI = 400.0
        private const val MIN_LO = 250.0
    }

    val frameSamples: Int = sampleRate * FRAME_MS / 1000

    private val ring = ArrayDeque<ShortArray>()
    private val ringMax = preMs / FRAME_MS + START_FRAMES
    private val seg = ArrayList<ShortArray>()
    private var noise = 120.0
    private var loudRun = 0
    private var silentFrames = 0

    var inSpeech: Boolean = false
        private set
    /** 0..1 loudness of the last frame, for the level meter. */
    var level: Float = 0f
        private set

    fun reset() {
        ring.clear(); seg.clear(); loudRun = 0; silentFrames = 0; inSpeech = false; level = 0f
    }

    private fun rms(f: ShortArray): Double {
        var sum = 0.0
        for (x in f) sum += x.toDouble() * x.toDouble()
        return sqrt(sum / max(1, f.size))
    }

    /** Returns the finished segment (PCM) when speech has ended, otherwise null. */
    fun push(frame: ShortArray): ShortArray? {
        val r = rms(frame)
        level = min(1.0, r / 6000.0).toFloat()
        val hi = max(noise * 3.5, MIN_HI)
        val lo = max(noise * 2.0, MIN_LO)

        if (!inSpeech) {
            ring.addLast(frame)
            while (ring.size > ringMax) ring.removeFirst()
            if (r > hi) loudRun++ else {
                loudRun = 0
                noise += (r - noise) * (if (r < noise) 0.2 else 0.02)
                noise = min(noise, 3000.0)
            }
            if (loudRun >= START_FRAMES) {
                inSpeech = true
                seg.clear(); seg.addAll(ring); ring.clear()
                silentFrames = 0
            }
            return null
        }

        seg.add(frame)
        if (r > lo) silentFrames = 0 else silentFrames++
        val ended = silentFrames * FRAME_MS >= postMs
        val tooLong = seg.size * FRAME_MS >= maxMs
        if (ended || tooLong) return finish()
        return null
    }

    /** Ends the current segment right now (user pressed stop). Null if no speech was in progress. */
    fun flush(): ShortArray? = if (inSpeech) finish() else null

    private fun finish(): ShortArray {
        val total = seg.sumOf { it.size }
        val out = ShortArray(total)
        var o = 0
        for (f in seg) { System.arraycopy(f, 0, out, o, f.size); o += f.size }
        seg.clear(); ring.clear()
        inSpeech = false; loudRun = 0; silentFrames = 0
        return out
    }
}
