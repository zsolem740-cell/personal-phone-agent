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

    // ---------- C pont: kiválasztás törléshez (pickFor) ----------

    /** A kérésre kiválasztott elemek; null, ha a társnak vissza kell kérdeznie. */
    private fun picked(about: String, vararg items: String): List<String>? =
        (FactRules.pickFor(items.toList(), about) { it } as? FactRules.Pick.Hits)?.items

    @Test
    fun forgetMatchesWordStartsNotFragments() {
        assertEquals(listOf("Apa kedden jön"), picked("apa", "Apa kedden jön", "A kapára új nyél kell"))
        assertEquals(listOf("Szeretem a kávét"), picked("kávé", "Szeretem a kávét", "Szeretem a teát"))
        assertEquals(listOf("A kávé jó reggel"), picked("kávét", "A kávé jó reggel", "Szeretem a teát"))
        assertEquals(listOf("Fáj a karom"), picked("kar", "Fáj a karom", "Karácsonykor utazunk"))
        assertEquals(listOf("TV javítás"), picked("TV-t", "TV javítás", "Tejet venni"))
        assertEquals(listOf("A kutyám fekete"), picked("fekete kutya", "A kutyám fekete", "A macskám fekete"))
        assertEquals(emptyList<String>(), picked("hajó", "Szeretem a kávét"))
    }

    @Test
    fun forgetPrefersExactNoteAndRespectsNegation() {
        assertEquals(listOf("Szeretem a kávét"), picked("szeretem a kávét.", "Szeretem a kávét", "Nem szeretem a kávét", "Reggel szeretem a kávét"))
        assertEquals(listOf("Reggel szeretem a kávét"), picked("szeretem a kávét", "Reggel szeretem a kávét", "Nem szeretem a kávét"))
        assertEquals(listOf("A kávét nem szeretem"), picked("nem szeretem a kávét", "A kávét nem szeretem", "A kávét szeretem"))
    }

    @Test
    fun forgetAsksBackWhenTooGeneral() {
        for (about in listOf("", "mindent", "az összes jegyzetet", "a", "2", "nem")) {
            assertTrue(about, FactRules.pickFor(listOf("Mindennap futok", "2 kutyám van"), about) { it } is FactRules.Pick.TooGeneral)
        }
    }

    @Test
    fun forgetAsksBackAboveThreeHits() {
        val three = arrayOf("Tejet venni", "Tejet forralni", "Tejes doboz")
        assertEquals(three.toList(), picked("tej", *three))
        val four = three.toList() + "Tejpor kell"
        val pick = FactRules.pickFor(four, "tej") { it }
        assertTrue(pick is FactRules.Pick.TooMany && pick.items == four)
        assertEquals(listOf("Tejet venni"), picked("Tejet venni", *four.toTypedArray()))
    }

    // ---------- C pont: megváltozott kedvenc ----------

    @Test
    fun changedFavoriteIsConflict() {
        assertTrue(FactRules.conflictsWith("A kedvenc színem a kék", "A kedvenc színem a zöld"))
        assertTrue(FactRules.conflictsWith("A kék a kedvenc színem", "A kedvenc színem már a zöld"))
        assertTrue(FactRules.conflictsWith("Anna kedvenc étele a dödöle", "Anna kedvenc étele a lángos"))
    }

    @Test
    fun differentOrExtendedFavoriteIsNotConflict() {
        assertFalse(FactRules.conflictsWith("A kedvenc színem a kék", "A kedvenc ételem a dödöle"))
        assertFalse(FactRules.conflictsWith("Anna kedvenc étele a dödöle", "Péter kedvenc étele a lángos"))
        assertFalse(FactRules.conflictsWith("A kedvenc színem a kék", "A kedvenc színem a kék és a zöld"))
        assertFalse(FactRules.conflictsWith("A kedvenc színem a kék", "A kék a kedvenc színem"))
    }

    // ---------- D pont: a függőben lévő jegyzet ismétlése ----------

    @Test
    fun fuggobenLevoIsmetleseFelismert() {
        assertTrue(FactRules.isPendingDuplicate("Szeretem a kávét.", "szeretem a kávét"))
        assertTrue(FactRules.isPendingDuplicate("Szeretem a kávét", "Szeretem a kávét."))
        assertFalse(FactRules.isPendingDuplicate("Szeretem a kávét.", "Szeretem a teát."))
    }

    // ---------- D pont: a „mindet” kapuja ----------

    @Test
    fun mindetElutasitasNelkulNem() {
        val gate = ForgetAllGate()
        gate.startTurn()
        assertEquals(null, gate.acceptedKeyword("tej"))
    }

    @Test
    fun mindetAzonosKorbenNem() {
        val gate = ForgetAllGate()
        gate.startTurn()
        gate.recordRefusal("tej")
        assertEquals(null, gate.acceptedKeyword("tej"))
    }

    @Test
    fun mindetKovetkezoKorbenIgenEredetiKulcsszoval() {
        val gate = ForgetAllGate()
        gate.startTurn()
        gate.recordRefusal("tej")
        gate.startTurn()
        assertEquals("tej", gate.acceptedKeyword("tej"))
        // A felhasználó válasza maga a „mindet” szó is lehet: a kapu az eredeti kulcsszót adja.
        val gate2 = ForgetAllGate()
        gate2.startTurn()
        gate2.recordRefusal("tej")
        gate2.startTurn()
        assertEquals("tej", gate2.acceptedKeyword("mindent"))
    }

    @Test
    fun mindetMasikTemaraNemNyilik() {
        val gate = ForgetAllGate()
        gate.startTurn()
        gate.recordRefusal("tej")
        gate.startTurn()
        assertEquals(null, gate.acceptedKeyword("kávé"))
    }

    @Test
    fun mindetKetKorMulvaIgenHaromKorMulvaNem() {
        val gate = ForgetAllGate()
        gate.startTurn()
        gate.recordRefusal("tej")
        gate.startTurn()
        gate.startTurn()
        assertEquals("tej", gate.acceptedKeyword("tej"))
        gate.startTurn()
        assertEquals(null, gate.acceptedKeyword("tej"))
    }

    @Test
    fun mindetTulAltalanosKeresreSosem() {
        val gate = ForgetAllGate()
        gate.startTurn()
        gate.recordRefusal("mindent")
        gate.startTurn()
        assertEquals(null, gate.acceptedKeyword("mindent"))
    }

    // ---------- PR #57 javítókör: a „mindet” kapu szigorítása (2. pont) ----------

    @Test
    fun mindetKaveRagosAlakraNyilik() {
        val gate = ForgetAllGate()
        gate.startTurn()
        gate.recordRefusal("kávé")
        gate.startTurn()
        assertEquals("kávé", gate.acceptedKeyword("kávét"))
    }

    @Test
    fun mindetKavefozoEsReggeliKaveNemNyilik() {
        val gate = ForgetAllGate()
        gate.startTurn()
        gate.recordRefusal("kávé")
        gate.startTurn()
        // A „kávéfőző” nem a „kávé” ragos alakja, csak szóeleji egyezés lenne.
        assertEquals(null, gate.acceptedKeyword("kávéfőző"))
        // A „reggeli kávé” sem csak a „kávé”: a plusz szó más témát jelöl.
        assertEquals(null, gate.acceptedKeyword("reggeli kávé"))
    }

    // ---------- PR #57 javítókör: a biztosíték döntései (1. és 4. pont) ----------

    @Test
    fun biztositekJegyzetNemGazdanalBeszeloElotagotKap() {
        assertEquals(
            "Anna mondta: szeretem a kávét",
            FactRules.notedFactText("szeretem a kávét", "Anna", speakerIsOwner = false)
        )
        assertEquals(
            "szeretem a kávét",
            FactRules.notedFactText("szeretem a kávét", "Gazda", speakerIsOwner = true)
        )
    }

    @Test
    fun addTaskCsakFelvettemEredmenynelSzamitMentesnek() {
        assertTrue(FactRules.countsAsSave("add_task", "Felvettem: tej (holnap 08:00-kor szólok)."))
        assertTrue(FactRules.countsAsSave("add_task", "Felvettem a feladataid közé: tej."))
        // Nem „Hiba”-kezdetű, mégis kudarc: a régi szabály mentésnek számolta.
        assertFalse(FactRules.countsAsSave("add_task", "A feladatkövetés ki van kapcsolva. Kapcsold be a Beállításokban."))
        assertFalse(FactRules.countsAsSave("add_task", "Nem tudtam értelmezni a határidőt: holnapután. Mondd el másképp."))
        assertFalse(FactRules.countsAsSave("add_task", "Hiba: nincs megadva a feladat szövege."))
        assertTrue(FactRules.countsAsSave("remember_fact", "Megjegyeztem: szeretem a kávét."))
        assertFalse(FactRules.countsAsSave("remember_fact", "Hiba: valami nem sikerült."))
        assertFalse(FactRules.countsAsSave("get_time", "2026. 12. 28., hétfő, 18:00"))
    }
}
