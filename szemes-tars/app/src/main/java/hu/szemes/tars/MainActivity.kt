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

/* ===================== Modellek ===================== */

enum class Mood { NEUTRAL, LISTENING, THINKING, SPEAKING, HAPPY, SAD, SURPRISED, LOVE, LAUGH, WINK, SLEEPY, ANGRY }

/** A válasz elején álló [hangulat] címke leválasztása; visszaadja a hangulatot és a tiszta szöveget. */
fun parseEmotion(raw: String): Pair<Mood, String> {
    val m = Regex("^\\s*\\[([^\\]]{2,14})\\]\\s*").find(raw) ?: return Mood.NEUTRAL to raw
    val mood = when (m.groupValues[1].trim().lowercase()) {
        "vidám", "vidam", "boldog" -> Mood.HAPPY
        "szomorú", "szomoru" -> Mood.SAD
        "meglepett" -> Mood.SURPRISED
        "szeretet", "szerelem" -> Mood.LOVE
        "nevet", "kacag" -> Mood.LAUGH
        "kacsint" -> Mood.WINK
        "morcos", "dühös", "duhos" -> Mood.ANGRY
        "gondolkodó", "gondolkodo" -> Mood.THINKING
        else -> Mood.NEUTRAL
    }
    val rest = raw.removeRange(m.range).trim()
    return mood to rest.ifBlank { raw }
}

private val WAKE_REGEX = Regex(
    "(?<![\\p{L}])(hé|he|hey|szia|hello|helló)\\s+szem(es)?(?![\\p{L}])|(?<![\\p{L}])szemes(?![\\p{L}])",
    setOf(RegexOption.IGNORE_CASE),
)
private val STOP_REGEX = Regex("(?<![\\p{L}])(állj|stop|elég|hallgass|csend|várj)(?![\\p{L}])", RegexOption.IGNORE_CASE)

/** Az ébresztő szó utáni szöveg; null, ha nem hangzott el ébresztő szó. */
fun stripWake(text: String): String? {
    val m = WAKE_REGEX.find(text) ?: return null
    return text.substring(m.range.last + 1).trim(' ', ',', '.', '!', '?')
}

fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHeart(c: Offset, size: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y + size * 0.55f)
        cubicTo(c.x - size * 1.1f, c.y - size * 0.1f, c.x - size * 0.6f, c.y - size * 0.85f, c.x, c.y - size * 0.3f)
        cubicTo(c.x + size * 0.6f, c.y - size * 0.85f, c.x + size * 1.1f, c.y - size * 0.1f, c.x, c.y + size * 0.55f)
        close()
    }
    drawPath(p, color)
}

data class UiState(
    val mood: Mood = Mood.NEUTRAL,
    val subtitle: String = "",
    val online: Boolean = true,
    val continuous: Boolean = false,
    val emotion: Mood = Mood.NEUTRAL,
)

data class Message(val fromUser: Boolean, val text: String)

const val SYSTEM_PROMPT =
    "Barátságos, okos, kíváncsi telefonos társ vagy. Magyarul beszélsz, röviden (1-3 mondat), " +
        "természetesen, felolvasásra alkalmas módon (nincs felsorolás, nincs emoji, nincs formázás). " +
        "Időjáráshoz a get_weather eszközt használd, egyéb aktuális információhoz a web_search eszközt. Ha a felhasználó időzítőt, ébresztőt, " +
        "alkalmazásnyitást vagy tárcsázást kér, használd a megfelelő eszközt. Csak azt mondd, hogy " +
        "megcsináltad, amit az eszköz eredménye sikeresnek jelzett; hibánál mondd el röviden, mi nem sikerült. " +
        "Ha a felhasználó azt kéri, hogy jegyezz meg valamit, vagy tartós tényt mond magáról (név, család, szokás, kedvenc), " +
        "használd a remember_fact eszközt; ha elfelejtetni kér valamit, a forget_fact-ot. " +
        "Naptár kérdéshez a get_calendar, új eseményhez az add_event, telefonszámhoz a find_contact eszközt használd. " +
        "Nehéz, elemzős vagy tervezős kérdésnél használhatod a think_hard eszközt, egyszerűnél ne. " +
        "A végső válaszod elejére mindig írj egy hangulatcímkét szögletes zárójelben, ami illik a válaszhoz: " +
        "[vidám], [szomorú], [meglepett], [szeretet], [nevet], [kacsint], [morcos], [gondolkodó] vagy [semleges]. " +
        "A címkét nem kell kimondani."

/* ===================== Agy ===================== */

interface Brain {
    suspend fun reply(history: List<Message>, userText: String): String
}

/** Felhős Gemini (REST, generateContent), függvényhívással (telefonos eszközök) és Google kereséssel. */
class CloudBrain(private val settings: Settings, private val tools: Tools) : Brain {

    /** Folyamatjelzés (pl. keresés közben), a felületen megjelenik. */
    @Volatile
    var onStatus: ((String) -> Unit)? = null

    private fun nowText(): String =
        java.text.SimpleDateFormat("yyyy. MM. dd., EEEE, HH:mm", Locale.forLanguageTag("hu-HU")).format(java.util.Date())

    private fun textContent(role: String, text: String) =
        JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", text)))

