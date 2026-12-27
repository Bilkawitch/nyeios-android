package ru.nya.nyeios.ui.share

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import ru.nya.nyeios.data.share.QrCodec
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Камера + ZXing для сканирования QR: только CameraX ImageAnalysis (Y-плоскость),
 * без ML Kit и Google Play Services. Повторный скан после ошибки — через смену [resetKey].
 */
@Composable
fun QrScanner(
    active: Boolean,
    resetKey: Int,
    onScanned: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnScanned by rememberUpdatedState(onScanned)
    val currentActive by rememberUpdatedState(active)
    val handled = remember { AtomicBoolean(false) }

    LaunchedEffect(resetKey) {
        handled.set(false)
    }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )

    DisposableEffect(lifecycleOwner) {
        val analysisExecutor = Executors.newSingleThreadExecutor()
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)

        val bindListener = Runnable {
            runCatching {
                val provider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .build()
                analysis.setAnalyzer(analysisExecutor) { image ->
                    try {
                        if (!currentActive || handled.get()) return@setAnalyzer
                        val plane = image.planes[0]
                        val width = image.width
                        val height = image.height
                        val rowStride = plane.rowStride
                        val needed = rowStride.toLong() * height.toLong()
                        if (width <= 0 || height <= 0 || needed <= 0L || needed > 64L * 1024L * 1024L) {
                            return@setAnalyzer
                        }
                        val buffer = plane.buffer
                        val bytes = ByteArray(needed.toInt())
                        buffer.rewind()
                        val toCopy = minOf(bytes.size, buffer.remaining())
                        if (toCopy <= 0) return@setAnalyzer
                        buffer.get(bytes, 0, toCopy)
                        val text = QrCodec.decodeYPlane(
                            yPlane = bytes,
                            width = width,
                            height = height,
                            rowStride = rowStride,
                            rotationDegrees = image.imageInfo.rotationDegrees
                        )
                        if (text != null && handled.compareAndSet(false, true)) {
                            mainExecutor.execute { currentOnScanned(text) }
                        }
                    } catch (_: Exception) {
                        // Кадр не декодировался — просто пропускаем
                    } finally {
                        image.close()
                    }
                }
                provider.unbindAll()
                provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
            }
        }
        cameraProviderFuture.addListener(bindListener, mainExecutor)

        onDispose {
            runCatching {
                if (cameraProviderFuture.isDone) cameraProviderFuture.get().unbindAll()
            }
            analysisExecutor.shutdown()
        }
    }
}
