package com.platelog.offline.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.platelog.offline.AppViewModel
import com.platelog.offline.ml.PlateCandidate
import com.platelog.offline.util.Persian
import com.platelog.offline.util.PlateParts
import kotlinx.coroutines.launch
import java.io.File

// ---------------------------------------------------------------- Home

private data class HomeItem(
    val titleKey: String,
    val subKey: String,
    val icon: ImageVector,
    val route: String,
    val color: Color
)

@Composable
fun HomeScreen(onNavigate: (String) -> Unit) {
    val entries = listOf(
        HomeItem("m_manual", "m_manual_sub", Icons.Default.Edit, "manual", Color(0xFF00796B)),
        HomeItem("m_auto", "m_auto_sub", Icons.Default.CameraAlt, "auto", Color(0xFF3949AB)),
        HomeItem("m_archive", "m_archive_sub", Icons.Default.Folder, "archive", Color(0xFFF57C00)),
        HomeItem("m_export", "m_export_sub", Icons.Default.PictureAsPdf, "export", Color(0xFFC62828)),
        HomeItem("m_settings", "m_settings_sub", Icons.Default.Settings, "settings", Color(0xFF546E7A)),
        HomeItem("m_about", "m_about_sub", Icons.Default.Info, "about", Color(0xFF8E24AA))
    )
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 56.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                    Text(
                        tr("app_title"),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        tr("home_sub"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.WifiOff, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            tr("offline_chip"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            items(entries.size) { i ->
                val item = entries[i]
                AppCard(Modifier.clickable { onNavigate(item.route) }) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(item.color),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(item.icon, contentDescription = null, tint = Color.White)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tr(item.titleKey), style = MaterialTheme.typography.titleMedium)
                            Text(
                                tr(item.subKey),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
                            tint = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Manual entry

@Composable
fun ManualScreen(vm: AppViewModel, onBack: () -> Unit) {
    var first by rememberSaveable { mutableStateOf("") }
    var letter by rememberSaveable { mutableStateOf("") }
    var last by rememberSaveable { mutableStateOf("") }
    var region by rememberSaveable { mutableStateOf("") }
    var model by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableStateOf("") }
    val autoJump by vm.autoJump.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val savedMsg = tr("plate_saved")
    val errFirst = tr("err_first")
    val errLetter = tr("err_letter")
    val errLast = tr("err_last")
    val errRegion = tr("err_region")
    val errUnknown = tr("err_unknown")

    AppScaffold(title = tr("manual_title"), onBack = onBack, snackbar = snackbar) { pad ->
        Column(
            modifier = Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                tr("enter_hint"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            PlateEditor(
                first, letter, last, region,
                onFirst = { first = it }, onLetter = { letter = it },
                onLast = { last = it }, onRegion = { region = it },
                autoJump = autoJump
            )
            MicFillButton(
                vm = vm, quickAllowed = true,
                onFill = { p -> first = p.first; letter = p.letter; last = p.last; region = p.region },
                onMessage = { m -> scope.launch { snackbar.showSnackbar(m) } }
            )
            OutlinedTextField(
                value = model, onValueChange = { model = it },
                label = { Text(tr("vehicle_model")) },
                placeholder = { Text(tr("model_ph")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = color, onValueChange = { color = it },
                label = { Text(tr("vehicle_color")) },
                placeholder = { Text(tr("color_ph")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    focus.clearFocus()
                    scope.launch {
                        val err = vm.saveManual(first, letter, last, region, model, color)
                        if (err == null) {
                            first = ""; letter = ""; last = ""; region = ""; model = ""; color = ""
                            snackbar.showSnackbar(savedMsg)
                        } else {
                            val msg = when (err) {
                                "err_first" -> errFirst
                                "err_letter" -> errLetter
                                "err_last" -> errLast
                                "err_region" -> errRegion
                                else -> errUnknown
                            }
                            snackbar.showSnackbar(msg)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Icon(Icons.Default.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(tr("save"))
            }
        }
    }
}

// ---------------------------------------------------------------- Automatic recognition

@Composable
fun AutoScreen(
    vm: AppViewModel, onBack: () -> Unit, onCandidateChosen: () -> Unit, onVoice: () -> Unit, onLiveCamera: () -> Unit
) {
    val ctx = LocalContext.current
    val st by vm.auto.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.processImage(uri)
    }

    AppScaffold(title = tr("auto_title"), onBack = onBack, snackbar = snackbar) { pad ->
        Column(
            modifier = Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AppCard(Modifier.clickable { onVoice() }) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFD81B60)),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Default.Mic, contentDescription = null, tint = Color.White) }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tr("voice_card"), style = MaterialTheme.typography.titleMedium)
                        Text(
                            tr("voice_card_sub"), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
                        tint = MaterialTheme.colorScheme.outline
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { onLiveCamera() }, enabled = !st.busy,
                    modifier = Modifier.weight(1f).height(54.dp)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null)
                    Spacer(Modifier.width(8.dp)); Text(tr("camera"))
                }
                OutlinedButton(
                    onClick = {
                        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !st.busy, modifier = Modifier.weight(1f).height(54.dp)
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                    Spacer(Modifier.width(8.dp)); Text(tr("gallery"))
                }
            }
            Text(
                tr("live_hint"), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (st.busy) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(tr("detecting"))
                }
            }

            val errKey = st.error
            if (errKey != null) {
                AppCard {
                    Text(
                        tr(errKey) + (st.errorDetail?.let { "\n$it" } ?: ""),
                        modifier = Modifier.padding(14.dp),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            val img = st.image
            if (img != null) {
                Image(
                    bitmap = img.asImageBitmap(), contentDescription = tr("photo_desc"),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Fit
                )
            }

            if (st.finished && st.candidates.isEmpty()) {
                AppCard { Text(tr("no_plate_found"), modifier = Modifier.padding(14.dp)) }
            }

            if (st.candidates.isNotEmpty()) {
                Text(
                    trn("plates_found", "n" to st.candidates.size.toString()),
                    style = MaterialTheme.typography.titleMedium
                )
                st.candidates.forEach { c ->
                    CandidateCard(c) {
                        vm.selectCandidate(c)
                        onCandidateChosen()
                    }
                }
            }
        }
    }
}

@Composable
private fun CandidateCard(c: PlateCandidate, onChoose: () -> Unit) {
    AppCard {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Image(
                bitmap = c.crop.asImageBitmap(), contentDescription = tr("cropped_plate"),
                modifier = Modifier.fillMaxWidth().height(80.dp), contentScale = ContentScale.Fit
            )
            val p = c.parts
            if (p != null) {
                PlateView(p, Modifier.fillMaxWidth())
            } else {
                Text(
                    if (c.rawText.isBlank()) tr("read_unreadable")
                    else trn("read_invalid", "t" to Persian.toPersianDigits(c.rawText)),
                    color = MaterialTheme.colorScheme.error
                )
            }
            Text(
                trn(
                    "det_conf",
                    "d" to (c.detectionScore * 100).toInt().toString(),
                    "t" to (c.ocrConfidence * 100).toInt().toString()
                ),
                style = MaterialTheme.typography.bodySmall
            )
            Button(onClick = onChoose, modifier = Modifier.fillMaxWidth()) { Text(tr("use_plate")) }
        }
    }
}

// ---------------------------------------------------------------- Preview / confirm

@Composable
fun PreviewScreen(vm: AppViewModel, onBack: () -> Unit, onSaved: () -> Unit) {
    val ctx = LocalContext.current
    val st by vm.auto.collectAsState()
    val autoJump by vm.autoJump.collectAsState()
    val selected = st.selected
    val image = st.image
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current

    var first by rememberSaveable { mutableStateOf(selected?.parts?.first ?: "") }
    var letter by rememberSaveable { mutableStateOf(selected?.parts?.letter ?: "") }
    var last by rememberSaveable { mutableStateOf(selected?.parts?.last ?: "") }
    var region by rememberSaveable { mutableStateOf(selected?.parts?.region ?: "") }
    var model by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val savedMsg = tr("plate_saved")
    val errFirst = tr("err_first")
    val errLetter = tr("err_letter")
    val errLast = tr("err_last")
    val errRegion = tr("err_region")
    val errSave = tr("err_save")
    val errUnknown = tr("err_unknown")
    val errNoImage = tr("err_no_image")
    val errNoPlate = tr("err_no_plate")

    AppScaffold(title = tr("confirm_title"), onBack = onBack, snackbar = snackbar) { pad ->
        if (selected == null || image == null) {
            Column(Modifier.padding(pad).padding(16.dp)) {
                Text(tr("no_selection"))
            }
            return@AppScaffold
        }
        Column(
            modifier = Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(tr("orig_photo"), style = MaterialTheme.typography.labelLarge)
            Image(
                bitmap = image.asImageBitmap(), contentDescription = tr("orig_photo"),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Fit
            )
            Text(tr("cropped_plate"), style = MaterialTheme.typography.labelLarge)
            Image(
                bitmap = selected.crop.asImageBitmap(), contentDescription = tr("cropped_plate"),
                modifier = Modifier.fillMaxWidth().height(90.dp), contentScale = ContentScale.Fit
            )
            Text(
                tr("recognized") + ": " +
                    (selected.parts?.display() ?: Persian.toPersianDigits(selected.rawText).ifBlank { "—" }),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                tr("confirm_note"),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            PlateEditor(
                first, letter, last, region,
                onFirst = { first = it }, onLetter = { letter = it },
                onLast = { last = it }, onRegion = { region = it },
                autoJump = autoJump
            )
            MicFillButton(
                vm = vm, quickAllowed = false,
                onFill = { p -> first = p.first; letter = p.letter; last = p.last; region = p.region },
                onMessage = { m -> scope.launch { snackbar.showSnackbar(m) } }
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
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                enabled = !saving,
                onClick = {
                    focus.clearFocus()
                    saving = true
                    scope.launch {
                        val err = vm.saveAutomatic(PlateParts(first, letter, last, region), model, color)
                        saving = false
                        if (err == null) {
                            Toast.makeText(ctx, savedMsg, Toast.LENGTH_SHORT).show()
                            vm.resetAuto()
                            onSaved()
                        } else {
                            val msg = when (err) {
                                "err_first" -> errFirst
                                "err_letter" -> errLetter
                                "err_last" -> errLast
                                "err_region" -> errRegion
                                "err_unknown" -> errUnknown
                                "err_no_image" -> errNoImage
                                "err_no_plate" -> errNoPlate
                                else -> errSave
                            }
                            snackbar.showSnackbar(msg)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Icon(Icons.Default.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(tr("confirm_save"))
            }
        }
    }
}
