package com.platelog.offline.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.platelog.offline.AppViewModel
import com.platelog.offline.LiveItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.Executors

/**
 * Live camera: every plate that comes into view is read and saved automatically, without confirmation.
 * Frames are analysed on this phone only (no network).
 */
@Composable
fun LiveCameraScreen(vm: AppViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = LocalView.current
    val ui by vm.live.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) permLauncher.launch(Manifest.permission.CAMERA) }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var hasFlash by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    var banner by remember { mutableStateOf<String?>(null) }

    val previewView = remember {
        PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    val executor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // scanning runs only while this screen is open and the permission is granted
    DisposableEffect(granted) {
        if (granted) vm.liveStart()
        onDispose { vm.liveStop() }
    }

    DisposableEffect(granted, owner) {
        var provider: ProcessCameraProvider? = null
        if (granted) {
            val future = ProcessCameraProvider.getInstance(ctx)
            future.addListener({
                try {
                    val p = future.get()
                    provider = p
                    val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                    val analysis = ImageAnalysis.Builder()
                        .setResolutionSelector(
                            ResolutionSelector.Builder()
                                .setResolutionStrategy(
                                    ResolutionStrategy(
                                        android.util.Size(1280, 720),
                                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                    )
                                )
                                .build()
                        )
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .build()
                    analysis.setAnalyzer(executor) { proxy -> analyzeFrame(vm, proxy) }
                    p.unbindAll()
                    val cam = p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                    camera = cam
                    hasFlash = cam.cameraInfo.hasFlashUnit()
                } catch (e: Exception) {
                    vm.liveMessage("err_cam")
                }
            }, ContextCompat.getMainExecutor(ctx))
        }
        onDispose {
            try { provider?.unbindAll() } catch (e: Exception) { }
            camera = null
        }
    }

    val msg = ui.messageKey?.let { tr(it) }
    LaunchedEffect(msg, ui.messageDetail) {
        if (msg != null) {
            snackbar.showSnackbar(if (ui.messageDetail != null) msg + "\n" + ui.messageDetail else msg)
            vm.liveClearMessage()
        }
    }
    LaunchedEffect(ui.savedSeq) {
        if (ui.savedSeq > 0) {
            banner = ui.lastSaved
            delay(2500)
            banner = null
        }
    }

    AppScaffold(title = tr("live_title"), onBack = onBack, snackbar = snackbar) { pad ->
        if (!granted) {
            Column(
                Modifier.padding(pad).fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(tr("cam_perm_needed"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(16.dp))
                Button(onClick = { permLauncher.launch(Manifest.permission.CAMERA) }) { Text(tr("cam_grant")) }
            }
            return@AppScaffold
        }

        Box(Modifier.padding(pad).fillMaxSize()) {
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

            // status
            Box(
                Modifier.align(Alignment.TopStart).padding(12.dp)
                    .clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    when {
                        ui.loading -> tr("live_loading")
                        ui.seen > 0 -> trn("live_seeing", "n" to ui.seen.toString())
                        else -> tr("live_searching")
                    },
                    color = Color.White, style = MaterialTheme.typography.labelLarge
                )
            }

            if (hasFlash) {
                IconButton(
                    onClick = { torchOn = !torchOn; camera?.cameraControl?.enableTorch(torchOn) },
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                        .clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(
                        if (torchOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                        contentDescription = tr("torch"), tint = Color.White
                    )
                }
            }

            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                banner?.let {
                    Box(
                        Modifier.align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(12.dp)).background(Color(0xFF2E7D32))
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(trn("live_saved", "p" to it), color = Color.White, style = MaterialTheme.typography.titleSmall)
                    }
                }
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        if (ui.items.isEmpty()) tr("live_empty") else trn("saved_n", "n" to ui.items.size.toString()),
                        style = MaterialTheme.typography.labelLarge
                    )
                    if (ui.items.isEmpty()) {
                        Text(
                            tr("live_hint"), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(ui.items, key = { it.seq }) { item ->
                                LiveItemCard(item, onDelete = { scope.launch { vm.liveDeleteItem(item) } })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveItemCard(item: LiveItem, onDelete: () -> Unit) {
    Column(
        Modifier.width(150.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        StoredImage(item.cropPath, Modifier.fillMaxWidth().height(44.dp), maxSide = 400)
        Text(item.text, style = MaterialTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (item.needsReview) {
                Icon(
                    Icons.Default.Warning, contentDescription = tr("needs_review"),
                    tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Delete, contentDescription = tr("delete"), modifier = Modifier.size(18.dp))
            }
        }
    }
}

private const val MIN_FRAME_INTERVAL_MS = 150L

/** Converts a camera frame to an upright bitmap, lets the view model read it, and always closes the frame. */
private fun analyzeFrame(vm: AppViewModel, proxy: ImageProxy) {
    val t0 = SystemClock.elapsedRealtime()
    try {
        var bmp: Bitmap = proxy.toBitmap()
        val rot = proxy.imageInfo.rotationDegrees
        if (rot != 0) {
            val m = Matrix()
            m.postRotate(rot.toFloat())
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        runBlocking { vm.liveFrame(bmp) }
    } catch (e: Exception) {
        // a broken frame is skipped
    } catch (e: OutOfMemoryError) {
        // skip this frame
    } finally {
        proxy.close()
    }
    val spent = SystemClock.elapsedRealtime() - t0
    if (spent < MIN_FRAME_INTERVAL_MS) {
        try { Thread.sleep(MIN_FRAME_INTERVAL_MS - spent) } catch (e: InterruptedException) { }
    }
}
