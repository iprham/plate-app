package com.platelog.offline.live

import com.platelog.offline.util.PlateParts

/**
 * Decides when a plate seen by the live camera should be saved, exactly once.
 *
 * - A plate is saved after it has been read in [stableFrames] frames (similar readings are grouped:
 *   two readings that differ in at most one character count as the same plate).
 * - The reading that occurs most often wins; the sharpest frame (highest OCR confidence) is kept.
 * - After saving, the same plate is not saved again until it has been out of view for [cooldownMs];
 *   a plate that stays in view keeps refreshing that timer (a parked car is saved once).
 * Pure Kotlin (the payload type is generic), so it is unit-tested on the JVM.
 */
class LiveTracker<F>(
    private val stableFrames: Int = 2,
    @Volatile var cooldownMs: Long = 60_000L,
    private val clusterTtlMs: Long = 4_000L
) {
    class Reading<F>(
        val parts: PlateParts, val conf: Float, val payload: F, val timeMs: Long, val frameId: Long
    )

    class Hit<F>(val parts: PlateParts, val conf: Float, val payload: F)

    private class Cluster<F>(var lastSeen: Long) {
        val counts = HashMap<String, Int>()
        val parts = HashMap<String, PlateParts>()
        val bestConf = HashMap<String, Float>()
        var total = 0
        var payload: F? = null
        var payloadConf = -1f
        var lastFrame = -1L
        var repKey = ""
    }

    private class Saved(val key: String, var lastSeen: Long, var lastFrame: Long)

    private val clusters = ArrayList<Cluster<F>>()
    private val saved = ArrayList<Saved>()

    companion object {
        fun keyOf(p: PlateParts): String = p.first + p.letter.take(1) + p.last + p.region

        fun similar(a: String, b: String): Boolean {
            if (a.length != b.length) return false
            var diff = 0
            for (i in a.indices) if (a[i] != b[i]) diff++
            return diff <= 1
        }
    }

    /** Offers one reading; returns a [Hit] when the plate should be saved now. */
    @Synchronized
    fun offer(r: Reading<F>): Hit<F>? {
        val now = r.timeMs
        clusters.removeAll { now - it.lastSeen > clusterTtlMs }
        saved.removeAll { now - it.lastSeen > cooldownMs }

        val key = keyOf(r.parts)
        // already saved recently -> still in view, just refresh its timer
        val s = saved.firstOrNull { it.lastFrame != r.frameId && similar(it.key, key) }
        if (s != null) {
            s.lastSeen = now
            s.lastFrame = r.frameId
            return null
        }

        // two plates in the same frame are different plates, so a cluster takes one reading per frame
        var c = clusters.firstOrNull { it.lastFrame != r.frameId && similar(it.repKey, key) }
        if (c == null) {
            c = Cluster(now)
            clusters.add(c)
        }
        c.total++
        c.lastSeen = now
        c.lastFrame = r.frameId
        c.counts[key] = (c.counts[key] ?: 0) + 1
        c.parts[key] = r.parts
        if (r.conf > (c.bestConf[key] ?: -1f)) c.bestConf[key] = r.conf
        if (r.conf > c.payloadConf) {
            c.payloadConf = r.conf
            c.payload = r.payload
        }
        var best = key
        for ((k, n) in c.counts) {
            val bn = c.counts.getValue(best)
            if (n > bn || (n == bn && (c.bestConf[k] ?: 0f) > (c.bestConf[best] ?: 0f))) best = k
        }
        c.repKey = best

        if (c.total >= stableFrames) {
            clusters.remove(c)
            saved.add(Saved(best, now, r.frameId))
            @Suppress("UNCHECKED_CAST")
            return Hit(c.parts.getValue(best), c.bestConf.getValue(best), c.payload as F)
        }
        return null
    }

    /** Forgets plates that were seen but not yet saved (when the camera is closed). */
    @Synchronized
    fun clearPending() { clusters.clear() }
}
