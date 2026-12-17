package com.platelog.offline.ml

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import com.platelog.offline.util.PlateParts
import com.platelog.offline.util.Persian

data class PlateCandidate(
    val box: RectF,
    val detectionScore: Float,
    val crop: Bitmap,
    val rawText: String,
    /** Null when the OCR text is not a structurally valid Iranian plate. */
    val parts: PlateParts?,
    val ocrConfidence: Float
)

class ModelsMissingException(message: String) : Exception(message)

/** End-to-end offline pipeline: detect plates -> crop -> OCR -> structure/validate. */
class PlateRecognizer private constructor(
    private val detector: PlateDetector,
    private val fallbackDetector: PlateDetector?,
    private val ocr: PlateOcr,
    private val cfg: ModelConfig
) : AutoCloseable {

    fun recognize(bitmap: Bitmap, confThreshold: Float): List<PlateCandidate> {
        var dets = detector.detect(bitmap, confThreshold)
        if (dets.isEmpty() && fallbackDetector != null) {
            dets = fallbackDetector.detect(bitmap, confThreshold)
        }
        return dets.sortedByDescending { it.score }.mapNotNull { d ->
            val padX = d.box.width() * cfg.cropPadding
            val padY = d.box.height() * cfg.cropPadding
            val l = (d.box.left - padX).toInt().coerceIn(0, bitmap.width - 1)
            val t = (d.box.top - padY).toInt().coerceIn(0, bitmap.height - 1)
            val r = (d.box.right + padX).toInt().coerceIn(l + 1, bitmap.width)
            val b = (d.box.bottom + padY).toInt().coerceIn(t + 1, bitmap.height)
            if (r - l < 4 || b - t < 4) return@mapNotNull null
            val crop = Bitmap.createBitmap(bitmap, l, t, r - l, b - t)
            val ocrResult = try {
                ocr.read(crop)
            } catch (e: Exception) {
                OcrResult("", 0f)
            }
            PlateCandidate(
                box = d.box,
                detectionScore = d.score,
                crop = crop,
                rawText = ocrResult.text,
                parts = Persian.parsePlate(ocrResult.text),
                ocrConfidence = ocrResult.confidence
            )
        }
    }

    override fun close() {
        detector.close()
        fallbackDetector?.close()
        ocr.close()
    }

    companion object {
        private fun assetExists(ctx: Context, dir: String, name: String): Boolean =
            try { ctx.assets.list(dir)?.contains(name) == true } catch (_: Exception) { false }

        /** Lists required model files that are absent from the APK assets. */
        fun missingFiles(ctx: Context): List<String> {
            val cfg = ModelConfig.load(ctx)
            return listOf(cfg.detectorFile, cfg.ocrFile, cfg.ocrLabelsFile)
                .filterNot { assetExists(ctx, "models", it) }
        }

        fun load(ctx: Context): PlateRecognizer {
            val cfg = ModelConfig.load(ctx)
            val missing = missingFiles(ctx)
            if (missing.isNotEmpty()) {
                throw ModelsMissingException(
                    "Model files missing from the app: ${missing.joinToString()}. " +
                        "Build the app with the model files in assets/models (see README)."
                )
            }
            val env = OrtEnvironment.getEnvironment()
            fun session(file: String): OrtSession {
                val bytes = ctx.assets.open("models/$file").use { it.readBytes() }
                val opts = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4))
                }
                return env.createSession(bytes, opts)
            }
            val detector = PlateDetector(env, session(cfg.detectorFile), cfg)
            val fallback = if (assetExists(ctx, "models", cfg.detectorFallbackFile))
                PlateDetector(env, session(cfg.detectorFallbackFile), cfg) else null
            val labels = ModelConfig.parseLabels(
                ctx.assets.open("models/${cfg.ocrLabelsFile}").bufferedReader().use { it.readText() }
            ).map { Persian.normalizeLetter(it) }
            val ocr = PlateOcr(env, session(cfg.ocrFile), labels, cfg)
            return PlateRecognizer(detector, fallback, ocr, cfg)
        }
    }
}
