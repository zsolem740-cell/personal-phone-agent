package hu.szemes.tars

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Kert-doboz (GardenWorld): feldolgozás, a biztonsági őr (ÁLLJ-lista nélküli
 * kertfájl nem kerülhet be), felismerés (hónap, növény, probléma, határozás)
 * és a doboz promptba kerülésének feltételei. A valódi assets/kert.json-t is
 * olvassa: ha valaki elrontja a JSON-t, a darabszámokat vagy az ÁLLJ-listát,
 * a teszt jelez. A unit teszt munkakönyvtára az app/ mappa.
 */
class GardenWorldTest {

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

    private fun garden() = GardenWorld.parseGarden(assetText("kert.json"))

    /* ---------- Parse: a valódi fájl ---------- */

    @Test
    fun teljesFajlEppel() {
        val g = garden()
        assertNotNull(g)
        g!!
        assertTrue(g.klima.contains("Körmend"))
        assertEquals(12, g.naptar.size)
        assertEquals(
            listOf(
                "február", "március", "április", "május", "június", "július",
                "augusztus", "szeptember", "október", "november", "december", "január"
            ),
            g.naptar.map { it.honap }
        )
        for (month in g.naptar) assertTrue(month.teendok.isNotEmpty())
        assertEquals(8, g.gondozas.size)
        for (sheet in g.gondozas) {
            assertTrue(sheet.noveny.isNotBlank())
            assertTrue(sheet.viz.isNotBlank())
        }
        assertEquals(7, g.problemak.size)
        for (problem in g.problemak) {
            assertTrue(problem.tunet.isNotBlank())
            assertTrue(problem.okok.isNotEmpty())
            assertTrue(problem.elsoLepes.isNotBlank())
        }
        assertNotNull(g.hatarozo)
        assertEquals(6, g.hatarozo!!.kerdesek.size)
        assertTrue(g.hatarozo!!.szabaly.isNotBlank())
        assertEquals(5, g.allj.size)
        assertEquals(0, GardenWorld.droppedByGuard)
    }

    /** Őrteszt a nyers fájlon: az ÁLLJ-listának léteznie és nem üresnek kell
     *  lennie, és a feldolgozás nem szűrheti ki a valódi fájlt. */
    @Test
    fun orzesAlljListaARawFajlban() {
        val raw = JSONObject(assetText("kert.json"))
        val allj = raw.optJSONArray("allj")
        assertTrue("Az ÁLLJ-lista hiányzik vagy üres a kert.json-ban", allj != null && allj.length() > 0)
        assertEquals(5, allj!!.length())
        assertNotNull(garden())
        assertEquals(0, GardenWorld.droppedByGuard)
    }

    /* ---------- A biztonsági őr: ÁLLJ nélküli fájl kiesik ---------- */

    @Test
    fun alljNelkuliFajlKiesik() {
        val json = """{"klima":"Teszt","naptar":[{"honap":"május","teendok":["Vetés."]}],""" +
            """"gondozas":[],"problemak":[],"hatarozo":null}"""
        assertNull(GardenWorld.parseGarden(json))
        assertEquals(1, GardenWorld.droppedByGuard)
    }

    @Test
    fun uresAlljListaKiesik() {
        val json = """{"klima":"Teszt","naptar":[],"gondozas":[],"problemak":[],"allj":[]}"""
        assertNull(GardenWorld.parseGarden(json))
        assertEquals(1, GardenWorld.droppedByGuard)
    }

    /* ---------- Felismerés ---------- */

    @Test
    fun felismeresHonap() {
        val g = garden()!!
        assertEquals("március", GardenWorld.matchFor(g, "Mit vessek márciusban?")?.honap?.honap)
        assertEquals("május", GardenWorld.matchFor(g, "Mit kell csinálni májusban a kertben?")?.honap?.honap)
        assertEquals("október", GardenWorld.matchFor(g, "Októberben mit ültessek?")?.honap?.honap)
    }

    @Test
    fun felismeresNoveny() {
        val g = garden()!!
        assertEquals("Paradicsom", GardenWorld.matchFor(g, "Hogyan gondozzam a paradicsomot?")?.gondozas?.noveny)
        assertEquals("Uborka", GardenWorld.matchFor(g, "Milyen gyakran öntözzem az uborkát?")?.gondozas?.noveny)
        // Az összetett fűszerlap tagonként is felismerhető.
        val fuszerek = GardenWorld.matchFor(g, "Mikor tehetem ki a bazsalikomot?")?.gondozas
        assertNotNull(fuszerek)
        assertTrue(fuszerek!!.noveny.contains("bazsalikom"))
    }

