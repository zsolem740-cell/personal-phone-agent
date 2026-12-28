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
 * Mesevilág és dalbank (TaleWorld): parse, mese- és dalválasztás, dallamadatok
 * érvényessége, és a mese-mag promptba kerülésének feltételei. A valódi
 * assets/mesek.json-t és assets/dalok.json-t is olvassa: ha valaki elrontja
 * a JSON-t vagy a darabszámokat, a teszt jelez.
 * A unit teszt munkakönyvtára az app/ mappa.
 */
class TaleWorldTest {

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

    private fun tales() = TaleWorld.parseTales(assetText("mesek.json"))
    private fun songs() = TaleWorld.parseSongs(assetText("dalok.json"))

    /* ---------- Parse: a valódi fájlok ---------- */

    @Test
    fun nyolcMeseEppel() {
        val list = tales()
        assertEquals(8, list.size)
        for (tale in list) {
            assertTrue(tale.cim.isNotBlank())
            assertTrue(tale.mag.isNotBlank())
            assertTrue(tale.tanulsag.isNotBlank())
            assertTrue(tale.mod in setOf("jatekos", "bolcs", "vagany", "komoly"))
            assertTrue(tale.tipus.isNotBlank())
        }
    }

    @Test
    fun otDalErvenyesDallammal() {
        val list = songs()
        assertEquals(5, list.size)
        for (song in list) {
            assertTrue(song.cim.isNotBlank())
            assertTrue(song.szoveg.isNotBlank())
            assertTrue(song.dallam.isNotEmpty())
            assertTrue(song.tempo in 40..200)
            for (note in song.dallam) {
                assertTrue("Érvénytelen hang: $note", TaleWorld.isValidNote(note.degree, note.beats))
            }
        }
    }

    /* ---------- Parse: hibás adatok kiszűrése ---------- */

    @Test
    fun hibasHangokKimaradnak() {
        val json = """{"dalok":[{"cim":"Teszt dal","szoveg":"Sor egy.\nSor kettő.","tempo":90,"mod":"jatekos",""" +
            """"dallam_tervezet":[[5,1],[8,1],[3,0],["x",1],[1,2]]}]}"""
        val list = TaleWorld.parseSongs(json)
        assertEquals(1, list.size)
        assertEquals(listOf("5", "1"), list[0].dallam.map { it.degree })
    }

    @Test
    fun dallamNelkuliDalKimarad() {
        val json = """{"dalok":[{"cim":"Néma dal","szoveg":"Szöveg.","tempo":90,"mod":"jatekos","dallam_tervezet":[[9,1]]}]}"""
        assertTrue(TaleWorld.parseSongs(json).isEmpty())
    }

    @Test
    fun uresCimuMeseKimarad() {
        val json = """{"mesek":[{"cim":"","mag":"Van mag.","tanulsag":"T.","mod":"jatekos","tipus":"trefas"},""" +
            """{"cim":"Jó mese","mag":"Van mag.","tanulsag":"T.","mod":"bolcs","tipus":"eszproba"}]}"""
        val list = TaleWorld.parseTales(json)
        assertEquals(1, list.size)
        assertEquals("Jó mese", list[0].cim)
    }

    @Test
    fun hangfokErvenyesseg() {
        assertTrue(TaleWorld.isValidNote("5", 1.0))
        assertTrue(TaleWorld.isValidNote("1'", 0.5))
        assertTrue(TaleWorld.isValidNote("3_", 2.0))
        assertFalse(TaleWorld.isValidNote("8", 1.0))
        assertFalse(TaleWorld.isValidNote("0", 1.0))
        assertFalse(TaleWorld.isValidNote("12", 1.0))
        assertFalse(TaleWorld.isValidNote("", 1.0))
        assertFalse(TaleWorld.isValidNote("5", 0.0))
        assertFalse(TaleWorld.isValidNote("5", -1.0))
    }

    /* ---------- Meseválasztás ---------- */

    @Test
    fun meseTeljesCimre() {
        val tale = TaleWorld.taleFor(tales(), "Meséld el A kis gömböc című mesét!") { 0 }
        assertEquals("A kis gömböc", tale?.cim)
    }

    @Test
    fun meseToredekreKulcsszoval() {
        val tale = TaleWorld.taleFor(tales(), "Mesélj a kiskakasról!") { 0 }
        assertEquals("A kiskakas gyémánt félkrajcárja", tale?.cim)
    }

    /** Claude PR #54-es átnézése: a cím-töredékhez a „mese” főnév is elég
     *  kulcsszónak — a „Mondd el a gömböcös mesét!” a gömböc meséjét hozza,
     *  nem véletlen mesét. */
    @Test
    fun meseToredekreFonevvel() {
        val tale = TaleWorld.taleFor(tales(), "Mondd el a gömböcös mesét!") { 0 }
        assertEquals("A kis gömböc", tale?.cim)
    }

    /** Claude PR #54-es átnézése: a „mesélsz” kérő alak visszakerült —
     *  megnevezett téma nélkül mesét indít, más témával nem. */
    @Test
    fun meseMeselszKeroAlakra() {
        assertNotNull(TaleWorld.taleFor(tales(), "Mesélsz nekem?") { 0 })
        assertNull(TaleWorld.taleFor(tales(), "Mesélsz a munkádról?") { 0 })
    }

    @Test
    fun meseAltalanosKeresre() {
        val tale = TaleWorld.taleFor(tales(), "Mondj egy mesét!") { 2 }
        assertEquals(tales()[2].cim, tale?.cim)
    }

