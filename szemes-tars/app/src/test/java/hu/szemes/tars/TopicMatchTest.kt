package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Témafelismerő javítás (TopicMatch): a közös illesztési szabályok és a
 * teljes témasorrend (mese > fahatározó > szakma > kert > erdő > élővilág)
 * a valódi assets fájlokkal. A régi szóeleji egyezés hétköznapi mondatokra
 * is dobozt töltött (a „Fáradt vagyok” az asztalost, a „Borzasztó napom
 * volt” a borzot, a „Nagyon jó napom volt” a Nagy fakopáncsot hozta) —
 * az A) lista mondatai ezért egyik dobozt sem tölthetik be, a B) lista
 * mondatainak pedig a megfelelő dobozt kell betölteniük.
 * A unit teszt munkakönyvtára az app/ mappa.
 */
class TopicMatchTest {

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

    private fun select(text: String): TopicMatch.Selection? = TopicMatch.select(
        text,
        TaleWorld.parseTales(assetText("mesek.json")),
        { 0 },
        TradeWorld.parseBoxes(assetText("szakmak.json")),
        GardenWorld.parseGarden(assetText("kert.json")),
        ForestWorld.parseForest(assetText("erdo.json")),
        WildlifeWorld.parseWildlife(assetText("elovilag.json")),
    )

    /* ---------- A) Nem tölthet be dobozt ---------- */

    @Test
    fun aListaEgyikSemTolthetDobozt() {
        val mondatok = listOf(
            "Fáradt vagyok ma.", "Fáj a fejem.", "Fantasztikus napom volt.",
            "Fagyni fog holnap?", "Hogy játszott a csapat?", "A csapatom nyert.",
            "Ma vizsgám lesz.", "Falun nőttem fel.", "Együnk egy falatot.",
            "Csodás nap volt.", "Csomagot várok.", "Székelyföldre utazom.",
            "Nagyon jó napom volt.", "A nagymamám telefonált.", "Nyáron utazunk.",
            "Borzasztó napom volt.", "Kérek egy fekete kávét.",
            "Fehér inget vettem.", "Magas a vérnyomásom.", "Hol a nyomtató?",
            "Hoztam egy füzetet.", "Májusban lesz a születésnapom.",
            "Határozott ember vagyok.", "Természetesen.",
            "Holnap találkozom Péterrel.", "Megfogadtam, hogy sportolok.",
            "Mit tegyek, ha szomorú vagyok?", "Rosszul viselkedett a főnök.",
        )
        assertEquals(28, mondatok.size)
        for (mondat in mondatok) {
            assertNull("Doboz töltődött a hétköznapi mondatra: $mondat", select(mondat))
        }
    }

    /* ---------- B) A megfelelő dobozt kell betöltenie ---------- */

    @Test
    fun bListaSzakma() {
        fun cim(mondat: String) = (select(mondat) as? TopicMatch.Selection.Trade)?.box?.cim
        // Víz
        assertEquals("Vízvezeték-szerelő", cim("Csöpög a csap."))
        assertEquals("Vízvezeték-szerelő", cim("Nem jön víz a csapból."))
        assertEquals("Vízvezeték-szerelő", cim("Csőtörés van."))
        assertEquals("Vízvezeték-szerelő", cim("Rossz a csaptelep."))
        // Villany
        assertEquals("Villanyszerelő", cim("Kiégett az égő."))
        assertEquals("Villanyszerelő", cim("Nincs áram a konyhában."))
        assertEquals("Villanyszerelő", cim("Lecsap a biztosíték."))
        // Asztalos
        assertEquals("Asztalos", cim("Nyikorog az ajtó."))
        assertEquals("Asztalos", cim("Hogyan ragasszam meg a fát?"))
        assertEquals("Asztalos", cim("Milyen fából készüljön a polc?"))
        // Kőműves
        assertEquals("Kőműves", cim("Reped a fal."))
        assertEquals("Kőműves", cim("Lejött a vakolat a falról."))
    }

    @Test
    fun bListaKert() {
        val marcius = select("Mit vessek márciusban?") as? TopicMatch.Selection.Garden
        assertEquals("március", marcius?.selection?.honap?.honap)
        val majus = select("Mit csináljak májusban a kertben?") as? TopicMatch.Selection.Garden
        assertEquals("május", majus?.selection?.honap?.honap)
        val sargul = select("Sárgul a paradicsom levele.") as? TopicMatch.Selection.Garden
        assertNotNull(sargul?.selection?.problema)
    }

    @Test
    fun bListaErdo() {
        val hatarozo = select("Milyen fa ez?") as? TopicMatch.Selection.Forest
        assertTrue(hatarozo?.selection?.hatarozo == true)
        val gomba = select("Ehető ez a gomba?") as? TopicMatch.Selection.Forest
        assertTrue(gomba?.selection?.gomba == true)
        val nyarfa = select("Hogyan ismerem fel a nyárfát?") as? TopicMatch.Selection.Forest
        assertEquals("Fehér nyár és rezgő nyár", nyarfa?.selection?.fa?.nev)
    }

