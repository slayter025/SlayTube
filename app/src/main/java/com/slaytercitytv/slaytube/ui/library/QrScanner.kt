package com.slaytercitytv.slaytube.ui.library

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
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** podgląd tylnego aparatu, który szuka kodu QR; onResult zwraca false, gdy kod nie pasuje i trzeba szukać dalej */
@Composable
fun QrScanner(modifier: Modifier = Modifier, onResult: (String) -> Boolean) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val handler by rememberUpdatedState(onResult)
    val previewView = remember {
        PreviewView(context).apply {
            // TextureView, bo SurfaceView w oknie dialogu potrafi zostać pod spodem
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    DisposableEffect(owner) {
        val future = ProcessCameraProvider.getInstance(context)
        val exec = Executors.newSingleThreadExecutor()
        val reader = QRCodeReader()
        val busy = AtomicBoolean(false)
        var provider: ProcessCameraProvider? = null
        val preview = Preview.Builder().build().apply { setSurfaceProvider(previewView.surfaceProvider) }
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        analysis.setAnalyzer(exec) { img ->
            val text = if (busy.get()) null else decode(reader, img)
            img.close()
            if (text != null && busy.compareAndSet(false, true)) {
                previewView.post {
                    if (!handler(text)) previewView.postDelayed({ busy.set(false) }, 1500)
                }
            }
        }
        future.addListener({
            runCatching {
                val p = future.get()
                provider = p
                p.unbindAll()
                p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            runCatching { provider?.unbind(preview, analysis) }
            exec.shutdown()
        }
    }
    AndroidView(factory = { previewView }, modifier = modifier)
}

private val hints = mapOf(DecodeHintType.TRY_HARDER to true)

/** kod szukany w samej jasności (płaszczyzna Y), kolor nie jest potrzebny */
private fun decode(reader: QRCodeReader, img: ImageProxy): String? {
    val plane = img.planes[0]
    val buf = plane.buffer
    val data = ByteArray(buf.remaining()).also { buf.get(it) }
    return try {
        val src = PlanarYUVLuminanceSource(data, plane.rowStride, img.height, 0, 0, img.width, img.height, false)
        reader.decode(BinaryBitmap(HybridBinarizer(src)), hints).text
    } catch (e: Exception) {
        null
    } finally {
        reader.reset()
    }
}
