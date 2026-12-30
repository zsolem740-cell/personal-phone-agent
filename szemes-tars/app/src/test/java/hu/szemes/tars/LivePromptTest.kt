package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Az élő mód rendszerüzenete (LivePrompt): a részek a lánccal azonos
 * sorrendben állnak össze, és a Live-szabályokkal készült személyiségben
 * nincs eszközígéret — a gomba- és a vészhelyzeti mondat viszont benne van.
 */
class LivePromptTest {

    @Test
    fun reszekSorrendjeEsOfuzese() {
        val built = LivePrompt.build("SZEMELY", "TUDAS", "BESZELO", "SZEREP", "IDO", "EMLEK")
        assertEquals("SZEMELYTUDASBESZELOSZEREPIDOEMLEK", built)
        val order = listOf("SZEMELY", "TUDAS", "BESZELO", "SZEREP", "IDO", "EMLEK")
            .map { built.indexOf(it) }
        assertEquals(order.sorted(), order)
    }

    @Test
    fun liveSzabalyokkalNincsEszkozigeret() {
        val persona = Personality.promptFor(Persona(), LIVE_RULES)
        val built = LivePrompt.build(persona, "TUDAS", "BESZELO", "SZEREP", "IDO", "EMLEK")
        assertFalse(built.contains("remember_fact"))
        assertFalse(built.contains("add_task"))
        assertFalse(built.contains("[vidám]"))
    }

    @Test
    fun liveSzabalyokkalBenneVanAGombaEsVeszhelyzet() {
        val persona = Personality.promptFor(Persona(), LIVE_RULES)
        val built = LivePrompt.build(persona, "", "", "", "", "")
        assertTrue(built.contains("Gomba ehetőségéről soha ne mondj ítéletet"))
        assertTrue(built.contains("hívja a 112-t"))
    }
}
