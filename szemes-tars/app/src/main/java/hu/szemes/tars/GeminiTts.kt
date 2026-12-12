package hu.szemes.tars

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.job
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume

/** Gemini beszédszintézis (TTS): természetesebb hang, de a Gemini API-kvótát használja. */
class GeminiTts(private val settings: Settings) {

    class Audio(val pcm: ByteArray, val rate: Int)

    /**
     * Beszédszintézis. A kérésbe pontosan a felolvasandó szöveg kerül, semmi más:
     * a Gemini TTS-modell mindent kimond, amit a kérés szövegeként kap, ezért
     * stílusutasítást SOHA nem szabad a szöveg elé fűzni (a 2026-12-11-i hiba:
     * a "Beszélj ... hangon:" előtagot a modell felolvasta a történet előtt).
     * A módok közti különbséget a rendszerhang tempó/hangmagasság szorzói adják.
     */
    suspend fun synth(text: String): Audio = withContext(Dispatchers.IO) {
        val key = settings.apiKey
        require(key.isNotBlank()) { "Nincs API-kulcs" }
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text)))))
            .put(
                "generationConfig",
                JSONObject()
                    .put("responseModalities", JSONArray().put("AUDIO"))
                    .put(
                        "speechConfig",
                        JSONObject().put(
                            "voiceConfig",
                            JSONObject().put(
                                "prebuiltVoiceConfig",
                                JSONObject().put("voiceName", settings.geminiVoice)
                            )
                        )
                    )
            )
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/${settings.ttsModel}:generateContent")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 6000
            readTimeout = 15000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("x-goog-api-key", key)
        }
        val handle = coroutineContext.job.invokeOnCompletion { if (it != null) conn.disconnect() }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                val msg = try {
                    JSONObject(err).getJSONObject("error").optString("message").ifBlank { err }
                } catch (_: Exception) {
                    err
                }
                error("HTTP $code " + msg.replace('\n', ' ').take(140))
            }
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            val part = json.getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0)
            val inline = part.optJSONObject("inlineData") ?: part.getJSONObject("inline_data")
            var pcm = Base64.decode(inline.getString("data"), Base64.DEFAULT)
            val mime = inline.optString("mimeType", inline.optString("mime_type"))
            val rate = Regex("rate=(\\d+)").find(mime)?.groupValues?.get(1)?.toIntOrNull() ?: 24000
            // Ha WAV fejléccel jön, a 44 bájtos fejlécet levágjuk.
            if (pcm.size > 44 && pcm[0] == 'R'.code.toByte() && pcm[1] == 'I'.code.toByte()) {
                pcm = pcm.copyOfRange(44, pcm.size)
            }
            require(pcm.size > 1000) { "túl rövid hang" }
            Audio(pcm, rate)
        } finally {
            handle.dispose()
            conn.disconnect()
        }
    }

    /** Lejátssza a nyers 16 bites mono PCM hangot, és megvárja a végét. */
    suspend fun play(a: Audio, onAudioStart: () -> Unit = {}) {
        val frames = a.pcm.size / 2
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(a.rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(a.pcm.size)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        try {
            track.write(a.pcm, 0, a.pcm.size)
            val ms = frames * 1000L / a.rate
            withTimeoutOrNull(ms + 2000) {
                suspendCancellableCoroutine<Unit> { cont ->
                    track.setNotificationMarkerPosition((frames - 1).coerceAtLeast(1))
                    track.setPlaybackPositionUpdateListener(
                        object : AudioTrack.OnPlaybackPositionUpdateListener {
                            override fun onMarkerReached(t: AudioTrack?) {
                                if (cont.isActive) cont.resume(Unit)
                            }
                            override fun onPeriodicNotification(t: AudioTrack?) {}
                        },
                        Handler(Looper.getMainLooper())
                    )
                    // A száj csak a tényleges hangindulástól mozog.
                    onAudioStart()
                    track.play()
                    cont.invokeOnCancellation { runCatching { track.stop() } }
                }
            }
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }
}
