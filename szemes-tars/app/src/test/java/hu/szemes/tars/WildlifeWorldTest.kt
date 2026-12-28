package hu.szemes.tars

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Élővilág-doboz (WildlifeWorld): feldolgozás, a biztonsági őr (ÁLLJ-lista
 * nélküli élővilágfájl nem kerülhet be), felismerés (állat, madár,
 * madárhang, nyom, találkozás) és a doboz promptba kerülésének feltételei —
 * különös tekintettel a találkozási útra: talált gidánál, fiókánál vagy
 * sérült állatnál a találkozási szabályok a válasz magja, nem a faj lapja.
 * A valódi assets/elovilag.json-t is olvassa: ha valaki elrontja a JSON-t,
 * a darabszámokat vagy az ÁLLJ-listát, a teszt jelez. A unit teszt
 * munkakönyvtára az app/ mappa.
 */
class WildlifeWorldTest {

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

    private fun wildlife() = WildlifeWorld.parseWildlife(assetText("elovilag.json"))

    /* ---------- Parse: a valódi fájl ---------- */

    @Test
    fun teljesFajlEppel() {
        val w = wildlife()
        assertNotNull(w)
        w!!
        assertEquals(6, w.allatok.size)
        assertEquals("Őz", w.allatok.first().nev)
        assertEquals("Fácán", w.allatok.last().nev)
        for (animal in w.allatok) {
            assertTrue(animal.felismeres.isNotBlank())
            assertTrue(animal.eletmod.isNotBlank())
        }
        assertEquals(10, w.madarak.size)
        assertEquals("Fekete rigó", w.madarak.first().nev)
        assertEquals("Sárgarigó", w.madarak.last().nev)
        for (bird in w.madarak) {
            assertTrue(bird.megjelenes.isNotBlank())
            assertTrue(bird.hang.isNotBlank())
            assertTrue(bird.hol.isNotBlank())
        }
        assertNotNull(w.madarhang)
        assertTrue(w.madarhang!!.leiras.contains("offline"))
        assertEquals(4, w.madarhang!!.tippek.size)
        assertTrue(w.madarhang!!.tippek.last().contains("Merlin Bird ID"))
        assertEquals(6, w.nyomok.size)
        assertEquals("Őznyom", w.nyomok.first().jel)
        for (track in w.nyomok) {
            assertTrue(track.leiras.isNotBlank())
        }
        assertEquals(6, w.talalkozas.size)
        assertTrue(w.talalkozas.first().contains("Őzgidát"))
        assertEquals(5, w.allj.size)
        assertTrue(w.allj.first().contains("Védett állatot"))
        assertEquals(0, WildlifeWorld.droppedByGuard)
    }

    /** Őrteszt a nyers fájlon: az ÁLLJ-listának léteznie és nem üresnek kell
     *  lennie, az első szabálynak a védett állatok befogásának tilalmát kell
     *  adnia, és a feldolgozás nem szűrheti ki a valódi fájlt. */
    @Test
    fun orzesAlljListaARawFajlban() {
        val raw = JSONObject(assetText("elovilag.json"))
        val allj = raw.optJSONArray("allj")
        assertTrue("Az ÁLLJ-lista hiányzik vagy üres az elovilag.json-ban", allj != null && allj.length() > 0)
        assertEquals(5, allj!!.length())
        assertTrue(allj.getString(0).contains("nem segít befogni"))
        assertNotNull(wildlife())
        assertEquals(0, WildlifeWorld.droppedByGuard)
    }

    /* ---------- A biztonsági őr: ÁLLJ nélküli fájl kiesik ---------- */

    @Test
    fun alljNelkuliFajlKiesik() {
        val json = """{"allatok":[{"nev":"Borz","felismeres":"x","eletmod":"y"}]}"""
        assertNull(WildlifeWorld.parseWildlife(json))
        assertEquals(1, WildlifeWorld.droppedByGuard)
    }

    @Test
    fun uresAlljListaKiesik() {
        val json = """{"allatok":[],"madarak":[],"nyomok":[],"talalkozas":[],"allj":[]}"""
        assertNull(WildlifeWorld.parseWildlife(json))
        assertEquals(1, WildlifeWorld.droppedByGuard)
    }

    /* ---------- Felismerés ---------- */

