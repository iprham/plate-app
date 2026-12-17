package com.platelog.offline.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import com.platelog.offline.data.PlateRecord
import com.platelog.offline.util.Fonts
import com.platelog.offline.util.Jalali
import com.platelog.offline.util.Persian
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Generates the RTL Persian table report fully offline, either as a PDF (PdfDocument) or as PNG
 * images (one per page). Text is laid out with StaticLayout (HarfBuzz shaping + bidi) so Persian
 * letters join correctly and digits keep the right visual order. Columns run right-to-left.
 */
class PdfExporter(private val ctx: Context) {

    private val pageW = 842   // A4 landscape, 1/72 inch
    private val pageH = 595
    private val margin = 28f
    private val headerRowH = 28f
    private val tableTop = 78f

    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 10f
        typeface = Fonts.regular(ctx)
    }
    private val headPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 10.5f
        typeface = Fonts.bold(ctx)
    }
    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 17f
        typeface = Fonts.bold(ctx)
    }
    private val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.DKGRAY
        textSize = 9.5f
        typeface = Fonts.regular(ctx)
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(90, 90, 90)
        style = Paint.Style.STROKE
        strokeWidth = 0.8f
    }
    private val headFill = Paint().apply { color = Color.rgb(38, 50, 56); style = Paint.Style.FILL }
    private val zebraFill = Paint().apply { color = Color.rgb(242, 245, 247); style = Paint.Style.FILL }
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private class Col(val title: String, val weight: Float)

    private class Plan(
        val cols: List<Col>,
        val widths: List<Float>,
        val rowH: Float,
        val rowsPerPage: Int,
        val pageCount: Int,
        val includeCrops: Boolean
    )

    private fun makePlan(recordCount: Int, includeCrops: Boolean): Plan {
        // Right-to-left order: first element is the right-most column.
        val cols = ArrayList<Col>()
        cols.add(Col("ردیف", 0.6f))
        cols.add(Col("شماره پلاک", 2.4f))
        cols.add(Col("مدل خودرو", 1.9f))
        cols.add(Col("رنگ", 1.1f))
        cols.add(Col("تاریخ ثبت", 1.2f))
        cols.add(Col("ساعت ثبت", 0.8f))
        cols.add(Col("روش ثبت", 0.9f))
        if (includeCrops) cols.add(Col("تصویر پلاک", 1.7f))
        val usableW = pageW - 2 * margin
        val totalWeight = cols.sumOf { it.weight.toDouble() }.toFloat()
        val widths = cols.map { it.weight / totalWeight * usableW }
        val rowH = if (includeCrops) 46f else 28f
        val bottomLimit = pageH - 34f
        val rowsPerPage = max(1, ((bottomLimit - tableTop - headerRowH) / rowH).toInt())
        val pageCount = max(1, (recordCount + rowsPerPage - 1) / rowsPerPage)
        return Plan(cols, widths, rowH, rowsPerPage, pageCount, includeCrops)
    }

    /** Writes a PDF. [rangeLabel] is Persian text for the date range, or null for "all records". */
    fun export(records: List<PlateRecord>, includeCrops: Boolean, out: File, rangeLabel: String?) {
        val plan = makePlan(records.size, includeCrops)
        val doc = PdfDocument()
        try {
            for (p in 0 until plan.pageCount) {
                val info = PdfDocument.PageInfo.Builder(pageW, pageH, p + 1).create()
                val page = doc.startPage(info)
                drawPage(page.canvas, plan, records, p, rangeLabel)
                doc.finishPage(page)
            }
            out.parentFile?.mkdirs()
            FileOutputStream(out).use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
    }

    /**
     * Writes one PNG per report page into [dir] (names: baseName_1.png, baseName_2.png, ...).
     * [scale] multiplies the page size so the text stays sharp in chat apps.
     */
    fun exportImages(
        records: List<PlateRecord>, includeCrops: Boolean, dir: File, baseName: String,
        rangeLabel: String?, scale: Float = 2.5f
    ): List<File> {
        val plan = makePlan(records.size, includeCrops)
        dir.mkdirs()
        val files = ArrayList<File>()
        for (p in 0 until plan.pageCount) {
            val bmp = Bitmap.createBitmap(
                (pageW * scale).toInt(), (pageH * scale).toInt(), Bitmap.Config.ARGB_8888
            )
            try {
                val c = Canvas(bmp)
                c.drawColor(Color.WHITE)
                c.scale(scale, scale)
                drawPage(c, plan, records, p, rangeLabel)
                val f = File(dir, baseName + "_" + (p + 1) + ".png")
                FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                files.add(f)
            } finally {
                bmp.recycle()
            }
        }
        return files
    }

    private fun drawPage(c: Canvas, plan: Plan, records: List<PlateRecord>, p: Int, rangeLabel: String?) {
        drawTitle(c, rangeLabel, records.size, p + 1, plan.pageCount)
        drawHeader(c, plan.cols, plan.widths, tableTop)
        val from = p * plan.rowsPerPage
        val to = min(records.size, from + plan.rowsPerPage)
        var y = tableTop + headerRowH
        for (i in from until to) {
            drawRow(c, records[i], i + 1, plan.widths, y, plan.rowH, plan.includeCrops, zebra = (i - from) % 2 == 1)
            y += plan.rowH
        }
        if (records.isEmpty()) {
            drawCell(c, "رکوردی برای نمایش وجود ندارد", margin, y, pageW - 2 * margin, 40f, textPaint)
        }
    }

    private fun drawTitle(c: Canvas, rangeLabel: String?, count: Int, pageNo: Int, pageCount: Int) {
        val width = pageW - 2 * margin
        drawRtlText(c, "گزارش پلاک‌های ثبت‌شده", margin, 24f, width, titlePaint, Layout.Alignment.ALIGN_NORMAL)
        val now = System.currentTimeMillis()
        val today = Jalali.fromEpoch(now).format()
        val nowTime = Jalali.timeOf(now)
        val range = rangeLabel ?: "همه رکوردها"
        val sub = Persian.toPersianDigits(
            "بازه: $range  |  تعداد: $count  |  تاریخ تهیه گزارش: $today  $nowTime  |  صفحه $pageNo از $pageCount"
        )
        drawRtlText(c, sub, margin, 48f, width, subPaint, Layout.Alignment.ALIGN_NORMAL)
    }

    private fun drawHeader(c: Canvas, cols: List<Col>, widths: List<Float>, top: Float) {
        var x = pageW - margin
        for (i in cols.indices) {
            val w = widths[i]
            val left = x - w
            c.drawRect(left, top, x, top + headerRowH, headFill)
            c.drawRect(left, top, x, top + headerRowH, linePaint)
            drawCell(c, cols[i].title, left, top, w, headerRowH, headPaint)
            x = left
        }
    }

    private fun drawRow(
        c: Canvas, r: PlateRecord, index: Int, widths: List<Float>,
        top: Float, rowH: Float, includeCrops: Boolean, zebra: Boolean
    ) {
        val method = when {
            r.registrationMethod.equals("Automatic", true) -> "خودکار"
            r.registrationMethod.equals("Voice", true) -> "صوتی"
            else -> "دستی"
        }
        val cells = listOf(
            Persian.toPersianDigits(index.toString()),
            r.recognizedPlateText,
            r.vehicleModel?.takeIf { it.isNotBlank() } ?: "—",
            r.vehicleColor?.takeIf { it.isNotBlank() } ?: "—",
            Persian.toPersianDigits(r.createdAtJalali),
            Persian.toPersianDigits(Jalali.timeOf(r.createdAt)),
            method
        )
        var x = pageW - margin
        for (i in widths.indices) {
            val w = widths[i]
            val left = x - w
            if (zebra) c.drawRect(left, top, x, top + rowH, zebraFill)
            c.drawRect(left, top, x, top + rowH, linePaint)
            if (i < cells.size) {
                drawCell(c, cells[i], left, top, w, rowH, textPaint)
            } else if (includeCrops) {
                drawCrop(c, r.croppedPlateImagePath, left, top, w, rowH)
            }
            x = left
        }
    }

    private fun drawCrop(c: Canvas, path: String?, left: Float, top: Float, w: Float, h: Float) {
        if (path.isNullOrBlank() || !File(path).exists()) {
            drawCell(c, "—", left, top, w, h, textPaint)
            return
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 400) sample *= 2
        val bmp: Bitmap = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return
        val pad = 4f
        val boxW = w - 2 * pad
        val boxH = h - 2 * pad
        val scale = min(boxW / bmp.width, boxH / bmp.height)
        val dw = bmp.width * scale
        val dh = bmp.height * scale
        val dl = left + (w - dw) / 2
        val dt = top + (h - dh) / 2
        c.drawBitmap(bmp, null, RectF(dl, dt, dl + dw, dt + dh), bmpPaint)
        bmp.recycle()
    }

    /** Draws RTL-shaped text centred in a cell. */
    private fun drawCell(c: Canvas, text: String, left: Float, top: Float, w: Float, h: Float, paint: TextPaint) {
        val inner = (w - 8f).toInt().coerceAtLeast(1)
        val layout = buildLayout(text, paint, inner, Layout.Alignment.ALIGN_CENTER, maxLines = 2)
        c.save()
        c.translate(left + 4f, top + (h - layout.height) / 2f)
        layout.draw(c)
        c.restore()
    }

    private fun drawRtlText(
        c: Canvas, text: String, left: Float, top: Float, w: Float, paint: TextPaint, align: Layout.Alignment
    ) {
        val layout = buildLayout(text, paint, w.toInt(), align, maxLines = 2)
        c.save()
        c.translate(left, top)
        layout.draw(c)
        c.restore()
    }

    private fun buildLayout(
        text: String, paint: TextPaint, width: Int, align: Layout.Alignment, maxLines: Int
    ): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(align)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setIncludePad(false)
            .build()
}
