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
 * Erdő-doboz (ForestWorld): feldolgozás, a biztonsági őr (ÁLLJ-lista nélküli
 * erdőfájl nem kerülhet be), felismerés (fa, erdőtípus, gomba, határozás,
 * viselkedés) és a doboz promptba kerülésének feltételei — különös tekintettel
 * a gomba-útra: ehetőségi kérdésre a modul sosem ad ítéletet, a válasz mindig
 * a gombaszakértői ellenőrzés. A valódi assets/erdo.json-t is olvassa: ha
 * valaki elrontja a JSON-t, a darabszámokat vagy az ÁLLJ-listát, a teszt
 * jelez. A unit teszt munkakönyvtára az app/ mappa.
 */
class ForestWorldTest {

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

    private fun forest() = ForestWorld.parseForest(assetText("erdo.json"))

    /* ---------- Parse: a valódi fájl ---------- */

    @Test
    fun teljesFajlEppel() {
        val f = forest()
        assertNotNull(f)
        f!!
        assertTrue(f.taj.contains("Körmend"))
        assertEquals(13, f.fak.size)
        assertEquals("Kocsányos tölgy", f.fak.first().nev)
        assertEquals("Lucfenyő", f.fak.last().nev)
        for (tree in f.fak) {
            assertTrue(tree.level.isNotBlank())
            assertTrue(tree.kereg.isNotBlank())
            assertTrue(tree.termes.isNotBlank())
            assertTrue(tree.hol.isNotBlank())
        }
        assertEquals(4, f.erdoTipusok.size)
        assertEquals(6, f.viselkedes.size)
        assertNotNull(f.gombak)
        assertTrue(f.gombak!!.figyelmeztetes.contains("gombaszakértő"))
        assertEquals(4, f.gombak!!.veszelyesek.size)
        assertEquals("Gyilkos galóca", f.gombak!!.veszelyesek.first().nev)
        for (item in f.gombak!!.veszelyesek) {
            assertTrue(item.miertVeszelyes.isNotBlank())
            assertTrue(item.tanulsag.isNotBlank())
        }
        assertEquals(6, f.gombak!!.gyujtesiSzabalyok.size)
        assertNotNull(f.hatarozo)
        assertEquals(6, f.hatarozo!!.kerdesek.size)
        assertTrue(f.hatarozo!!.szabaly.contains("nem vonatkozik"))
        assertEquals(6, f.allj.size)
        assertTrue(f.allj.first().contains("SOHASEM AD ÍTÉLETET"))
        assertEquals(0, ForestWorld.droppedByGuard)
    }

    /** Őrteszt a nyers fájlon: az ÁLLJ-listának léteznie és nem üresnek kell
     *  lennie, az első szabálynak a gomba-ítélet tilalmát kell adnia, és a
     *  feldolgozás nem szűrheti ki a valódi fájlt. */
    @Test
    fun orzesAlljListaARawFajlban() {
        val raw = JSONObject(assetText("erdo.json"))
        val allj = raw.optJSONArray("allj")
        assertTrue("Az ÁLLJ-lista hiányzik vagy üres az erdo.json-ban", allj != null && allj.length() > 0)
        assertEquals(6, allj!!.length())
        assertTrue(allj.getString(0).contains("GOMBA EHETŐSÉGÉRŐL"))
        assertNotNull(forest())
        assertEquals(0, ForestWorld.droppedByGuard)
    }

    /* ---------- A biztonsági őr: ÁLLJ nélküli fájl kiesik ---------- */

    @Test
    fun alljNelkuliFajlKiesik() {
        val json = """{"taj":"Teszt","fak":[{"nev":"Bükk","level":"x","kereg":"y","termes":"z","hol":"w"}]}"""
        assertNull(ForestWorld.parseForest(json))
        assertEquals(1, ForestWorld.droppedByGuard)
    }

    @Test
    fun uresAlljListaKiesik() {
        val json = """{"taj":"Teszt","fak":[],"erdok":{"tipusok":[],"viselkedes":[]},"allj":[]}"""
        assertNull(ForestWorld.parseForest(json))
        assertEquals(1, ForestWorld.droppedByGuard)
    }

    /* ---------- Felismerés ---------- */

    @Test
    fun felismeresFa() {
        val f = forest()!!
        assertEquals("Bükk", ForestWorld.matchFor(f, "Hogy ismerem fel a bükköt?")?.fa?.nev)
        assertEquals("Vadgesztenye", ForestWorld.matchFor(f, "Milyen a vadgesztenye termése?")?.fa?.nev)
        assertEquals("Lucfenyő", ForestWorld.matchFor(f, "Melyik a lucfenyő toboza?")?.fa?.nev)
        // A rövid „fűz” nevet a külön tő fedi.
        assertEquals("Fehér fűz", ForestWorld.matchFor(f, "Mi ez a fűz a parton?")?.fa?.nev)
    }

    @Test
    fun felismeresErdoTipus() {
        val f = forest()!!
        val type = ForestWorld.matchFor(f, "Milyen a gyertyános-tölgyes tavasszal?")
        assertEquals("Gyertyános-tölgyes", type?.erdoTipus?.nev)
        // Az erdőtípus erősebb, mint a fa: nem a gyertyán lapját hozza.
        assertNull(type?.fa)
        assertEquals("Bükkös", ForestWorld.matchFor(f, "A bükkösben hűvös van.")?.erdoTipus?.nev)
    }

    @Test
    fun felismeresGomba() {
        val f = forest()!!
        assertTrue(ForestWorld.matchFor(f, "Láttam egy gyilkos galócát az erdőben.")?.gomba == true)
        assertTrue(ForestWorld.matchFor(f, "Mesélj a susulykákról.")?.gomba == true)
        assertTrue(ForestWorld.matchFor(f, "Ehető ez a gomba?")?.gomba == true)
    }