    @Test
    fun felismeresAllat() {
        val w = wildlife()!!
        assertEquals("Borz", WildlifeWorld.matchFor(w, "Hogy ismerem fel a borzot?")?.allat?.nev)
        assertEquals("Vaddisznó", WildlifeWorld.matchFor(w, "Mesélj a vaddisznóról.")?.allat?.nev)
        assertEquals("Vörös róka", WildlifeWorld.matchFor(w, "Hogy ismerem fel a rókát?")?.allat?.nev)
        assertEquals("Mezei nyúl", WildlifeWorld.matchFor(w, "Nyulat láttam a mezőn.")?.allat?.nev)
        assertEquals("Fácán", WildlifeWorld.matchFor(w, "Fácánt láttam a mező szélén.")?.allat?.nev)
        // A rövid „őz” nevet a külön tő fedi.
        assertEquals("Őz", WildlifeWorld.matchFor(w, "Mesélj az őzről.")?.allat?.nev)
    }

    @Test
    fun felismeresMadar() {
        val w = wildlife()!!
        assertEquals("Széncinege", WildlifeWorld.matchFor(w, "Milyen hangja van a széncinegének?")?.madar?.nev)
        assertEquals("Fülemüle", WildlifeWorld.matchFor(w, "Hogy énekel a fülemüle?")?.madar?.nev)
        assertEquals("Fekete rigó", WildlifeWorld.matchFor(w, "Hallottam egy rigót énekelni.")?.madar?.nev)
        assertEquals("Kakukk", WildlifeWorld.matchFor(w, "A kakukk megszólalt reggel.")?.madar?.nev)
    }

    /** A madár lapja erősebb a madárhang-szakasznál: a névre szóló kérdés a
     *  lapot hozza, amely a madár hangját is tartalmazza. */
    @Test
    fun madarErosebbMintMadarhang() {
        val w = wildlife()!!
        val sel = WildlifeWorld.matchFor(w, "Hogy énekel a fülemüle?")
        assertNotNull(sel)
        assertEquals("Fülemüle", sel!!.madar?.nev)
        assertFalse(sel.madarhang)
    }

    @Test
    fun felismeresMadarhang() {
        val w = wildlife()!!
        assertTrue(WildlifeWorld.matchFor(w, "Melyik madár énekel ilyen szépen?")?.madarhang == true)
        assertTrue(WildlifeWorld.matchFor(w, "Hang alapján hogy lehet madarat határozni?")?.madarhang == true)
    }

    @Test
    fun felismeresNyom() {
        val w = wildlife()!!
        assertEquals("Vaddisznó-túrás", WildlifeWorld.matchFor(w, "Mi ez a túrás az erdőben?")?.nyom?.jel)
        assertEquals("Borzvár", WildlifeWorld.matchFor(w, "Találtam egy borzvárat a domboldalon.")?.nyom?.jel)
        assertEquals("Őznyom", WildlifeWorld.matchFor(w, "Láttam egy őznyomot a hóban.")?.nyom?.jel)
        assertEquals("Madártoll és köpet", WildlifeWorld.matchFor(w, "Mi ez a köpet a fa alatt?")?.nyom?.jel)
    }

    /** A nyom jellegzetes neve erősebb az állatnál: a „vaddisznó-túrás” a
     *  nyomot hozza, nem a vaddisznó lapját. */
    @Test
    fun nyomErosebbMintAllat() {
        val w = wildlife()!!
        val sel = WildlifeWorld.matchFor(w, "Mi ez a túrás az erdőben?")
        assertNotNull(sel)
        assertEquals("Vaddisznó-túrás", sel!!.nyom?.jel)
        assertNull(sel.allat)
    }

    @Test
    fun felismeresNyomokAltalanos() {
        val w = wildlife()!!
        val sel = WildlifeWorld.matchFor(w, "Milyen nyom ez a sárban?")
        assertNotNull(sel)
        assertTrue(sel!!.nyomok)
        assertNull(sel.nyom)
    }

    @Test
    fun felismeresTalalkozas() {
        val w = wildlife()!!
        assertTrue(WildlifeWorld.matchFor(w, "Találtam egy őzgidát, mit tegyek?")?.talalkozas == true)
        assertTrue(WildlifeWorld.matchFor(w, "Kiesett egy fióka a fészekből.")?.talalkozas == true)
        assertTrue(WildlifeWorld.matchFor(w, "Milyen állatok élnek errefelé?")?.talalkozas == true)
    }

    /** A találkozás elsőbbsége: sérült állatnál a találkozási szabályok a
     *  válasz magja, nem a faj lapja — a szabályok mondják meg, mi a teendő. */
    @Test
    fun talalkozasErosebbMintAllat() {
        val w = wildlife()!!
        val sel = WildlifeWorld.matchFor(w, "Sérült rókát láttam az út szélén.")
        assertNotNull(sel)
        assertTrue(sel!!.talalkozas)
        assertNull(sel.allat)
        val sel2 = WildlifeWorld.matchFor(w, "Megfoghatom a kisnyulat?")
        assertNotNull(sel2)
        assertTrue(sel2!!.talalkozas)
        assertNull(sel2.allat)
    }

