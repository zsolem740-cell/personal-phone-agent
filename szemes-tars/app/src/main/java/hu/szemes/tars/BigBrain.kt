package hu.szemes.tars

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Nagy agy: egy nagyobb modell (OpenRouter, OpenAI-kompatibilis) a nehéz kérdésekhez. Blokkoló hívás. */
class BigBrain(private val settings: Settings) {

    fun ask(question: String): String {
        val key = settings.bigKey
        require(key.isNotBlank()) { "Nincs nagy agy kulcs" }
        val body = JSONObject()
            .put("model", settings.bigModel)
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", "Pontosan és tömören válaszolj magyarul, legfeljebb 5 mondatban, felsorolás és formázás nélkül."))
                    .put(JSONObject().put("role", "user").put("content", question))
            )
        val conn = (URL("https://openrouter.ai/api/v1/chat/completions").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 6000
            readTimeout = 18000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $key")
            setRequestProperty("X-Title", "Szemes tars")
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                val msg = try { JSONObject(err).getJSONObject("error").optString("message").ifBlank { err } } catch (_: Exception) { err }
                error("Nagy agy HTTP $code " + msg.replace('\n', ' ').take(140))
            }
            val text = JSONObject(conn.inputStream.bufferedReader().readText())
                .getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content")
            return text.replace(Regex("(?s)<think>.*?</think>"), "").trim().ifBlank { error("üres válasz") }
        } finally {
            conn.disconnect()
        }
    }
}
