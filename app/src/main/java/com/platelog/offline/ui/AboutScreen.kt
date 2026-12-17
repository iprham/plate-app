package com.platelog.offline.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platelog.offline.util.Fonts

private const val TELEGRAM_ID = "iPrham"
private const val RUBIKA_ID = "StalleR"

private fun copyToClipboard(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("id", text))
}

/** Tries each URL in order; if none can be opened, copies [id] to the clipboard and shows [toast]. */
private fun openOrCopy(ctx: Context, urls: List<String>, id: String, toast: String) {
    for (u in urls) {
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (e: ActivityNotFoundException) {
            // try the next one
        } catch (e: Exception) {
            // try the next one
        }
    }
    copyToClipboard(ctx, id)
    Toast.makeText(ctx, toast, Toast.LENGTH_SHORT).show()
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val version = remember {
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "1.0" } catch (e: Exception) { "1.0" }
    }
    val copiedMsg = tr("copied")
    val persianBold = remember { FontFamily(Fonts.bold(ctx)) }

    AppScaffold(title = tr("about_title"), onBack = onBack) { pad ->
        Column(
            modifier = Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Quote with the national emblem (always Persian, right-to-left)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AppCard {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            bitmap = Imgs.emblem,
                            contentDescription = null,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            tr("quote"),
                            style = TextStyle(
                                fontFamily = persianBold, fontWeight = FontWeight.Bold,
                                fontSize = 14.sp, lineHeight = 24.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        )
                    }
                }
            }

            AppCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("app_title"), style = MaterialTheme.typography.titleLarge)
                    Text(
                        trn("version", "v" to version),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(tr("about_desc"), style = MaterialTheme.typography.bodyMedium)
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
                            tr("offline_chip"), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            AppCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("how_title"), style = MaterialTheme.typography.titleMedium)
                    Text(tr("how_text"), style = MaterialTheme.typography.bodyMedium)
                }
            }

            AppCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("guide_title"), style = MaterialTheme.typography.titleMedium)
                    for (k in listOf("guide_1", "guide_2", "guide_3", "guide_4", "guide_5", "guide_6")) {
                        Text(tr(k), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            AppCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(tr("dev_title"), style = MaterialTheme.typography.titleMedium)
                    ContactRow(
                        image = { Image(bitmap = Imgs.telegram, contentDescription = null, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))) },
                        name = tr("telegram"),
                        handle = "@" + TELEGRAM_ID,
                        onClick = {
                            openOrCopy(
                                ctx,
                                listOf("tg://resolve?domain=" + TELEGRAM_ID, "https://t.me/" + TELEGRAM_ID),
                                "@" + TELEGRAM_ID, copiedMsg
                            )
                        }
                    )
                    ContactRow(
                        image = { Image(bitmap = Imgs.rubika, contentDescription = null, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))) },
                        name = tr("rubika"),
                        handle = "@" + RUBIKA_ID,
                        onClick = {
                            openOrCopy(ctx, listOf("https://rubika.ir/" + RUBIKA_ID), "@" + RUBIKA_ID, copiedMsg)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactRow(image: @Composable () -> Unit, name: String, handle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        image()
        Spacer(Modifier.width(12.dp))
        Column {
            Text(name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // Handles are always left-to-right Latin text.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(handle, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
