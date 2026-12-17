package com.platelog.offline.ui

import android.Manifest
import android.media.MediaPlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.platelog.offline.AppViewModel
import com.platelog.offline.util.PlateParts
import com.platelog.offline.voice.VoiceMode
import com.platelog.offline.voice.VoicePhase
import com.platelog.offline.voice.VoiceResult
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- shared pieces

/** Returns a function that starts listening, asking for the microphone permission first if needed. */
@Composable
fun rememberMicStarter(vm: AppViewModel): (VoiceMode, Boolean) -> Unit {
    var waiting by remember { mutableStateOf<Pair<VoiceMode, Boolean>?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val w = waiting
        waiting = null
        if (granted && w != null) vm.voice.start(w.first, w.second) else vm.voice.postMessage("err_mic_perm")
    }
    return { mode, quick ->
        if (vm.voice.hasPermission()) {
            vm.voice.start(mode, quick)
        } else {
            waiting = mode to quick
            launcher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}

@Composable
private fun phaseText(phase: VoicePhase): String = when (phase) {
    VoicePhase.LOADING -> tr("st_loading")
    VoicePhase.LISTENING -> tr("st_listening")
    VoicePhase.SPEECH -> tr("st_speech")
    VoicePhase.PROCESSING -> tr("st_processing")
    VoicePhase.IDLE -> ""
}

/** Round microphone button; the halo grows with the voice level. */
@Composable
private fun BigMic(active: Boolean, level: Float, enabled: Boolean, onClick: () -> Unit) {
    val base = if (active) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size((96 + level * 54f).dp)
                .clip(CircleShape)
                .background(base.copy(alpha = 0.18f))
        )
        Box(
            Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(if (enabled) base else MaterialTheme.colorScheme.outline)
                .clickable(enabled = enabled) { onClick() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (active) Icons.Default.Stop else Icons.Default.Mic,
                contentDescription = if (active) tr("voice_stop") else tr("mic_button"),
                tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(44.dp)
            )
        }
    }
}

