package com.platelog.offline

import android.app.Application
import android.content.ContentValues
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.platelog.offline.data.AppDatabase
import com.platelog.offline.data.PlateRecord
import com.platelog.offline.ml.ModelsMissingException
import com.platelog.offline.ml.PlateCandidate
import com.platelog.offline.ml.PlateRecognizer
import com.platelog.offline.pdf.PdfExporter
import android.os.SystemClock
import com.platelog.offline.live.LiveTracker
import com.platelog.offline.util.AudioStore
import com.platelog.offline.util.ImageStore
import com.platelog.offline.util.Jalali
import com.platelog.offline.util.Persian
import com.platelog.offline.util.PlateParts
import com.platelog.offline.voice.VoiceController
import com.platelog.offline.voice.VoiceMode
import com.platelog.offline.voice.VoiceOutcome
import com.platelog.offline.voice.VoiceResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Inclusive date range in epoch millis (device time zone). */
data class DateRange(val fromMillis: Long, val toMillis: Long) {
    fun label(): String {
        val a = Jalali.fromEpoch(fromMillis).format()
        val b = Jalali.fromEpoch(toMillis).format()
        return if (a == b) a else a + " تا " + b
    }
}

data class AutoState(
    val busy: Boolean = false,
    /** Translation key of the error, or null. */
    val error: String? = null,
    val errorDetail: String? = null,
    /** Original decoded photo (downsampled to <= 2048 px). */
    val image: Bitmap? = null,
    val candidates: List<PlateCandidate> = emptyList(),
    /** True once a recognition run has finished (so "no plate found" can be shown). */
    val finished: Boolean = false,
    val selected: PlateCandidate? = null
)

/** A plate that the live camera saved in the current session. */
data class LiveItem(val seq: Int, val recordId: Long, val text: String, val needsReview: Boolean, val cropPath: String)

data class LiveUi(
    val running: Boolean = false,
    val loading: Boolean = false,
    /** Valid plates seen in the latest frame. */
    val seen: Int = 0,
    val items: List<LiveItem> = emptyList(),
    val savedSeq: Int = 0,
    val lastSaved: String? = null,
    /** Translation key of an error, or null. */
    val messageKey: String? = null,
    val messageDetail: String? = null
)

/** Frame + plate crop kept for a reading, in case it becomes the saved one. */
class LiveShot(val frame: Bitmap, val crop: Bitmap)

