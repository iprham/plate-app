package com.platelog.offline.util

import android.content.Context
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID

/** Voice recordings: 16 kHz, mono, 16-bit PCM WAV files in the app's private storage. */
object AudioStore {
    const val SAMPLE_RATE = 16000

    private fun dir(ctx: Context): File = File(ctx.filesDir, "audio").apply { mkdirs() }
    private fun tmpDir(ctx: Context): File = File(ctx.cacheDir, "voice_tmp").apply { mkdirs() }

    /** Writes [pcm] as a temporary WAV (not yet part of any record). */
    fun writeTemp(ctx: Context, pcm: ShortArray): File {
        val f = File(tmpDir(ctx), "rec_" + System.currentTimeMillis() + "_" + UUID.randomUUID().toString().take(6) + ".wav")
        writeWav(f, pcm)
        return f
    }

    /** Moves a temporary recording into permanent storage and returns its path. */
    fun keep(ctx: Context, temp: File): String {
        val dest = File(dir(ctx), UUID.randomUUID().toString() + "_voice.wav")
        if (!temp.renameTo(dest)) {
            temp.copyTo(dest, overwrite = true)
            temp.delete()
        }
        return dest.absolutePath
    }

    fun deleteTemp(f: File?) {
        try { f?.delete() } catch (e: Exception) { }
    }

    fun cleanTemp(ctx: Context) {
        try { tmpDir(ctx).listFiles()?.forEach { it.delete() } } catch (e: Exception) { }
    }

    fun delete(path: String?) {
        if (path.isNullOrBlank()) return
        try { File(path).delete() } catch (e: Exception) { }
    }

    /** Removes every stored recording ("delete all history" leaves no orphan audio). */
    fun deleteAll(ctx: Context) {
        try { dir(ctx).listFiles()?.forEach { it.delete() } } catch (e: Exception) { }
    }

    fun writeWav(f: File, pcm: ShortArray) {
        val dataLen = pcm.size * 2
        RandomAccessFile(f, "rw").use { raf ->
            raf.setLength(0)
            val h = java.nio.ByteBuffer.allocate(44 + dataLen).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            h.put("RIFF".toByteArray()); h.putInt(36 + dataLen); h.put("WAVE".toByteArray())
            h.put("fmt ".toByteArray()); h.putInt(16); h.putShort(1); h.putShort(1)
            h.putInt(SAMPLE_RATE); h.putInt(SAMPLE_RATE * 2); h.putShort(2); h.putShort(16)
            h.put("data".toByteArray()); h.putInt(dataLen)
            for (x in pcm) h.putShort(x)
            raf.write(h.array())
        }
    }
}
