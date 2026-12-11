package hu.szemes.tars

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.coroutineContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** A helyi modell letöltésének állapota (a Beállítások-sorhoz). */
enum class LocalModelStatus { UNKNOWN, AVAILABLE, DOWNLOADING, DOWNLOADABLE, UNAVAILABLE, FAILED }

/** Helyi Gemini Nano (ML Kit Prompt API), internet nélkül. */
class LocalBrain(private val memoryText: () -> String = { "" }) : Brain {
    private val model = Generation.getClient()

    /** A helyi modell letöltési állapota (a Beállítások-sor ezt figyeli). */
    val downloadState = MutableStateFlow(LocalModelStatus.UNKNOWN)
    /** A letöltésből eddig megérkezett bájtok (-1, ha ismeretlen). */
    val downloadedBytes = MutableStateFlow(-1L)
    /** A letöltendő bájtok összesen (-1, ha ismeretlen). */
    val bytesToDownload = MutableStateFlow(-1L)

    /** Igaz, amíg egy letöltés-gyűjtés fut (párhuzamos letöltés-indítást nem engedünk). */
    private val downloading = AtomicBoolean(false)
    /** Igaz, ha a modell bemelegítése már megtörtént. */
    @Volatile private var warmedUp = false

    /** Az aktuális állapot lekérdezése (hiba esetén UNKNOWN). A checkStatus() suspend, ezért ez is suspend. */
    suspend fun currentStatus(): LocalModelStatus {
        return try {
            when (model.checkStatus()) {
                FeatureStatus.AVAILABLE -> LocalModelStatus.AVAILABLE
                FeatureStatus.DOWNLOADING -> LocalModelStatus.DOWNLOADING
                FeatureStatus.UNAVAILABLE -> LocalModelStatus.UNAVAILABLE
                else -> LocalModelStatus.DOWNLOADABLE
            }
        } catch (e: Exception) {
            LocalModelStatus.UNKNOWN
        }
    }

    /**
     * A helyi modell letöltése, ha még nincs letöltve. Háttérszálon hívandó
     * (a letöltés ~1 GB, percekig tarthat); nem a reply()-ből indul.
     * Többszöri hívás biztonságos: futó letöltés mellett azonnal visszatér.
     */
    suspend fun ensureDownloaded() {
        if (!downloading.compareAndSet(false, true)) {
            DiagLog.add("helyi modell letöltése már folyamatban")
            return
        }
        try {
            when (model.checkStatus()) {
                FeatureStatus.AVAILABLE -> {
                    downloadState.value = LocalModelStatus.AVAILABLE
                    warmUpIfNeeded()
                    return
                }
                FeatureStatus.UNAVAILABLE -> {
                    downloadState.value = LocalModelStatus.UNAVAILABLE
                    DiagLog.add("helyi modell nem támogatott ezen a készüléken")
                    return
                }
                FeatureStatus.DOWNLOADING -> {
                    downloadState.value = LocalModelStatus.DOWNLOADING
                    DiagLog.add("helyi modell letöltése már folyamatban")
                }
                FeatureStatus.DOWNLOADABLE -> {
                    downloadState.value = LocalModelStatus.DOWNLOADABLE
                    DiagLog.add("helyi modell letöltése indul")
                }
                else -> {
                    downloadState.value = LocalModelStatus.UNKNOWN
                    DiagLog.add("helyi modell állapota ismeretlen")
                    return
                }
            }
            var totalBytes = -1L
            var lastLoggedPercent = -1
            model.download().collect { status ->
                when (status) {
                    is DownloadStatus.DownloadStarted -> {
                        totalBytes = status.bytesToDownload
                        bytesToDownload.value = totalBytes
                        downloadedBytes.value = 0L
                        downloadState.value = LocalModelStatus.DOWNLOADING
                        DiagLog.add("helyi modell letöltése indul: " + (totalBytes / 1024 / 1024) + " MB")
                    }
                    is DownloadStatus.DownloadProgress -> {
                        downloadedBytes.value = status.totalBytesDownloaded
                        downloadState.value = LocalModelStatus.DOWNLOADING
                        if (totalBytes > 0) {
                            val percent = ((status.totalBytesDownloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                            if (percent >= lastLoggedPercent + 10) {
                                lastLoggedPercent = percent
                                DiagLog.add("helyi modell letöltése: " + percent + "%")
                            }
                        }
                    }
                    DownloadStatus.DownloadCompleted -> {
                        downloadState.value = LocalModelStatus.AVAILABLE
                        downloading.set(false)
                        DiagLog.add("helyi modell letöltve")
                        warmUpIfNeeded()
                    }
                    is DownloadStatus.DownloadFailed -> {
                        downloadState.value = LocalModelStatus.FAILED
                        downloading.set(false)
                        DiagLog.add("helyi modell letöltése sikertelen: " + (status.e.message ?: status.e.javaClass.simpleName).replace('\n', ' ').take(80))
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            downloadState.value = LocalModelStatus.FAILED
            DiagLog.add("helyi modell letöltése sikertelen: " + (e.message ?: e.javaClass.simpleName).replace('\n', ' ').take(80))
        } finally {
            downloading.set(false)
        }
    }

    /** A modell bemelegítése az első helyi válasz előtt (csak egyszer, csak ha letöltve van). A warmup() suspend, ezért ez is suspend. */
    private suspend fun warmUpIfNeeded() {
        if (warmedUp) return
        try {
            model.warmup()
            warmedUp = true
        } catch (e: Exception) {
            DiagLog.add("helyi modell bemelegítése sikertelen: " + (e.message ?: e.javaClass.simpleName).replace('\n', ' ').take(80))
        }
    }

    override suspend fun reply(history: List<Message>, userText: String): String {
        when (model.checkStatus()) {
            FeatureStatus.UNAVAILABLE -> error("a helyi modell nem támogatott ezen a készüléken")
            FeatureStatus.DOWNLOADABLE, FeatureStatus.DOWNLOADING -> error("a helyi modell még nem töltődött le")
            else -> {}
        }
        val prompt = buildString {
            appendLine(SYSTEM_PROMPT)
            // A társ emlékei (jegyzetek, beszélgetés-emlékek, hangulat) offline is megvannak.
            val mem = memoryText()
            if (mem.isNotBlank()) appendLine(mem)
            history.takeLast(10).forEach {
                appendLine(if (it.fromUser) "Felhasználó: ${it.text}" else "Te: ${it.text}")
            }
            appendLine("Felhasználó: $userText")
            append("Te:")
        }
        return withTimeout(20_000) { model.generateContent(prompt).candidates[0].text.trim() }
    }
}