data class ExportResult(
    val pdf: File?,
    val images: List<File>,
    val count: Int,
    /** Translation key of the error, or null. */
    val error: String?
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDatabase.get(app).plateDao()
    private val prefs = app.getSharedPreferences("settings", 0)

    // ---- settings ----
    val detectionThreshold = MutableStateFlow(prefs.getFloat("det_thr", 0.35f))
    val originalQuality = MutableStateFlow(prefs.getInt("jpeg_q", 85))
    /** "system", "en" or "fa". */
    val language = MutableStateFlow(prefs.getString("lang", "system") ?: "system")
    val autoJump = MutableStateFlow(prefs.getBoolean("auto_jump", false))

    fun setDetectionThreshold(v: Float) { detectionThreshold.value = v; prefs.edit().putFloat("det_thr", v).apply() }
    fun setOriginalQuality(v: Int) { originalQuality.value = v; prefs.edit().putInt("jpeg_q", v).apply() }
    fun setLanguage(v: String) { language.value = v; prefs.edit().putString("lang", v).apply() }
    fun setAutoJump(v: Boolean) { autoJump.value = v; prefs.edit().putBoolean("auto_jump", v).apply() }

    /** Voice "quick save": the spoken plate is saved immediately (incomplete plates too, flagged for review). */
    val quickSave = MutableStateFlow(prefs.getBoolean("quick_save", false))
    /** Always-listening mode ignores speech with fewer understood digits than this (needs a plate letter too). */
    val contMinDigits = MutableStateFlow(prefs.getInt("cont_min_digits", 4))
    fun setQuickSave(v: Boolean) { quickSave.value = v; prefs.edit().putBoolean("quick_save", v).apply() }
    fun setContMinDigits(v: Int) { contMinDigits.value = v; prefs.edit().putInt("cont_min_digits", v).apply() }

    // ---- archive ----
    val allRecords: StateFlow<List<PlateRecord>> =
        dao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchQuery = MutableStateFlow("")
    val dateFilter = MutableStateFlow<DateRange?>(null)
    /** Archive filter: show only records that still need review. */
    val reviewFilter = MutableStateFlow(false)

    val filteredRecords: StateFlow<List<PlateRecord>> =
        combine(allRecords, searchQuery, dateFilter, reviewFilter) { list, q, range, onlyReview ->
            val needle = Persian.searchNeedle(q)
            list.filter { r ->
                val matchesText = needle.isEmpty() || searchKey(r).contains(needle)
                val matchesDate = range == null || r.createdAt in range.fromMillis..range.toMillis
                val matchesReview = !onlyReview || r.needsReview
                matchesText && matchesDate && matchesReview
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private fun searchKey(r: PlateRecord): String =
        r.plateFirstDigits + Persian.normalizeLetter(r.plateLetter) + r.plateLastDigits + r.regionCode

    // ---- saving ----
    private fun newRecord(
        parts: PlateParts, model: String, color: String, method: String,
        originalPath: String?, cropPath: String?
    ): PlateRecord {
        val now = System.currentTimeMillis()
        return PlateRecord(
            plateFirstDigits = parts.first,
            plateLetter = parts.letter,
            plateLastDigits = parts.last,
            regionCode = parts.region,
            vehicleModel = model.trim().ifEmpty { null },
            vehicleColor = color.trim().ifEmpty { null },
            originalImagePath = originalPath,
            croppedPlateImagePath = cropPath,
            recognizedPlateText = parts.display(),
            registrationMethod = method,
            createdAt = now,
            createdAtJalali = Jalali.fromEpoch(now).format()
        )
    }

    /** Returns an error translation key, or null on success. */
    suspend fun saveManual(first: String, letter: String, last: String, region: String, model: String, color: String): String? {
        val parts = PlateParts(first, letter, last, region)
        validate(parts)?.let { return it }
        withContext(Dispatchers.IO) {
            dao.insert(newRecord(parts, model, color, "Manual", null, null))
        }
        return null
    }

    /** Returns an error translation key, or null when the plate is complete. */
    fun validate(p: PlateParts): String? = when {
        p.first.length != 2 -> "err_first"
        p.letter.isEmpty() -> "err_letter"
        p.last.length != 3 -> "err_last"
        p.region.length != 2 -> "err_region"
        p.hasUnknown -> "err_unknown"
        else -> null
    }

    // ---- automatic recognition ----
    private val _auto = MutableStateFlow(AutoState())
    val auto: StateFlow<AutoState> = _auto
    private var recognizer: PlateRecognizer? = null
    private val recognizerLock = Mutex()

    fun resetAuto() { _auto.value = AutoState() }

    /** Picks which detected plate will be prepared for saving. */
    fun selectCandidate(c: PlateCandidate) { _auto.update { it.copy(selected = c) } }

    fun processImage(uri: Uri) {
        _auto.value = AutoState(busy = true)
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val bmp = ImageStore.decode(getApplication<Application>(), uri, 2048)
                val rec = recognizerLock.withLock {
                    recognizer ?: PlateRecognizer.load(getApplication<Application>()).also { recognizer = it }
                }
                val found = recognizerLock.withLock { rec.recognize(bmp, detectionThreshold.value) }
                _auto.value = AutoState(image = bmp, candidates = found, finished = true)
            } catch (e: ModelsMissingException) {
                _auto.value = AutoState(error = "err_models", errorDetail = e.message)
            } catch (e: OutOfMemoryError) {
                _auto.value = AutoState(error = "err_oom")
            } catch (e: Exception) {
                _auto.value = AutoState(error = "err_process", errorDetail = e.message ?: e.javaClass.simpleName)
            }
        }
    }

    /** Saves the selected candidate after manual confirmation. Returns an error key or null. */
    suspend fun saveAutomatic(parts: PlateParts, model: String, color: String): String? {
        validate(parts)?.let { return it }
        val st = _auto.value
        val image = st.image ?: return "err_no_image"
        val crop = st.selected?.crop ?: return "err_no_plate"
        return withContext(Dispatchers.IO) {
            var orig: String? = null
            var cropPath: String? = null
            try {
                orig = ImageStore.saveOriginal(getApplication<Application>(), image, originalQuality.value)
                cropPath = ImageStore.savePlate(getApplication<Application>(), crop)
                dao.insert(newRecord(parts, model, color, "Automatic", orig, cropPath))
                null
            } catch (e: Exception) {
                ImageStore.delete(orig)
                ImageStore.delete(cropPath)
                "err_save"
            }
        }
    }

    // ---- live camera ----
    val liveCooldownSec = MutableStateFlow(prefs.getInt("live_cooldown", 60))
    /** Live records with OCR confidence below this percentage are flagged "needs review". */
    val liveReviewPct = MutableStateFlow(prefs.getInt("live_review_pct", 80))
    fun setLiveCooldownSec(v: Int) { liveCooldownSec.value = v; prefs.edit().putInt("live_cooldown", v).apply() }
    fun setLiveReviewPct(v: Int) { liveReviewPct.value = v; prefs.edit().putInt("live_review_pct", v).apply() }

    val live = MutableStateFlow(LiveUi())
    private val tracker = LiveTracker<LiveShot>(stableFrames = 2)
    private var liveFrameCounter = 0L
    private var liveSeq = 0

    fun liveStart() {
        tracker.clearPending()
        live.value = LiveUi(running = true, loading = recognizer == null)
    }

    fun liveStop() {
        tracker.clearPending()
        live.update { it.copy(running = false, loading = false, seen = 0) }
    }

    fun liveMessage(key: String) { live.update { it.copy(messageKey = key, messageDetail = null) } }
    fun liveClearMessage() { live.update { it.copy(messageKey = null, messageDetail = null) } }

    /** Reads one camera frame and saves every plate that has become stable. Called from the analyzer thread. */
    suspend fun liveFrame(frame: Bitmap) {
        if (!live.value.running) return
        try {
            val rec = recognizerLock.withLock {
                recognizer ?: PlateRecognizer.load(getApplication<Application>()).also { recognizer = it }
            }
            if (live.value.loading) live.update { it.copy(loading = false) }
            tracker.cooldownMs = liveCooldownSec.value * 1000L
            val found = recognizerLock.withLock { rec.recognize(frame, detectionThreshold.value) }
            val now = SystemClock.elapsedRealtime()
            val frameId = ++liveFrameCounter
            var valid = 0
            for (c in found) {
                val p = c.parts ?: continue
                if (!p.isComplete) continue
                valid++
                val hit = tracker.offer(LiveTracker.Reading(p, c.ocrConfidence, LiveShot(frame, c.crop), now, frameId))
                if (hit != null) saveLiveHit(hit.parts, hit.conf, hit.payload)
            }
            live.update { it.copy(seen = valid) }
        } catch (e: ModelsMissingException) {
            live.update { it.copy(running = false, loading = false, messageKey = "err_models", messageDetail = e.message) }
        } catch (e: OutOfMemoryError) {
            live.update { it.copy(messageKey = "err_oom", messageDetail = null) }
        } catch (e: Exception) {
            live.update { it.copy(messageKey = "err_process", messageDetail = e.message ?: e.javaClass.simpleName) }
        }
    }

    private suspend fun saveLiveHit(parts: PlateParts, conf: Float, shot: LiveShot) {
        val review = conf * 100f < liveReviewPct.value
        val ctx = getApplication<Application>()
        withContext(Dispatchers.IO) {
            var orig: String? = null
            var cropPath: String? = null
            try {
                orig = ImageStore.saveOriginal(ctx, shot.frame, originalQuality.value)
                cropPath = ImageStore.savePlate(ctx, shot.crop)
                val id = dao.insert(newRecord(parts, "", "", "Automatic", orig, cropPath).copy(needsReview = review))
                liveSeq++
                val item = LiveItem(liveSeq, id, parts.display(), review, cropPath)
                live.update {
                    it.copy(items = (listOf(item) + it.items).take(40), savedSeq = it.savedSeq + 1, lastSaved = item.text)
                }
            } catch (e: Exception) {
                ImageStore.delete(orig)
                ImageStore.delete(cropPath)
            }
        }
    }

    /** Removes a record that the live camera saved (undo). */
    suspend fun liveDeleteItem(item: LiveItem) {
        getRecord(item.recordId)?.let { deleteRecord(it) }
        live.update { s -> s.copy(items = s.items.filter { it.seq != item.seq }) }
    }

    // ---- voice ----
    val voice = VoiceController(app, viewModelScope) { res, mode, quickAllowed -> onVoiceResult(res, mode, quickAllowed) }

    init { AudioStore.cleanTemp(app) }

    private suspend fun saveVoiceRecord(
        parts: PlateParts, heard: String, wav: File, needsReview: Boolean, model: String, color: String
    ): Long = withContext(Dispatchers.IO) {
        val path = AudioStore.keep(getApplication<Application>(), wav)
        try {
            dao.insert(
                newRecord(parts, model, color, "Voice", null, null).copy(
                    audioPath = path, needsReview = needsReview, heardText = heard.ifBlank { null }
                )
            )
        } catch (e: Exception) {
            AudioStore.delete(path)
            throw e
        }
    }

    /** Decides what happens with one understood utterance. */
    private suspend fun onVoiceResult(res: VoiceResult, mode: VoiceMode, quickAllowed: Boolean): VoiceOutcome {
        val p = res.parse
        val save: Boolean = when (mode) {
            VoiceMode.CONTINUOUS ->
                // hands-free: only a plausible plate (letter + enough digits); incomplete ones need quick save
                p.letterKnown && p.digitCount >= contMinDigits.value && (p.isComplete || quickSave.value)
            VoiceMode.SINGLE -> quickAllowed && quickSave.value
        }
        if (!save) {
            return if (mode == VoiceMode.CONTINUOUS) VoiceOutcome.Ignored else VoiceOutcome.Pending
        }
        return try {
            val review = p.needsReview
            val id = saveVoiceRecord(p.parts, p.heard, res.wav, review, "", "")
            VoiceOutcome.Saved(id, p.parts.display(), review, p.heard)
        } catch (e: Exception) {
            VoiceOutcome.Ignored
        }
    }

    /** Saves the result that is waiting for confirmation (the user may have edited the plate). */
    suspend fun saveVoicePending(parts: PlateParts, model: String, color: String): String? {
        validate(parts)?.let { return it }
        val pending = voice.state.value.pending ?: return "err_no_plate"
        return try {
            saveVoiceRecord(parts, pending.parse.heard, pending.wav, false, model, color)
            voice.clearPending(deleteAudio = false)
            null
        } catch (e: Exception) {
            "err_save"
        }
    }

    /** Deletes a record that was saved during this voice session (undo). */
    suspend fun deleteVoiceItem(recordId: Long, seq: Int) {
        getRecord(recordId)?.let { deleteRecord(it) }
        voice.removeItem(seq)
    }

    // ---- edit / confirm ----
    /** Applies a corrected plate. Returns an error key or null. A fully valid plate clears "needs review". */
    suspend fun updateRecord(r: PlateRecord, parts: PlateParts, model: String, color: String): String? {
        validate(parts)?.let { return it }
        withContext(Dispatchers.IO) {
            dao.update(
                r.copy(
                    plateFirstDigits = parts.first, plateLetter = parts.letter,
                    plateLastDigits = parts.last, regionCode = parts.region,
                    recognizedPlateText = parts.display(),
                    vehicleModel = model.trim().ifEmpty { null },
                    vehicleColor = color.trim().ifEmpty { null },
                    needsReview = false
                )
            )
        }
        return null
    }

    suspend fun confirmRecord(r: PlateRecord) = withContext(Dispatchers.IO) {
        dao.update(r.copy(needsReview = false))
    }

    // ---- details / delete ----
    suspend fun getRecord(id: Long): PlateRecord? = withContext(Dispatchers.IO) { dao.getById(id) }

    /** Deletes the row first, then its image files, so no orphan files remain. */
    suspend fun deleteRecord(r: PlateRecord) = withContext(Dispatchers.IO) {
        dao.delete(r)
        ImageStore.delete(r.originalImagePath)
        ImageStore.delete(r.croppedPlateImagePath)
        AudioStore.delete(r.audioPath)
    }

    /** Number of records in [range] (all records when [range] is null). */
    suspend fun countRange(range: DateRange?): Int = withContext(Dispatchers.IO) {
        if (range == null) dao.countAll() else dao.countRange(range.fromMillis, range.toMillis)
    }

    /** Deletes all records in [range] (everything when null) together with their images. Returns the count. */
    suspend fun deleteRange(range: DateRange?): Int = withContext(Dispatchers.IO) {
        val list = if (range == null) dao.getAllOnce() else dao.getRange(range.fromMillis, range.toMillis)
        if (range == null) dao.deleteAll() else dao.deleteRange(range.fromMillis, range.toMillis)
        for (r in list) {
            ImageStore.delete(r.originalImagePath)
            ImageStore.delete(r.croppedPlateImagePath)
            AudioStore.delete(r.audioPath)
        }
        if (range == null) {
            ImageStore.deleteAll(getApplication<Application>())
            AudioStore.deleteAll(getApplication<Application>())
        }
        list.size
    }

    // ---- export (PDF and/or images) ----
    suspend fun generateExport(
        range: DateRange?, includeCrops: Boolean, wantPdf: Boolean, wantImages: Boolean
    ): ExportResult = withContext(Dispatchers.IO) {
        try {
            val list = if (range == null) dao.getAllOnce() else dao.getRange(range.fromMillis, range.toMillis)
            if (list.isEmpty()) {
                return@withContext ExportResult(null, emptyList(), 0, "err_no_records")
            }
            val ctx = getApplication<Application>()
            val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val now = System.currentTimeMillis()
            val stamp = Jalali.fromEpoch(now).format().replace("/", "-") + "_" + Jalali.timeOf(now).replace(":", "")
            val exporter = PdfExporter(ctx)
            var pdf: File? = null
            var images: List<File> = emptyList()
            if (wantPdf) {
                val f = File(dir, "plates_" + stamp + ".pdf")
                exporter.export(list, includeCrops, f, range?.label())
                pdf = f
            }
            if (wantImages) {
                images = exporter.exportImages(list, includeCrops, dir, "plates_" + stamp, range?.label())
            }
            ExportResult(pdf, images, list.size, null)
        } catch (e: Exception) {
            ExportResult(null, emptyList(), 0, "err_export")
        }
    }

    /** Copies exported PNGs into Pictures/PlateRegistry (Android 10+). Returns false if not possible. */
    suspend fun saveImagesToGallery(files: List<File>): Boolean = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext false
        try {
            val resolver = getApplication<Application>().contentResolver
            for (f in files) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, f.name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/PlateRegistry")
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext false
                resolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun onCleared() {
        recognizer?.close()
        voice.release()
        super.onCleared()
    }

    companion object {
        /** Start-of-day / end-of-day millis for UTC-midnight dates from the Material date pickers. */
        fun dayRange(utcStartMillis: Long, utcEndMillis: Long): DateRange {
            val a = Instant.ofEpochMilli(utcStartMillis).atZone(ZoneId.of("UTC")).toLocalDate()
            val b = Instant.ofEpochMilli(utcEndMillis).atZone(ZoneId.of("UTC")).toLocalDate()
            val first = if (a.isBefore(b)) a else b
            val last = if (a.isBefore(b)) b else a
            return rangeOfDates(first, last)
        }

        fun rangeOfDate(d: LocalDate): DateRange = rangeOfDates(d, d)

        private fun rangeOfDates(first: LocalDate, last: LocalDate): DateRange {
            val zone = ZoneId.systemDefault()
            val start = first.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = last.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
            return DateRange(start, end)
        }
    }
}