/** Play / stop for a saved recording. */
@Composable
fun AudioPlayerRow(path: String) {
    var mp by remember(path) { mutableStateOf<MediaPlayer?>(null) }
    fun stopPlay() {
        try { mp?.stop() } catch (e: Exception) { }
        try { mp?.release() } catch (e: Exception) { }
        mp = null
    }
    DisposableEffect(path) { onDispose { stopPlay() } }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Button(onClick = {
            if (mp != null) {
                stopPlay()
            } else {
                try {
                    val m = MediaPlayer()
                    m.setDataSource(path)
                    m.prepare()
                    m.setOnCompletionListener { stopPlay() }
                    m.start()
                    mp = m
                } catch (e: Exception) {
                    stopPlay()
                }
            }
        }) {
            Icon(if (mp != null) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(if (mp != null) tr("voice_stop") else tr("play"))
        }
        Spacer(Modifier.width(12.dp))
        Text(tr("recording"), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Microphone button for the plate forms. One utterance is recognised and put into the plate boxes
 * (or, with "quick save" on and [quickAllowed], saved at once as a voice record).
 */
@Composable
fun MicFillButton(
    vm: AppViewModel,
    quickAllowed: Boolean,
    onFill: (PlateParts) -> Unit,
    onMessage: (String) -> Unit
) {
    val ui by vm.voice.state.collectAsState()
    val quick by vm.quickSave.collectAsState()
    val start = rememberMicStarter(vm)
    var started by remember { mutableStateOf(false) }
    val msg = ui.messageKey?.let { tr(it) }
    val savedText = tr("voice_saved_quick")

    LaunchedEffect(ui.pending) {
        val p = ui.pending
        if (started && p != null) {
            onFill(p.parse.parts)
            vm.voice.clearPending(deleteAudio = true)
        }
    }
    LaunchedEffect(msg) {
        if (started && msg != null) {
            onMessage(msg)
            vm.voice.clearMessage()
            started = false
        }
    }
    LaunchedEffect(ui.savedSeq) {
        if (started && ui.savedSeq > 0) onMessage(savedText)
    }
    LaunchedEffect(ui.active) { if (!ui.active) started = false }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton(
            onClick = { started = true; start(VoiceMode.SINGLE, quickAllowed) },
            enabled = !ui.active, modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Icon(Icons.Default.Mic, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(tr("mic_button"))
        }
        Text(
            if (quickAllowed && quick) tr("mic_quick_on") else tr("mic_fill_hint"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (started && ui.active) {
        AlertDialog(
            onDismissRequest = { vm.voice.cancel() },
            title = { Text(tr("mic_button")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(phaseText(ui.phase))
                    LinearProgressIndicator(progress = { ui.level }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = { TextButton(onClick = { vm.voice.stop() }) { Text(tr("voice_stop")) } },
            dismissButton = { TextButton(onClick = { vm.voice.cancel() }) { Text(tr("cancel")) } }
        )
    }
}

// ---------------------------------------------------------------- voice screen

@Composable
fun VoiceScreen(vm: AppViewModel, onBack: () -> Unit) {
    val ui by vm.voice.state.collectAsState()
    val quick by vm.quickSave.collectAsState()
    val autoJump by vm.autoJump.collectAsState()
    var modeKey by rememberSaveable { mutableStateOf("single") }
    val mode = if (modeKey == "cont") VoiceMode.CONTINUOUS else VoiceMode.SINGLE
    val start = rememberMicStarter(vm)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val owner = LocalLifecycleOwner.current

    val msg = ui.messageKey?.let { tr(it) }
    val savedText = tr("voice_saved_quick")
    val savedText2 = tr("plate_saved")
    val errFirst = tr("err_first"); val errLetter = tr("err_letter"); val errLast = tr("err_last")
    val errRegion = tr("err_region"); val errUnknown = tr("err_unknown"); val errSave = tr("err_save")
    val errNoPlate = tr("err_no_plate")

    // keep the screen on while listening; stop listening when the screen is left or the app is hidden
    DisposableEffect(ui.active) {
        view.keepScreenOn = ui.active
        onDispose { view.keepScreenOn = false }
    }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) vm.voice.stop() }
        owner.lifecycle.addObserver(obs)
        onDispose {
            owner.lifecycle.removeObserver(obs)
            vm.voice.cancel()
            vm.voice.clearPending(deleteAudio = true)
            vm.voice.clearSession()
        }
    }
    LaunchedEffect(msg) {
        if (msg != null) { snackbar.showSnackbar(msg); vm.voice.clearMessage() }
    }
    LaunchedEffect(ui.savedSeq) {
        if (ui.savedSeq > 0 && mode == VoiceMode.SINGLE) snackbar.showSnackbar(savedText)
    }

    AppScaffold(title = tr("voice_title"), onBack = onBack, snackbar = snackbar) { pad ->
        Column(
            modifier = Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ---- quick save
            AppCard {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tr("quick_save"), style = MaterialTheme.typography.titleSmall)
                        Text(
                            tr("quick_save_hint"), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            tr("quick_save_note"), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = quick, onCheckedChange = { vm.setQuickSave(it) })
                }
            }

            // ---- mode
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = modeKey == "single", enabled = !ui.active,
                    onClick = { modeKey = "single" }, label = { Text(tr("mode_single")) }
                )
                FilterChip(
                    selected = modeKey == "cont", enabled = !ui.active,
                    onClick = { modeKey = "cont" }, label = { Text(tr("mode_cont")) }
                )
            }
            Text(
                if (mode == VoiceMode.SINGLE) tr("mode_single_hint") else tr("mode_cont_hint"),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // ---- mic
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                BigMic(
                    active = ui.active, level = ui.level,
                    enabled = ui.phase != VoicePhase.LOADING && ui.phase != VoicePhase.PROCESSING,
                    onClick = { if (ui.active) vm.voice.stop() else start(mode, true) }
                )
                Text(
                    if (ui.active) phaseText(ui.phase)
                    else if (mode == VoiceMode.SINGLE) tr("voice_tap_start") else tr("voice_start_cont"),
                    style = MaterialTheme.typography.titleSmall
                )
                if (ui.active) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { ui.level }, modifier = Modifier.fillMaxWidth())
                }
            }

            // ---- single mode: result waiting for confirmation
            val pending = ui.pending
            if (pending != null) {
                PendingCard(
                    vm = vm, res = pending, autoJump = autoJump,
                    onSaved = { scope.launch { snackbar.showSnackbar(savedText2) } },
                    onError = { key ->
                        val m = when (key) {
                            "err_first" -> errFirst; "err_letter" -> errLetter; "err_last" -> errLast
                            "err_region" -> errRegion; "err_unknown" -> errUnknown
                            "err_no_plate" -> errNoPlate; else -> errSave
                        }
                        scope.launch { snackbar.showSnackbar(m) }
                    }
                )
            }

            // ---- this session
            if (ui.items.isNotEmpty() || ui.ignored > 0) {
                Text(
                    trn("saved_n", "n" to ui.items.size.toString()) +
                        (if (ui.ignored > 0) "   •   " + trn("ignored_n", "n" to ui.ignored.toString()) else ""),
                    style = MaterialTheme.typography.labelLarge
                )
                ui.items.forEach { item ->
                    AppCard {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.text, style = MaterialTheme.typography.titleMedium)
                                if (item.heard.isNotBlank()) {
                                    Text(
                                        tr("heard_label") + ": " + item.heard,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (item.needsReview) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.Warning, contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            tr("needs_review"), style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = { scope.launch { vm.deleteVoiceItem(item.recordId, item.seq) } }) {
                                Icon(Icons.Default.Delete, contentDescription = tr("delete"))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingCard(
    vm: AppViewModel,
    res: VoiceResult,
    autoJump: Boolean,
    onSaved: () -> Unit,
    onError: (String) -> Unit
) {
    val p = res.parse.parts
    var first by remember(res) { mutableStateOf(p.first) }
    var letter by remember(res) { mutableStateOf(p.letter) }
    var last by remember(res) { mutableStateOf(p.last) }
    var region by remember(res) { mutableStateOf(p.region) }
    var model by remember(res) { mutableStateOf("") }
    var color by remember(res) { mutableStateOf("") }
    var saving by remember(res) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AppCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("voice_result"), style = MaterialTheme.typography.titleMedium)
            Text(
                tr("heard_label") + ": " + res.parse.heard.ifBlank { "—" },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AudioPlayerRow(res.wav.absolutePath)
            Text(
                tr("voice_check_note"), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            PlateEditor(
                first, letter, last, region,
                onFirst = { first = it }, onLetter = { letter = it },
                onLast = { last = it }, onRegion = { region = it },
                autoJump = autoJump
            )
            if (res.parse.letterAlternatives.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("alt_letters"), style = MaterialTheme.typography.labelMedium)
                    res.parse.letterAlternatives.forEach { alt ->
                        AssistChip(onClick = { letter = alt }, label = { Text(alt) })
                    }
                }
            }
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
                    enabled = !saving,
                    onClick = {
                        saving = true
                        scope.launch {
                            val err = vm.saveVoicePending(PlateParts(first, letter, last, region), model, color)
                            saving = false
                            if (err == null) onSaved() else onError(err)
                        }
                    },
                    modifier = Modifier.weight(1f).height(50.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("save"))
                }
                OutlinedButton(
                    onClick = { vm.voice.clearPending(deleteAudio = true) },
                    modifier = Modifier.weight(1f).height(50.dp)
                ) { Text(tr("discard")) }
            }
        }
    }
}