    private fun systemInstruction(text: String) =
        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text)))

    override suspend fun reply(history: List<Message>, userText: String): String =
        withContext(Dispatchers.IO) {
            val key = settings.apiKey
            require(key.isNotBlank()) { "Nincs API-kulcs" }
            val model = settings.model
            val times = mutableListOf<Long>()
            val firstBytes = mutableListOf<Long>()
            var badRounds = 0
            val toolNotes = mutableListOf<String>()
            lastTrace = ""
            hedges = 0

            val contents = JSONArray()
            (history.takeLast(20) + Message(true, userText)).forEach {
                contents.put(textContent(if (it.fromUser) "user" else "model", it.text))
            }

            repeat(MAX_ROUNDS) {
                val body = JSONObject()
                    .put("systemInstruction", systemInstruction(SYSTEM_PROMPT + " A mostani helyi idő: " + nowText() + "." + tools.memoryText()))
                    .put("contents", contents)
                    .put("tools", JSONArray().put(JSONObject().put("functionDeclarations", tools.declarations)))
                val t0 = System.currentTimeMillis()
                val resp = post(key, model, body)
                times += System.currentTimeMillis() - t0
                firstBytes += lastFirstByteMs
                val cand = resp.getJSONArray("candidates").getJSONObject(0)
                val finish = cand.optString("finishReason")
                if (finish == "MALFORMED_FUNCTION_CALL") {
                    badRounds++
                    return@repeat // hibás eszközhívás: ugyanazt a kérést újra elküldjük
                }
                val content = cand.optJSONObject("content") ?: error("Üres válasz" + if (finish.isNotBlank()) " ($finish)" else "")
                val parts = content.optJSONArray("parts") ?: error("Üres válasz" + if (finish.isNotBlank()) " ($finish)" else "")
                val items = (0 until parts.length()).map { parts.getJSONObject(it) }
                val calls = items.filter { it.has("functionCall") }

                if (calls.isEmpty()) {
                    lastTrace = "kérések: " + times.joinToString(" + ") { "%.1f s".format(it / 1000.0) } + " · első bájt: " + firstBytes.joinToString(" + ") { "%.1f s".format(it / 1000.0) } +
                        (if (hedges > 0) " · újrapróba×$hedges" else "") +
                        (if (badRounds > 0) " · hibás válasz×$badRounds" else "") +
                        (if (toolNotes.isNotEmpty()) " · " + toolNotes.joinToString(" | ") else "") + " [$model]"
                    val text = items.filter { !it.optBoolean("thought") }
                        .joinToString("") { it.optString("text") }.trim()
                    if (text.none { it.isLetter() }) {
                        badRounds++ // értelmetlen, betű nélküli válasz (pl. ")}"): újrapróba
                        return@repeat
                    }
                    return@withContext text
                }

                // A modell válaszát változatlanul visszaadjuk (a gondolati aláírásokkal együtt).
                contents.put(content)
                val results = JSONArray()
                for (c in calls) {
                    val fc = c.getJSONObject("functionCall")
                    val name = fc.getString("name")
                    val args = fc.optJSONObject("args") ?: JSONObject()
                    onStatus?.invoke(if (name == "web_search") "keresek az interneten…" else "eszköz: $name")
                    val t1 = System.currentTimeMillis()
                    val out = if (name == "web_search") search(key, model, args.optString("query"))
                    else tools.execute(name, args)
                    times += System.currentTimeMillis() - t1
                    toolNotes += name + ": " + out.take(60).replace('\n', ' ')
                    results.put(
                        JSONObject().put(
                            "functionResponse",
                            JSONObject().put("name", name).put("response", JSONObject().put("result", out))
                        )
                    )
                }
                contents.put(JSONObject().put("role", "user").put("parts", results))
            }
            error(if (badRounds > 0) "a modell hibás választ adott ($badRounds×)" else "Túl sok egymás utáni eszközhívás")
        }

    /** Külön kérés a Google kereséssel (a keresés nem keveredik a saját eszközökkel). */
    private suspend fun search(key: String, model: String, query: String): String = try {
        val body = JSONObject()
            .put("systemInstruction", systemInstruction("Válaszolj tömören, magyarul, tényszerűen."))
            .put("contents", JSONArray().put(textContent("user", query)))
            .put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
        val parts = post(key, model, body).getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts")
        buildString {
            for (i in 0 until parts.length()) append(parts.getJSONObject(i).optString("text"))
        }.trim().ifBlank { "A keresés nem hozott eredményt." }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        "A keresés nem sikerült: ${e.message}"
    }

    /** Lassú válasznál (2,5 s) párhuzamos második kérés indul; az győz, amelyik előbb megjön. */
    private suspend fun post(key: String, model: String, body: JSONObject): JSONObject = coroutineScope {
        val a = async { runCatching { postOnce(key, model, body) } }
        val b = async {
            delay(HEDGE_MS)
            hedges++
            runCatching { postOnce(key, model, body) }
        }
        val first = select<Result<JSONObject>> {
            a.onAwait { it }
            b.onAwait { it }
        }
        // Ha a második kérés hibázott, de az első még fut, az első eredményét várjuk meg.
        val result = if (first.isFailure && a.isActive) a.await() else first
        a.cancel()
        b.cancel()
        result.getOrThrow()
    }

    private suspend fun postOnce(key: String, model: String, body: JSONObject): JSONObject {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 6000
            readTimeout = 12000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("x-goog-api-key", key)
        }
        // Megszakításkor (pl. időtúllépés) a blokkoló olvasás is álljon le.
        val handle = coroutineContext.job.invokeOnCompletion { if (it != null) conn.disconnect() }
        try {
            val tStart = System.currentTimeMillis()
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            lastFirstByteMs = System.currentTimeMillis() - tStart
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                val msg = try {
                    JSONObject(err).getJSONObject("error").optString("message").ifBlank { err }
                } catch (_: Exception) {
                    err
                }
                error("HTTP $code " + msg.replace('\n', ' ').take(160))
            }
            return JSONObject(conn.inputStream.bufferedReader().readText())
        } finally {
            handle.dispose()
            conn.disconnect()
        }
    }

    companion object {
        private const val MAX_ROUNDS = 6
        private const val HEDGE_MS = 2500L

        /** Hányszor indult párhuzamos újrapróba az aktuális válasznál (diagnosztika). */
        @Volatile
        var hedges: Int = 0

        /** A legutóbbi válasz időmérése (diagnosztika). */
        @Volatile
        var lastTrace: String = ""

        /** A legutóbbi kérés ideje az első válasz-bájtig (kapcsolat + a modell gondolkodása). */
        @Volatile
        var lastFirstByteMs: Long = 0

        /** Kapcsolat előmelegítése, hogy az első kérésnél ne a kézfogás vigye az időt. */
        fun warmUp() {
            try {
                val c = URL("https://generativelanguage.googleapis.com/").openConnection() as HttpURLConnection
                c.connectTimeout = 4000
                c.readTimeout = 4000
                val code = c.responseCode
                (if (code < 400) c.inputStream else c.errorStream)?.readBytes()
                c.disconnect()
            } catch (_: Exception) {
            }
        }
    }
}

/** Helyi Gemini Nano (ML Kit Prompt API), internet nélkül. */
class LocalBrain : Brain {
    private val model = Generation.getClient()

    override suspend fun reply(history: List<Message>, userText: String): String {
        when (model.checkStatus()) {
            FeatureStatus.UNAVAILABLE -> error("a helyi modell nem támogatott ezen a készüléken")
            FeatureStatus.DOWNLOADABLE, FeatureStatus.DOWNLOADING -> error("a helyi modell még nem töltődött le")
            else -> {}
        }
        val prompt = buildString {
            appendLine(SYSTEM_PROMPT)
            history.takeLast(10).forEach {
                appendLine(if (it.fromUser) "Felhasználó: ${it.text}" else "Te: ${it.text}")
            }
            appendLine("Felhasználó: $userText")
            append("Te:")
        }
        return withTimeout(20_000) { model.generateContent(prompt).candidates[0].text.trim() }
    }
}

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

/* ===================== Hang ===================== */

/** Beszédfelismerés az Android rendszerszolgáltatásával (hu-HU). */
class SpeechInput(private val context: Context) {

    fun isAvailable() = SpeechRecognizer.isRecognitionAvailable(context)

    /** A legutóbbi felismerési hiba érthető magyar leírása (üres, ha nem volt hiba). */
    @Volatile
    var lastError: String = ""
        private set

    fun clearError() { lastError = "" }

    private fun describe(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_NO_MATCH -> "nem értettem, mit mondtál"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "nem hallottam beszédet"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "a felismerő foglalt"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "nincs mikrofon-engedély"
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "hálózati hiba a felismerésnél"
        SpeechRecognizer.ERROR_AUDIO -> "hiba a hangfelvételnél"
        SpeechRecognizer.ERROR_SERVER -> "a felismerő szervere hibázott"
        SpeechRecognizer.ERROR_CLIENT -> "kliens hiba"
        12, 13 -> "a magyar nyelv nem érhető el a felismerőben"
        else -> "ismeretlen hiba"
    } + " (hibakód $code)"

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
                override fun onError(error: Int) {
                    lastError = describe(error)
                    finish(null)
                }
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

/** Felolvasás az Android TTS-sel (hu-HU), választható hanggal. */
class SpeechOutput(context: Context, private val settings: Settings) {
    private val gemini = GeminiTts(settings)
    private val _note = MutableStateFlow("")

