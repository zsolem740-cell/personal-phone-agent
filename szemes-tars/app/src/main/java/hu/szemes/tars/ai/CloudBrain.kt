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
