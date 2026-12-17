package com.platelog.offline.ml

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tunable preprocessing parameters. Defaults can be overridden by assets/models/model_config.json
 * (all keys optional). Run tools/verify_models.py after fetching the models to confirm that
 * the input names/shapes below match the actual ONNX files.
 */
data class ModelConfig(
    val detectorFile: String = "plate_yolo.onnx",
    val detectorFallbackFile: String = "plate_yolo_fallback.onnx",
    val ocrFile: String = "ocr_crnn.onnx",
    val ocrLabelsFile: String = "ocr_crnn.labels.json",
    /** Used only when the detector input has dynamic H/W. */
    val detectorInputSize: Int = 640,
    val detectorIou: Float = 0.45f,
    val ocrWidth: Int = 128,
    val ocrHeight: Int = 32,
    val ocrMean: Float = 0f,
    val ocrStd: Float = 1f,
    /** Relative padding added around each detected plate before OCR (fraction of box size). */
    val cropPadding: Float = 0.04f
) {
    companion object {
        fun load(ctx: Context): ModelConfig {
            val d = ModelConfig()
            return try {
                val text = ctx.assets.open("models/model_config.json").bufferedReader().use { it.readText() }
                val j = JSONObject(text)
                d.copy(
                    detectorFile = j.optString("detectorFile", d.detectorFile),
                    detectorFallbackFile = j.optString("detectorFallbackFile", d.detectorFallbackFile),
                    ocrFile = j.optString("ocrFile", d.ocrFile),
                    ocrLabelsFile = j.optString("ocrLabelsFile", d.ocrLabelsFile),
                    detectorInputSize = j.optInt("detectorInputSize", d.detectorInputSize),
                    detectorIou = j.optDouble("detectorIou", d.detectorIou.toDouble()).toFloat(),
                    ocrWidth = j.optInt("ocrWidth", d.ocrWidth),
                    ocrHeight = j.optInt("ocrHeight", d.ocrHeight),
                    ocrMean = j.optDouble("ocrMean", d.ocrMean.toDouble()).toFloat(),
                    ocrStd = j.optDouble("ocrStd", d.ocrStd.toDouble()).toFloat(),
                    cropPadding = j.optDouble("cropPadding", d.cropPadding.toDouble()).toFloat()
                )
            } catch (e: Exception) {
                d // no config file -> defaults
            }
        }

        /** Parses labels as a JSON array of strings, or an object of index -> string. */
        fun parseLabels(text: String): List<String> {
            val trimmed = text.trim()
            if (trimmed.startsWith("[")) {
                val a = JSONArray(trimmed)
                return List(a.length()) { a.optString(it) }
            }
            val o = JSONObject(trimmed)
            // Wrapper object such as {"labels": [...]} or {"idx_to_char": {...}}
            val keys = o.keys().asSequence().toList()
            if (keys.isNotEmpty() && keys.none { it.toIntOrNull() != null }) {
                for (k in keys) {
                    val v = o.get(k)
                    if (v is JSONArray || v is JSONObject) return parseLabels(v.toString())
                }
            }
            val map = keys.mapNotNull { k -> k.toIntOrNull()?.let { it to o.optString(k) } }.toMap()
            val max = map.keys.maxOrNull() ?: return emptyList()
            return List(max + 1) { map[it] ?: "" }
        }
    }
}
