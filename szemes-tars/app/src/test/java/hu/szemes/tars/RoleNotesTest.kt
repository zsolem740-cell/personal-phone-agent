package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Szerep-jegyzetek (2. ciklus) tesztjei, kitalált nevekkel és példákkal. */
class RoleNotesTest {

    @Test
    fun mentesEsVisszaolvasasKorbejaras() {
        val notes = mapOf(
            RoleNotes.key("Péter") to RoleNote("bolcs", "nyugodtan, kevés viccel", "sakk", "politika"),
            RoleNotes.key("Réka") to RoleNote("vagany", "pörgősen, haverkodva"),
        )
        val (parsed, error) = RoleNotes.parse(RoleNotes.serialize(notes))
        assertFalse(error)
        assertEquals(2, parsed.size)
        assertEquals("bolcs", parsed[RoleNotes.key("Péter")]?.mod)
        assertEquals("nyugodtan, kevés viccel", parsed[RoleNotes.key("peter")]?.hangnem)
        assertEquals("pörgősen, haverkodva", parsed[RoleNotes.key("REKA")]?.hangnem)
    }

    @Test
    fun serultFajlUresAllapot() {
        val (parsed, error) = RoleNotes.parse("ez nem json")
        assertTrue(parsed.isEmpty())
        assertTrue(error)
    }

    @Test
    fun ervenyesitesModEsHosszak() {
        val note = RoleNotes.normalized(
            RoleNote("ismeretlen-mod", "x".repeat(500), "y".repeat(500), "z".repeat(500))
        )!!
        assertEquals(RoleNotes.MOD_AUTO, note.mod)
        assertEquals(RoleNotes.MAX_HANGNEM, note.hangnem.length)
        assertEquals(RoleNotes.MAX_ERDEKLODES, note.erdeklodes.length)
        assertEquals(RoleNotes.MAX_KERULENDO, note.kerulendo.length)
    }

    @Test
    fun uresJegyzetNemTarolodik() {
        assertNull(RoleNotes.normalized(RoleNote()))
        val (parsed, _) = RoleNotes.parse(
            RoleNotes.serialize(mapOf(RoleNotes.key("Péter") to RoleNote()))
        )
        assertTrue(parsed.isEmpty())
    }

    @Test
    fun promptCsakAktualisBeszelo() {
        val notes = mapOf(
            RoleNotes.key("Péter") to RoleNote("bolcs", "nyugodtan válaszolj neki"),
            RoleNotes.key("Réka") to RoleNote("vagany", "viccesen válaszolj neki"),
        )
        val peter = RoleNotes.promptText("Péter", notes, enabled = true)
        assertTrue(peter.contains("nyugodtan válaszolj neki"))
        assertFalse(peter.contains("viccesen"))
        // Beszélőváltás után az új beszélő jegyzete érvényes.
        val reka = RoleNotes.promptText("Réka", notes, enabled = true)
        assertTrue(reka.contains("viccesen válaszolj neki"))
        assertFalse(reka.contains("nyugodtan"))
    }

    @Test
    fun promptKeretEsEgeszMezok() {
        val notes = mapOf(
            RoleNotes.key("Péter") to RoleNote(
                "bolcs", "a".repeat(RoleNotes.MAX_HANGNEM),
                "b".repeat(RoleNotes.MAX_ERDEKLODES), "c".repeat(RoleNotes.MAX_KERULENDO),
            )
        )
        val text = RoleNotes.promptText("Péter", notes, enabled = true)
        assertTrue(text.length <= RoleNotes.PROMPT_MAX_CHARS)
        // Egész mezők maradnak ki, szó közepén nincs csonkítás.
        assertFalse(text.contains("b".repeat(10)) && !text.contains("b".repeat(RoleNotes.MAX_ERDEKLODES)))
        assertFalse(text.contains("c".repeat(10)) && !text.contains("c".repeat(RoleNotes.MAX_KERULENDO)))
    }

    @Test
    fun fokapcsoloKiEsIsmeretlenBeszelo() {
        val notes = mapOf(RoleNotes.key("Péter") to RoleNote("bolcs", "nyugodtan"))
        assertEquals("", RoleNotes.promptText("Péter", notes, enabled = false))
        assertEquals("", RoleNotes.promptText("Vendég", notes, enabled = true))
        assertNull(RoleNotes.noteFor("Vendég", notes))
    }

    @Test
    fun ellenpontSzabalyErosebbAJegyzetnel() {
        val notes = mapOf(RoleNotes.key("Péter") to RoleNote("vagany", "mindig bólogass neki"))
        val text = RoleNotes.promptText("Péter", notes, enabled = true)
        assertTrue(text.contains("ellenpont"))
        assertTrue(text.contains("erősebb"))
        assertTrue(text.contains("nem kötelező"))
    }
}
