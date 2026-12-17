package com.platelog.offline.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.graphics.Bitmap
import com.platelog.offline.util.Persian
import java.nio.FloatBuffer
import kotlin.math.exp

data class OcrResult(val text: String, val confidence: Float)

/**
 * Whole-plate CRNN reader (CTC, greedy decoding) on ONNX Runtime.
 *
 * The CTC blank index is detected from the output itself (the most frequent argmax class is the
 * blank), and the decoded text is tried in both reading orders; the first structurally valid
 * Iranian plate (2 digits, letter, 3 digits, 2-digit region) wins.
 */
class PlateOcr(
    private val env: OrtEnvironment,
    private val session: OrtSession,
    private val labels: List<String>,
    private val cfg: ModelConfig
) : AutoCloseable {

    private val inputName = session.inputNames.first()

    fun read(crop: Bitmap): OcrResult {
        val w = cfg.ocrWidth
        val h = cfg.ocrHeight
        val scaled = Bitmap.createScaledBitmap(crop, w, h, true)
        val px = IntArray(w * h)
        scaled.getPixels(px, 0, w, 0, 0, w, h)
        if (scaled !== crop) scaled.recycle()

        val data = FloatArray(w * h)
        for (i in px.indices) {
            val p = px[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val gray = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            data[i] = (gray - cfg.ocrMean) / cfg.ocrStd
        }

        val tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(data), longArrayOf(1, 1, h.toLong(), w.toLong()))
        val logits: Array<FloatArray> = tensor.use { t -> // [T][C]
            session.run(mapOf(inputName to t)).use { result ->
                toTimeMajor(result.get(0).value)
            }
        }
        return decode(logits)
    }

    /** Converts [1,T,C], [T,1,C] or [1,C,T] outputs to [T][C]. */
    private fun toTimeMajor(value: Any?): Array<FloatArray> {
        @Suppress("UNCHECKED_CAST")
        val a = value as Array<Array<FloatArray>>
        val d0 = a.size
        val d1 = a[0].size
        val d2 = a[0][0].size
        val l = labels.size
        fun isClassDim(n: Int) = n == l || n == l + 1
        return when {
            isClassDim(d2) && d0 == 1 -> a[0]                                   // [1, T, C]
            isClassDim(d2) && d1 == 1 -> Array(d0) { a[it][0] }                  // [T, 1, C]
            isClassDim(d1) && d0 == 1 -> Array(d2) { t -> FloatArray(d1) { c -> a[0][c][t] } } // [1, C, T]
            else -> error("Unexpected OCR output shape [$d0,$d1,$d2] for ${labels.size} labels")
        }
    }

    private fun argmax(row: FloatArray): Int {
        var arg = 0
        var mx = row[0]
        for (k in 1 until row.size) if (row[k] > mx) { mx = row[k]; arg = k }
        return arg
    }

    private fun decode(logits: Array<FloatArray>): OcrResult {
        val c = logits[0].size
        val l = labels.size

        // The blank dominates CTC output, so the most frequent argmax class is the blank.
        val counts = IntArray(c)
        for (row in logits) counts[argmax(row)]++
        val blankByFreq = counts.indices.maxByOrNull { counts[it] } ?: 0

        // (blankIndex, labelOffset): char for class k is labels[k - labelOffset]
        val hyps = LinkedHashSet<Pair<Int, Int>>()
        if (c == l + 1) {
            if (blankByFreq == 0) hyps.add(0 to 1) else hyps.add(l to 0)
            hyps.add(l to 0)
            hyps.add(0 to 1)
        } else {
            hyps.add(blankByFreq to 0)
            hyps.add((c - 1) to 0)
            hyps.add(0 to 0)
        }

        var fallback: OcrResult? = null
        for ((blank, offset) in hyps) {
            val (tokens, conf) = greedy(logits, blank, offset)
            for (ordered in listOf(tokens, tokens.reversed())) {
                val text = ordered.joinToString("")
                if (Persian.parsePlate(text) != null) return OcrResult(text, conf)
            }
            if (fallback == null) fallback = OcrResult(tokens.joinToString(""), conf)
        }
        return fallback ?: OcrResult("", 0f)
    }

    private fun greedy(logits: Array<FloatArray>, blank: Int, offset: Int): Pair<List<String>, Float> {
        val tokens = ArrayList<String>()
        var prev = -1
        var confSum = 0f
        var confN = 0
        for (row in logits) {
            val arg = argmax(row)
            if (arg != blank && arg != prev) {
                val idx = arg - offset
                if (idx in labels.indices) {
                    tokens.add(labels[idx])
                    confSum += probability(row, arg)
                    confN++
                }
            }
            prev = arg
        }
        val conf = if (confN == 0) 0f else confSum / confN
        return tokens to conf
    }

    /** Softmax probability of class [k]; if the row already looks like probabilities it is used as is. */
    private fun probability(row: FloatArray, k: Int): Float {
        var sum = 0f
        var nonNeg = true
        for (v in row) { sum += v; if (v < 0f) nonNeg = false }
        if (nonNeg && sum in 0.98f..1.02f) return row[k]
        val mx = row.max()
        var denom = 0.0
        for (v in row) denom += exp((v - mx).toDouble())
        return (exp((row[k] - mx).toDouble()) / denom).toFloat()
    }

    override fun close() {
        session.close()
    }
}