    /** A hang állapotjelzése (pl. miért esett vissza a rendszerhangra). */
    val note: StateFlow<String> = _note

    private val speakLock = Mutex()
    private var ready = false
    private var tts: TextToSpeech? = null

    /** Azonnal leállítja a rendszerhangot (a Gemini hang a korutin megszakításával áll le). */
    fun stop() {
        tts?.stop()
    }

    init {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.forLanguageTag("hu-HU")
                applyVoice()
                ready = true
            }
        }
    }

    /** A telefonra telepített magyar hangok, a legjobb minőségűek elöl. */
    fun voices(): List<Voice> = try {
        tts?.voices.orEmpty()
            .filter { it.locale.language == "hu" && !it.features.contains("notInstalled") }
            .sortedWith(compareByDescending<Voice> { it.quality }.thenBy { it.name })
    } catch (_: Exception) {
        emptyList()
    }

    private fun applyVoice() {
        val e = tts ?: return
        val all = voices()
        val chosen = all.firstOrNull { it.name == settings.ttsVoice } ?: all.firstOrNull()
        if (chosen != null) e.voice = chosen
        e.setSpeechRate(settings.ttsRate)
        e.setPitch(settings.ttsPitch)
    }

    /** Felolvasás: Gemini hanggal, ha be van kapcsolva; hiba vagy lassúság esetén a rendszerhanggal. */
    suspend fun speak(text: String) = speakLock.withLock { speakInner(text) }

    private suspend fun speakInner(text: String) {
        if (settings.geminiTts && settings.apiKey.isNotBlank()) {
            try {
                _note.value = "Gemini hang kéri: ${settings.geminiVoice}…"
                val audio = withTimeout(20_000) { gemini.synth(text) }
                _note.value = "Gemini hang szól: ${settings.geminiVoice}"
                gemini.play(audio)
                return
            } catch (_: TimeoutCancellationException) {
                _note.value = "Gemini hang: időtúllépés, rendszerhang"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _note.value = "Gemini hang: " + (e.message ?: e.javaClass.simpleName).take(110) + " (rendszerhang)"
            }
        }
        speakSystem(text)
    }

    private suspend fun speakSystem(text: String) = suspendCancellableCoroutine<Unit> { cont ->
        val engine = tts
        if (!ready || engine == null) {
            cont.resume(Unit)
            return@suspendCancellableCoroutine
        }
        applyVoice()
        val used = engine.voice?.name ?: "alapértelmezett"
        if (!_note.value.startsWith("Gemini hang:")) _note.value = "Rendszerhang szól: $used"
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
    private val settings = Settings(app)
    private val output = SpeechOutput(app, settings)
    private val tools = Tools(app)
    private val commands = LocalCommands(tools)
    private val cloud = CloudBrain(settings, tools)
    private val brain = HybridBrain(app, cloud, LocalBrain(), OpenAiBrain(settings, tools), settings)
    init {
        val big = BigBrain(settings)
        tools.think = { q -> big.ask(q) }
        viewModelScope.launch(Dispatchers.IO) { CloudBrain.warmUp() }
        cloud.onStatus = { msg -> _state.value = _state.value.copy(subtitle = msg) }
    }

    private val history = mutableListOf<Message>()
    private var job: Job? = null
    private var continuous = false

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    private val _timing = MutableStateFlow("")
    val timing: StateFlow<String> = _timing

    private val _reason = MutableStateFlow("")
    val reason: StateFlow<String> = _reason

    /** A telepített magyar hangok neve és minősége a beállítások képernyőhöz. */
    val voiceNote: StateFlow<String> get() = output.note

    fun voiceList(): List<String> = output.voices().map {
        it.name + if (it.isNetworkConnectionRequired) " (hálózati)" else ""
    }

    @Volatile private var awakeUntil = 0L
    private var wakeStarted = false

    /** Ébresztő szó mód elindítása/leállítása a beállítás szerint (az app előterében). */
    fun applyWake(hasMic: Boolean) {
        if (settings.wakeWord) {
            if (hasMic && !continuous && job?.isActive != true) {
                continuous = true
                wakeStarted = true
                start(hasMic)
            }
        } else if (wakeStarted) {
            onBackground()
        }
    }

    fun onBackground() {
        if (wakeStarted) {
            wakeStarted = false
            continuous = false
            job?.cancel()
            _state.value = UiState(online = brain.lastUsedOnline)
        }
    }

    private suspend fun speakInterruptible(text: String) {
        if (!(settings.wakeWord && continuous)) {
            output.speak(text)
            return
        }
        coroutineScope {
            val speaker = launch { output.speak(text) }
            val ears = launch {
                while (isActive && speaker.isActive) {
                    val h = input.listenOnce()
                    if (h != null && h.trim().split(Regex("\\s+")).size <= 4 && (stripWake(h) != null || STOP_REGEX.containsMatchIn(h))) {
                        awakeUntil = System.currentTimeMillis() + 8000
                        speaker.cancel()
                        break
                    }
                    delay(250)
                }
            }
            speaker.join()
            ears.cancel()
        }
    }

    private var reactJob: Job? = null
    private var lastReact = 0L

    /** Magától kezdeményezett rövid reakció (köszönés, rázás). Nem szól bele a beszélgetésbe. */
    fun react(text: String, emotion: Mood, minGapMs: Long = 4000) {
        val now = System.currentTimeMillis()
        if (job?.isActive == true || reactJob?.isActive == true || now - lastReact < minGapMs) return
        lastReact = now
        reactJob = viewModelScope.launch {
            _state.value = UiState(Mood.SPEAKING, text, brain.lastUsedOnline, continuous, emotion)
            output.speak(text)
            _state.value = UiState(online = brain.lastUsedOnline, continuous = continuous)
        }
    }

    fun greet() {
        val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val text = when (h) {
            in 5..9 -> "Jó reggelt!"
            in 10..17 -> "Szia!"
            in 18..22 -> "Jó estét!"
            else -> "Szia! Még fent vagy?"
        }
        react(text, Mood.HAPPY, 0)
    }

    private var previewJob: Job? = null

    /** Hangpróba: az előző próbát leállítja, így nem szólnak egyszerre. */
    fun previewVoice() {
        previewJob?.cancel()
        output.stop()
        previewJob = viewModelScope.launch { output.speak("Szia! Így hangzom ezzel a hanggal.") }
    }

    /** Koppintás: beszélgetés indítása, vagy megszakítása. */
    fun onTap(hasMicPermission: Boolean) {
        if (settings.wakeWord && continuous && job?.isActive == true) {
            awakeUntil = System.currentTimeMillis() + 8000
            _state.value = UiState(Mood.LISTENING, "", brain.lastUsedOnline, continuous)
            return
        }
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
                    val wakeMode = settings.wakeWord && continuous
                    val ok = turn()
                    if (ok) empty = 0
                    else if (wakeMode) delay(400)
                    else if (++empty >= 3) continuous = false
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
        input.clearError()
        val wakeMode = settings.wakeWord && continuous
        _state.value = UiState(
            if (wakeMode && System.currentTimeMillis() >= awakeUntil) Mood.NEUTRAL else Mood.LISTENING,
            "", brain.lastUsedOnline, continuous,
        )
        var heard = input.listenOnce() ?: run {
            _state.value = UiState(Mood.NEUTRAL, if (wakeMode) "" else "hallgatás: " + input.lastError.ifBlank { "nincs eredmény" }, brain.lastUsedOnline, continuous)
            return false
        }
        if (wakeMode && System.currentTimeMillis() >= awakeUntil) {
            val rest = stripWake(heard) ?: return true // nem hangzott el ébresztő szó: figyelmen kívül hagyjuk
            if (rest.isBlank()) {
                awakeUntil = System.currentTimeMillis() + 8000
                _state.value = UiState(Mood.SPEAKING, "Igen?", brain.lastUsedOnline, continuous, Mood.HAPPY)
                output.speak("Igen?")
                _state.value = UiState(Mood.LISTENING, "", brain.lastUsedOnline, continuous)
                return true
            }
            heard = rest
        }
        // Gyakori parancsok helyben, modell nélkül (azonnali, offline is működik).
        commands.handle(heard)?.let { reply ->
            _timing.value = "helyi parancs, modell nélkül"
            _reason.value = ""
            history += Message(true, heard)
            history += Message(false, reply)
            while (history.size > 40) history.removeAt(0)
            _state.value = UiState(Mood.SPEAKING, reply, brain.lastUsedOnline, continuous)
            speakInterruptible(reply)
            awakeUntil = System.currentTimeMillis() + 8000
            _state.value = UiState(Mood.NEUTRAL, "", brain.lastUsedOnline, continuous)
            return true
        }
        _state.value = UiState(Mood.THINKING, heard, brain.lastUsedOnline, continuous)
        val tBrain = System.currentTimeMillis()
        val answerRaw = brain.reply(history, heard)
        val (emotion, answer) = parseEmotion(answerRaw)
        _reason.value = brain.lastError
        _timing.value = "agy összesen: %.1f s · %s".format((System.currentTimeMillis() - tBrain) / 1000.0, CloudBrain.lastTrace)
        history += Message(true, heard)
        history += Message(false, answerRaw)
        while (history.size > 40) history.removeAt(0)

        _state.value = UiState(Mood.SPEAKING, answer, brain.lastUsedOnline, continuous, emotion)
        speakInterruptible(answer)
        awakeUntil = System.currentTimeMillis() + 8000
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
fun EyesCanvas(mood: Mood, modifier: Modifier = Modifier, gaze: Offset? = null, emotion: Mood = Mood.NEUTRAL) {
    val look = if (mood == Mood.SPEAKING && emotion != Mood.NEUTRAL) emotion else mood
    val talking = mood == Mood.SPEAKING
    val gx by animateFloatAsState(gaze?.x ?: 0f, tween(250), label = "gx")
    val gy by animateFloatAsState(gaze?.y ?: 0f, tween(250), label = "gy")
    val track by animateFloatAsState(if (gaze != null) 1f else 0f, tween(400), label = "track")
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
    val talk by transition.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(190), RepeatMode.Reverse), label = "talk"
    )
    val spin by transition.animateFloat(
        0f, 6.2832f,
        infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "spin"
    )

    val openness = when (look) {
        Mood.SURPRISED -> 1.15f
        Mood.SAD, Mood.THINKING -> 0.8f
        Mood.HAPPY -> 0.7f
        Mood.LAUGH -> 0.35f
        Mood.SLEEPY -> 0.45f
        Mood.ANGRY -> 0.85f
        else -> 1f
    }
    val eyeColor = when (look) {
        Mood.LOVE -> Color(0xFFFF7CA8)
        Mood.LAUGH -> Color(0xFFFFE27C)
        Mood.ANGRY -> Color(0xFFFF7C6B)
        Mood.SLEEPY -> Color(0xFF7C8FA8)
        Mood.LISTENING -> Color(0xFF7CD4FF)
        Mood.THINKING -> Color(0xFFFFD27C)
        Mood.SAD -> Color(0xFF9AA7FF)
        else -> Color(0xFF7CFFB2)
    }
    val scale = if (mood == Mood.SPEAKING) pulse else 1f

    Canvas(modifier.fillMaxSize().background(Color(0xFF02080A))) {
        val eyeW = minOf(size.width * 0.30f, size.height * 0.14f)
        val eyeH = minOf(size.height * 0.40f, eyeW * 3.1f)
        val cy = size.height / 2
        val sy = openness * blink.value.coerceAtLeast(0.04f) * scale
        listOf(size.width * 0.26f, size.width * 0.74f).forEachIndexed { idx, cx ->
            val c = Offset(cx, cy)
            withTransform({ scale(1f, if (look == Mood.WINK && idx == 1) 0.05f else sy, c) }) {
                val left = cx - eyeW / 2
                val top = cy - eyeH / 2
                // lágy fénykör az egész szem körül
                drawOval(
                    Brush.radialGradient(listOf(eyeColor.copy(alpha = 0.35f), Color.Transparent), c, eyeH * 0.62f),
                    Offset(cx - eyeH * 0.62f, cy - eyeH * 0.62f), Size(eyeH * 1.24f, eyeH * 1.24f),
                )
                // üvegtest
                drawOval(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0B3A36), Color(0xFF061C20), Color(0xFF0B3A36)), top, top + eyeH,
                    ),
                    Offset(left, top), Size(eyeW, eyeH),
                )
                drawOval(eyeColor, Offset(left, top), Size(eyeW, eyeH), style = Stroke(eyeW * 0.045f))
                drawOval(
                    eyeColor.copy(alpha = 0.45f),
                    Offset(left + eyeW * 0.07f, top + eyeW * 0.07f), Size(eyeW * 0.86f, eyeH - eyeW * 0.14f),
                    style = Stroke(eyeW * 0.012f),
                )
                // külső gyűrű apró osztásokkal (lassan forog)
                val ringR = eyeW * 0.62f
                drawCircle(eyeColor.copy(alpha = 0.7f), ringR, c, style = Stroke(eyeW * 0.014f))
                for (i in 0 until 72) {
                    val ang = spin * 0.3f + i * (2f * Math.PI.toFloat() / 72f)
                    val len = if (i % 6 == 0) eyeW * 0.07f else eyeW * 0.035f
                    drawLine(
                        eyeColor.copy(alpha = 0.6f),
                        Offset(cx + cos(ang) * ringR, cy + sin(ang) * ringR),
                        Offset(cx + cos(ang) * (ringR - len), cy + sin(ang) * (ringR - len)),
                        strokeWidth = eyeW * 0.008f,
                    )
                }
                // írisz
                val irisR = eyeW * 0.46f
                val dx: Float
                val dy: Float
                if (look == Mood.THINKING) {
                    dx = cos(spin) * eyeW * 0.08f
                    dy = sin(spin) * eyeW * 0.08f
                } else {
                    dx = drift * eyeW * 0.07f * (1f - track) + gx * eyeW * 0.17f * track
                    dy = gy * eyeW * 0.14f * track
                }
                val ic = Offset(cx + dx, cy + dy)
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color(0xFF031512), eyeColor.copy(alpha = 0.55f), eyeColor, Color(0xFF0E6A6A)),
                        ic, irisR,
                    ),
                    irisR, ic,
                )
                for (i in 0 until 60) {
                    val ang = i * (2f * Math.PI.toFloat() / 60f)
                    drawLine(
                        Color.White.copy(alpha = 0.22f),
                        Offset(ic.x + cos(ang) * irisR * 0.35f, ic.y + sin(ang) * irisR * 0.35f),
                        Offset(ic.x + cos(ang) * irisR * 0.97f, ic.y + sin(ang) * irisR * 0.97f),
                        strokeWidth = eyeW * 0.006f,
                    )
                }
                drawCircle(Color(0xFF0E7A62), irisR, ic, style = Stroke(eyeW * 0.02f))
                // pupilla
                if (look == Mood.LOVE) drawHeart(ic, irisR * 0.62f, Color(0xFFFF4F8B)) else drawCircle(Color.Black, irisR * 0.46f, ic)
                // csillanás a pupillán és az üvegen
                drawCircle(Color.White.copy(alpha = 0.85f), irisR * 0.1f, Offset(ic.x - irisR * 0.18f, ic.y - irisR * 0.18f))
                drawOval(
                    Color.White.copy(alpha = 0.16f),
                    Offset(left + eyeW * 0.14f, top + eyeH * 0.05f), Size(eyeW * 0.22f, eyeH * 0.30f),
                )
                if (look == Mood.ANGRY) {
                    val inner = if (idx == 0) left + eyeW + 6f else left - 6f
                    val outer = if (idx == 0) left - 6f else left + eyeW + 6f
                    val lid = Path().apply {
                        moveTo(outer, top - 6f)
                        lineTo(inner, top - 6f)
                        lineTo(inner, top + eyeH * 0.30f)
                        close()
                    }
                    drawPath(lid, Color(0xFF02080A))
                }
            }
        }
        // száj
        val mw = eyeW * 0.9f
        val mc = Offset(size.width / 2, cy + eyeH / 2 + size.height * 0.07f)
        val sw = mw * 0.06f
        fun curve(bend: Float, halfW: Float, shift: Float = 0f) = Path().apply {
            moveTo(mc.x - halfW + shift, mc.y)
            quadraticBezierTo(mc.x + shift, mc.y + bend, mc.x + halfW + shift, mc.y)
        }
        fun line(path: Path) {
            drawPath(path, eyeColor.copy(alpha = 0.25f), style = Stroke(sw * 3f, cap = StrokeCap.Round))
            drawPath(path, eyeColor, style = Stroke(sw, cap = StrokeCap.Round))
        }
        when {
            talking || look == Mood.LAUGH -> {
                val h = mw * (0.08f + 0.34f * (if (talking) talk else 0.9f))
                val w = mw * 0.55f
                drawOval(Color(0xFF031512), Offset(mc.x - w / 2, mc.y - h / 2), Size(w, h))
                drawOval(eyeColor, Offset(mc.x - w / 2, mc.y - h / 2), Size(w, h), style = Stroke(sw))
            }
            look == Mood.SURPRISED -> {
                drawCircle(eyeColor.copy(alpha = 0.25f), mw * 0.15f, mc, style = Stroke(sw * 3f))
                drawCircle(eyeColor, mw * 0.15f, mc, style = Stroke(sw))
            }
            look == Mood.HAPPY || look == Mood.LOVE || look == Mood.WINK -> line(curve(mw * 0.55f, mw * 0.5f))
            look == Mood.SAD -> line(curve(-mw * 0.35f, mw * 0.3f))
            look == Mood.ANGRY -> line(curve(-mw * 0.25f, mw * 0.3f))
            look == Mood.SLEEPY -> line(curve(0f, mw * 0.15f))
            look == Mood.THINKING -> line(curve(0f, mw * 0.18f, shift = mw * 0.2f))
            else -> line(curve(mw * 0.14f, mw * 0.34f))
        }
    }
}