    @Test
    fun felismeresProblema() {
        val g = garden()!!
        assertTrue(
            GardenWorld.matchFor(g, "Sárgulnak a levelek, mi lehet a baj?")?.problema?.tunet
                ?.startsWith("Sárgulnak") == true
        )
        assertTrue(
            GardenWorld.matchFor(g, "Megjelentek a levéltetvek a rózsán.")?.problema?.tunet
                ?.startsWith("Levéltetvek") == true
        )
        // A probléma erősebb, mint a növény: a lisztharmatos uborka a problémát
        // hozza, nem az uborka gondozási lapját.
        val lisztharmat = GardenWorld.matchFor(g, "Fehér, lisztes bevonat van az uborka levelén.")
        assertNotNull(lisztharmat?.problema)
        assertTrue(lisztharmat!!.problema!!.tunet.contains("lisztharmat"))
        assertNull(lisztharmat.gondozas)
    }

    @Test
    fun felismeresHatarozas() {
        val g = garden()!!
        val sel = GardenWorld.matchFor(g, "Milyen növény ez, segíts meghatározni.")
        assertNotNull(sel)
        assertTrue(sel!!.hatarozo)
    }

    @Test
    fun felismeresAltalanosKert() {
        val g = garden()!!
        val sel = GardenWorld.matchFor(g, "Mit vessek most a kertbe?")
        assertNotNull(sel)
        assertTrue(sel!!.teljesNaptar)
        assertNull(sel.honap)
    }

    @Test
    fun nemKertKeresreNull() {
        val g = garden()!!
        assertNull(GardenWorld.matchFor(g, "Hány óra van?"))
        assertNull(GardenWorld.matchFor(g, "Milyen idő lesz holnap?"))
        assertNull(GardenWorld.matchFor(g, "Mesélj egy történetet a tegnapi napról."))
        // A szakma-doboz területe nem kerti kérdés.
        assertNull(GardenWorld.matchFor(g, "Csöpög a csap."))
        assertNull(GardenWorld.matchFor(g, ""))
    }

    /* ---------- A doboz csak kerti kérésre kerül a promptba ---------- */

    @Test
    fun promptCsakFuggoValasztasnal() {
        val g = garden()!!
        assertEquals("", GardenWorld.promptAddition(g, null))
        assertEquals("", GardenWorld.promptAddition(null, GardenWorld.Selection(teljesNaptar = true)))
        val month = g.naptar.first { it.honap == "március" }
        val addition = GardenWorld.promptAddition(g, GardenWorld.Selection(honap = month))
        assertTrue(addition.contains("Körmend"))
        assertTrue(addition.contains("március"))
        assertTrue(addition.contains(month.teendok[0]))
        assertTrue(addition.contains("nem a gazda emléke"))
        // A biztonsági határ: minden ÁLLJ-tétel és a megállító utasítás.
        for (item in g.allj) {
            assertTrue("Hiányzó ÁLLJ-tétel a promptban: $item", addition.contains(item))
        }
        assertTrue(addition.contains("BIZTONSÁGI HATÁR"))
        assertTrue(addition.contains("NE adj ellenkező tanácsot"))
    }

    @Test
    fun promptProblemaTartalom() {
        val g = garden()!!
        val problem = g.problemak.first { it.tunet.startsWith("Sárgulnak") }
        val addition = GardenWorld.promptAddition(g, GardenWorld.Selection(problema = problem))
        assertTrue(addition.contains(problem.tunet))
        assertTrue(addition.contains(problem.okok[0]))
        assertTrue(addition.contains(problem.elsoLepes))
    }

    @Test
    fun promptHatarozoTartalom() {
        val g = garden()!!
        val addition = GardenWorld.promptAddition(g, GardenWorld.Selection(hatarozo = true))
        assertTrue(addition.contains(g.hatarozo!!.kerdesek[0]))
        assertTrue(addition.contains("nem bizonyosság"))
        // A gombahatározás kizárása az ÁLLJ-listából is bekerül.
        assertTrue(addition.contains("nem ad gombahatározást"))
    }
}