    @Test
    fun bListaElovilag() {
        val serult = select("Sérült őzet találtam, mit tegyek?") as? TopicMatch.Selection.Wildlife
        assertTrue(serult?.selection?.talalkozas == true)
        val fioka = select("Kiesett egy fióka a fészekből.") as? TopicMatch.Selection.Wildlife
        assertTrue(fioka?.selection?.talalkozas == true)
        val borz = select("Milyen hangja van a borznak?") as? TopicMatch.Selection.Wildlife
        assertEquals("Borz", borz?.selection?.allat?.nev)
        val rigo = select("Láttam egy fekete rigót.") as? TopicMatch.Selection.Wildlife
        assertEquals("Fekete rigó", rigo?.selection?.madar?.nev)
    }

    /* ---------- A sorrend: a mese elsőbbsége megmarad ---------- */

    @Test
    fun sorrendMeseEloszor() {
        // A mondat szakma-kulcsszót is tartalmaz (csap), de a mesekérés nyer.
        val sel = select("Mesélj egy mesét a csapról.")
        assertTrue(sel is TopicMatch.Selection.Tale)
    }

    /* ---------- A rövid kulcs szabálya ---------- */

    @Test
    fun rovidKulcsCsakSzoVagyRagosAlak() {
        // Teljes szó és ragos alak talál.
        assertTrue(TopicMatch.matchesShortKey("csap", "csap"))
        assertTrue(TopicMatch.matchesShortKey("csapbol", "csap"))
        assertTrue(TopicMatch.matchesShortKey("csapot", "csap"))
        assertTrue(TopicMatch.matchesShortKey("falon", "fal"))
        assertTrue(TopicMatch.matchesShortKey("fat", "fa"))
        assertTrue(TopicMatch.matchesShortKey("fabol", "fa"))
        assertTrue(TopicMatch.matchesShortKey("borzot", "borz"))
        assertTrue(TopicMatch.matchesShortKey("ozrol", "oz"))
        // Felsorolt összetétel talál.
        assertTrue(TopicMatch.matchesShortKey("csotores", "cso"))
        assertTrue(TopicMatch.matchesShortKey("csaptelep", "csap"))
        assertTrue(TopicMatch.matchesShortKey("vizvezetek", "viz"))
        // Az „at” nem rag: a csapat és a falat nem talál.
        assertFalse(TopicMatch.matchesShortKey("csapat", "csap"))
        assertFalse(TopicMatch.matchesShortKey("csapatom", "csap"))
        assertFalse(TopicMatch.matchesShortKey("falatot", "fal"))
        // Más szókezdetek sem találnak.
        assertFalse(TopicMatch.matchesShortKey("faradt", "fa"))
        assertFalse(TopicMatch.matchesShortKey("faj", "fa"))
        assertFalse(TopicMatch.matchesShortKey("vizsgam", "viz"))
        assertFalse(TopicMatch.matchesShortKey("falun", "fal"))
        assertFalse(TopicMatch.matchesShortKey("fuzetet", "fuz"))
        assertFalse(TopicMatch.matchesShortKey("csodas", "cso"))
        assertFalse(TopicMatch.matchesShortKey("szekelyfoldre", "szek"))
        assertFalse(TopicMatch.matchesShortKey("borzaszto", "borz"))
    }

    /* ---------- A szócsalád szabálya (nyom, természet) ---------- */

    @Test
    fun szoCsaladCsakSzohataron() {
        assertTrue(TopicMatch.matchesWordFamily("nyom", "nyom"))
        assertTrue(TopicMatch.matchesWordFamily("nyomot", "nyom"))
        assertTrue(TopicMatch.matchesWordFamily("nyomok", "nyom"))
        assertFalse(TopicMatch.matchesWordFamily("nyomtato", "nyom"))
        assertFalse(TopicMatch.matchesWordFamily("nyomas", "nyom"))
        assertFalse(TopicMatch.matchesWordFamily("vernyomasom", "nyom"))
        assertTrue(TopicMatch.matchesWordFamily("termeszet", "termeszet"))
        assertTrue(TopicMatch.matchesWordFamily("termeszetben", "termeszet"))
        assertFalse(TopicMatch.matchesWordFamily("termeszetesen", "termeszet"))
    }

    /* ---------- A fajnevek jelzője önmagában nem talál ---------- */