/* ===================== Maci arc ===================== */

@Composable
fun BearCanvas(mood: Mood, modifier: Modifier = Modifier, gaze: Offset? = null, emotion: Mood = Mood.NEUTRAL) {
    val look = if (mood == Mood.SPEAKING && emotion != Mood.NEUTRAL) emotion else mood
    val talking = mood == Mood.SPEAKING
    val gx by animateFloatAsState(gaze?.x ?: 0f, tween(250), label = "gx")
    val gy by animateFloatAsState(gaze?.y ?: 0f, tween(250), label = "gy")
    val track by animateFloatAsState(if (gaze != null) 1f else 0f, tween(400), label = "track")
    val blink = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2000, 5500))
            blink.animateTo(0.05f, tween(80))
            blink.animateTo(1f, tween(120))
        }
    }
    val transition = rememberInfiniteTransition(label = "bear")
    val drift by transition.animateFloat(
        -1f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing), RepeatMode.Reverse), label = "drift"
    )
    val talk by transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(190), RepeatMode.Reverse), label = "talk"
    )
    val spin by transition.animateFloat(
        0f, 6.2832f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "spin"
    )
    val gold = Color(0xFFC9A24B)
    val cream = Color(0xFFEDE3C8)
    val green = Color(0xFF2E6B4C)

    Canvas(modifier.fillMaxSize().background(Color(0xFF0B0F0C))) {
        val w = size.width
        val h = size.height
        val gw = minOf(w * 0.38f, h * 0.17f)
        val gh = minOf(h * 0.40f, gw * 2.3f)
        val cy = h * 0.40f
        val xs = listOf(w * 0.27f, w * 0.73f)

        // fülek
        listOf(w * 0.13f, w * 0.87f).forEach { ex ->
            drawCircle(Color(0xFF3C7A55), gw * 0.30f, Offset(ex, cy - gh * 0.47f))
            drawCircle(Color(0xFFB8923F), gw * 0.18f, Offset(ex, cy - gh * 0.47f))
        }

        xs.forEachIndexed { idx, cx ->
            val s = if (idx == 0) -1f else 1f
            val left = cx - gw / 2
            val top = cy - gh / 2
            // szemüveg-keret
            drawOval(
                Brush.verticalGradient(listOf(Color(0xFF2E6B4C), Color(0xFF1B4533)), top, top + gh),
                Offset(left, top), Size(gw, gh),
            )
            // áramköri minta az üvegen
            val clip = Path().apply { addOval(Rect(Offset(left, top), Size(gw, gh))) }
            clipPath(clip) {
                val lc = Color(0xFF8FD0A0).copy(alpha = 0.32f)
                for (k in 1..9) {
                    val y = top + gh * k / 10f
                    val bend = if (k % 2 == 0) gw * 0.18f else -gw * 0.18f
                    val x0 = left + gw * (0.12f + 0.05f * (k % 3))
                    drawLine(lc, Offset(x0, y), Offset(cx + bend, y), strokeWidth = gw * 0.012f)
                    drawLine(lc, Offset(cx + bend, y), Offset(cx + bend, y + gh * 0.05f), strokeWidth = gw * 0.012f)
                    drawCircle(lc, gw * 0.016f, Offset(x0, y))
                    drawCircle(lc, gw * 0.016f, Offset(cx + bend, y + gh * 0.05f))
                }
            }
            drawOval(gold, Offset(left, top), Size(gw, gh), style = Stroke(gw * 0.035f))
            drawOval(
                Color(0xFF8E7A3A), Offset(left + gw * 0.05f, top + gw * 0.05f),
                Size(gw * 0.9f, gh - gw * 0.1f), style = Stroke(gw * 0.01f),
            )

            // kerek szem
            val er = gw * 0.34f
            val ec = Offset(
                cx + drift * gw * 0.03f * (1f - track) + gx * gw * 0.12f * track,
                cy + gh * 0.03f + gy * gw * 0.10f * track,
            )
            val sy = blink.value.coerceAtLeast(0.05f) *
                (if (look == Mood.WINK && idx == 1) 0.05f else when (look) {
                    Mood.HAPPY -> 0.8f
                    Mood.SURPRISED -> 1.1f
                    Mood.LAUGH -> 0.3f
                    Mood.SLEEPY -> 0.45f
                    Mood.ANGRY -> 0.9f
                    else -> 1f
                })
            withTransform({ scale(1f, sy, ec) }) {
                drawCircle(Color(0xFF1C3B2F), er * 1.2f, ec)
                drawCircle(gold, er * 1.2f, ec, style = Stroke(gw * 0.015f))
                drawCircle(Color(0xFF26493C), er * 1.05f, ec, style = Stroke(gw * 0.025f))
                val irisCenter = if (look == Mood.THINKING) Offset(ec.x + cos(spin) * er * 0.12f, ec.y + sin(spin) * er * 0.12f) else ec
                drawCircle(
                    Brush.radialGradient(listOf(Color(0xFFE0A64A), Color(0xFFB97A24), Color(0xFF5A3511)), irisCenter, er * 0.9f),
                    er * 0.9f, irisCenter,
                )
                val pupil = er * (if (look == Mood.SURPRISED) 0.5f else 0.38f)
                if (look == Mood.LOVE) drawHeart(irisCenter, er * 0.62f, Color(0xFFFF4F8B)) else drawCircle(Color.Black, pupil, irisCenter)
                drawCircle(Color.White.copy(alpha = 0.9f), er * 0.12f, Offset(irisCenter.x - er * 0.25f, irisCenter.y - er * 0.28f))
                drawCircle(Color.White.copy(alpha = 0.35f), er * 0.07f, Offset(irisCenter.x + er * 0.28f, irisCenter.y + er * 0.22f))
            }

            // szemöldök
            var lift = 0f
            var deg = 0f
            when (look) {
                Mood.ANGRY -> { deg = -s * 16f; lift = -gh * 0.02f }
                Mood.SLEEPY -> lift = -gh * 0.03f
                Mood.LAUGH -> lift = gh * 0.04f
                Mood.LOVE -> lift = gh * 0.02f
                Mood.SAD -> deg = s * 14f
                Mood.HAPPY -> { deg = -s * 6f; lift = gh * 0.02f }
                Mood.SURPRISED -> lift = gh * 0.05f
                Mood.THINKING -> if (idx == 1) { lift = gh * 0.04f; deg = -s * 8f }
                else -> {}
            }
            val bc = Offset(cx, cy - gh * 0.30f - lift)
            withTransform({ rotate(deg, bc) }) {
                drawRoundRect(
                    cream, Offset(bc.x - gw * 0.26f, bc.y - gw * 0.045f), Size(gw * 0.52f, gw * 0.09f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(gw * 0.045f),
                )
            }
        }

        // pofa és száj
        val mr = gw * 0.34f
        val mc = Offset(w / 2, cy + gh * 0.30f)
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFFF6EDD3), Color(0xFFD8CBA6)), mc, mr),
            mr, mc,
        )
        drawCircle(gold.copy(alpha = 0.6f), mr, mc, style = Stroke(gw * 0.012f))
        val nose = Offset(mc.x, mc.y - mr * 0.45f)
        drawOval(green, Offset(nose.x - mr * 0.28f, nose.y - mr * 0.17f), Size(mr * 0.56f, mr * 0.36f))
        drawOval(Color.White.copy(alpha = 0.4f), Offset(nose.x - mr * 0.12f, nose.y - mr * 0.12f), Size(mr * 0.16f, mr * 0.08f))
        val my = mc.y + mr * 0.12f
        drawLine(green, Offset(mc.x, nose.y + mr * 0.17f), Offset(mc.x, my), strokeWidth = gw * 0.014f)
        val ink = Color(0xFF2B1A14)
        fun smile(bend: Float, half: Float) {
            val path = Path().apply {
                moveTo(mc.x - half, my)
                quadraticBezierTo(mc.x, my + bend, mc.x + half, my)
            }
            drawPath(path, ink, style = Stroke(gw * 0.016f, cap = StrokeCap.Round))
        }
        when {
            talking || look == Mood.LAUGH -> {
                val oh = mr * (0.12f + 0.5f * (if (talking) talk else 0.9f))
                val ow = mr * 0.9f
                drawOval(Color(0xFF3A1520), Offset(mc.x - ow / 2, my), Size(ow, oh))
                if (oh > mr * 0.3f) drawOval(Color(0xFFE88A9A), Offset(mc.x - ow * 0.28f, my + oh * 0.55f), Size(ow * 0.56f, oh * 0.4f))
                drawOval(ink, Offset(mc.x - ow / 2, my), Size(ow, oh), style = Stroke(gw * 0.012f))
            }
            look == Mood.SURPRISED -> drawOval(Color(0xFF3A1520), Offset(mc.x - mr * 0.14f, my), Size(mr * 0.28f, mr * 0.36f))
            look == Mood.HAPPY || look == Mood.LOVE || look == Mood.WINK -> smile(mr * 0.6f, mr * 0.55f)
            look == Mood.SAD -> smile(-mr * 0.35f, mr * 0.35f)
            look == Mood.ANGRY -> smile(-mr * 0.25f, mr * 0.3f)
            look == Mood.SLEEPY -> smile(0f, mr * 0.15f)
            look == Mood.THINKING -> smile(0f, mr * 0.2f)
            else -> smile(mr * 0.28f, mr * 0.4f)
        }
    }
}

