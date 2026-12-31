package hu.szemes.tars

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A setup üzenet tömörítési beállítása (PR B feltétel): a csúszóablak
 * konkrét triggerTokens és targetTokens értéket kap a LiveCompression
 * konstansaiból — üresen hagyva a kör bemenete a percenkénti keret fölé
 * nőhetne hosszú beszélgetésben.
 */
class LiveProtocolCompressionTest {

    @Test
    fun `a setup tartalmazza a tomoritesi ertekeket`() {
        val setup = JSONObject(LiveProtocol.setup("gemini-4-live", "Kore", "prompt", seedHistory = false))
            .getJSONObject("setup")
        val compression = setup.getJSONObject("contextWindowCompression")
        assertEquals(LiveCompression.TRIGGER_TOKENS, compression.getInt("triggerTokens"))
        assertEquals(LiveCompression.TARGET_TOKENS, compression.getInt("targetTokens"))
        assertTrue(compression.has("slidingWindow"))
    }
}
