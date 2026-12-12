package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Személyiség-parse és prompt (Personality). A legfontosabb teszt a módnevek
 * tilalma: a promptban nem szerepelhetnek a hangnemek nevei, mert a modell
 * kimondta őket a válasz elején (2026-12-11-i módnév-kiszivárgás).
 */
class PersonalityTest {

    private fun assetText(name: String): String {
        val candidates = listOf(
            "src/main/assets/$name",
            "app/src/main/assets/$name",
            "../app/src/main/assets/$name"
        )
        val file = candidates.map { File(it) }.firstOrNull { it.exists() }
        if (file == null) fail("Nem található az assets fájl: $name (munkakönyvtár: ${File(".").absolutePath})")
        return file!!.readText()
    }

    @Test
    fun valodiPersonalityJsonParseOlhato() {
        val persona = Personality.parse(assetText("personality.json"))
        assertEquals("2.5", persona.version)
        assertEquals("Szem Társ", persona.identity)
        assertEquals(3, persona.maxSentences)
    }

    @Test
    fun promptbanNincsenekModnevek() {
        val persona = Personality.parse(assetText("personality.json"))
        val prompt = Personality.promptFor(persona).lowercase()
        assertTrue(!prompt.contains("játékos-kíváncsi"))
        assertTrue(!prompt.contains("bölcs-nyugodt"))
        assertTrue(!prompt.contains("vagány-humoros"))
    }

    @Test
    fun promptTartalma() {
        val persona = Personality.parse(assetText("personality.json"))
        val prompt = Personality.promptFor(persona)
        assertTrue(prompt.contains("Szem Társ"))
        assertTrue(prompt.contains("Magyarul"))
        assertTrue(prompt.contains("1-3 mondat"))
    }

    @Test
    fun szellemIdentitasVaz() {
        val persona = Personality.parse(assetText("personality.json"))
        assertTrue(persona.origin.contains("szellem"))
        assertTrue(persona.origin.contains("vízözön"))
        assertTrue(persona.origin.contains("magiszterek"))
        assertTrue(persona.origin.contains("nem, AI társ vagy"))
        val prompt = Personality.promptFor(persona)
        assertTrue(prompt.contains(persona.origin))
    }

    @Test
    fun visszakerdezesEsEllenpont() {
        val persona = Personality.parse(assetText("personality.json"))
        val prompt = Personality.promptFor(persona)
        assertTrue(prompt.contains("kérdezz vissza"))
        assertTrue(prompt.contains("saját véleményed és ellenpontod"))
        assertTrue(prompt.contains("ne csak bólogass és visszhangozz"))
        assertTrue(prompt.contains("tárgyilagos kérdésre tárgyilagosan"))
        assertTrue(prompt.contains("könnyed helyzetben lehetsz vicces"))
    }

    @Test
    fun hianyzoMezokAlapertekek() {
        val persona = Personality.parse("{}")
        assertEquals("Szem Társ", persona.identity)
        assertEquals("2.0", persona.version)
        assertEquals(3, persona.maxSentences)
        assertTrue(persona.modok.isEmpty())
        assertTrue(persona.traits.isNotEmpty())
        assertTrue(persona.origin.isEmpty())
    }

    @Test
    fun maxSentencesKorlat() {
        val nagy = Personality.parse("""{"style":{"max_sentences":99}}""")
        assertEquals(8, nagy.maxSentences)
        val kicsi = Personality.parse("""{"style":{"max_sentences":0}}""")
        assertEquals(1, kicsi.maxSentences)
    }

    @Test
    fun regiFormatumModokNelkul() {
        val persona = Personality.parse("""{"identity":"Szem Társ","personality_version":"2.1"}""")
        assertTrue(persona.modok.isEmpty())
        val prompt = Personality.promptFor(persona)
        assertTrue(!prompt.contains("Hangnemeid"))
        assertTrue(prompt.contains("Szem Társ"))
    }
}