/* ===================== Beállítások ===================== */

@Composable
fun SettingsScreen(settings: Settings, memory: Memory, voices: List<String>, voiceNote: String, onPreview: () -> Unit, onDone: () -> Unit) {
    var key by remember { mutableStateOf(settings.apiKey) }
    var model by remember { mutableStateOf(settings.model) }
    var bKey by remember { mutableStateOf(settings.bigKey) }
    var bModel by remember { mutableStateOf(settings.bigModel) }
    var gKey by remember { mutableStateOf(settings.groqKey) }
    var gModel by remember { mutableStateOf(settings.groqModel) }
    var facts by remember { mutableStateOf(memory.all()) }
    var face by remember { mutableStateOf(settings.face) }
    var showText by remember { mutableStateOf(settings.showText) }
    var faceTrack by remember { mutableStateOf(settings.faceTrack) }
    var alive by remember { mutableStateOf(settings.alive) }
    var wake by remember { mutableStateOf(settings.wakeWord) }
    var voice by remember { mutableStateOf(settings.ttsVoice) }
    var gTts by remember { mutableStateOf(settings.geminiTts) }
    var gVoice by remember { mutableStateOf(settings.geminiVoice) }
    var ttsModel by remember { mutableStateOf(settings.ttsModel) }
    var rate by remember { mutableStateOf(settings.ttsRate) }
    var pitch by remember { mutableStateOf(settings.ttsPitch) }
    val fieldStyle = TextStyle(color = Color.White, fontSize = 16.sp)
    val label = TextStyle(color = Color.White, fontSize = 15.sp)
    Box(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding().padding(24.dp)) {
        Column(
            Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (voiceNote.isNotBlank()) {
                BasicText(voiceNote, style = TextStyle(color = Color(0xFFFFD27C), fontSize = 14.sp))
            }
            BasicText(
                "Arc: " + if (face == 1) "Maci (koppints a váltáshoz)" else "Robotszem (koppints a váltáshoz)",
                style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 16.sp),
                modifier = Modifier.clickable { face = 1 - face; settings.face = face }.padding(vertical = 6.dp),
            )
            BasicText(
                "Szöveg és hibajelzés a képernyőn: " + if (showText) "BE" else "KI (csak beszél)",
                style = TextStyle(color = if (showText) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable { showText = !showText; settings.showText = showText }.padding(vertical = 6.dp),
            )
            BasicText(
                "Arckövetés (előlapi kamera, a képek nem hagyják el a telefont): " + if (faceTrack) "BE" else "KI",
                style = TextStyle(color = if (faceTrack) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable { faceTrack = !faceTrack; settings.faceTrack = faceTrack }.padding(vertical = 6.dp),
            )
            BasicText(
                "Magától élő viselkedés (körbenézés, grimaszok, köszönés, rázásra reagál): " + if (alive) "BE" else "KI",
                style = TextStyle(color = if (alive) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable { alive = !alive; settings.alive = alive }.padding(vertical = 6.dp),
            )
            BasicText(
                "Ébresztő szó („Hé, Szem”, amíg az app nyitva van figyel): " + if (wake) "BE" else "KI",
                style = TextStyle(color = if (wake) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable { wake = !wake; settings.wakeWord = wake }.padding(vertical = 6.dp),
            )
            if (wake) BasicText(
                "A mikrofon végig figyel, a felismerést a telefon beszédszolgáltatása végzi (lehet, hogy a Google szervere); " +
                    "ha nyit-zár hangot hallasz, az ettől van. Beszéd közben az „állj”, „elég” vagy az ébresztő szó megszakítja.",
                style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp),
            )
            BasicText("Gemini API-kulcs (Google AI Studio)", style = label)
            BasicTextField(
                value = key, onValueChange = { key = it }, singleLine = true,
                textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth().background(Color(0xFF222222)).padding(12.dp),
            )
            BasicText("Modell", style = label)
            BasicTextField(
                value = model, onValueChange = { model = it }, singleLine = true,
                textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth().background(Color(0xFF222222)).padding(12.dp),
            )
            BasicText("Tartalék agy: Groq API-kulcs (console.groq.com, ingyenes; üres = nincs tartalék)", style = label)
            BasicTextField(
                value = gKey, onValueChange = { gKey = it }, singleLine = true,
                textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth().background(Color(0xFF222222)).padding(12.dp),
            )
            BasicText("Tartalék modell", style = label)
            BasicTextField(
                value = gModel, onValueChange = { gModel = it }, singleLine = true,
                textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth().background(Color(0xFF222222)).padding(12.dp),
            )
            BasicText("Nagy agy: OpenRouter API-kulcs (openrouter.ai, ingyenes modellel; üres = kikapcsolva)", style = label)
            BasicTextField(
                value = bKey, onValueChange = { bKey = it }, singleLine = true,
                textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth().background(Color(0xFF222222)).padding(12.dp),
            )
            BasicText("Nagy agy modellje (az ingyenes modellek neve :free végű)", style = label)
            BasicTextField(
                value = bModel, onValueChange = { bModel = it }, singleLine = true,
                textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth().background(Color(0xFF222222)).padding(12.dp),
            )
            BasicText("Amit rólad tudok (${facts.size} jegyzet) — koppints a törléséhez", style = label)
            facts.forEach { f ->
                BasicText("• $f", style = TextStyle(color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp),
                    modifier = Modifier.clickable { memory.remove(f); facts = memory.all() }.padding(vertical = 3.dp))
            }

            BasicText(
                "Gemini hang (természetesebb, de a Gemini-kvótát használja): " + if (gTts) "BE" else "KI",
                style = TextStyle(color = if (gTts) Color(0xFF7CFFB2) else Color.White, fontSize = 15.sp),
                modifier = Modifier.clickable {
                    gTts = !gTts
                    settings.geminiTts = gTts
                    if (gTts) onPreview()
                }.padding(vertical = 6.dp),
            )
            if (gTts) {
                BasicText("Gemini hang modellje", style = label)
                BasicTextField(
                    value = ttsModel, onValueChange = { ttsModel = it; settings.ttsModel = it }, singleLine = true,
                    textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.fillMaxWidth().background(Color(0xFF222222)).padding(12.dp),
                )
                BasicText("Gemini hang kiválasztása (koppints a kipróbáláshoz)", style = label)
                listOf("Kore", "Puck", "Zephyr", "Charon", "Leda", "Aoede", "Fenrir", "Orus").forEach { g ->
                    BasicText(
                        (if (g == gVoice) "✓ " else "   ") + g,
                        style = TextStyle(color = if (g == gVoice) Color(0xFF7CFFB2) else Color.White, fontSize = 15.sp),
                        modifier = Modifier.clickable {
                            gVoice = g
                            settings.geminiVoice = g
                            onPreview()
                        }.padding(vertical = 4.dp),
                    )
                }
            }

            BasicText("Rendszerhang (tartalék; koppints a kipróbáláshoz)", style = label)
            if (voices.isEmpty()) {
                BasicText(
                    "Nem található magyar hang. Telepíts egyet: Android beállítások > Általános > " +
                        "Nyelv > Szövegfelolvasó.",
                    style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp),
                )
            }
            voices.forEach { v ->
                val bare = v.substringBefore(" (")
                val chosen = bare == voice || (voice.isBlank() && v == voices.first())
                BasicText(
                    (if (chosen) "✓ " else "   ") + v,
                    style = TextStyle(color = if (chosen) Color(0xFF7CFFB2) else Color.White, fontSize = 15.sp),
                    modifier = Modifier.clickable {
                        voice = bare
                        settings.ttsVoice = bare
                        onPreview()
                    }.padding(vertical = 4.dp),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                BasicText("Sebesség: %.1f".format(rate), style = label)
                BasicText("−", style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 22.sp),
                    modifier = Modifier.clickable { rate = (rate - 0.1f).coerceIn(0.5f, 2.0f); settings.ttsRate = rate; onPreview() })
                BasicText("+", style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 22.sp),
                    modifier = Modifier.clickable { rate = (rate + 0.1f).coerceIn(0.5f, 2.0f); settings.ttsRate = rate; onPreview() })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                BasicText("Hangmagasság: %.1f".format(pitch), style = label)
                BasicText("−", style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 22.sp),
                    modifier = Modifier.clickable { pitch = (pitch - 0.1f).coerceIn(0.5f, 2.0f); settings.ttsPitch = pitch; onPreview() })
                BasicText("+", style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 22.sp),
                    modifier = Modifier.clickable { pitch = (pitch + 0.1f).coerceIn(0.5f, 2.0f); settings.ttsPitch = pitch; onPreview() })
            }

            BasicText(
                "Az ingyenes szinten a Google a tartalmat felhasználhatja a termékei fejlesztésére. " +
                    "A kulcs csak ezen a telefonon tárolódik.",
                style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp),
            )
            BasicText(
                "Mentés",
                style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 18.sp),
                modifier = Modifier.clickable {
                    settings.apiKey = key
                    settings.model = model
                    settings.bigKey = bKey
                    settings.bigModel = bModel
                    settings.groqKey = gKey
                    settings.groqModel = gModel
                    onDone()
                }.padding(vertical = 8.dp),
            )
        }
    }
}