    @Test
    fun nemMeseKeresreNull() {
        assertNull(TaleWorld.taleFor(tales(), "Hány óra van?") { 0 })
        assertNull(TaleWorld.taleFor(tales(), "Mi a véleményed a fociról?") { 0 })
        // Töredék önmagában, mesekulcsszó nélkül nem indít mesét.
        assertNull(TaleWorld.taleFor(tales(), "A paszuly felkúszott a kerítésre.") { 0 })
    }

    /** A korrekció szabálya: mese csak a „mese” főnévre vagy kérő alakra
     *  indul, szó elején — a szó belseji részlet nem kérés. */
    @Test
    fun meseNemIndulReszletszora() {
        // Az „elmeselem” részlete nem mesekérés: nem meséről van szó.
        assertNull(TaleWorld.taleFor(tales(), "Elmesélem, mi történt ma.") { 0 })
        // A „Mesélj a munkádról” sem az: a kérő alak más témáról szól.
        assertNull(TaleWorld.taleFor(tales(), "Mesélj a munkádról") { 0 })
    }

    @Test
    fun uresMeseListaNull() {
        assertNull(TaleWorld.taleFor(emptyList(), "Mondj egy mesét!") { 0 })
    }

    /* ---------- Dalválasztás ---------- */

    @Test
    fun dalTeljesCimre() {
        val song = TaleWorld.songFor(songs(), "Énekeld el: A csitári hegyek alatt") { 0 }
        assertEquals("A csitári hegyek alatt", song?.cim)
    }

    @Test
    fun dalToredekreKulcsszoval() {
        val song = TaleWorld.songFor(songs(), "Énekeld a tavaszi szelet!") { 0 }
        assertEquals("Tavaszi szél vizet áraszt", song?.cim)
    }

    @Test
    fun dalAltalanosKeresre() {
        val song = TaleWorld.songFor(songs(), "Énekelj valamit!") { 4 }
        assertEquals(songs()[4].cim, song?.cim)
    }

    @Test
    fun nemDalKeresreNull() {
        assertNull(TaleWorld.songFor(songs(), "Milyen az időjárás?") { 0 })
        assertNull(TaleWorld.songFor(songs(), "Szeretem a dalokat.") { 0 })
        assertNull(TaleWorld.songFor(emptyList(), "Énekelj!") { 0 })
    }

    /** A korrekció szabálya: dal csak kérő alakra indul, szó elején — a
     *  régi részletszavas szabály az „oldalt” és a „szandált” szavakra is
     *  dalt adott (a „dalt” részlet miatt), és a leíró „énekel” is dalnak
     *  számított. A dalpróbának a songFor hívást magát kell ellenőriznie,
     *  mert a MainActivity ezzel az előellenőrzéssel dönt. */
    @Test
    fun dalNemIndulReszletszora() {
        assertNull(TaleWorld.songFor(songs(), "Fordíts egy oldalt a könyvben.") { 0 })
        assertNull(TaleWorld.songFor(songs(), "Vettem egy szandált.") { 0 })
        assertNull(TaleWorld.songFor(songs(), "Hogy énekel a fülemüle?") { 0 })
    }

    /* ---------- Mese-dalbetét párosítás ---------- */

    @Test
    fun parositasKomolyMesehez() {
        val tale = tales().first { it.mod == "komoly" }
        assertEquals("Kis kece lányom", TaleWorld.songForTale(songs(), tale)?.cim)
    }

    @Test
    fun parositasJatekosMesehez() {
        val tale = tales().first { it.mod == "jatekos" }
        assertEquals("Bújj, bújj, zöld ág", TaleWorld.songForTale(songs(), tale)?.cim)
    }

    @Test
    fun parositasMasModhozNincs() {
        val list = tales()
        assertNull(TaleWorld.songForTale(songs(), list.first { it.mod == "vagany" }))
        assertNull(TaleWorld.songForTale(songs(), list.first { it.mod == "bolcs" }))
    }

    @Test
    fun parositasHianyzoDalhozNull() {
        val tale = tales().first { it.mod == "komoly" }
        assertNull(TaleWorld.songForTale(emptyList(), tale))
    }

    @Test
    fun dalbetetElsoSorai() {
        val song = songs().first { it.cim == "Kis kece lányom" }
        assertEquals(
            listOf(
                "Kis kece lányom, fehér a gyócsod,",
                "kérettelek, babám, sokszor, de nem adtál csókot."
            ),
            TaleWorld.interludeLines(song)
        )
    }

    /* ---------- A mese-mag csak mesekérésre kerül a promptba ---------- */

    @Test
    fun promptCsakFuggoMesetTartalmaz() {
        // Alapállapot: nincs függő mese, a kiegészítés üres.
        TaleWorld.pendingTale = null
        assertEquals("", TaleWorld.promptAddition())
        val tale = tales().first()
        try {
            TaleWorld.pendingTale = tale
            val addition = TaleWorld.promptAddition()
            assertTrue(addition.contains(tale.cim))
            assertTrue(addition.contains(tale.mag))
            assertTrue(addition.contains("kitalált mese"))
        } finally {
            TaleWorld.pendingTale = null
        }
        assertEquals("", TaleWorld.promptAddition())
    }

    @Test
    fun meseModCimAlapjan() {
        val list = tales()
        assertEquals("komoly", TaleWorld.taleModFor(list, "Elmeséltem: Fehérlófia története."))
        assertEquals("jatekos", TaleWorld.taleModFor(list, "A kis gömböc kipukkadt."))
        assertNull(TaleWorld.taleModFor(list, "Ma szép idő van."))
    }
}
