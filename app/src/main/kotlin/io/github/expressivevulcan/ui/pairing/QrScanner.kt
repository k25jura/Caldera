package io.github.expressivevulcan.ui.pairing

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The camera preview with ML Kit reading QR codes from it. [onCode] gets the raw text of each code on the
 * main thread and is never logged here. The camera runs only while this is in the composition.
 */
@Composable
fun QrScanner(onCode: (String) -> Unit, modifier: Modifier = Modifier, onFailed: () -> Unit = {}) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnCode by rememberUpdatedState(onCode)
    val currentOnFailed by rememberUpdatedState(onFailed)

    val main = remember { ContextCompat.getMainExecutor(context) }
    val preview = remember { PreviewView(context) }

    // Made and closed together, so a new lifecycle owner never inherits a closed scanner.
    DisposableEffect(lifecycleOwner) {
        val scanner = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build(),
        )
        val executor = Executors.newSingleThreadExecutor()
        val providerFuture = ProcessCameraProvider.getInstance(context)
        // Frames still in flight after this leaves are closed and dropped.
        val stopped = AtomicBoolean(false)
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        analysis.setAnalyzer(executor) { image ->
            analyse(image, scanner, main, isStopped = stopped::get) { raw -> currentOnCode(raw) }
        }

        providerFuture.addListener({
            if (stopped.get()) return@addListener
            val view = Preview.Builder().build().also { it.surfaceProvider = preview.surfaceProvider }
            val bound = runCatching {
                providerFuture.get().bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, view, analysis)
            }
            if (bound.isFailure) currentOnFailed()
        }, main)

        onDispose {
            stopped.set(true)
            analysis.clearAnalyzer()
            if (providerFuture.isDone) runCatching { providerFuture.get().unbindAll() }
            scanner.close()
            executor.shutdown()
        }
    }

    AndroidView(factory = { preview }, modifier = modifier)
}

// The proxy is closed on every path: no image, a failed read, a finished scan and a stopped scanner.
@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
private fun analyse(
    proxy: ImageProxy,
    scanner: BarcodeScanner,
    main: Executor,
    isStopped: () -> Boolean,
    onCode: (String) -> Unit,
) {
    val media = proxy.image
    if (media == null || isStopped()) {
        proxy.close()
        return
    }
    try {
        scanner.process(InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees))
            .addOnSuccessListener(main) { codes ->
                if (!isStopped()) codes.firstNotNullOfOrNull { it.rawValue }?.let(onCode)
            }
            .addOnCompleteListener(main) { proxy.close() }
    } catch (e: RuntimeException) {
        proxy.close()
    }
}
