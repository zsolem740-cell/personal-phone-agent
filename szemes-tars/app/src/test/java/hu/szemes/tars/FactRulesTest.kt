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

    // ---------- A pont: a kijavított jegyzet nem veszhet el ----------

    @Test
    fun visszavontAllitasNemIsmetles() {
        assertEquals(FactRules.DedupDecision.NEW, FactRules.dedupDecision("Nem szeretem a kávét.", "Szeretem a kávét."))
        assertEquals(FactRules.DedupDecision.NEW, FactRules.dedupDecision("Szeretem a kávét.", "Nem szeretem a kávét."))
        assertTrue(conflicts("Nem szeretem a kávét.", "Szeretem a kávét."))
        assertTrue(conflicts("Szeretem a kávét.", "Nem szeretem a kávét."))
        assertTrue(conflicts("Este nem kérek emlékeztetőt.", "Este kérek emlékeztetőt."))
        assertEquals(
            FactRules.DedupDecision.NEW,
            FactRules.dedupDecision("Ne kérdezz vissza minden mondatnál.", "Kérdezz vissza minden mondatnál.")
        )
        assertTrue(conflicts("Röviden válaszolj munka után.", "Ne válaszolj röviden munka után."))
    }

    @Test
    fun szamReszletNemIsmetles() {
        assertEquals(FactRules.DedupDecision.NEW, FactRules.dedupDecision("Naponta 16 órát dolgozom.", "6 órát dolgozom."))
        assertTrue(conflicts("Naponta 8 órát dolgozom.", "Naponta 10 órát dolgozom."))
    }

    // ---------- A pont: két külön dolog nem ellentmondás ----------

    @Test
    fun kulonDolgokNemEllentmondas() {
        assertFalse(conflicts("Péter szereti a kávét.", "Péter nem szereti a halat."))
        assertFalse(conflicts("Péter szereti a kávét.", "Péter utálja a halat."))
        assertFalse(conflicts("A felhasználó szereti a kávét.", "A felhasználó nem szereti a halat."))
        assertFalse(conflicts("Péter 30 éve az autóiparban dolgozik.", "Péter 3 éve gitározik."))
        assertFalse(conflicts("Naponta 8 órát dolgozom.", "Naponta 2 órát edzek."))
        // Két különböző ember véleménye nem ellentmondás.
        assertFalse(conflicts("János szereti a halat.", "Péter utálja a halat."))
        // A bővítés sem az.
        assertFalse(conflicts("Szeretem a kávét.", "Szeretem a kávét, de cukor nélkül."))
    }

    @Test
    fun ugyanazADologTovabbraIsEllentmondas() {
        assertTrue(conflicts("Péter szereti a kávét.", "Péter nem szereti a kávét."))
        assertTrue(conflicts("Péter szereti a kávét.", "Péter utálja a kávét."))
        assertTrue(conflicts("Szeretem a halat.", "Utálom a halat."))
        assertTrue(conflicts("Péter dohányzik.", "Péter nem dohányzik."))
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
