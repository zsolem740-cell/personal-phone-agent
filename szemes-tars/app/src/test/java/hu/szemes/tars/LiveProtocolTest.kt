package hu.szemes.tars

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A Live üzenetformátum (LiveProtocol): a setup a próbalapon bizonyított
 * alakú, eszközök és kulcs nélkül; a szerverüzenetek bontása az ismeretlen
 * mezőket átugorja, a hibás JSON üres listát ad.
 */
class LiveProtocolTest {

    @Test
    fun setupErvenyesJsonCsakAudioKimenettel() {
        val raw = LiveProtocol.setup("gemini-4-live", "Kore", "RENDSZER", seedHistory = false)
        val setup = JSONObject(raw).getJSONObject("setup")
        assertEquals("models/gemini-4-live", setup.getString("model"))
        val modalities = setup.getJSONObject("generationConfig").getJSONArray("responseModalities")
        assertEquals(1, modalities.length())
        assertEquals("AUDIO", modalities.getString(0))
        val voice = setup.getJSONObject("generationConfig")
            .getJSONObject("speechConfig").getJSONObject("voiceConfig")
            .getJSONObject("prebuiltVoiceConfig").getString("voiceName")
        assertEquals("Kore", voice)
        val system = setup.getJSONObject("systemInstruction")
            .getJSONArray("parts").getJSONObject(0).getString("text")
        assertEquals("RENDSZER", system)
        assertTrue(setup.has("inputAudioTranscription"))
        assertTrue(setup.has("outputAudioTranscription"))
        assertTrue(setup.getJSONObject("contextWindowCompression").has("slidingWindow"))
    }

    @Test
    fun setupbanNincsToolsEsNincsKulcs() {
        val raw = LiveProtocol.setup("gemini-4-live", "Kore", "RENDSZER", seedHistory = false)
        assertFalse(JSONObject(raw).getJSONObject("setup").has("tools"))
        assertFalse(raw.contains("apiKey"))
        assertFalse(raw.contains("x-goog-api-key"))
    }

    @Test
    fun setupMagyarNyelvkodotKuld() {
        val setup = JSONObject(LiveProtocol.setup("gemini-4-live", "Kore", "R", seedHistory = false))
            .getJSONObject("setup")
        val speech = setup.getJSONObject("generationConfig").getJSONObject("speechConfig")
        assertEquals("hu", speech.getString("languageCode"))
    }

    @Test
    fun folytatoSetupIsMagyarNyelvkodotKuld() {
        val setup = JSONObject(
            LiveProtocol.setup("gemini-4-live", "Kore", "R", seedHistory = false, resumeHandle = "azonosito"),
        ).getJSONObject("setup")
        val speech = setup.getJSONObject("generationConfig").getJSONObject("speechConfig")
        assertEquals("hu", speech.getString("languageCode"))
    }

    @Test
    fun setupHistoryCsakKeresre() {
        val withSeed = JSONObject(LiveProtocol.setup("gemini-4-live", "Kore", "R", seedHistory = true))
            .getJSONObject("setup")
        assertTrue(withSeed.getJSONObject("historyConfig").getBoolean("initialHistoryInClientContent"))
        val without = JSONObject(LiveProtocol.setup("gemini-4-live", "Kore", "R", seedHistory = false))
            .getJSONObject("setup")
        assertFalse(without.has("historyConfig"))
    }

    @Test
    fun setupModellPrefixNemDuplazodik() {
        val setup = JSONObject(LiveProtocol.setup("models/gemini-4-live", "Kore", "R", seedHistory = false))
            .getJSONObject("setup")
        assertEquals("models/gemini-4-live", setup.getString("model"))
    }