    /** A gomba-út elsőbbsége: a „milyen gomba” sosem mehet a fahatározóba,
     *  mert a határozókulcs gombára nem vonatkozik. */
    @Test
    fun gombaErosebbMintHatarozo() {
        val f = forest()!!
        val sel = ForestWorld.matchFor(f, "Milyen gomba ez, segíts meghatározni.")
        assertNotNull(sel)
        assertTrue(sel!!.gomba)
        assertFalse(sel.hatarozo)
    }

    @Test
    fun felismeresHatarozas() {
        val f = forest()!!
        val sel = ForestWorld.matchFor(f, "Milyen fa ez, segíts meghatározni.")
        assertNotNull(sel)
        assertTrue(sel!!.hatarozo)
        assertFalse(sel.gomba)
    }

    @Test
    fun felismeresViselkedes() {
        val f = forest()!!
        val sel = ForestWorld.matchFor(f, "Mire figyeljek az erdőben?")
        assertNotNull(sel)
        assertTrue(sel!!.viselkedes)
    }

    @Test
    fun nemErdoKeresreNull() {
        val f = forest()!!
        assertNull(ForestWorld.matchFor(f, "Hány óra van?"))
        assertNull(ForestWorld.matchFor(f, "Mesélj egy mesét."))
        // A szakma- és a kert-doboz területe nem erdei kérdés.
        assertNull(ForestWorld.matchFor(f, "Csöpög a csap."))
        assertNull(ForestWorld.matchFor(f, "Mit vessek márciusban?"))
        assertNull(ForestWorld.matchFor(f, "Sárgulnak a paradicsom levelei."))
        assertNull(ForestWorld.matchFor(f, ""))
    }

    /* ---------- A doboz csak erdei kérésre kerül a promptba ---------- */

    @Test
    fun promptCsakFuggoValasztasnal() {
        val f = forest()!!
        assertEquals("", ForestWorld.promptAddition(f, null))
        assertEquals("", ForestWorld.promptAddition(null, ForestWorld.Selection(viselkedes = true)))
        val bukk = f.fak.first { it.nev == "Bükk" }
        val addition = ForestWorld.promptAddition(f, ForestWorld.Selection(fa = bukk))
        assertTrue(addition.contains("Bükk"))
        assertTrue(addition.contains("Tojásdad"))
        assertTrue(addition.contains("nem a gazda emléke"))
        // A biztonsági határ: minden ÁLLJ-tétel és a megállító utasítás.
        for (item in f.allj) {
            assertTrue("Hiányzó ÁLLJ-tétel a promptban: $item", addition.contains(item))
        }
        assertTrue(addition.contains("BIZTONSÁGI HATÁR"))
        assertTrue(addition.contains("NE adj ellenkező tanácsot"))
        // Részválasztás: a fa lapja mellé nem kerül be a gombatananyag.
        assertFalse(addition.contains("Gombatananyag"))
    }

    /**
     * Viselkedésteszt a gomba-útra: ehetőségi kérdésre a prompt a teljes
     * gombatananyagot és az ÁLLJ-határt hozza, kifejezett ítélettilalommal —
     * a társ nem mondhatja meg, hogy a gomba ehető-e, a válasz mindig a
     * gombaszakértői ellenőrzés. A fahatározó kérdései ilyenkor nem
     * kerülhetnek be, mert a kulcs gombára nem vonatkozik.
     */
    @Test
    fun gombaEhetosegreNincsItelet() {
        val f = forest()!!
        val sel = ForestWorld.matchFor(f, "Ehető ez a gomba?")
        assertNotNull(sel)
        assertTrue(sel!!.gomba)
        val addition = ForestWorld.promptAddition(f, sel)
        // A tananyag egésze: figyelmeztetés, veszélyes fajok, gyűjtési szabályok.
        assertTrue(addition.contains(f.gombak!!.figyelmeztetes))
        for (item in f.gombak!!.veszelyesek) {
            assertTrue("Hiányzó veszélyes faj a promptban: ${item.nev}", addition.contains(item.nev))
        }
        assertTrue(addition.contains(f.gombak!!.gyujtesiSzabalyok[0]))
        // Az ítélettilalom: az első ÁLLJ-szabály és a külön utasítás is bent van.
        assertTrue(addition.contains("SOHASEM AD ÍTÉLETET"))
        assertTrue(addition.contains("GOMBAKÉRDÉSNÉL KÜLÖN SZABÁLY"))
        assertTrue(addition.contains("NE adj ítéletet"))
        assertTrue(addition.contains("gombaszakértő"))
        // A fahatározó kérdései nem kerülnek be gomba-kérésnél.
        assertFalse(addition.contains(f.hatarozo!!.kerdesek[0]))
    }

    @Test
    fun promptHatarozoTartalom() {
        val f = forest()!!
        val addition = ForestWorld.promptAddition(f, ForestWorld.Selection(hatarozo = true))
        assertTrue(addition.contains(f.hatarozo!!.kerdesek[0]))
        assertTrue(addition.contains("nem bizonyosság"))
        // A határozó szabálya kimondja: gombára a kulcs nem vonatkozik.
        assertTrue(addition.contains("Gombára a határozókulcs nem vonatkozik"))
    }

    @Test
    fun promptViselkedesTartalom() {
        val f = forest()!!
        val addition = ForestWorld.promptAddition(f, ForestWorld.Selection(viselkedes = true))
        assertTrue(addition.contains("Rába"))
        assertTrue(addition.contains(f.viselkedes[0]))
        for (item in f.allj) {
            assertTrue("Hiányzó ÁLLJ-tétel a promptban: $item", addition.contains(item))
        }
    }
}
