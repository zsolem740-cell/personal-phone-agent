package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Beszélő szerinti jegyzetek (0.3 terv, 4. lépés): az „Anna mondta: …”
 * előtagos jegyzet nem írhatja felül a gazdáét, és fordított sorrendben
 * sem veszhet el a gazda mondata (az élő hiba javításának tesztjei).
 */
class SpeakerFactRulesTest {

    // ---------- előtag szétbontása ----------

    @Test
    fun elotagSzétbontas() {
        val (name, content) = FactRules.speakerSplit("Anna mondta: szeretem a halat")
        assertEquals("Anna", name)
        assertEquals("szeretem a halat", content)
    }

    @Test
    fun elotagNelkulAGazdae() {
        val (name, content) = FactRules.speakerSplit("Szeretem a kávét")
        assertNull(name)
        assertEquals("Szeretem a kávét", content)
    }

    @Test
    fun ketszavasNevElotagja() {
        val (name, content) = FactRules.speakerSplit("Kis Anna mondta: holnap jön")
        assertEquals("Kis Anna", name)
        assertEquals("holnap jön", content)
    }

    // ---------- előtag rátevése (factTextForSpeaker) ----------

    @Test
    fun gazdanalNincsElotag() {
        assertEquals("szeretem a halat", FactRules.factTextForSpeaker("szeretem a halat", "Péter", true))
    }

    @Test
    fun annanalElotagotKap() {
        assertEquals(
            "Anna mondta: szeretem a halat",
            FactRules.factTextForSpeaker("szeretem a halat", "Anna", false)
        )
    }

    @Test
    fun nevvelKezdodoNemKapElotagot() {
        assertEquals(
            "Anna szereti a halat",
            FactRules.factTextForSpeaker("Anna szereti a halat", "Anna", false)
        )
    }

    @Test
    fun marElotagosNemKapUjat() {
        assertEquals(
            "Anna mondta: szeretem a halat",
            FactRules.factTextForSpeaker("Anna mondta: szeretem a halat", "Anna", false)
        )
    }

    // ---------- dedup beszélők között ----------

    @Test
    fun dedupGazdaMajdAnnaUj() {
        assertEquals(
            FactRules.DedupDecision.NEW,
            FactRules.dedupDecision("Szeretem a kávét", "Anna mondta: szeretem a kávét")
        )
    }

    @Test
    fun dedupAnnaMajdGazdaUj() {
        assertEquals(
            FactRules.DedupDecision.NEW,
            FactRules.dedupDecision("Anna mondta: szeretem a kávét", "Szeretem a kávét")
        )
    }

    @Test
    fun dedupAnnaKetszerIsmert() {
        assertEquals(
            FactRules.DedupDecision.KNOWN,
            FactRules.dedupDecision("Anna mondta: szeretem a kávét", "Anna mondta: szeretem a kávét")
        )
    }

    @Test
    fun dedupAnnaPontositvaOsszevon() {
        assertEquals(
            FactRules.DedupDecision.MERGE,
            FactRules.dedupDecision("Anna mondta: szeretem a kávét", "Anna mondta: szeretem a kávét és a teát")
        )
    }

    @Test
    fun dedupGazdaKetszerIsmertMarad() {
        assertEquals(
            FactRules.DedupDecision.KNOWN,
            FactRules.dedupDecision("Szeretem a kávét", "Szeretem a kávét")
        )
    }

    // ---------- ellentmondás beszélők között ----------

    @Test
    fun ellentmondasBeszeloKozottNincs() {
        assertFalse(FactRules.conflictsWith("Nem szeretem a kávét", "Anna mondta: szeretem a kávét"))
        assertFalse(FactRules.conflictsWith("Anna mondta: szeretem a kávét", "Nem szeretem a kávét"))
    }

    @Test
    fun ellentmondasAnnanBelulVan() {
        assertTrue(FactRules.conflictsWith("Anna mondta: nem szeretem a kávét", "Anna mondta: szeretem a kávét"))
    }

    @Test
    fun ellentmondasGazdaMarad() {
        assertTrue(FactRules.conflictsWith("Szeretem a kávét", "Nem szeretem a kávét"))
    }
}
