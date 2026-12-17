package com.platelog.offline.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.graphics.Bitmap
import android.graphics.RectF
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min

data class Detection(val box: RectF, val score: Float)

/**
 * YOLO plate detector running on ONNX Runtime (CPU).
 * Supports the two common export layouts:
 *  - raw YOLOv8: [1, 4+nc, N] or [1, N, 4+nc] (cx, cy, w, h, class scores...) -> NMS applied here
 *  - end-to-end:  [1, N, 6] (x1, y1, x2, y2, score, class)
 */
class PlateDetector(
    private val env: OrtEnvironment,
    private val session: OrtSession,
    private val cfg: ModelConfig
) : AutoCloseable {

    private val inputName: String = session.inputNames.first()
    private val inputSize: Int

    init {
        val shape = (session.inputInfo[inputName]!!.info as ai.onnxruntime.TensorInfo).shape
        val h = shape.getOrNull(2) ?: -1L
        val w = shape.getOrNull(3) ?: -1L
        inputSize = if (h > 0 && w > 0 && h == w) h.toInt() else cfg.detectorInputSize
    }

    fun detect(bitmap: Bitmap, confThreshold: Float): List<Detection> {
        val s = inputSize
        val scale = min(s.toFloat() / bitmap.width, s.toFloat() / bitmap.height)
        val newW = max(1, (bitmap.width * scale).toInt())
        val newH = max(1, (bitmap.height * scale).toInt())
        val padX = (s - newW) / 2
        val padY = (s - newH) / 2

        val resized = Bitmap.createScaledBitmap(bitmap, newW, newH, true)
        val pixels = IntArray(newW * newH)
        resized.getPixels(pixels, 0, newW, 0, 0, newW, newH)
        if (resized !== bitmap) resized.recycle()

        val plane = s * s
        val data = FloatArray(3 * plane) { 114f / 255f }
        for (y in 0 until newH) {
            val rowOut = (y + padY) * s + padX
            val rowIn = y * newW
            for (x in 0 until newW) {
                val p = pixels[rowIn + x]
                val o = rowOut + x
                data[o] = ((p shr 16) and 0xFF) / 255f
                data[plane + o] = ((p shr 8) and 0xFF) / 255f
                data[2 * plane + o] = (p and 0xFF) / 255f
            }
        }

        val tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(data), longArrayOf(1, 3, s.toLong(), s.toLong()))
        @Suppress("UNCHECKED_CAST")
        val raw: Array<FloatArray> = tensor.use { t ->
            session.run(mapOf(inputName to t)).use { result ->
                (result.get(0).value as Array<Array<FloatArray>>)[0]
            }
        }

        val candidates = parse(raw, confThreshold)
        val kept = nms(candidates, cfg.detectorIou)

        // Map from letterboxed coordinates back to the source bitmap.
        return kept.map { d ->
            val b = RectF(
                ((d.box.left - padX) / scale).coerceIn(0f, bitmap.width.toFloat()),
                ((d.box.top - padY) / scale).coerceIn(0f, bitmap.height.toFloat()),
                ((d.box.right - padX) / scale).coerceIn(0f, bitmap.width.toFloat()),
                ((d.box.bottom - padY) / scale).coerceIn(0f, bitmap.height.toFloat())
            )
            Detection(b, d.score)
        }.filter { it.box.width() > 4f && it.box.height() > 4f }
    }

    private fun parse(out: Array<FloatArray>, conf: Float): List<Detection> {
        val d1 = out.size
        val d2 = if (d1 > 0) out[0].size else 0
        val list = ArrayList<Detection>()
        if (d1 == 0 || d2 == 0) return list

        // End-to-end layout [N, 6]
        if (d2 == 6 && d1 != 6 && d1 <= 1000) {
            for (row in out) {
                val score = row[4]
                if (score >= conf) list.add(Detection(RectF(row[0], row[1], row[2], row[3]), score))
            }
            return list
        }

        val channelsFirst = d1 < d2 // [C, N]
        val c = if (channelsFirst) d1 else d2
        val n = if (channelsFirst) d2 else d1
        if (c < 5) return list
        for (i in 0 until n) {
            fun v(ch: Int): Float = if (channelsFirst) out[ch][i] else out[i][ch]
            var best = 0f
            for (ch in 4 until c) best = max(best, v(ch))
            if (best < conf) continue
            val cx = v(0); val cy = v(1); val w = v(2); val h = v(3)
            list.add(Detection(RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2), best))
        }
        return list
    }

    private fun nms(dets: List<Detection>, iouThr: Float): List<Detection> {
        val sorted = dets.sortedByDescending { it.score }
        val kept = ArrayList<Detection>()
        for (d in sorted) {
            if (kept.none { iou(it.box, d.box) > iouThr }) kept.add(d)
        }
        return kept
    }

    private fun iou(a: RectF, b: RectF): Float {
        val l = max(a.left, b.left); val t = max(a.top, b.top)
        val r = min(a.right, b.right); val bt = min(a.bottom, b.bottom)
        val inter = max(0f, r - l) * max(0f, bt - t)
        val union = a.width() * a.height() + b.width() * b.height() - inter
        return if (union <= 0f) 0f else inter / union
    }

    override fun close() {
        session.close()
    }
}
