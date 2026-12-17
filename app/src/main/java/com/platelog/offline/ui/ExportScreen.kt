package com.platelog.offline.ui

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.platelog.offline.AppViewModel
import com.platelog.offline.DateRange
import com.platelog.offline.ExportResult
import com.platelog.offline.util.Persian
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun ExportScreen(vm: AppViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    // 0 = all, 1 = single day, 2 = date range
    var scopeKind by remember { mutableStateOf(0) }
    var day by remember { mutableStateOf<DateRange?>(null) }
    var range by remember { mutableStateOf<DateRange?>(null) }
    // 0 = PDF, 1 = image, 2 = both
    var format by remember { mutableStateOf(0) }
    var includeCrops by remember { mutableStateOf(false) }
    var showDayPicker by remember { mutableStateOf(false) }
    var showRangePicker by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ExportResult?>(null) }

    val activeRange: DateRange? = when (scopeKind) {
        1 -> day
        2 -> range
        else -> null
    }
    val needsDate = scopeKind != 0 && activeRange == null

    val count: Int? by produceState<Int?>(null, scopeKind, activeRange) {
        value = if (needsDate) null else vm.countRange(activeRange)
    }

    val msgPdfSaved = tr("pdf_saved")
    val msgImgsSaved = tr("imgs_saved")
    val msgSaveFailed = tr("save_failed")
    val msgShare = tr("share_title")
    val errNoRecords = tr("err_no_records")
    val errExport = tr("err_export")

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val f = result?.pdf
        if (uri != null && f != null) {
            scope.launch {
                try {
                    ctx.contentResolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
                    snackbar.showSnackbar(msgPdfSaved)
                } catch (e: Exception) {
                    snackbar.showSnackbar(msgSaveFailed)
                }
            }
        }
    }

    AppScaffold(title = tr("export_title"), onBack = onBack, snackbar = snackbar) { pad ->
        Column(
            modifier = Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ---- which records
            AppCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("exp_records"), style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = scopeKind == 0, onClick = { scopeKind = 0 })
                        Text(tr("exp_all"))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = scopeKind == 1, onClick = {
                            scopeKind = 1
                            if (day == null) showDayPicker = true
                        })
                        Text(tr("exp_day"))
                    }
                    if (scopeKind == 1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(onClick = { showDayPicker = true }) {
                                Text(day?.let { num(it.label()) } ?: tr("choose_day"))
                            }
                            FilterChip(
                                selected = false,
                                onClick = { day = AppViewModel.rangeOfDate(LocalDate.now()) },
                                label = { Text(tr("today")) }
                            )
                            FilterChip(
                                selected = false,
                                onClick = { day = AppViewModel.rangeOfDate(LocalDate.now().minusDays(1)) },
                                label = { Text(tr("yesterday")) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = scopeKind == 2, onClick = {
                            scopeKind = 2
                            if (range == null) showRangePicker = true
                        })
                        Text(tr("exp_range"))
                    }
                    if (scopeKind == 2) {
                        OutlinedButton(onClick = { showRangePicker = true }) {
                            Text(range?.let { num(it.label()) } ?: tr("choose_dates"))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (needsDate) tr("pick_first")
                        else if (count == null) ""
                        else trn("rec_count", "n" to (count ?: 0).toString()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ---- format
            AppCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("exp_format"), style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = format == 0, onClick = { format = 0 }, label = { Text(tr("fmt_pdf")) })
                        FilterChip(selected = format == 1, onClick = { format = 1 }, label = { Text(tr("fmt_img")) })
                        FilterChip(selected = format == 2, onClick = { format = 2 }, label = { Text(tr("fmt_both")) })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = includeCrops, onCheckedChange = { includeCrops = it })
                        Spacer(Modifier.width(12.dp))
                        Text(tr("include_crops"), modifier = Modifier.weight(1f))
                    }
                }
            }

            Button(
                enabled = !busy && !needsDate && (count ?: 0) > 0,
                onClick = {
                    busy = true
                    result = null
                    scope.launch {
                        val res = vm.generateExport(activeRange, includeCrops, format != 1, format != 0)
                        busy = false
                        result = res
                        val key = res.error
                        if (key != null) {
                            snackbar.showSnackbar(if (key == "err_no_records") errNoRecords else errExport)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(tr("generate"))
            }

            if (busy) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(tr("creating"))
                }
            }

            val res = result
            if (res != null && res.error == null) {
                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            trn("ready", "n" to res.count.toString()),
                            style = MaterialTheme.typography.titleMedium
                        )
                        val pdf = res.pdf
                        if (pdf != null) {
                            Text("PDF", style = MaterialTheme.typography.labelLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = { saveLauncher.launch(pdf.name) }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Save, contentDescription = null)
                                    Spacer(Modifier.width(6.dp)); Text(tr("save_pdf"))
                                }
                                OutlinedButton(
                                    onClick = { shareFiles(ctx, listOf(pdf), "application/pdf", msgShare) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null)
                                    Spacer(Modifier.width(6.dp)); Text(tr("share_pdf"))
                                }
                            }
                        }
                        if (res.images.isNotEmpty()) {
                            Text(
                                trn("images_n", "n" to res.images.size.toString()),
                                style = MaterialTheme.typography.labelLarge
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                val ok = vm.saveImagesToGallery(res.images)
                                                snackbar.showSnackbar(if (ok) msgImgsSaved else msgSaveFailed)
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Image, contentDescription = null)
                                        Spacer(Modifier.width(6.dp)); Text(tr("save_gallery"))
                                    }
                                }
                                OutlinedButton(
                                    onClick = { shareFiles(ctx, res.images, "image/png", msgShare) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null)
                                    Spacer(Modifier.width(6.dp)); Text(tr("share_images"))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDayPicker) {
        DayDialog(
            onDismiss = { showDayPicker = false; if (day == null) scopeKind = 0 },
            onConfirm = { day = it; showDayPicker = false }
        )
    }
    if (showRangePicker) {
        DateRangeDialog(
            onDismiss = { showRangePicker = false; if (range == null) scopeKind = 0 },
            onConfirm = { range = it; showRangePicker = false }
        )
    }
}
