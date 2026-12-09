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
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.google.mlkit.genai.prompt.Generation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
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

/* ===================== Modellek ===================== */

enum class Mood { NEUTRAL, LISTENING, THINKING, SPEAKING, HAPPY, SAD, SURPRISED }

data class UiState(
    val mood: Mood = Mood.NEUTRAL,
    val subtitle: String = "",
    val online: Boolean = true,
    val continuous: Boolean = false,
)

data class Message(val fromUser: Boolean, val text: String)

const val SYSTEM_PROMPT =
    "Barátságos, okos, kíváncsi asztali társ vagy. Magyarul beszélsz, röviden (1-3 mondat), " +
        "természetesen, felolvasásra alkalmas módon (nincs felsorolás, nincs emoji, nincs formázás). " +
        "Ha aktuális információ kell, használd a keresést. Kérdezz vissza, ha érdekes a téma."

/* ===================== Agy ===================== */

interface Brain {
    suspend fun reply(history: List<Message>, userText: String): String
}

/** Felhős Gemini (REST), Google Search támogatással. */
class CloudBrain(private val apiKey: String, private val model: String) : Brain {

    override suspend fun reply(history: List<Message>, userText: String): String =
        withContext(Dispatchers.IO) {
            require(apiKey.isNotBlank()) { "Nincs API-kulcs" }

            val contents = JSONArray()
            (history.takeLast(20) + Message(true, userText)).forEach { m ->
                contents.put(
                    JSONObject()
                        .put("role", if (m.fromUser) "user" else "model")
                        .put("parts", JSONArray().put(JSONObject().put("text", m.text)))
                )
            }
            val body = JSONObject()
                .put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT)))
                )
                .put("contents", contents)
                .put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))

            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6000
                readTimeout = 12000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-goog-api-key", apiKey)
            }
            // Megszakításkor (pl. időtúllépés) a blokkoló olvasás is álljon le.
            val handle = coroutineContext.job.invokeOnCompletion { if (it != null) conn.disconnect() }
            try {
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                if (conn.responseCode !in 200..299) {
                    val err = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                    error("HTTP ${conn.responseCode} $err")
                }
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                val parts = json.getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                buildString {
                    for (i in 0 until parts.length()) append(parts.getJSONObject(i).optString("text"))
                }.trim().ifBlank { error("Üres válasz") }
            } finally {
                handle.dispose()
                conn.disconnect()
            }
        }
}

/** Helyi Gemini Nano (ML Kit Prompt API), internet nélkül. */
class LocalBrain : Brain {
    private val model = Generation.getClient()

    override suspend fun reply(history: List<Message>, userText: String): String {
        val prompt = buildString {
            appendLine(SYSTEM_PROMPT)
            history.takeLast(10).forEach {
                appendLine(if (it.fromUser) "Felhasználó: ${it.text}" else "Te: ${it.text}")
            }
            appendLine("Felhasználó: $userText")
            append("Te:")
        }
        return model.generateContent(prompt).candidates[0].text.trim()
    }
}

/** Online: felhő. Hiba, időtúllépés vagy nincs net: helyi modell. */
class HybridBrain(
    private val context: Context,
    private val cloud: Brain,
    private val local: Brain,
) : Brain {
    @Volatile
    var lastUsedOnline = true
        private set

    private fun hasNet(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    override suspend fun reply(history: List<Message>, userText: String): String {
        if (hasNet()) {
            try {
                val r = withTimeout(15_000) { cloud.reply(history, userText) }
                lastUsedOnline = true
                return r
            } catch (_: TimeoutCancellationException) {
                // a withTimeout kivétele CancellationException leszármazott: ezt NEM dobjuk tovább, visszaesünk
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // visszaesés a helyi modellre
            }
        }
        lastUsedOnline = false
        return try {
            local.reply(history, userText)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            "Most nem érem el az okos agyamat. Próbáld újra egy kicsit később."
        }
    }
}

/* ===================== Hang ===================== */

/** Beszédfelismerés az Android rendszerszolgáltatásával (hu-HU). */
class SpeechInput(private val context: Context) {

    fun isAvailable() = SpeechRecognizer.isRecognitionAvailable(context)

    suspend fun listenOnce(): String? = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine<String?> { cont ->
            val rec = SpeechRecognizer.createSpeechRecognizer(context)
            var done = false
            fun finish(value: String?) {
                if (done) return
                done = true
                if (cont.isActive) cont.resume(value)
                rec.destroy()
            }
            rec.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onError(error: Int) = finish(null)
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.takeIf { it.isNotBlank() }
                    finish(text)
                }
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hu-HU")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            rec.startListening(intent)
            cont.invokeOnCancellation {
                if (!done) {
                    done = true
                    rec.cancel()
                    rec.destroy()
                }
            }
        }
    }
}

/** Felolvasás az Android TTS-sel (hu-HU). */
class SpeechOutput(context: Context) {
    private var ready = false
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.forLanguageTag("hu-HU")
                ready = true
            }
        }
    }

    suspend fun speak(text: String) = suspendCancellableCoroutine<Unit> { cont ->
        val engine = tts
        if (!ready || engine == null) {
            cont.resume(Unit)
            return@suspendCancellableCoroutine
        }
        val id = UUID.randomUUID().toString()
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                if (utteranceId == id && cont.isActive) cont.resume(Unit)
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (cont.isActive) cont.resume(Unit)
            }
        })
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        cont.invokeOnCancellation { engine.stop() }
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
    }
}

/* ===================== Vezérlés ===================== */

