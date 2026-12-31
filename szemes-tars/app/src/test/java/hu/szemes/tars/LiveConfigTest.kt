package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A LiveConfig döntései: a nyolc hang listája és rendje, a hatályos hang
 * feloldása és az előzmény-magozás modellfeltétele.
 */
class LiveConfigTest {

    @Test
    fun `mind a nyolc hang valaszthato, a meglevo rendben`() {
        assertEquals(
            listOf("Kore", "Puck", "Zephyr", "Charon", "Leda", "Aoede", "Fenrir", "Orus"),
            LiveConfig.VOICES,
        )
    }

    @Test
    fun `a kulon elo hang el, ha be van allitva`() {
        assertEquals("Puck", LiveConfig.effectiveVoice("Puck", "Kore"))
    }

    @Test
    fun `ures elo hangnal a gemini hang az ervenyes`() {
        assertEquals("Zephyr", LiveConfig.effectiveVoice("", "Zephyr"))
        assertEquals("Zephyr", LiveConfig.effectiveVoice("   ", "Zephyr"))
    }

    @Test
    fun `elozmeny magozas csak a gemini-4-live modellnel van`() {
        assertTrue(LiveConfig.seedsHistory("gemini-4-live"))
        assertTrue(LiveConfig.seedsHistory("models/gemini-4-live"))
        assertTrue(LiveConfig.seedsHistory(" gemini-4-live "))
        assertFalse(LiveConfig.seedsHistory("gemini-live-1"))
        assertFalse(LiveConfig.seedsHistory(""))
    }
}
