package com.platelog.offline.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

/** Stores images in the app's private internal storage and manages their lifecycle. */
object ImageStore {
    private fun dir(ctx: Context): File = File(ctx.filesDir, "images").apply { mkdirs() }

    /**
     * Decodes [uri] with down-sampling so the longest side is at most [maxSide], applying EXIF rotation.
     * Supports every format that Android's BitmapFactory supports (JPEG, PNG, WebP, HEIF on capable devices).
     */
    fun decode(ctx: Context, uri: Uri, maxSide: Int = 2048): Bitmap {
        val resolver = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Unsupported or unreadable image" }

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bmp = resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, opts) }
            ?: error("Could not decode image")

        val orientation = try {
            resolver.openInputStream(uri).use { s ->
                if (s == null) ExifInterface.ORIENTATION_NORMAL
                else ExifInterface(s).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                )
            }
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
        }
        if (!m.isIdentity) {
            val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            if (rotated !== bmp) bmp.recycle()
            bmp = rotated
        }
        return bmp
    }

    /**
     * Saves the original vehicle photo as JPEG (longest side <= 1920 px, quality [quality]).
     * Returns the absolute path.
     */
    fun saveOriginal(ctx: Context, bmp: Bitmap, quality: Int): String {
        val scaled = scaleDown(bmp, 1920)
        val f = File(dir(ctx), "${UUID.randomUUID()}_orig.jpg")
        FileOutputStream(f).use { scaled.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(50, 100), it) }
        if (scaled !== bmp) scaled.recycle()
        return f.absolutePath
    }

    /**
     * Saves the cropped plate losslessly (PNG) so that characters never lose legibility.
     * Plate crops are small, so lossless storage costs little space.
     */
    fun savePlate(ctx: Context, bmp: Bitmap): String {
        val f = File(dir(ctx), "${UUID.randomUUID()}_plate.png")
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f.absolutePath
    }

    /** Removes every stored image (used by "delete all history" to leave no orphan files). */
    fun deleteAll(ctx: Context) {
        try { dir(ctx).listFiles()?.forEach { it.delete() } } catch (_: Exception) { }
    }

    fun delete(path: String?) {
        if (path.isNullOrBlank()) return
        try { File(path).delete() } catch (_: Exception) { }
    }

    /** Loads a stored image, down-sampled to roughly [maxSide]. Returns null if the file is gone. */
    fun load(path: String?, maxSide: Int = 1024): Bitmap? {
        if (path.isNullOrBlank()) return null
        val f = File(path)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun scaleDown(bmp: Bitmap, maxSide: Int): Bitmap {
        val longest = max(bmp.width, bmp.height)
        if (longest <= maxSide) return bmp
        val s = maxSide.toFloat() / longest
        return Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true)
    }
}
