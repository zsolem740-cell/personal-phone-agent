package hu.szemes.tars

import android.annotation.SuppressLint
import androidx.activity.ComponentActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.ui.geometry.Offset
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executors

/**
 * Arckövetés az előlapi kamerával (ML Kit, a telefonon fut). A képek nem mentődnek és nem hagyják el a telefont.
 * A gaze értéke -1..1 (x: balra negatív, y: lefelé pozitív), null, ha nincs arc.
 */
class FaceTracker(private val activity: ComponentActivity) {
    private val _gaze = MutableStateFlow<Offset?>(null)
    val gaze: StateFlow<Offset?> = _gaze

    private val _smiling = MutableStateFlow(false)
    /** Igaz, ha a felhasználó mosolyog (néhány egymás utáni képkockán át). */
    val smiling: StateFlow<Boolean> = _smiling
    private var smileFrames = 0

    private val executor = Executors.newSingleThreadExecutor()
    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.15f)
            .build()
    )
    private var provider: ProcessCameraProvider? = null
    private var lastRun = 0L
    private var lastSeen = 0L

    // Lint-elnyomás oka: a kód helyes, az opt-in jelölés megvan, de a lint
    // a lambda szerkezet miatt nem ismeri fel. Az elnyomás egyetlen helyre szól.
    @SuppressLint("UnsafeOptInUsageError")
    @OptIn(ExperimentalGetImage::class)
    fun start() {
        val future = ProcessCameraProvider.getInstance(activity)
        future.addListener({
            try {
                val p = future.get()
                provider = p
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { proxy ->
                    val now = System.currentTimeMillis()
                    val media = proxy.image
                    if (media == null || now - lastRun < 110) {
                        proxy.close()
                        return@setAnalyzer
                    }
                    lastRun = now
                    val rot = proxy.imageInfo.rotationDegrees
                    val w = if (rot == 90 || rot == 270) proxy.height else proxy.width
                    val h = if (rot == 90 || rot == 270) proxy.width else proxy.height
                    detector.process(InputImage.fromMediaImage(media, rot))
                        .addOnSuccessListener { faces ->
                            val f = faces.maxByOrNull { it.boundingBox.width() }
                            if (f != null) {
                                lastSeen = System.currentTimeMillis()
                                if ((f.smilingProbability ?: 0f) > 0.7f) smileFrames++ else smileFrames = 0
                                _smiling.value = smileFrames >= 3
                                val cx = f.boundingBox.exactCenterX() / w
                                val cy = f.boundingBox.exactCenterY() / h
                                // tükrözött (szelfi) nézet: a képernyő bal oldalán álló arc balra nézést ad
                                _gaze.value = Offset(
                                    ((0.5f - cx) * 2f).coerceIn(-1f, 1f),
                                    ((cy - 0.5f) * 2f).coerceIn(-1f, 1f),
                                )
                            } else if (System.currentTimeMillis() - lastSeen > 1500) {
                                _gaze.value = null
                                smileFrames = 0
                                _smiling.value = false
                            }
                        }
                        .addOnCompleteListener { proxy.close() }
                }
                p.unbindAll()
                p.bindToLifecycle(activity, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
            } catch (_: Exception) {
                _gaze.value = null
            }
        }, ContextCompat.getMainExecutor(activity))
    }

    fun stop() {
        try { provider?.unbindAll() } catch (_: Exception) {}
        _gaze.value = null
        _smiling.value = false
    }
}
