package com.platelog.offline.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.platelog.offline.AppViewModel
import com.platelog.offline.ml.PlateRecognizer

@Composable
fun SettingsScreen(vm: AppViewModel, onBack: () -> Unit, onManage: () -> Unit) {
    val ctx = LocalContext.current
    val thr by vm.detectionThreshold.collectAsState()
    val quality by vm.originalQuality.collectAsState()
    val lang by vm.language.collectAsState()
    val autoJump by vm.autoJump.collectAsState()
    val quick by vm.quickSave.collectAsState()
    val contMin by vm.contMinDigits.collectAsState()
    val liveCool by vm.liveCooldownSec.collectAsState()
    val liveReview by vm.liveReviewPct.collectAsState()
    val missing = remember { PlateRecognizer.missingFiles(ctx) }

    AppScaffold(title = tr("settings_title"), onBack = onBack) { pad ->
        Column(
            modifier = Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ---- language
            AppCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("language"), style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = lang == "system", onClick = { vm.setLanguage("system") },
                            label = { Text(tr("lang_system")) }
                        )
                        FilterChip(
                            selected = lang == "en", onClick = { vm.setLanguage("en") },
                            label = { Text(tr("lang_en")) }
                        )
                        FilterChip(
                            selected = lang == "fa", onClick = { vm.setLanguage("fa") },
                            label = { Text(tr("lang_fa")) }
                        )
                    }
                }
            }

            // ---- keyboard behaviour
            AppCard {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("auto_jump"), style = MaterialTheme.typography.titleSmall)
                        Text(
                            tr("auto_jump_hint"), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = autoJump, onCheckedChange = { vm.setAutoJump(it) })
                }
            }

            // ---- live camera
            AppCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("live_settings"), style = MaterialTheme.typography.titleSmall)
                    Text(trn("live_cooldown", "n" to liveCool.toString()), style = MaterialTheme.typography.titleSmall)
                    Slider(
                        value = liveCool.toFloat(), onValueChange = { vm.setLiveCooldownSec((it / 10f).toInt() * 10) },
                        valueRange = 10f..300f, steps = 28
                    )
                    Text(
                        tr("live_cooldown_hint"), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(trn("live_review", "n" to liveReview.toString()), style = MaterialTheme.typography.titleSmall)
                    Slider(
                        value = liveReview.toFloat(), onValueChange = { vm.setLiveReviewPct((it / 5f).toInt() * 5) },
                        valueRange = 50f..95f, steps = 8
                    )
                    Text(
                        tr("live_review_hint"), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ---- voice
            AppCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("voice_settings"), style = MaterialTheme.typography.titleSmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tr("quick_save"), style = MaterialTheme.typography.titleSmall)
                            Text(
                                tr("quick_save_hint"), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(checked = quick, onCheckedChange = { vm.setQuickSave(it) })
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        trn("cont_min", "n" to contMin.toString()),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = contMin.toFloat(), onValueChange = { vm.setContMinDigits(it.toInt()) },
                        valueRange = 3f..6f, steps = 2
                    )
                    Text(
                        tr("cont_min_hint"), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ---- detection and photos
            AppCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        trn("det_sens", "n" to (thr * 100).toInt().toString()),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(value = thr, onValueChange = { vm.setDetectionThreshold(it) }, valueRange = 0.1f..0.9f)
                    Text(
                        tr("det_sens_hint"), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        trn("photo_quality", "n" to quality.toString()),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = quality.toFloat(), onValueChange = { vm.setOriginalQuality(it.toInt()) },
                        valueRange = 60f..95f
                    )
                    Text(
                        tr("photo_hint"), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ---- manage data
            AppCard(Modifier.clickable { onManage() }) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tr("manage_data"), style = MaterialTheme.typography.titleSmall)
                        Text(
                            tr("manage_sub"), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
                        tint = MaterialTheme.colorScheme.outline
                    )
                }
            }

            // ---- models, privacy, licences
            AppCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("ai_models"), style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (missing.isEmpty()) tr("models_ok")
                        else trn("models_missing", "f" to missing.joinToString()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (missing.isEmpty()) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(tr("privacy"), style = MaterialTheme.typography.titleSmall)
                    Text(tr("privacy_text"), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(tr("licenses"), style = MaterialTheme.typography.titleSmall)
                    Text(tr("licenses_text"), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
