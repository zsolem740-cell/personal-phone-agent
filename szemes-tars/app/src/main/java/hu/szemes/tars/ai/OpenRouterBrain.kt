package hu.szemes.tars

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.coroutines.coroutineContext

/**
 * Második tartalék felhős agy: OpenRouter (OpenAI-kompatibilis, ingyenes modellek).
 * Egyszerű beszélgetés eszközök nélkül; ugyanazt a személyiséget (rendszerüzenet) és memóriát kapja.
 */
class OpenRouterBrain(private val settings: Settings, private val tools: Tools) : Brain {

    override suspend fun reply(history: List<Message>, userText: String): String =
        withContext(Dispatchers.IO) {
            val key = settings.bigKey
            require(key.isNotBlank()) { "Nincs OpenRouter kulcs" }
            val model = settings.bigModel
            val sys = SYSTEM_PROMPT.replace("a web_search eszközt", "a tudásodat") +
                " Most nem érhetők el eszközök (időzítő, naptár, keresés), csak beszélgess, és ha eszköz kellene, mondd el röviden, hogy most nem tudod." +
                " A mostani helyi idő: " + java.text.SimpleDateFormat("yyyy. MM. dd., EEEE, HH:mm", Locale.forLanguageTag("hu-HU")).format(java.util.Date()) + "." +
                tools.memoryText()
            val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", sys))
            (history.takeLast(20) + Message(true, userText)).forEach {
                msgs.put(JSONObject().put("role", if (it.fromUser) "user" else "assistant").put("content", it.text))
            }
            val body = JSONObject().put("model", model).put("messages", msgs).put("temperature", 0.6)
            val t0 = System.currentTimeMillis()
            val conn = (URL("https://openrouter.ai/api/v1/chat/completions").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6000
                readTimeout = 20000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $key")
                setRequestProperty("X-Title", "Szemes tars")
            }
            val handle = coroutineContext.job.invokeOnCompletion { if (it != null) conn.disconnect() }
            try {
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                val code = conn.responseCode
                if (code !in 200..299) {
                    val err = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                    val msg = try { JSONObject(err).getJSONObject("error").optString("message").ifBlank { err } } catch (_: Exception) { err }
                    error("OpenRouter HTTP $code " + msg.replace('\n', ' ').take(140))
                }
                val text = JSONObject(conn.inputStream.bufferedReader().readText())
                    .getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content")
                    .replace(Regex("(?s)<think>.*?</think>"), "").trim()
                if (text.none { it.isLetter() }) error("üres válasz")
                CloudBrain.lastTrace = "második tartalék agy (OpenRouter) · %.1f s [%s]".format((System.currentTimeMillis() - t0) / 1000.0, model)
                text
            } finally {
                handle.dispose()
                conn.disconnect()
            }
        }
}
