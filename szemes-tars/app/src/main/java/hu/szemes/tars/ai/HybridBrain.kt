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
import kotlin.coroutines.resume
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Online: felhő. Hiba, időtúllépés vagy nincs net: helyi modell. */
class HybridBrain(
    private val context: Context,
    private val cloud: Brain,
    private val local: Brain,
    private val backup: Brain? = null,
    private val settings: Settings? = null,
) : Brain {
    @Volatile
    var lastUsedOnline = true
        private set

    /** A legutóbbi visszaesés rövid oka (üres, ha a felhős agy rendben válaszolt). */
    @Volatile
    var lastError: String = ""
        private set

    private fun reason(e: Throwable) = (e.message ?: e.javaClass.simpleName).replace('\n', ' ').take(120)

    private fun hasNet(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    override suspend fun reply(history: List<Message>, userText: String): String {
        if (hasNet()) {
            try {
                val r = withTimeout(25_000) { cloud.reply(history, userText) }
                lastUsedOnline = true
                lastError = ""
                return r
            } catch (_: TimeoutCancellationException) {
                // a withTimeout kivétele CancellationException leszármazott: ezt NEM dobjuk tovább, visszaesünk
                lastError = "időtúllépés"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = reason(e)
            }
            // Tartalék felhős agy (ha van kulcsa): a Gemini hibája után ezzel próbálkozunk.
            if (backup != null && settings?.groqKey?.isNotBlank() == true) {
                try {
                    val r = withTimeout(20_000) { backup.reply(history, userText) }
                    lastUsedOnline = true
                    lastError = "Gemini: $lastError → tartalék agy válaszolt"
                    return r
                } catch (_: TimeoutCancellationException) {
                    lastError += " | tartalék: időtúllépés"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError += " | tartalék: " + reason(e)
                }
            }
        } else {
            lastError = "nincs internet"
        }
        lastUsedOnline = false
        return try {
            local.reply(history, userText)
        } catch (_: TimeoutCancellationException) {
            lastError += " | helyi: időtúllépés"
            "Most nem érem el az okos agyamat. Próbáld újra egy kicsit később."
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lastError += " | helyi: " + reason(e)
            "Most nem érem el az okos agyamat. Próbáld újra egy kicsit később."
        }
    }
}
