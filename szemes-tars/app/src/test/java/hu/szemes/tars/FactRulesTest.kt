package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ellentmondás-felismerés és dedup-döntés (FactRules).
 * A példamondatok kitaláltak; a „Balázs rendőr / katona” pár a már ismert tesztpélda.
 */
class FactRulesTest {

    // ---------- ellentmondás-felismerés ----------

    @Test
    fun antonimaRendOrKatona() {
        assertTrue(FactRules.conflictsWith("Balázs rendőr.", "Balázs katona."))
    }

    @Test
    fun antonimaForditva() {
        assertTrue(FactRules.conflictsWith("Balázs katona.", "Balázs rendőr."))
    }

    @Test
    fun eletkorKisebbEllentmondas() {
        assertTrue(FactRules.conflictsWith("Mari 77 éves.", "Mari 76 éves."))
    }

    @Test
    fun eletkorNagyobbNemEllentmondas() {
        // Eltelt az idő: csendes frissítés, nem ellentmondás.
        assertFalse(FactRules.conflictsWith("Mari 77 éves.", "Mari 78 éves."))
    }

    @Test
    fun eletkorAzonosNemEllentmondas() {
        assertFalse(FactRules.conflictsWith("Mari 77 éves.", "Mari 77 éves."))
    }

    @Test
    fun szamEllentmondas() {
        assertTrue(FactRules.conflictsWith("Zsoltnak 2 kutyája van.", "Zsoltnak 1 kutyája van."))
    }

    @Test
    fun tagadasEllentmondas() {
        assertTrue(FactRules.conflictsWith("Andi szereti a dödölét.", "Andi nem szereti a dödölét."))
    }

    @Test
    fun allatfajtaEllentmondas() {
        assertTrue(FactRules.conflictsWith("Cuki maltipoo.", "Cuki baltico."))
    }

    @Test
    fun szinonimaNemEllentmondas() {
        assertFalse(FactRules.conflictsWith("Balázs rendőrként dolgozik.", "Balázs járőrként dolgozik."))
    }

    @Test
    fun bovitesNemEllentmondas() {
        assertFalse(
            FactRules.conflictsWith(
                "Andi kedvenc étele a dödöle.",
                "Andi kedvenc étele a dödöle, főleg tejföllel."
            )
        )
    }

    @Test
    fun reszszovegNemEllentmondas() {
        assertFalse(
            FactRules.conflictsWith(
                "Andi kedvenc étele a dödöle, főleg tejföllel.",
                "Andi kedvenc étele a dödöle."
            )
        )
    }

    @Test
    fun kulonbozoTargyNemEllentmondas() {
        assertFalse(FactRules.conflictsWith("Balázs rendőr.", "Kitti katona."))
    }

    @Test
    fun fuggetlenTenylekUgyanArrolNemEllentmondas() {
        assertFalse(FactRules.conflictsWith("Balázs rendőr.", "Balázs Xboxon játszik."))
    }

    @Test
    fun pontosEgyezesNemEllentmondas() {
        assertFalse(FactRules.conflictsWith("Balázs rendőr.", "Balázs rendőr."))
    }

    // ---------- dedup-döntés ----------

    @Test
    fun dedupPontosEgyezesMarTudjuk() {
        assertEquals(
            FactRules.DedupDecision.KNOWN,
            FactRules.dedupDecision("Andi kedvenc étele a dödöle.", "Andi kedvenc étele a dödöle.")
        )
    }

    @Test
    fun dedupUjARegiReszszovegeMarTudjuk() {
        assertEquals(
            FactRules.DedupDecision.KNOWN,
            FactRules.dedupDecision("Andi kedvenc étele a dödöle, főleg tejföllel.", "Andi kedvenc étele a dödöle.")
        )
    }

    @Test
    fun dedupBovitesOsszevonas() {
        assertEquals(
            FactRules.DedupDecision.MERGE,
            FactRules.dedupDecision("Andi kedvenc étele a dödöle.", "Andi kedvenc étele a dödöle, főleg tejföllel.")
        )
    }

    @Test
    fun dedupFuggetlenUjJegyzet() {
        assertEquals(
            FactRules.DedupDecision.NEW,
            FactRules.dedupDecision("Balázs rendőr.", "Kitti pszichológiát tanul.")
        )
    }

    @Test
    fun dedupRovidReszszovegNemVonOssze() {
        // 8 karakternél rövidebb részszöveg nem von össze tévesen.
        assertEquals(
            FactRules.DedupDecision.NEW,
            FactRules.dedupDecision("Andi kedvenc étele a dödöle.", "dödöle")
        )
        assertEquals(
            FactRules.DedupDecision.NEW,
            FactRules.dedupDecision("Cuki jó.", "Cuki jó kutya.")
        )
    }
}
