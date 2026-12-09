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

/** Tartalék felhős agy: OpenAI-kompatibilis API (Groq, ingyenes szint), ugyanazokkal az eszközökkel. */
class OpenAiBrain(private val settings: Settings, private val tools: Tools) : Brain {

    private fun lowerTypes(o: JSONObject): JSONObject {
        val r = JSONObject()
        for (k in o.keys()) {
            val v = o.get(k)
            r.put(
                k,
                when {
                    k == "type" && v is String -> v.lowercase(Locale.ROOT)
                    v is JSONObject -> lowerTypes(v)
                    else -> v
                }
            )
        }
        return r
    }

    private fun toolList(): JSONArray {
        val out = JSONArray()
        val d = tools.declarations
        for (i in 0 until d.length()) {
            val f = d.getJSONObject(i)
            if (f.getString("name") == "web_search") continue // a keresés a Gemini-hez kötött
            val params = f.optJSONObject("parameters")?.let { lowerTypes(it) }
                ?: JSONObject().put("type", "object").put("properties", JSONObject())
            out.put(
                JSONObject().put("type", "function").put(
                    "function",
                    JSONObject().put("name", f.getString("name")).put("description", f.optString("description")).put("parameters", params)
                )
            )
        }
        return out
    }

    override suspend fun reply(history: List<Message>, userText: String): String =
        withContext(Dispatchers.IO) {
            val key = settings.groqKey
            require(key.isNotBlank()) { "Nincs tartalék kulcs" }
            val model = settings.groqModel
            val sys = SYSTEM_PROMPT.replace("a web_search eszközt", "a tudásodat") +
                " A mostani helyi idő: " + java.text.SimpleDateFormat("yyyy. MM. dd., EEEE, HH:mm", Locale.forLanguageTag("hu-HU")).format(java.util.Date()) + "." +
                tools.memoryText()
            val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", sys))
            (history.takeLast(20) + Message(true, userText)).forEach {
                msgs.put(JSONObject().put("role", if (it.fromUser) "user" else "assistant").put("content", it.text))
            }
            val toolNotes = mutableListOf<String>()
            val t0 = System.currentTimeMillis()
            repeat(6) {
                val body = JSONObject().put("model", model).put("messages", msgs)
                    .put("tools", toolList()).put("temperature", 0.6)
                val msg = postOnce(key, body).getJSONArray("choices").getJSONObject(0).getJSONObject("message")
                val calls = msg.optJSONArray("tool_calls")
                if (calls == null || calls.length() == 0) {
                    val text = msg.optString("content").trim()
                    if (text.none { it.isLetter() }) error("üres válasz")
                    CloudBrain.lastTrace = "tartalék agy (Groq) · %.1f s".format((System.currentTimeMillis() - t0) / 1000.0) +
                        (if (toolNotes.isNotEmpty()) " · " + toolNotes.joinToString(" | ") else "") + " [$model]"
                    return@withContext text
                }
                msgs.put(msg)
                for (i in 0 until calls.length()) {
                    val c = calls.getJSONObject(i)
                    val fn = c.getJSONObject("function")
                    val name = fn.getString("name")
                    val args = try { JSONObject(fn.optString("arguments", "{}").ifBlank { "{}" }) } catch (_: Exception) { JSONObject() }
                    val out = tools.execute(name, args)
                    toolNotes += name + ": " + out.take(60).replace('\n', ' ')
                    msgs.put(JSONObject().put("role", "tool").put("tool_call_id", c.getString("id")).put("content", out))
                }
            }
            error("Túl sok egymás utáni eszközhívás")
        }

    private suspend fun postOnce(key: String, body: JSONObject): JSONObject {
        val conn = (URL("https://api.groq.com/openai/v1/chat/completions").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 6000
            readTimeout = 15000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $key")
        }
        val handle = coroutineContext.job.invokeOnCompletion { if (it != null) conn.disconnect() }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                val msg = try { JSONObject(err).getJSONObject("error").optString("message").ifBlank { err } } catch (_: Exception) { err }
                error("Groq HTTP $code " + msg.replace('\n', ' ').take(140))
            }
            return JSONObject(conn.inputStream.bufferedReader().readText())
        } finally {
            handle.dispose()
            conn.disconnect()
        }
    }
}