    @Test
    fun fajnevReszeiJelzoNelkul() {
        assertEquals(listOf("fakopancs"), TopicMatch.nameParts("Nagy fakopáncs"))
        assertEquals(listOf("fuz"), TopicMatch.nameParts("Fehér fűz"))
        assertEquals(listOf("roka"), TopicMatch.nameParts("Vörös róka"))
        assertEquals(listOf("nyul"), TopicMatch.nameParts("Mezei nyúl"))
        assertEquals(listOf("rigo"), TopicMatch.nameParts("Fekete rigó"))
        assertEquals(listOf("tolgy"), TopicMatch.nameParts("Kocsányos tölgy"))
        assertEquals(listOf("hars"), TopicMatch.nameParts("Kislevelű hárs"))
        assertEquals(listOf("nyar"), TopicMatch.nameParts("Fehér nyár és rezgő nyár"))
        // Az egytagú rövid név megmarad.
        assertEquals(listOf("oz"), TopicMatch.nameParts("Őz"))
        // A főnév maga talál: a rigót és a borznak ragos alakja is.
        val words = TopicMatch.words("Láttam egy fekete rigót.")
        assertTrue(TopicMatch.hasKey(words, "rigo"))
        assertTrue(TopicMatch.hasKey(TopicMatch.words("Milyen hangja van a borznak?"), "borz"))
    }

    /* ---------- A fahatározó-kérdés ---------- */

    @Test
    fun fahatarozoKerdesSzoAlapu() {
        assertTrue(TopicMatch.isTreeIdQuestion(TopicMatch.words("Milyen fa ez?")))
        assertTrue(TopicMatch.isTreeIdQuestion(TopicMatch.words("Milyen fa az ott?")))
        // A „fából” nem önálló „fa” szó: ez asztalos-kérdés marad.
        assertFalse(TopicMatch.isTreeIdQuestion(TopicMatch.words("Milyen fából készüljön a polc?")))
    }

    /* ---------- Korrekció: a kétértelmű kulcs kapuja ---------- */

    @Test
    fun ketertelmuKulcsCsakJavitasiSzoval() {
        // A kulcs önmagában nem elég: javításra utaló szó is kell.
        assertFalse(TopicMatch.hasAmbiguousKey(TopicMatch.words("Kérek egy pohár vizet."), "viz"))
        assertFalse(TopicMatch.hasAmbiguousKey(TopicMatch.words("Az asztalnál vacsoráztunk."), "asztal"))
        // A „nincs” is javítási helyzetet jelez.
        assertTrue(TopicMatch.hasAmbiguousKey(TopicMatch.words("Nincs víz."), "viz"))
        assertTrue(TopicMatch.hasAmbiguousKey(TopicMatch.words("Billeg az asztal."), "asztal"))
        // A „ragaszt” ige tárgyas alakja (ragasszam) is javítási kontextus.
        assertTrue(TopicMatch.hasAmbiguousKey(TopicMatch.words("Hogyan ragasszam meg a fát?"), "fa"))
    }

    /* ---------- Korrekció: az öt próbasmondat ---------- */

    private fun songs() = TaleWorld.parseSongs(assetText("dalok.json"))

    @Test
    fun korrekcioProbak() {
        // 1. Az összetett gomba neve is gombakérdés: a gombaanyag töltődik.
        val ozlab = select("Szabad megenni ezt az őzlábgombát?") as? TopicMatch.Selection.Forest
        assertTrue(ozlab?.selection?.gomba == true)
        // 2. A hétköznapi „pohár vizet” nem tölthet dobozt.
        assertNull(select("Kérek egy pohár vizet."))
        // 3. Az „asztalnál vacsoráztunk” sem.
        assertNull(select("Az asztalnál vacsoráztunk."))
        // 4. Az „Elmesélem” nem mesekérés.
        assertNull(select("Elmesélem, mi történt ma."))
        // 5. A fülemüle élővilág-kérdés, és a songFor-úton sem indul dal.
        val fulemule = select("Hogy énekel a fülemüle?") as? TopicMatch.Selection.Wildlife
        assertEquals("Fülemüle", fulemule?.selection?.madar?.nev)
        assertNull(TaleWorld.songFor(songs(), "Hogy énekel a fülemüle?") { 0 })
    }

    /* ---------- Korrekció: Claude további hibás mondatai ---------- */