/* ===================== Activity ===================== */

class MainActivity : ComponentActivity() {
    private val vm: ConversationViewModel by viewModels()
    private var micGranted = false
    private val tracker by lazy { FaceTracker(this) }

    private fun startTracking() {
        if (settings.faceTrack && checkSelfPermission(Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) tracker.start()
    }

    private var lastShake = 0L
    private val shakeListener = object : android.hardware.SensorEventListener {
        override fun onSensorChanged(e: android.hardware.SensorEvent) {
            val g = Math.sqrt((e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]).toDouble())
            val now = System.currentTimeMillis()
            if (g > 24.0 && now - lastShake > 5000 && settings.alive) {
                lastShake = now
                when ((0..2).random()) {
                    0 -> vm.react("Hé, ne rázz!", Mood.ANGRY)
                    1 -> vm.react("Hoppá!", Mood.SURPRISED)
                    else -> vm.react("Szédülök!", Mood.SURPRISED)
                }
            }
        }
        override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) {}
    }

    override fun onResume() {
        super.onResume()
        startTracking()
        vm.applyWake(micGranted)
        val sm = getSystemService(android.hardware.SensorManager::class.java)
        sm.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)?.let {
            sm.registerListener(shakeListener, it, android.hardware.SensorManager.SENSOR_DELAY_UI)
        }
    }

    override fun onPause() {
        tracker.stop()
        vm.onBackground()
        getSystemService(android.hardware.SensorManager::class.java).unregisterListener(shakeListener)
        super.onPause()
    }
    private val settings by lazy { Settings(this) }

    private val permissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        micGranted = it[Manifest.permission.RECORD_AUDIO] ?: micGranted
        startTracking()
        vm.applyWake(micGranted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        micGranted = checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val wanted = listOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CALENDAR, Manifest.permission.READ_CONTACTS, Manifest.permission.CAMERA)
            .filter { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (wanted.isNotEmpty()) permissions.launch(wanted.toTypedArray())

        setContent {
            val ui by vm.state.collectAsState()
            val reason by vm.reason.collectAsState()
            val timing by vm.timing.collectAsState()
            val voiceNote by vm.voiceNote.collectAsState()
            val gaze by tracker.gaze.collectAsState()
            val smiling by tracker.smiling.collectAsState()
            var sleepy by remember { mutableStateOf(false) }
            LaunchedEffect(ui.mood, gaze != null) {
                sleepy = false
                if (ui.mood == Mood.NEUTRAL && gaze == null) {
                    delay(90_000)
                    sleepy = true
                }
            }
            val alive = settings.alive
            var idleGaze by remember { mutableStateOf<Offset?>(null) }
            var flash by remember { mutableStateOf<Mood?>(null) }
            LaunchedEffect(ui.mood, gaze != null, sleepy, alive) {
                idleGaze = null
                flash = null
                if (!alive || ui.mood != Mood.NEUTRAL || gaze != null || sleepy) return@LaunchedEffect
                while (true) {
                    delay(Random.nextLong(2500, 6500))
                    idleGaze = Offset(Random.nextFloat() * 2f - 1f, Random.nextFloat() - 0.5f)
                    if (Random.nextInt(4) == 0) {
                        flash = listOf(Mood.SURPRISED, Mood.WINK, Mood.HAPPY, Mood.THINKING).random()
                        delay(1600)
                        flash = null
                    }
                    delay(Random.nextLong(1200, 2500))
                    idleGaze = null
                }
            }
            var lastFace by remember { mutableStateOf(0L) }
            LaunchedEffect(gaze != null) {
                val now = System.currentTimeMillis()
                if (gaze != null) {
                    if (alive && (lastFace == 0L || now - lastFace > 30 * 60_000L)) vm.greet()
                    lastFace = now
                } else if (lastFace != 0L) {
                    lastFace = now
                }
            }
            val effMood = when {
                ui.mood != Mood.NEUTRAL -> ui.mood
                smiling -> Mood.HAPPY
                flash != null -> flash!!
                sleepy -> Mood.SLEEPY
                else -> Mood.NEUTRAL
            }
            var showSettings by remember { mutableStateOf(settings.apiKey.isBlank()) }
            if (showSettings) {
                SettingsScreen(settings, Memory(this@MainActivity), vm.voiceList(), voiceNote, { vm.previewVoice() }) {
                    showSettings = false
                    vm.applyWake(micGranted)
                }
            } else {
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
                    if (settings.face == 1) BearCanvas(effMood, gaze = gaze ?: idleGaze, emotion = ui.emotion) else EyesCanvas(effMood, gaze = gaze ?: idleGaze, emotion = ui.emotion)
                    BasicText(
                        text = "beállítások",
                        style = TextStyle(color = Color.White.copy(alpha = 0.35f), fontSize = 14.sp),
                        modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(20.dp)
                            .clickable { showSettings = true },
                    )
                    if (settings.showText) BasicText(
                        text = (if (ui.online) "online" else "offline") +
                            (if (reason.isNotBlank()) " (" + reason + ")" else "") +
                            (if (ui.continuous) " · folyamatos" else "") +
                            (if (timing.isNotBlank()) "\n" + timing else "") +
                            (if (voiceNote.isNotBlank()) "\n" + voiceNote else "") +
                            (if (ui.subtitle.isNotBlank()) "\n" + ui.subtitle else ""),
                        style = TextStyle(color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp),
                        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp),
                    )
                }
            }
        }
    }
}
