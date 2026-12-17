package com.platelog.offline.voice

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.min

/**
 * Offline speech-to-text with the Vosk Persian model that is bundled inside the APK
 * (assets/vosk-model, downloaded at build time by the CI workflow). Nothing leaves the phone.
 */
class VoskTranscriber(private val ctx: Context, vocab: VoiceVocab) {
    companion object {
        const val ASSET_DIR = "vosk-model"
        private const val SAMPLE_RATE = 16000f

        fun modelAvailable(ctx: Context): Boolean = try {
            (ctx.assets.list(ASSET_DIR)?.size ?: 0) > 0
        } catch (e: IOException) {
            false
        }
    }

    private var model: Model? = null
    private val grammar: String = JSONArray(vocab.allWords() + "[unk]").toString()

    /** Copies the model out of the APK on first use (once), then loads it. Slow: call off the main thread. */
    @Synchronized
    fun load() {
        if (model != null) return
        val dir = File(ctx.filesDir, "vosk-model")
        val marker = File(dir, ".ready")
        if (!marker.exists()) {
            dir.deleteRecursively()
            copyAsset(ASSET_DIR, dir)
            marker.writeText("1")
        }
        model = Model(dir.absolutePath)
    }

    private fun copyAsset(path: String, dest: File) {
        val names = ctx.assets.list(path) ?: emptyArray()
        if (names.isEmpty()) {
            try {
                dest.parentFile?.mkdirs()
                ctx.assets.open(path).use { input -> FileOutputStream(dest).use { out -> input.copyTo(out) } }
            } catch (e: IOException) {
                dest.mkdirs() // an empty directory
            }
        } else {
            dest.mkdirs()
            for (n in names) copyAsset("$path/$n", File(dest, n))
        }
    }

    private fun newRecognizer(m: Model): Recognizer =
        try {
            Recognizer(m, SAMPLE_RATE, grammar)
        } catch (e: Exception) {
            Recognizer(m, SAMPLE_RATE) // model without grammar support: free recognition
        }

    private fun textOf(json: String): String =
        try { JSONObject(json).optString("text", "") } catch (e: Exception) { "" }

    /** Converts a whole recording (16 kHz mono PCM) to text. Slower than real time on weak phones. */
    @Synchronized
    fun transcribe(pcm: ShortArray): String {
        val m = model ?: return ""
        val rec = newRecognizer(m)
        try {
            val sb = StringBuilder()
            val bytes = ByteArray(8000)
            var i = 0
            while (i < pcm.size) {
                val n = min(4000, pcm.size - i)
                for (k in 0 until n) {
                    val s = pcm[i + k].toInt()
                    bytes[2 * k] = (s and 0xFF).toByte()
                    bytes[2 * k + 1] = ((s shr 8) and 0xFF).toByte()
                }
                if (rec.acceptWaveForm(bytes, n * 2)) sb.append(textOf(rec.getResult())).append(' ')
                i += n
            }
            sb.append(textOf(rec.getFinalResult()))
            return sb.toString().trim()
        } finally {
            rec.close()
        }
    }

    @Synchronized
    fun close() {
        try { model?.close() } catch (e: Exception) { }
        model = null
    }
}