    @Test
    fun historySzerepekEsLezaras() {
        val raw = LiveProtocol.history(listOf(Message(true, "Szia!"), Message(false, "Szia, hogy vagy?")))
        val cc = JSONObject(raw).getJSONObject("clientContent")
        assertTrue(cc.getBoolean("turnComplete"))
        val turns = cc.getJSONArray("turns")
        assertEquals(2, turns.length())
        assertEquals("user", turns.getJSONObject(0).getString("role"))
        assertEquals("Szia!", turns.getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text"))
        assertEquals("model", turns.getJSONObject(1).getString("role"))
    }

    @Test
    fun audioUzenetFormatuma() {
        val raw = LiveProtocol.audio("QUJD")
        val audio = JSONObject(raw).getJSONObject("realtimeInput").getJSONObject("audio")
        assertEquals("QUJD", audio.getString("data"))
        assertEquals("audio/pcm;rate=16000", audio.getString("mimeType"))
    }

    @Test
    fun parseSetupComplete() {
        val events = LiveProtocol.parse("""{"setupComplete":{}}""")
        assertEquals(listOf(LiveEvent.SetupComplete), events)
    }

    @Test
    fun parseEgyUzenetbenHangEsSzoveg() {
        val raw = """{"serverContent":{"inputTranscription":{"text":"Szia!"},
            "outputTranscription":{"text":"Szia!"},
            "modelTurn":{"parts":[{"inlineData":{"mimeType":"audio/pcm;rate=24000","data":"QUJD"}}]},
            "turnComplete":true}}"""
        val events = LiveProtocol.parse(raw)
        assertEquals(
            listOf(
                LiveEvent.UserText("Szia!"),
                LiveEvent.ModelText("Szia!"),
                LiveEvent.ModelAudio("QUJD"),
                LiveEvent.TurnComplete(true),
            ),
            events,
        )
    }

    @Test
    fun parseFelbeszakitasEsGoAway() {
        assertEquals(
            listOf(LiveEvent.Interrupted),
            LiveProtocol.parse("""{"serverContent":{"interrupted":true}}"""),
        )
        assertEquals(
            listOf(LiveEvent.GoAway),
            LiveProtocol.parse("""{"goAway":{"timeLeft":"30s"}}"""),
        )
    }

    @Test
    fun parseUsage() {
        val events = LiveProtocol.parse(
            """{"usageMetadata":{"promptTokenCount":100,"responseTokenCount":20,"totalTokenCount":120}}""",
        )
        assertEquals(listOf(LiveEvent.Usage(100, 20, 120)), events)
    }

    @Test
    fun parseGenerationComplete() {
        assertEquals(
            listOf(LiveEvent.GenerationComplete),
            LiveProtocol.parse("""{"serverContent":{"generationComplete":true}}"""),
        )
        // A generationComplete a turnComplete előtt áll a sorban.
        assertEquals(
            listOf(LiveEvent.GenerationComplete, LiveEvent.TurnComplete(true)),
            LiveProtocol.parse("""{"serverContent":{"generationComplete":true,"turnComplete":true}}"""),
        )
    }

    @Test
    fun parseTurnCompleteInteractionStatus() {
        // interactionStatus nélkül a kör kész; IDLE-lel is; mással még nem.
        assertEquals(
            listOf(LiveEvent.TurnComplete(true)),
            LiveProtocol.parse("""{"serverContent":{"turnComplete":true}}"""),
        )
        assertEquals(
            listOf(LiveEvent.TurnComplete(true)),
            LiveProtocol.parse("""{"serverContent":{"turnComplete":true,"interactionStatus":"IDLE"}}"""),
        )
        assertEquals(
            listOf(LiveEvent.TurnComplete(false)),
            LiveProtocol.parse("""{"serverContent":{"turnComplete":true,"interactionStatus":"GENERATING"}}"""),
        )
    }

    @Test
    fun parseThoughtReszNemKerulAzAtiratba() {
        // A thought jelölésű rész a modell gondolatmenete: sem szövegként,
        // sem más eseményként nem kerülhet az átiratba.
        val raw = """{"serverContent":{"modelTurn":{"parts":[
            {"text":"Ezen még gondolkodom...","thought":true},
            {"text":"A válasz szövege."},
            {"inlineData":{"mimeType":"audio/pcm;rate=24000","data":"QUJD"}}]},
            "turnComplete":true}}"""
        assertEquals(
            listOf(
                LiveEvent.ModelText("A válasz szövege."),
                LiveEvent.ModelAudio("QUJD"),
                LiveEvent.TurnComplete(true),
            ),
            LiveProtocol.parse(raw),
        )
        val csakThought = """{"serverContent":{"modelTurn":{"parts":[{"text":"rejtett","thought":true}]}}}"""
        assertTrue(LiveProtocol.parse(csakThought).isEmpty())
    }

    @Test
    fun parseIsmeretlenMezoNemDobHibat() {
        val events = LiveProtocol.parse("""{"serverContent":{"valamiUj":{"x":1},"turnComplete":true},"masikUj":42}""")
        assertEquals(listOf(LiveEvent.TurnComplete(true)), events)
    }

    @Test
    fun parseHibasJsonUresListatAd() {
        assertTrue(LiveProtocol.parse("ez nem json").isEmpty())
        assertTrue(LiveProtocol.parse("").isEmpty())
        assertTrue(LiveProtocol.parse("{}").isEmpty())
    }
}
