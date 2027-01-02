package hu.szemes.tars

import org.json.JSONArray
import org.json.JSONObject

/**
 * A Gemini Live (BidiGenerateContent) üzeneteinek JSON-formája (tiszta,
 * hálózat nélkül, JVM-teszttel ellenőrizhető). A setup alakja a 2026-12-30-i
 * telefonos próbalap (live-proba.html) bizonyított formája: csak AUDIO
 * kimenet, mindkét irányú átirat bekapcsolva, csúszóablakos tömörítés,
 * eszközök (tools) nélkül — az első változat csak beszélget. Az API-kulcs
 * sosem kerül üzenetbe: az a WebSocket fejlécében utazik.
 */
object LiveProtocol {

    /** Bemeneti hang formátuma: 16 bites PCM mono, 16 kHz (a Live API előírása). */
    const val INPUT_MIME = "audio/pcm;rate=16000"

    /**
     * A beszéd nyelvkódja (speechConfig.languageCode). Enélkül a
     * szerver amerikai angol alapra állíthatja a hangot, és
     * folytatáskor (PR C) a hang meg is változott vele: a
     * 2027-01-02-i telefonos mérésben Kore hanggal nyelvkód nélkül
     * a váltásnál más hang szólalt meg, a „hu” kóddal viszont a
     * hang mindkét váltásnál ugyanaz maradt, és a magyar kiejtés
     * is jó volt (Zsolt ítélete).
     */
    const val LANGUAGE_CODE = "hu"

    /**
     * A kapcsolódás setup üzenete. Ha a seedHistory igaz, a setup jelzi,
     * hogy az előzményt a kliens adja a clientContent üzenetben (ezt csak
     * a gemini-4-live tudja); a history() üzenetet a hívó küldi utána.
     */
    fun setup(model: String, voice: String, system: String, seedHistory: Boolean, resumeHandle: String? = null): String {
        val setup = JSONObject()
        setup.put("model", if (model.startsWith("models/")) model else "models/$model")
        val voiceConfig = JSONObject()
            .put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice))
        val generationConfig = JSONObject()
            .put("responseModalities", JSONArray().put("AUDIO"))
            .put(
                "speechConfig", JSONObject()
                    .put("voiceConfig", voiceConfig)
                    .put("languageCode", LANGUAGE_CODE),
            )
        setup.put("generationConfig", generationConfig)
        setup.put(
            "systemInstruction",
            JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))),
        )
        setup.put("inputAudioTranscription", JSONObject())
        setup.put("outputAudioTranscription", JSONObject())
        // Korlátozott előzménytömörítés (PR B feltétel): a csúszóablak
        // konkrét kiváltó- és célértéket kap, hogy egy kör bemenete
        // tartósan a percenkénti keret alatt maradjon (LiveCompression).
        // A targetTokens a slidingWindow objektumon belül van (PR #64
        // javítókör, Claude 2. pontja: felül a szerver elutasítaná a
        // setupot, és a CONFIG-ág újraindításig zárolná a Live-ot).
        setup.put(
            "contextWindowCompression",
            JSONObject()
                .put("triggerTokens", LiveCompression.TRIGGER_TOKENS)
                .put(
                    "slidingWindow",
                    JSONObject().put("targetTokens", LiveCompression.TARGET_TOKENS),
                ),
        )
        // Folytatás (PR C): a sessionResumption minden setupban ott
        // van, azonosító nélkül üres objektumként, különben a szerver
        // nem ad azonosítót. Folytatáskor a historyConfig akkor is
        // kimarad, ha a seedHistory igaz: a folytatott munkamenet
        // előzményét a szerver őrzi, kétszer nem mehet be.
        if (resumeHandle == null) {
            setup.put("sessionResumption", JSONObject())
            if (seedHistory) {
                setup.put(
                    "historyConfig",
                    JSONObject().put("initialHistoryInClientContent", true),
                )
            }
        } else {
            setup.put("sessionResumption", JSONObject().put("handle", resumeHandle))
        }
        return JSONObject().put("setup", setup).toString()
    }

    /** Az előzmény átadása induláskor, lezárt körlistaként. */
    fun history(turns: List<Message>): String {
        val arr = JSONArray()
        for (turn in turns) {
            arr.put(
                JSONObject()
                    .put("role", if (turn.fromUser) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", turn.text))),
            )
        }
        val clientContent = JSONObject()
            .put("turns", arr)
            .put("turnComplete", true)
        return JSONObject().put("clientContent", clientContent).toString()
    }

    /** Egy mikrofon-darab elküldése (base64 kódolt PCM). */
    fun audio(base64Pcm: String): String {
        val audio = JSONObject()
            .put("data", base64Pcm)
            .put("mimeType", INPUT_MIME)
        return JSONObject().put("realtimeInput", JSONObject().put("audio", audio)).toString()
    }

    /**
     * Egy szerverüzenet eseményekre bontása. Egy üzenetben több esemény is
     * lehet (átirat, hang és körvég együtt); az ismeretlen mezőket
     * átugorjuk, a hibás JSON üres listát ad — a kapcsolat emiatt nem
     * omolhat össze.
     */
    fun parse(raw: String): List<LiveEvent> {
        val root = try {
            JSONObject(raw)
        } catch (e: Exception) {
            return emptyList()
        }
        val events = mutableListOf<LiveEvent>()
        if (root.has("setupComplete")) events += LiveEvent.SetupComplete
        if (root.has("goAway")) events += LiveEvent.GoAway
        // A folytatási állapot a serverContent korai visszatérése elé
        // kerül (PR C): a sessionResumptionUpdate önálló mező, a
        // serverContent nélküli üzenetben sem veszhet el.
        root.optJSONObject("sessionResumptionUpdate")?.let { update ->
            events += LiveEvent.ResumptionUpdate(
                newHandle = update.optString("newHandle").takeIf { it.isNotEmpty() },
                resumable = update.optBoolean("resumable"),
            )
        }
        root.optJSONObject("usageMetadata")?.let { usage ->
            events += LiveEvent.Usage(
                promptTokens = usage.optInt("promptTokenCount"),
                responseTokens = usage.optInt("responseTokenCount"),
                totalTokens = usage.optInt("totalTokenCount"),
            )
        }
        val content = root.optJSONObject("serverContent") ?: return events
        content.optJSONObject("inputTranscription")?.optString("text")
            ?.takeIf { it.isNotEmpty() }
            ?.let { events += LiveEvent.UserText(it) }
        content.optJSONObject("outputTranscription")?.optString("text")
            ?.takeIf { it.isNotEmpty() }
            ?.let { events += LiveEvent.ModelText(it) }
        val parts = content.optJSONObject("modelTurn")?.optJSONArray("parts")
        if (parts != null) {
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                // A thought jelölésű rész a modell gondolatmenete, nem a
                // kimondott válasz: az átiratba nem kerülhet bele.
                if (part.optBoolean("thought")) continue
                part.optString("text").takeIf { it.isNotEmpty() }
                    ?.let { events += LiveEvent.ModelText(it) }
                part.optJSONObject("inlineData")?.optString("data")
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { events += LiveEvent.ModelAudio(it) }
            }
        }
        if (content.optBoolean("interrupted")) events += LiveEvent.Interrupted
        // A generationComplete a turnComplete előtt érkezik: a modell a
        // kör tartalmát már legenerálta, több hangdarab nem jön — a
        // lejátszási mérés és a tartalék-kapu ezt használja, mert a
        // turnComplete a lejátszás végéig késhet (Claude pontja a
        // PR #66 javítókörében).
        if (content.optBoolean("generationComplete")) events += LiveEvent.GenerationComplete
        if (content.optBoolean("turnComplete")) {
            // A gemini-4-live-nál a turnComplete önmagában nem elég: ha az
            // interactionStatus szerepel, csak IDLE állapotban kész a kör.
            val status = content.optString("interactionStatus")
            events += LiveEvent.TurnComplete(finished = status.isEmpty() || status == "IDLE")
        }
        return events
    }
}