    @Test
    fun korrekcioUjMondatok() {
        // A kertben talált gomba gombakérdés, nem kerti.
        val gombaKert = select("Gombát találtam a kertben, megehetem?") as? TopicMatch.Selection.Forest
        assertTrue(gombaKert?.selection?.gomba == true)
        // A fal mellett nőtt gomba is az, nem kőműves-kérdés.
        val gombaFal = (select("Ehető a gomba, ami a fal mellett nőtt, rossz szaga van?")
            as? TopicMatch.Selection.Forest)
        assertTrue(gombaFal?.selection?.gomba == true)
        // A „Milyen fa ez?” önmagában fahatározó lenne, de a biztonsági
        // sorrendben a gomba előbb áll: a gombaanyag töltődik.
        val gombaFan = select("Milyen fa ez, és ehető a gomba rajta?")
            as? TopicMatch.Selection.Forest
        assertTrue(gombaFan?.selection?.gomba == true)
        // A kertben talált sérült süni találkozás, nem kerti kérdés.
        val suni = (select("Találtam egy sérült sünit a kertben, mit tegyek?")
            as? TopicMatch.Selection.Wildlife)
        assertTrue(suni?.selection?.talalkozas == true)
        // A „dalt” részlet nem indít dalt, és doboz sem töltődik.
        assertNull(select("Fordíts egy oldalt a könyvben."))
        assertNull(TaleWorld.songFor(songs(), "Fordíts egy oldalt a könyvben.") { 0 })
        assertNull(select("Vettem egy szandált."))
        assertNull(TaleWorld.songFor(songs(), "Vettem egy szandált.") { 0 })
    }

    /* ---------- Korrekció: ami továbbra is működik ---------- */

    @Test
    fun korrekcioTovabbraIsMukodik() {
        fun cim(mondat: String) = (select(mondat) as? TopicMatch.Selection.Trade)?.box?.cim
        assertEquals("Vízvezeték-szerelő", cim("Nincs víz"))
        assertEquals("Vízvezeték-szerelő", cim("Folyik a víz a mosdó alatt"))
        assertEquals("Asztalos", cim("Billeg az asztal"))
        assertTrue(select("Mondj egy mesét!") is TopicMatch.Selection.Tale)
        assertNotNull(TaleWorld.songFor(songs(), "Énekelj valamit!") { 0 })
    }

    /* ---------- Claude PR #54-es átnézése: a hat javítási pont ---------- */

    @Test
    fun claudeAtnézesHatPont() {
        fun cim(mondat: String) = (select(mondat) as? TopicMatch.Selection.Trade)?.box?.cim
        // 1. Az „áram” szóeleji egyezése: a biztonsági téma felismerése
        // nem gyengülhet — az áramütés és az áramszünet is villany-kérdés.
        assertEquals("Villanyszerelő", cim("Áramütés ért."))
        assertEquals("Villanyszerelő", cim("Áramszünet van."))
        assertEquals("Villanyszerelő", cim("Mi a teendő árammal?"))
        // Kivétel: az áramlás nem villany-téma.
        assertNull(select("A folyó áramlását nézem."))
        // 2. Összetételek (csőrep-, vízcsap) és hasonult -val/-vel alakok.
        assertEquals("Vízvezeték-szerelő", cim("Csőrepedés van a falban."))
        assertEquals("Vízvezeték-szerelő", cim("Nem jó a vízcsap."))
        assertEquals("Vízvezeték-szerelő", cim("Csappal van gond."))
        // Az erős összetétel a kapu nélkül is talál: a mondatban nincs
        // javításra utaló szó, a vízóra mégis szakma-szó.
        assertEquals("Vízvezeték-szerelő", cim("A vízóra a pincében van."))
        // A primitív szintjén is: a hasonult alak talál, a „borzalom” nem.
        assertTrue(TopicMatch.matchesShortKey("csappal", "csap"))
        assertTrue(TopicMatch.matchesShortKey("fallal", "fal"))
        assertTrue(TopicMatch.matchesShortKey("borzzal", "borz"))
        assertFalse(TopicMatch.matchesShortKey("borzalom", "borz"))
        // 3. Állatszavak bővítése: a denevér és a süni is találkozási
        // kontextus a „megfog-” kapu mellett.
        val denever = select("Megfogott a gyerek egy denevért.") as? TopicMatch.Selection.Wildlife
        assertTrue(denever?.selection?.talalkozas == true)
        val suni = select("Megfoghatom a sünit?") as? TopicMatch.Selection.Wildlife
        assertTrue(suni?.selection?.talalkozas == true)
        // 4. Az „oz” részletszó szigorítása: a „dolgozom” nem őz.
        assertNull(select("Mit tegyek, ha sokat dolgozom?"))
        // 5. Az őzgida a szó belseji „gida”-val is találkozás; a Brigida
        // név viszont nem állat, találkozóval sem hoz találkozást.
        val gida = select("Találtam egy őzgidát az erdőben") as? TopicMatch.Selection.Wildlife
        assertTrue(gida?.selection?.talalkozas == true)
        assertNull(select("Találkoztam Brigidával a boltban."))
        // 6. A gömböcös mese: a cím-töredék a „mese” főnévvel is talál.
        val gomboc = select("Mondd el a gömböcös mesét!") as? TopicMatch.Selection.Tale
        assertEquals("A kis gömböc", gomboc?.tale?.cim)
    }
}