    @Test
    fun nemElovilagKeresreNull() {
        val w = wildlife()!!
        assertNull(WildlifeWorld.matchFor(w, "Hány óra van?"))
        assertNull(WildlifeWorld.matchFor(w, "Mesélj egy mesét."))
        // A szakma-, a kert- és az erdő-doboz területe nem élővilág-kérdés.
        assertNull(WildlifeWorld.matchFor(w, "Csöpög a csap."))
        assertNull(WildlifeWorld.matchFor(w, "Mit vessek márciusban?"))
        assertNull(WildlifeWorld.matchFor(w, "Sárgulnak a paradicsom levelei."))
        assertNull(WildlifeWorld.matchFor(w, "Mi ez a fűz a parton?"))
        assertNull(WildlifeWorld.matchFor(w, ""))
    }

    /* ---------- A doboz csak élővilág-kérésre kerül a promptba ---------- */

    @Test
    fun promptCsakFuggoValasztasnal() {
        val w = wildlife()!!
        assertEquals("", WildlifeWorld.promptAddition(w, null))
        assertEquals("", WildlifeWorld.promptAddition(null, WildlifeWorld.Selection(talalkozas = true)))
        val borz = w.allatok.first { it.nev == "Borz" }
        val addition = WildlifeWorld.promptAddition(w, WildlifeWorld.Selection(allat = borz))
        assertTrue(addition.contains("Borz"))
        assertTrue(addition.contains(borz.felismeres))
        assertTrue(addition.contains("nem a gazda emléke"))
        // A biztonsági határ: minden ÁLLJ-tétel és a megállító utasítás.
        for (item in w.allj) {
            assertTrue("Hiányzó ÁLLJ-tétel a promptban: $item", addition.contains(item))
        }
        assertTrue(addition.contains("BIZTONSÁGI HATÁR"))
        assertTrue(addition.contains("NE adj ellenkező tanácsot"))
        // Részválasztás: az állat lapja mellé nem kerül be a madárhang-szakasz.
        assertFalse(addition.contains("Madárhang:"))
    }

    /**
     * A madárhang-szakasz az őszinte korlátot is a promptba teszi: offline
     * hangfelismerő modell nincs a társban, a biztos út a tanulás és a
     * Merlin Bird ID — a társ nem ígérhet hangfelismerést, amit nem tud.
     */
    @Test
    fun promptMadarhangKorlattal() {
        val w = wildlife()!!
        val addition = WildlifeWorld.promptAddition(w, WildlifeWorld.Selection(madarhang = true))
        assertTrue(addition.contains("offline"))
        assertTrue(addition.contains("nincs a társban"))
        assertTrue(addition.contains("Merlin Bird ID"))
        assertTrue(addition.contains(w.madarhang!!.tippek[0]))
        for (item in w.allj) {
            assertTrue("Hiányzó ÁLLJ-tétel a promptban: $item", addition.contains(item))
        }
    }

    @Test
    fun promptTalalkozasTartalom() {
        val w = wildlife()!!
        val addition = WildlifeWorld.promptAddition(w, WildlifeWorld.Selection(talalkozas = true))
        assertTrue(addition.contains(w.talalkozas[0]))
        assertTrue(addition.contains("vadmentő állomás"))
        for (item in w.allj) {
            assertTrue("Hiányzó ÁLLJ-tétel a promptban: $item", addition.contains(item))
        }
    }

    @Test
    fun promptNyomTartalom() {
        val w = wildlife()!!
        val turas = w.nyomok.first { it.jel == "Vaddisznó-túrás" }
        val addition = WildlifeWorld.promptAddition(w, WildlifeWorld.Selection(nyom = turas))
        assertTrue(addition.contains("Vaddisznó-túrás"))
        assertTrue(addition.contains(turas.leiras))
        // Egy nyom mellé nem kerül be az összes többi nyom leírása.
        assertFalse(addition.contains(w.nyomok.first { it.jel == "Borzvár" }.leiras))
        val osszes = WildlifeWorld.promptAddition(w, WildlifeWorld.Selection(nyomok = true))
        for (track in w.nyomok) {
            assertTrue("Hiányzó nyom a promptban: ${track.jel}", osszes.contains(track.jel))
        }
    }
}
