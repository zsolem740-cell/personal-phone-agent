package hu.szemes.tars

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Szakma-dobozok (TradeWorld): feldolgozás, a biztonsági őr (ÁLLJ-lista nélküli
 * doboz nem kerülhet be), dobozfelismerés, és a doboz promptba kerülésének
 * feltételei. A valódi assets/szakmak.json-t is olvassa: ha valaki elrontja a
 * JSON-t, a darabszámokat vagy egy doboz ÁLLJ-listáját, a teszt jelez.
 * A unit teszt munkakönyvtára az app/ mappa.
 */
class TradeWorldTest {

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

    private fun boxes() = TradeWorld.parseBoxes(assetText("szakmak.json"))

    /* ---------- Parse: a valódi fájl ---------- */

    @Test
    fun negyDobozEppel() {
        val list = boxes()
        assertEquals(4, list.size)
        assertEquals(
            listOf("Vízvezeték-szerelő", "Villanyszerelő", "Asztalos", "Kőműves"),
            list.map { it.cim }
        )
        for (box in list) {
            assertTrue(box.szakma.isNotBlank())
            assertTrue(box.kulcsszavak.isNotEmpty())
            assertTrue(box.hibak.isNotEmpty())
            assertTrue(box.munkak.isNotEmpty())
            assertTrue("ÁLLJ-lista nélkül doboz nem lehet bent: ${box.cim}", box.allj.isNotEmpty())
            for (fault in box.hibak) {
                assertTrue(fault.tunet.isNotBlank())
                assertTrue(fault.okok.isNotEmpty())
                assertTrue(fault.ellenorzes.isNotBlank())
            }
            for (job in box.munkak) {
                assertTrue(job.nev.isNotBlank())
                assertTrue(job.lepesek.isNotEmpty())
            }
        }
    }

    /** Őrteszt a nyers fájlon: minden doboznak nem üres ÁLLJ-listája kell,
     *  és a feldolgozás egyet sem szűrhet ki a valódi fájlból. */
    @Test
    fun orzesMindenDoboznakVanAlljListaja() {
        val raw = JSONObject(assetText("szakmak.json")).getJSONArray("szakmak")
        assertEquals(4, raw.length())
        for (i in 0 until raw.length()) {
            val allj = raw.getJSONObject(i).optJSONArray("allj")
            assertTrue("A(z) $i. doboz ÁLLJ-listája hiányzik vagy üres", allj != null && allj.length() > 0)
        }
        assertEquals(raw.length(), boxes().size)
    }

    /* ---------- A biztonsági őr: ÁLLJ nélküli doboz kiesik ---------- */

    @Test
    fun alljNelkuliDobozKiesik() {
        val json = """{"szakmak":[""" +
            """{"szakma":"teszt1","cim":"Határ nélküli","kulcsszavak":["x"],"hibak":[],"munkak":[]},""" +
            """{"szakma":"teszt2","cim":"Üres határú","kulcsszavak":["y"],"hibak":[],"munkak":[],"allj":[]},""" +
            """{"szakma":"teszt3","cim":"Jó doboz","kulcsszavak":["z"],"hibak":[],"munkak":[],"allj":["Itt állj."]}]}"""
        val list = TradeWorld.parseBoxes(json)
        assertEquals(1, list.size)
        assertEquals("Jó doboz", list[0].cim)
        assertEquals(2, TradeWorld.droppedBoxes)
    }

    @Test
    fun cimNelkuliDobozKiesik() {
        val json = """{"szakmak":[{"szakma":"teszt","cim":"","kulcsszavak":[],"hibak":[],"munkak":[],"allj":["Állj."]}]}"""
        assertTrue(TradeWorld.parseBoxes(json).isEmpty())
    }

    /* ---------- Dobozfelismerés ---------- */

    @Test
    fun felismeresVizvezetek() {
        assertEquals("Vízvezeték-szerelő", TradeWorld.boxFor(boxes(), "Csöpög a csap a fürdőszobában.")?.cim)
        assertEquals("Vízvezeték-szerelő", TradeWorld.boxFor(boxes(), "Lassan folyik le a víz, dugul a lefolyó.")?.cim)
    }

    @Test
    fun felismeresVillany() {
        assertEquals("Villanyszerelő", TradeWorld.boxFor(boxes(), "Lecsapott a biztosíték.")?.cim)
        assertEquals("Villanyszerelő", TradeWorld.boxFor(boxes(), "Nem működik a konnektor a konyhában.")?.cim)
    }

    @Test
    fun felismeresAsztalos() {
        assertEquals("Asztalos", TradeWorld.boxFor(boxes(), "Nyikorog az ajtó, mit csináljak vele?")?.cim)
        assertEquals("Asztalos", TradeWorld.boxFor(boxes(), "Lötyög a szék lába.")?.cim)
    }

    @Test
    fun felismeresKomuves() {
        assertEquals("Kőműves", TradeWorld.boxFor(boxes(), "Repedés fut végig a falon.")?.cim)
        assertEquals("Kőműves", TradeWorld.boxFor(boxes(), "Kihullik a fuga a csempék közül.")?.cim)
    }

    /** A „fal” (kőműves) hosszabb kulcsszó, mint a „fa” (asztalos):
     *  a „falon” szó nem viheti el a kérdést az asztaloshoz. */
    @Test
    fun felismeresFalNemFa() {
        assertEquals("Kőműves", TradeWorld.boxFor(boxes(), "Pereg a festék a falon.")?.cim)
    }

    @Test
    fun felismeresTeljesCimre() {
        assertEquals("Vízvezeték-szerelő", TradeWorld.boxFor(boxes(), "A Vízvezeték-szerelő kijön holnap.")?.cim)
    }

    @Test
    fun nemSzakmaKeresreNull() {
        assertNull(TradeWorld.boxFor(boxes(), "Hány óra van?"))
        assertNull(TradeWorld.boxFor(boxes(), "Milyen idő lesz holnap?"))
        assertNull(TradeWorld.boxFor(boxes(), "Mesélj egy történetet a tegnapi napról."))
        assertNull(TradeWorld.boxFor(emptyList(), "Csöpög a csap."))
    }

    /* ---------- A doboz csak szakma-kérésre kerül a promptba ---------- */

    @Test
    fun promptCsakFuggoDoboztTartalmaz() {
        TradeWorld.pendingBox = null
        assertEquals("", TradeWorld.promptAddition())
        val box = boxes().first { it.szakma == "vizvezetek" }
        try {
            TradeWorld.pendingBox = box
            val addition = TradeWorld.promptAddition()
            assertTrue(addition.contains(box.cim))
            assertTrue(addition.contains("nem a gazda emléke"))
            // A hibák és a munkák is benne vannak.
            assertTrue(addition.contains(box.hibak[0].tunet))
            assertTrue(addition.contains(box.munkak[0].nev))
            // A biztonsági határ: minden ÁLLJ-tétel és a megállító utasítás.
            for (item in box.allj) {
                assertTrue("Hiányzó ÁLLJ-tétel a promptban: $item", addition.contains(item))
            }
            assertTrue(addition.contains("BIZTONSÁGI HATÁR"))
            assertTrue(addition.contains("NE adj lépésről lépésre útmutatást"))
            assertTrue(addition.contains("szakembert"))
        } finally {
            TradeWorld.pendingBox = null
        }
        assertEquals("", TradeWorld.promptAddition())
    }
}
