package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Alapértelmezett modellnevek és a TOOL_RULES szöveges őrtesztjei.
 * A Settings konstansai const val-ok, így a teszt nem tölti be az Android-osztályt.
 */
class SettingsDefaultsTest {

    @Test
    fun alapertelmezettModellek() {
        // Nem a levezetett llama-modell (a Groq 2026-08-16-án kivezette).
        assertEquals("openai/gpt-oss-120b", Settings.DEFAULT_GROQ)
        assertEquals("openrouter/free", Settings.DEFAULT_BIG)
    }

    @Test
    fun szerepJegyzetAlapbolKi() {
        // A szerep-jegyzet a felhős agyakhoz is eljut, ezért alapból ki van kapcsolva.
        assertFalse(Settings.DEFAULT_ROLE_NOTES)
    }

    @Test
    fun toolRulesModnevTilalom() {
        assertTrue(TOOL_RULES.contains("hangnemed nevét soha ne mondd ki"))
    }

    @Test
    fun toolRulesEllentmondasSzabaly() {
        assertTrue(TOOL_RULES.contains("ELLENTMONDÁST"))
        assertTrue(TOOL_RULES.contains("resolve_fact"))
        assertTrue(TOOL_RULES.contains("check_facts"))
    }
}