class ConversationViewModel(app: Application) : AndroidViewModel(app) {
    private val input = SpeechInput(app)
    private val output = SpeechOutput(app)
    private val brain = HybridBrain(
        app,
        CloudBrain(BuildConfig.GEMINI_API_KEY, BuildConfig.GEMINI_MODEL),
        LocalBrain(),
    )
    private val history = mutableListOf<Message>()
    private var job: Job? = null
    private var continuous = false

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    /** Koppintás: beszélgetés indítása, vagy megszakítása. */
    fun onTap(hasMicPermission: Boolean) {
        if (job?.isActive == true) {
            continuous = false
            job?.cancel()
            _state.value = UiState(online = brain.lastUsedOnline)
            return
        }
        start(hasMicPermission)
    }

    /** Hosszú nyomás: folyamatos beszélgetés be/ki. */
    fun onLongPress(hasMicPermission: Boolean) {
        if (continuous) {
            continuous = false
            job?.cancel()
            _state.value = UiState(online = brain.lastUsedOnline)
        } else {
            continuous = true
            if (job?.isActive != true) start(hasMicPermission)
        }
    }

    private fun start(hasMicPermission: Boolean) {
        job = viewModelScope.launch {
            try {
                if (!hasMicPermission) { say("Engedélyezd a mikrofont a beállításokban.", Mood.SAD); return@launch }
                if (!input.isAvailable()) { say("Ezen a készüléken nincs beszédfelismerés.", Mood.SAD); return@launch }
                var empty = 0
                do {
                    val ok = turn()
                    if (ok) empty = 0 else if (++empty >= 3) continuous = false
                    if (continuous) delay(300)
                } while (continuous && isActive)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                say("Hopp, valami elromlott. Próbáld újra!", Mood.SAD)
            }
        }
    }

    private suspend fun turn(): Boolean {
        _state.value = UiState(Mood.LISTENING, "", brain.lastUsedOnline, continuous)
        val heard = input.listenOnce() ?: run {
            _state.value = UiState(Mood.NEUTRAL, "", brain.lastUsedOnline, continuous)
            return false
        }
        _state.value = UiState(Mood.THINKING, heard, brain.lastUsedOnline, continuous)
        val answer = brain.reply(history, heard)
        history += Message(true, heard)
        history += Message(false, answer)
        while (history.size > 40) history.removeAt(0)

        _state.value = UiState(Mood.SPEAKING, answer, brain.lastUsedOnline, continuous)
        output.speak(answer)
        _state.value = UiState(Mood.NEUTRAL, "", brain.lastUsedOnline, continuous)
        return true
    }

    private suspend fun say(text: String, mood: Mood) {
        _state.value = UiState(mood, text, brain.lastUsedOnline, continuous)
        output.speak(text)
        _state.value = UiState(online = brain.lastUsedOnline, continuous = continuous)
    }

    override fun onCleared() {
        output.shutdown()
    }
}

/* ===================== Szem ===================== */

@Composable
fun EyesCanvas(mood: Mood, modifier: Modifier = Modifier) {
    val blink = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2000, 5500))
            blink.animateTo(0.05f, tween(80))
            blink.animateTo(1f, tween(120))
        }
    }
    val transition = rememberInfiniteTransition(label = "idle")
    val drift by transition.animateFloat(
        -1f, 1f,
        infiniteRepeatable(tween(3000, easing = LinearEasing), RepeatMode.Reverse), label = "drift"
    )
    val pulse by transition.animateFloat(
        0.96f, 1.04f,
        infiniteRepeatable(tween(450), RepeatMode.Reverse), label = "pulse"
    )
    val spin by transition.animateFloat(
        0f, 6.2832f,
        infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "spin"
    )

    val openness = when (mood) {
        Mood.SURPRISED -> 1.15f
        Mood.SAD, Mood.THINKING -> 0.8f
        Mood.HAPPY -> 0.7f
        else -> 1f
    }
    val eyeColor = when (mood) {
        Mood.LISTENING -> Color(0xFF7CD4FF)
        Mood.THINKING -> Color(0xFFFFD27C)
        Mood.SAD -> Color(0xFF9AA7FF)
        else -> Color(0xFF7CFFB2)
    }
    val scale = if (mood == Mood.SPEAKING) pulse else 1f

    Canvas(modifier.fillMaxSize().background(Color.Black)) {
        val eyeW = size.width * 0.26f
        val eyeH = size.height * 0.34f * openness * blink.value * scale
        val cy = size.height / 2
        listOf(size.width * 0.27f, size.width * 0.73f).forEach { cx ->
            drawOval(eyeColor, Offset(cx - eyeW / 2, cy - eyeH / 2), Size(eyeW, eyeH))
            val dx: Float
            val dy: Float
            if (mood == Mood.THINKING) {
                dx = cos(spin) * eyeW * 0.2f
                dy = sin(spin) * eyeH * 0.2f
            } else {
                dx = drift * eyeW * 0.12f
                dy = 0f
            }
            drawCircle(
                Color.Black,
                radius = eyeW * 0.16f * blink.value.coerceAtLeast(0.2f),
                center = Offset(cx + dx, cy + dy),
            )
        }
    }
}

/* ===================== Activity ===================== */

class MainActivity : ComponentActivity() {
    private val vm: ConversationViewModel by viewModels()
    private var micGranted = false

    private val micPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { micGranted = it }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        micGranted = checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!micGranted) micPermission.launch(Manifest.permission.RECORD_AUDIO)

        setContent {
            val ui by vm.state.collectAsState()
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { vm.onTap(micGranted) },
                            onLongPress = { vm.onLongPress(micGranted) },
                        )
                    }
            ) {
                EyesCanvas(ui.mood)
                BasicText(
                    text = (if (ui.online) "online" else "offline") +
                        (if (ui.continuous) " · folyamatos" else "") +
                        (if (ui.subtitle.isNotBlank()) "\n" + ui.subtitle else ""),
                    style = TextStyle(color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp),
                )
            }
        }
    }
}
