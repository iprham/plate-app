package com.platelog.offline.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.platelog.offline.AppViewModel
import com.platelog.offline.data.PlateRecord
import com.platelog.offline.util.Jalali
import com.platelog.offline.util.Persian
import com.platelog.offline.util.PlateParts
import kotlinx.coroutines.launch

private fun PlateRecord.parts() = PlateParts(plateFirstDigits, plateLetter, plateLastDigits, regionCode)

private fun PlateRecord.dateTimeText(): String =
    Persian.toPersianDigits(createdAtJalali + "  " + Jalali.timeOf(createdAt))

@Composable
private fun methodText(raw: String): String = when {
    raw.equals("Automatic", true) -> tr("method_auto")
    raw.equals("Voice", true) -> tr("method_voice")
    else -> tr("method_manual")
}

// ---------------------------------------------------------------- Archive

@Composable
fun ArchiveScreen(vm: AppViewModel, onBack: () -> Unit, onOpen: (Long) -> Unit, onManage: () -> Unit) {
    val records by vm.filteredRecords.collectAsState()
    val total by vm.allRecords.collectAsState()
    val query by vm.searchQuery.collectAsState()
    val range by vm.dateFilter.collectAsState()
    var showPicker by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    AppScaffold(
        title = tr("archive_title"), onBack = onBack,
        actions = {
            IconButton(onClick = { showPicker = true }) {
                Icon(Icons.Default.DateRange, contentDescription = tr("filter_date"))
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = tr("more"))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(tr("delete_records")) },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                        onClick = { menuOpen = false; onManage() }
                    )
                }
            }
        }
    ) { pad ->
        Column(modifier = Modifier.padding(pad).fillMaxSize()) {
            OutlinedTextField(
                value = query, onValueChange = { vm.searchQuery.value = it },
                placeholder = { Text(tr("search_ph")) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { vm.searchQuery.value = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = tr("clear_search"))
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            )
            val r = range
            if (r != null) {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    AssistChip(
                        onClick = { vm.dateFilter.value = null },
                        label = { Text(trn("dates_chip", "d" to r.label())) },
                        trailingIcon = {
                            Icon(
                                Icons.Default.Clear, contentDescription = tr("clear_date"),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )
                }
            }
            val reviewCount = total.count { it.needsReview }
            val onlyReview by vm.reviewFilter.collectAsState()
            if (reviewCount > 0 || onlyReview) {
                Row(Modifier.padding(horizontal = 16.dp)) {
                    FilterChip(
                        selected = onlyReview,
                        onClick = { vm.reviewFilter.value = !onlyReview },
                        label = { Text(trn("review_n", "n" to reviewCount.toString())) },
                        leadingIcon = {
                            Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    )
                }
            }
            Text(
                trn("count_of", "a" to records.size.toString(), "b" to total.size.toString()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            if (records.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (total.isEmpty()) tr("no_records_yet") else tr("no_match"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(records, key = { it.id }) { rec ->
                        AppCard(Modifier.clickable { onOpen(rec.id) }) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (rec.croppedPlateImagePath != null) {
                                    StoredImage(
                                        rec.croppedPlateImagePath,
                                        Modifier.width(96.dp).height(44.dp), maxSide = 300
                                    )
                                    Spacer(Modifier.width(12.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(rec.recognizedPlateText, style = MaterialTheme.typography.titleMedium)
                                        if (rec.needsReview) {
                                            Spacer(Modifier.width(6.dp))
                                            Icon(
                                                Icons.Default.Warning, contentDescription = tr("needs_review"),
                                                tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        if (rec.audioPath != null) {
                                            Spacer(Modifier.width(6.dp))
                                            Icon(
                                                Icons.Default.Mic, contentDescription = null,
                                                tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    val extra = listOfNotNull(rec.vehicleModel, rec.vehicleColor).joinToString(" • ")
                                    Text(
                                        rec.dateTimeText() + "  •  " + methodText(rec.registrationMethod) +
                                            (if (extra.isNotEmpty()) "\n" + extra else ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPicker) {
        DateRangeDialog(
            onDismiss = { showPicker = false },
            onConfirm = { vm.dateFilter.value = it; showPicker = false }
        )
    }
}

// ---------------------------------------------------------------- Detail

@Composable
fun DetailScreen(vm: AppViewModel, id: Long, onBack: () -> Unit) {
    var reload by remember { mutableIntStateOf(0) }
    val record by produceState<PlateRecord?>(null, id, reload) { value = vm.getRecord(id) }
    var confirmDelete by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val autoJump by vm.autoJump.collectAsState()
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    val errFirst = tr("err_first"); val errLetter = tr("err_letter"); val errLast = tr("err_last")
    val errRegion = tr("err_region"); val errUnknown = tr("err_unknown")

    AppScaffold(title = tr("detail_title"), onBack = onBack, snackbar = snackbar) { pad ->
        val r = record
        if (r == null) {
            Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@AppScaffold
        }
        var first by remember(r, editing) { mutableStateOf(r.plateFirstDigits) }
        var letter by remember(r, editing) { mutableStateOf(r.plateLetter) }
        var last by remember(r, editing) { mutableStateOf(r.plateLastDigits) }
        var region by remember(r, editing) { mutableStateOf(r.regionCode) }
        var model by remember(r, editing) { mutableStateOf(r.vehicleModel ?: "") }
        var color by remember(r, editing) { mutableStateOf(r.vehicleColor ?: "") }

        Column(
            modifier = Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!editing) PlateView(r.parts(), Modifier.fillMaxWidth())

            if (r.needsReview) {
                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(8.dp))
                            Text(tr("needs_review"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                        }
                        Text(tr("review_banner"), style = MaterialTheme.typography.bodyMedium)
                        if (!editing) {
                            Button(
                                onClick = { scope.launch { vm.confirmRecord(r); reload++ } },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(tr("confirm"))
                            }
                        }
                    }
                }
            }

            if (r.audioPath != null) {
                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AudioPlayerRow(r.audioPath)
                        if (!r.heardText.isNullOrBlank()) {
                            Text(
                                tr("heard_label") + ": " + r.heardText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (editing) {
                PlateEditor(
                    first, letter, last, region,
                    onFirst = { first = it }, onLetter = { letter = it },
                    onLast = { last = it }, onRegion = { region = it },
                    autoJump = autoJump
                )
                OutlinedTextField(
                    value = model, onValueChange = { model = it },
                    label = { Text(tr("vehicle_model")) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = color, onValueChange = { color = it },
                    label = { Text(tr("vehicle_color")) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            scope.launch {
                                val err = vm.updateRecord(r, PlateParts(first, letter, last, region), model, color)
                                if (err == null) {
                                    editing = false
                                    reload++
                                } else {
                                    snackbar.showSnackbar(
                                        when (err) {
                                            "err_first" -> errFirst; "err_letter" -> errLetter
                                            "err_last" -> errLast; "err_region" -> errRegion
                                            else -> errUnknown
                                        }
                                    )
                                }
                            }
                        },
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) { Text(tr("save_changes")) }
                    OutlinedButton(
                        onClick = { editing = false },
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) { Text(tr("cancel")) }
                }
            } else {
                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        DetailRow(tr("plate"), r.recognizedPlateText)
                        DetailRow(tr("vehicle_model"), r.vehicleModel ?: "—")
                        DetailRow(tr("vehicle_color"), r.vehicleColor ?: "—")
                        DetailRow(tr("date_jalali"), Persian.toPersianDigits(r.createdAtJalali))
                        DetailRow(tr("time"), Persian.toPersianDigits(Jalali.timeOf(r.createdAt)))
                        DetailRow(tr("method"), methodText(r.registrationMethod))
                    }
                }
                OutlinedButton(
                    onClick = { editing = true },
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("edit"))
                }
            }

            if (r.originalImagePath != null) {
                Text(tr("orig_photo"), style = MaterialTheme.typography.labelLarge)
                StoredImage(r.originalImagePath, Modifier.fillMaxWidth().height(240.dp), maxSide = 1600)
            }
            if (r.croppedPlateImagePath != null) {
                Text(tr("cropped_plate"), style = MaterialTheme.typography.labelLarge)
                StoredImage(r.croppedPlateImagePath, Modifier.fillMaxWidth().height(100.dp), maxSide = 800)
            }
            Button(
                onClick = { confirmDelete = true },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Icon(Icons.Default.Delete, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(tr("delete_record"))
            }
        }
        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text(tr("delete_q")) },
                text = { Text(tr("delete_msg")) },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDelete = false
                        scope.launch { vm.deleteRecord(r); onBack() }
                    }) { Text(tr("delete")) }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("cancel")) } }
            )
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
