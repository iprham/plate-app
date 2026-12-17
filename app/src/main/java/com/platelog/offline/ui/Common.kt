package com.platelog.offline.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Shapes
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.platelog.offline.AppViewModel
import com.platelog.offline.DateRange
import com.platelog.offline.util.ImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val AppColors = lightColorScheme(
    primary = Color(0xFF00796B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7F0EC),
    onPrimaryContainer = Color(0xFF00332D),
    secondary = Color(0xFF455A64),
    tertiary = Color(0xFFFF8A65),
    background = Color(0xFFF4F7F8),
    onBackground = Color(0xFF12201F),
    surface = Color.White,
    onSurface = Color(0xFF12201F),
    surfaceVariant = Color(0xFFE6ECEE),
    onSurfaceVariant = Color(0xFF546E7A),
    outline = Color(0xFFB0BEC5),
    error = Color(0xFFC62828),
    errorContainer = Color(0xFFFBE4E4),
    onErrorContainer = Color(0xFF7A1010)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/** Inter for English (closest free match to the iPhone look), Vazirmatn for Persian. */
private fun appFontFamily(ctx: Context, lang: Lang): FontFamily {
    val assets = ctx.assets
    val names: Set<String> = try { assets.list("fonts")?.toSet() ?: emptySet() } catch (e: Exception) { emptySet() }
    val fonts = ArrayList<Font>()
    if (lang == Lang.FA) {
        if ("Vazirmatn-Regular.ttf" in names) {
            fonts.add(Font(path = "fonts/Vazirmatn-Regular.ttf", assetManager = assets, weight = FontWeight.Normal))
            fonts.add(Font(path = "fonts/Vazirmatn-Regular.ttf", assetManager = assets, weight = FontWeight.Medium))
        }
        val bold = if ("Vazirmatn-Bold.ttf" in names) "Vazirmatn-Bold.ttf" else null
        if (bold != null) {
            fonts.add(Font(path = "fonts/$bold", assetManager = assets, weight = FontWeight.SemiBold))
            fonts.add(Font(path = "fonts/$bold", assetManager = assets, weight = FontWeight.Bold))
        }
    } else {
        if ("Inter-Regular.ttf" in names) {
            fonts.add(Font(path = "fonts/Inter-Regular.ttf", assetManager = assets, weight = FontWeight.Normal))
        }
        if ("Inter-SemiBold.ttf" in names) {
            for (w in listOf(FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)) {
                fonts.add(Font(path = "fonts/Inter-SemiBold.ttf", assetManager = assets, weight = w))
            }
        }
    }
    return if (fonts.isEmpty()) FontFamily.Default else FontFamily(fonts)
}

private fun typographyFor(f: FontFamily): Typography {
    val d = Typography()
    return Typography(
        displayLarge = d.displayLarge.copy(fontFamily = f),
        displayMedium = d.displayMedium.copy(fontFamily = f),
        displaySmall = d.displaySmall.copy(fontFamily = f),
        headlineLarge = d.headlineLarge.copy(fontFamily = f),
        headlineMedium = d.headlineMedium.copy(fontFamily = f),
        headlineSmall = d.headlineSmall.copy(fontFamily = f),
        titleLarge = d.titleLarge.copy(fontFamily = f),
        titleMedium = d.titleMedium.copy(fontFamily = f),
        titleSmall = d.titleSmall.copy(fontFamily = f),
        bodyLarge = d.bodyLarge.copy(fontFamily = f),
        bodyMedium = d.bodyMedium.copy(fontFamily = f),
        bodySmall = d.bodySmall.copy(fontFamily = f),
        labelLarge = d.labelLarge.copy(fontFamily = f),
        labelMedium = d.labelMedium.copy(fontFamily = f),
        labelSmall = d.labelSmall.copy(fontFamily = f)
    )
}

@Composable
fun AppTheme(lang: Lang, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val family = remember(lang) { appFontFamily(ctx, lang) }
    val typo = remember(family) { typographyFor(family) }
    val dir = if (lang == Lang.FA) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLang provides lang, LocalLayoutDirection provides dir) {
        MaterialTheme(colorScheme = AppColors, typography = typo, shapes = AppShapes, content = content)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScaffold(
    title: String,
    onBack: (() -> Unit)?,
    snackbar: SnackbarHostState? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("back"))
                        }
                    }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { if (snackbar != null) SnackbarHost(snackbar) },
        content = content
    )
}

/** White rounded card used across the app. */
@Composable
fun AppCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        content = content
    )
}

/** Loads an image file from disk off the main thread. */
@Composable
fun StoredImage(
    path: String?,
    modifier: Modifier,
    maxSide: Int = 1024,
    scale: ContentScale = ContentScale.Fit
) {
    val img: ImageBitmap? by produceState<ImageBitmap?>(null, path) {
        value = withContext(Dispatchers.IO) { ImageStore.load(path, maxSide)?.asImageBitmap() }
    }
    val bmp = img
    if (bmp != null) {
        Image(bitmap = bmp, contentDescription = null, modifier = modifier, contentScale = scale)
    } else {
        Box(modifier, contentAlignment = Alignment.Center) {
            Icon(Icons.Default.BrokenImage, contentDescription = null, tint = Color.Gray)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateRangeDialog(onDismiss: () -> Unit, onConfirm: (DateRange) -> Unit) {
    val state = rememberDateRangePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedStartDateMillis != null,
                onClick = {
                    val s = state.selectedStartDateMillis ?: return@TextButton
                    val e = state.selectedEndDateMillis ?: s
                    onConfirm(AppViewModel.dayRange(s, e))
                }
            ) { Text(tr("apply")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("cancel")) } }
    ) {
        DateRangePicker(state = state, modifier = Modifier.height(480.dp))
    }
}

/** Picks a single (Gregorian) day. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayDialog(onDismiss: () -> Unit, onConfirm: (DateRange) -> Unit) {
    val state = rememberDatePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = {
                    val d = state.selectedDateMillis ?: return@TextButton
                    onConfirm(AppViewModel.dayRange(d, d))
                }
            ) { Text(tr("apply")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("cancel")) } }
    ) {
        DatePicker(state = state, modifier = Modifier.padding(bottom = 4.dp))
    }
}

/** Shares one or more cached files through the system share sheet. */
fun shareFiles(ctx: Context, files: List<File>, mime: String, chooserTitle: String) {
    if (files.isEmpty()) return
    val uris = ArrayList<Uri>(files.map { FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", it) })
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).apply { putExtra(Intent.EXTRA_STREAM, uris[0]) }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply { putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris) }
    }
    intent.type = mime
    val clip = ClipData.newRawUri("files", uris[0])
    for (i in 1 until uris.size) clip.addItem(ClipData.Item(uris[i]))
    intent.clipData = clip
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(intent, chooserTitle))
}
