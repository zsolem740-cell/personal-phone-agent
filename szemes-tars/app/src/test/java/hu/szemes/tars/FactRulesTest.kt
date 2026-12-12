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

    // ---------- ellentmondás-felismerés ----------

    @Test
    fun antonimaRendOrKatona() {
        assertTrue(FactRules.conflictsWith("Péter rendőr.", "Péter katona."))
    }

    @Test
    fun antonimaForditva() {
        assertTrue(FactRules.conflictsWith("Péter katona.", "Péter rendőr."))
    }

    @Test
    fun eletkorKisebbEllentmondas() {
        assertTrue(FactRules.conflictsWith("Péter 77 éves.", "Péter 76 éves."))
    }

    @Test
    fun eletkorNagyobbNemEllentmondas() {
        // Eltelt az idő: csendes frissítés, nem ellentmondás.
        assertFalse(FactRules.conflictsWith("Péter 77 éves.", "Péter 78 éves."))
    }

    @Test
    fun eletkorAzonosNemEllentmondas() {
        assertFalse(FactRules.conflictsWith("Péter 77 éves.", "Péter 77 éves."))
    }

    @Test
    fun szamEllentmondas() {
        assertTrue(FactRules.conflictsWith("a gazdának 2 kutyája van.", "a gazdának 1 kutyája van."))
    }

    @Test
    fun tagadasEllentmondas() {
        assertTrue(FactRules.conflictsWith("Péter szereti a dödölét.", "Péter nem szereti a dödölét."))
    }

    @Test
    fun allatfajtaEllentmondas() {
        assertTrue(FactRules.conflictsWith("Buksi maltipoo.", "Buksi baltico."))
    }

    @Test
    fun szinonimaNemEllentmondas() {
        assertFalse(FactRules.conflictsWith("Péter rendőrként dolgozik.", "Péter járőrként dolgozik."))
    }

    @Test
    fun bovitesNemEllentmondas() {
        assertFalse(
            FactRules.conflictsWith(
                "Péter kedvenc étele a dödöle.",
                "Péter kedvenc étele a dödöle, főleg tejföllel."
            )
        )
    }

    @Test
    fun reszszovegNemEllentmondas() {
        assertFalse(
            FactRules.conflictsWith(
                "Péter kedvenc étele a dödöle, főleg tejföllel.",
                "Péter kedvenc étele a dödöle."
            )
        )
    }

    @Test
    fun kulonbozoTargyNemEllentmondas() {
        assertFalse(FactRules.conflictsWith("Péter rendőr.", "János katona."))
    }

    @Test
    fun fuggetlenTenylekUgyanArrolNemEllentmondas() {
        assertFalse(FactRules.conflictsWith("Péter rendőr.", "Péter Xboxon játszik."))
    }

    @Test
    fun pontosEgyezesNemEllentmondas() {
        assertFalse(FactRules.conflictsWith("Péter rendőr.", "Péter rendőr."))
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
            FactRules.dedupDecision("Buksi jó.", "Buksi jó kutya.")
        )
    }
}
