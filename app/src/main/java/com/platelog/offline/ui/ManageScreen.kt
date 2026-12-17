package com.platelog.offline.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.platelog.offline.AppViewModel
import com.platelog.offline.DateRange
import kotlinx.coroutines.launch

private class PendingDelete(val range: DateRange?, val count: Int)

/** Delete records of one day, a date range, or the whole history (images are removed too). */
@Composable
fun ManageScreen(vm: AppViewModel, onBack: () -> Unit, onExport: () -> Unit) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    // 0 = none, 1 = day picker, 2 = range picker
    var picker by remember { mutableStateOf(0) }
    var pending by remember { mutableStateOf<PendingDelete?>(null) }
    var typed by remember { mutableStateOf("") }
    val msgNothing = tr("nothing_to_delete")
    val deletedTemplate = tr("deleted_n")
    val fa = LocalLang.current == Lang.FA

    fun prepare(range: DateRange?) {
        scope.launch {
            val c = vm.countRange(range)
            if (c == 0) {
                snackbar.showSnackbar(msgNothing)
            } else {
                typed = ""
                pending = PendingDelete(range, c)
            }
        }
    }

    AppScaffold(title = tr("manage_title"), onBack = onBack, snackbar = snackbar) { pad ->
        Column(
            modifier = Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                tr("manage_intro"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ActionCard(Icons.Default.Today, Color(0xFFF57C00), tr("del_day"), tr("del_day_sub")) { picker = 1 }
            ActionCard(Icons.Default.DateRange, Color(0xFF3949AB), tr("del_range"), tr("del_range_sub")) { picker = 2 }
            ActionCard(Icons.Default.DeleteForever, Color(0xFFC62828), tr("del_all"), tr("del_all_sub")) { prepare(null) }
        }
    }

    if (picker == 1) {
        DayDialog(onDismiss = { picker = 0 }, onConfirm = { picker = 0; prepare(it) })
    }
    if (picker == 2) {
        DateRangeDialog(onDismiss = { picker = 0 }, onConfirm = { picker = 0; prepare(it) })
    }

    val p = pending
    if (p != null) {
        val isAll = p.range == null
        val typedOk = typed.trim().equals("DELETE", ignoreCase = true) || typed.trim() == "حذف"
        AlertDialog(
            onDismissRequest = { pending = null },
            icon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(tr("confirm_del_title")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (p.range != null) {
                        Text(num(p.range.label()), style = MaterialTheme.typography.labelLarge)
                    }
                    Text(trn("confirm_del_msg", "n" to p.count.toString()))
                    if (isAll) {
                        OutlinedTextField(
                            value = typed, onValueChange = { typed = it },
                            label = { Text(tr("type_delete")) },
                            singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                    }
                    TextButton(onClick = { pending = null; onExport() }) { Text(tr("export_first")) }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isAll || typedOk,
                    onClick = {
                        val r = p.range
                        pending = null
                        scope.launch {
                            val n = vm.deleteRange(r)
                            val shown = if (fa) com.platelog.offline.util.Persian.toPersianDigits(n.toString()) else n.toString()
                            snackbar.showSnackbar(deletedTemplate.replace("{n}", shown))
                        }
                    }
                ) { Text(tr("delete"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(tr("cancel")) } }
        )
    }
}

@Composable
private fun ActionCard(icon: ImageVector, color: Color, title: String, sub: String, onClick: () -> Unit) {
    AppCard(Modifier.clickable { onClick() }) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(color),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Color.White)
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    sub, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