/** A Live szerverüzenetek eseményei, a LiveProtocol.parse kimenete. */
sealed class LiveEvent {
    /** A setup kész, a beszélgetés indulhat. */
    object SetupComplete : LiveEvent()

    /** A szerver bontást jelez előre (tömörítéssel kb. az 57. percben); a kör végén kezelendő. */
    object GoAway : LiveEvent()

    /**
     * Folytatási állapot a szervertől (PR C): jött-e új azonosító, és a
     * munkamenet most folytatható-e. Sima osztály, nem data class: a
     * toString nem írhatja ki az azonosítót. Az üres newHandle null.
     */
    class ResumptionUpdate(val newHandle: String?, val resumable: Boolean) : LiveEvent() {
        override fun toString(): String =
            "ResumptionUpdate(resumable=$resumable, azonosító=${if (newHandle != null) "van" else "nincs"})"
    }

    /** Tokenhasználat a naplóhoz (szöveg sosem). */
    data class Usage(val promptTokens: Int, val responseTokens: Int, val totalTokens: Int) : LiveEvent()

    /** A felhasználó mondatának átirata (darabokban érkezhet). */
    data class UserText(val text: String) : LiveEvent()

    /** A társ válaszának átirata (darabokban érkezhet). */
    data class ModelText(val text: String) : LiveEvent()

    /** A társ hangja: egy base64 kódolt PCM-darab (24 kHz). */
    data class ModelAudio(val base64Pcm: String) : LiveEvent()

    /** A felhasználó a társ szavába vágott: a lejátszás azonnal áll. */
    object Interrupted : LiveEvent()

    /** A modell a kör tartalmát legenerálta: ehhez a körhöz több hangdarab nem érkezik. */
    object GenerationComplete : LiveEvent()

    /**
     * Kör vége. A finished csak akkor igaz, ha a kör valóban lezárult
     * (interactionStatus hiányában vagy IDLE értékkel).
     */
    data class TurnComplete(val finished: Boolean) : LiveEvent()
}
