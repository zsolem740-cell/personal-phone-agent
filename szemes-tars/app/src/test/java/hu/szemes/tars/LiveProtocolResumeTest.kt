package hu.szemes.tars

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A LiveProtocol folytatási (sessionResumption) része (PR C
 * specifikáció, 6.3): a setup minden esetben kér folytatást, az
 * azonosító sosem kerül naplóba vagy toString-be, és a
 * sessionResumptionUpdate a serverContent nélküli üzenetben sem
 * veszhet el.
 */
class LiveProtocolResumeTest {

    private fun setupJson(raw: String): JSONObject = JSONObject(raw).getJSONObject("setup")

    @Test
    fun `1 - azonosito nelkul a sessionResumption letezik es ures`() {
        val setup = setupJson(LiveProtocol.setup("gemini-4-live", "Kore", "RENDSZER", seedHistory = false))
        assertTrue(setup.has("sessionResumption"))
        assertEquals(0, setup.getJSONObject("sessionResumption").length())
    }

    @Test
    fun `2 - azonositoval a handle pontosan az atadott ertek`() {
        val setup = setupJson(
            LiveProtocol.setup("gemini-4-live", "Kore", "RENDSZER", seedHistory = false, resumeHandle = "HANDLE-1"),
        )
        assertEquals("HANDLE-1", setup.getJSONObject("sessionResumption").getString("handle"))
    }

    @Test
    fun `3 - azonosito es seedHistory eseten sincs historyConfig`() {
        val setup = setupJson(
            LiveProtocol.setup("gemini-4-live", "Kore", "RENDSZER", seedHistory = true, resumeHandle = "HANDLE-1"),
        )
        assertFalse(setup.has("historyConfig"))
    }

    @Test
    fun `4 - a ket setup a sessionResumption mezon kivul azonos`() {
        val a = setupJson(LiveProtocol.setup("gemini-4-live", "Kore", "RENDSZER", seedHistory = false))
        val b = setupJson(
            LiveProtocol.setup("gemini-4-live", "Kore", "RENDSZER", seedHistory = false, resumeHandle = "HANDLE-1"),
        )
        assertEquals(a.getString("model"), b.getString("model"))
        val ga = a.getJSONObject("generationConfig")
        val gb = b.getJSONObject("generationConfig")
        assertEquals(
            ga.getJSONObject("speechConfig").getJSONObject("voiceConfig")
                .getJSONObject("prebuiltVoiceConfig").getString("voiceName"),
            gb.getJSONObject("speechConfig").getJSONObject("voiceConfig")
                .getJSONObject("prebuiltVoiceConfig").getString("voiceName"),
        )
        assertEquals(
            ga.getJSONArray("responseModalities").getString(0),
            gb.getJSONArray("responseModalities").getString(0),
        )
        assertEquals(
            a.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text"),
            b.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text"),
        )
        val ca = a.getJSONObject("contextWindowCompression")
        val cb = b.getJSONObject("contextWindowCompression")
        assertEquals(ca.getInt("triggerTokens"), cb.getInt("triggerTokens"))
        assertEquals(
            ca.getJSONObject("slidingWindow").getInt("targetTokens"),
            cb.getJSONObject("slidingWindow").getInt("targetTokens"),
        )
    }

    @Test
    fun `5 - sessionResumptionUpdate esemeny ertekekkel`() {
        val events = LiveProtocol.parse("""{"sessionResumptionUpdate":{"newHandle":"A","resumable":true}}""")
        assertEquals(1, events.size)
        val e = events.single() as LiveEvent.ResumptionUpdate
        assertEquals("A", e.newHandle)
        assertTrue(e.resumable)
    }

    @Test
    fun `6 - hianyzo resumable hamis`() {
        val events = LiveProtocol.parse("""{"sessionResumptionUpdate":{"newHandle":"A"}}""")
        val e = events.single() as LiveEvent.ResumptionUpdate
        assertFalse(e.resumable)
    }

    @Test
    fun `7 - hianyzo es ures newHandle null`() {
        val missing = LiveProtocol.parse("""{"sessionResumptionUpdate":{"resumable":true}}""")
        assertEquals(null, (missing.single() as LiveEvent.ResumptionUpdate).newHandle)
        val empty = LiveProtocol.parse("""{"sessionResumptionUpdate":{"newHandle":"","resumable":true}}""")
        assertEquals(null, (empty.single() as LiveEvent.ResumptionUpdate).newHandle)
    }

    @Test
    fun `8 - usageMetadata es sessionResumptionUpdate egy uzenetben`() {
        val events = LiveProtocol.parse(
            """{"usageMetadata":{"promptTokenCount":10},"sessionResumptionUpdate":{"newHandle":"A","resumable":true}}""",
        )
        assertTrue(events.any { it is LiveEvent.Usage })
        assertTrue(events.any { it is LiveEvent.ResumptionUpdate })
    }

    @Test
    fun `9 - az esemeny toString-jeben nincs azonosito`() {
        val e = LiveEvent.ResumptionUpdate("TITKOS-AZONOSITO", true)
        assertFalse(e.toString().contains("TITKOS-AZONOSITO"))
        assertTrue(e.toString().contains("azonosító=van"))
    }
}
