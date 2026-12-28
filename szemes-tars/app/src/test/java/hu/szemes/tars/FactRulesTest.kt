package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ellentmondás-felismerés és dedup-döntés (FactRules).
 * A példamondatok kitaláltak; a „Péter rendőr / katona” pár a már ismert tesztpélda.
 */
class FactRulesTest {

    /** Kitalált ismert nevek, ahogy a privát beszélőlista adná őket. */
    private val knownNames = listOf("Péter", "János", "Buksi")

    private fun conflicts(a: String, b: String) = FactRules.conflictsWith(a, b, knownNames)

    // ---------- ellentmondás-felismerés ----------

    @Test
    fun antonimaRendOrKatona() {
        assertTrue(conflicts("Péter rendőr.", "Péter katona."))
    }

    @Test
    fun antonimaForditva() {
        assertTrue(conflicts("Péter katona.", "Péter rendőr."))
    }

    @Test
    fun eletkorKisebbEllentmondas() {
        assertTrue(conflicts("Péter 77 éves.", "Péter 76 éves."))
    }

    @Test
    fun eletkorNagyobbNemEllentmondas() {
        // Eltelt az idő: csendes frissítés, nem ellentmondás.
        assertFalse(conflicts("Péter 77 éves.", "Péter 78 éves."))
    }

    @Test
    fun eletkorAzonosNemEllentmondas() {
        assertFalse(conflicts("Péter 77 éves.", "Péter 77 éves."))
    }

    @Test
    fun szamEllentmondas() {
        assertTrue(conflicts("a gazdának 2 kutyája van.", "a gazdának 1 kutyája van."))
    }

    @Test
    fun tagadasEllentmondas() {
        assertTrue(conflicts("Péter szereti a dödölét.", "Péter nem szereti a dödölét."))
    }

    @Test
    fun allatfajtaEllentmondas() {
        assertTrue(conflicts("Buksi maltipoo.", "Buksi baltico."))
    }

    @Test
    fun szinonimaNemEllentmondas() {
        assertFalse(conflicts("Péter rendőrként dolgozik.", "Péter járőrként dolgozik."))
    }

    @Test
    fun bovitesNemEllentmondas() {
        assertFalse(
            conflicts(
                "Péter kedvenc étele a dödöle.",
                "Péter kedvenc étele a dödöle, főleg tejföllel."
            )
        )
    }

    @Test
    fun reszszovegNemEllentmondas() {
        assertFalse(
            conflicts(
                "Péter kedvenc étele a dödöle, főleg tejföllel.",
                "Péter kedvenc étele a dödöle."
            )
        )
    }

    @Test
    fun kulonbozoTargyNemEllentmondas() {
        assertFalse(conflicts("Péter rendőr.", "János katona."))
    }

    @Test
    fun fuggetlenTenylekUgyanArrolNemEllentmondas() {
        assertFalse(conflicts("Péter rendőr.", "Péter Xboxon játszik."))
    }

    @Test
    fun pontosEgyezesNemEllentmondas() {
        assertFalse(conflicts("Péter rendőr.", "Péter rendőr."))
    }

    // ---------- kimondott jegyzetkérés ----------

    @Test
    fun jegyzetkeresTartalma() {
        assertEquals("munka után röviden válaszolj", FactRules.explicitNote("Jegyezd meg, hogy munka után röviden válaszolj."))
        assertEquals("Anna kedvenc étele a dödöle", FactRules.explicitNote("Jegyezd meg: Anna kedvenc étele a dödöle."))
        assertEquals("szeretem a kávét", FactRules.explicitNote("Kérlek, jegyezd meg, hogy szeretem a kávét"))
        listOf(
            "Mit jegyeztél meg rólam?", "Ezt jól megjegyezted.", "Jegyezd meg!",
            "Jegyezd fel a feladataim közé, hogy tejet venni.",
        ).forEach { assertEquals(it, null, FactRules.explicitNote(it)) }
    }

    // ---------- dedup-döntés ----------

    @Test
    fun dedupPontosEgyezesMarTudjuk() {
        assertEquals(
            FactRules.DedupDecision.KNOWN,
            FactRules.dedupDecision("Péter kedvenc étele a dödöle.", "Péter kedvenc étele a dödöle.")
        )
    }

    @Test
    fun dedupUjARegiReszszovegeMarTudjuk() {
        assertEquals(
            FactRules.DedupDecision.KNOWN,
            FactRules.dedupDecision("Péter kedvenc étele a dödöle, főleg tejföllel.", "Péter kedvenc étele a dödöle.")
        )
    }

    @Test
    fun dedupBovitesOsszevonas() {
        assertEquals(
            FactRules.DedupDecision.MERGE,
            FactRules.dedupDecision("Péter kedvenc étele a dödöle.", "Péter kedvenc étele a dödöle, főleg tejföllel.")
        )
    }

    @Test
    fun dedupFuggetlenUjJegyzet() {
        assertEquals(
            FactRules.DedupDecision.NEW,
            FactRules.dedupDecision("Péter rendőr.", "Péter pszichológiát tanul.")
        )
    }

    @Test
    fun dedupRovidReszszovegNemVonOssze() {
        // 8 karakternél rövidebb részszöveg nem von össze tévesen.
        assertEquals(
            FactRules.DedupDecision.NEW,
            FactRules.dedupDecision("Péter kedvenc étele a dödöle.", "dödöle")
        )
        assertEquals(
            FactRules.DedupDecision.NEW,
            FactRules.dedupDecision("Pici jó.", "Pici jó kutya.")
        )
    }
}
