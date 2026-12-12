package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Life Core tesztek: a régi és az új működés összehasonlítása.
 * A „régi” függvények a refaktor előtti MainActivity-logika pontos másai;
 * minden bemenet-kombinációra ugyanazt kell adniuk, mint az új LifeEngine.
 */
class LifeEngineTest {

    // A régi effMood-sorrend a képernyőről, változtatás nélkül.
    private fun oldEffMood(uiMood: Mood, smiling: Boolean, flash: Mood?, sleepy: Boolean): Mood = when {
        uiMood != Mood.NEUTRAL -> uiMood
        smiling -> Mood.HAPPY
        flash != null -> flash
        sleepy -> Mood.SLEEPY
        else -> Mood.NEUTRAL
    }

    // A régi tétlen-feltétel: if (!alive || ui.mood != NEUTRAL || gaze != null || sleepy) return
    private fun oldIdleAllowed(alive: Boolean, uiMood: Mood, faceVisible: Boolean, sleepy: Boolean): Boolean =
        !(!alive || uiMood != Mood.NEUTRAL || faceVisible || sleepy)

    @Test
    fun arcHangulatMindenKombinaciobanEgyezikARegivel() {
        val flashes = listOf<Mood?>(null, Mood.SURPRISED, Mood.WINK, Mood.HAPPY, Mood.THINKING)
        for (ui in Mood.values()) for (smiling in listOf(false, true)) for (flash in flashes) for (sleepy in listOf(false, true)) {
            assertEquals(
                "ui=$ui smiling=$smiling flash=$flash sleepy=$sleepy",
                oldEffMood(ui, smiling, flash, sleepy),
                LifeEngine.resolveFaceMood(ui, smiling, flash, sleepy),
            )
        }
    }

    @Test
    fun tetlenFeltetelMindenKombinaciobanEgyezikARegivel() {
        for (alive in listOf(false, true)) for (ui in Mood.values()) for (face in listOf(false, true)) for (sleepy in listOf(false, true)) {
            assertEquals(
                "alive=$alive ui=$ui face=$face sleepy=$sleepy",
                oldIdleAllowed(alive, ui, face, sleepy),
                LifeEngine.idleAllowed(alive, ui, face, sleepy),
            )
        }
    }

    @Test
    fun beszelgetesKozbenNincsTetlenMozgas() {
        for (ui in listOf(Mood.LISTENING, Mood.THINKING, Mood.SPEAKING)) {
            assertFalse(LifeEngine.idleAllowed(alive = true, uiMood = ui, faceVisible = false, sleepy = false))
            assertFalse(LifeEngine.sleepyAllowed(ui, faceVisible = false))
        }
    }

    @Test
    fun prioritasAlacsonyabbNemIrjaFelulAMagasabbat() {
        val e = LifeEngine()
        assertTrue(e.request(LifeEngine.State.SPEAKING, LifeEngine.Source.CONVERSATION))
        assertFalse(e.request(LifeEngine.State.EXPRESSING, LifeEngine.Source.IDLE_LOGIC))
        assertFalse(e.request(LifeEngine.State.SLEEPY, LifeEngine.Source.IDLE_LOGIC))
        assertEquals(LifeEngine.State.SPEAKING, e.state)
        // Visszatérés nyugalomba mindig megy, utána újra kérhető alacsonyabb is.
        assertTrue(e.request(LifeEngine.State.IDLE, LifeEngine.Source.CONVERSATION))
        assertTrue(e.request(LifeEngine.State.EXPRESSING, LifeEngine.Source.IDLE_LOGIC))
        assertEquals(LifeEngine.State.EXPRESSING, e.state)
    }

    @Test
    fun pauseCsakAzOnalloViselkedestAllitjaLe() {
        val e = LifeEngine()
        e.pause()
        assertTrue(e.paused)
        assertFalse(e.request(LifeEngine.State.EXPRESSING, LifeEngine.Source.IDLE_LOGIC))
        assertFalse(e.request(LifeEngine.State.REACTING, LifeEngine.Source.FACE))
        // A beszélgetés szüneteltetés alatt is működik.
        assertTrue(e.request(LifeEngine.State.LISTENING, LifeEngine.Source.CONVERSATION))
        assertTrue(e.request(LifeEngine.State.SPEAKING, LifeEngine.Source.CONVERSATION))
        e.resume()
        assertFalse(e.paused)
        assertTrue(e.request(LifeEngine.State.IDLE, LifeEngine.Source.CONVERSATION))
        assertTrue(e.request(LifeEngine.State.EXPRESSING, LifeEngine.Source.IDLE_LOGIC))
    }

    @Test
    fun eletciklusHatterEloter() {
        val e = LifeEngine()
        e.request(LifeEngine.State.EXPRESSING, LifeEngine.Source.IDLE_LOGIC)
        e.onBackground()
        assertTrue(e.paused)
        assertEquals(LifeEngine.State.IDLE, e.state)
        e.onForeground()
        assertFalse(e.paused)
    }

    @Test
    fun hangulatAllapotLekepes() {
        assertEquals(LifeEngine.State.SPEAKING, LifeEngine.stateFor(Mood.SPEAKING))
        assertEquals(LifeEngine.State.LISTENING, LifeEngine.stateFor(Mood.LISTENING))
        assertEquals(LifeEngine.State.THINKING, LifeEngine.stateFor(Mood.THINKING))
        assertEquals(LifeEngine.State.SLEEPY, LifeEngine.stateFor(Mood.SLEEPY))
        assertEquals(LifeEngine.State.IDLE, LifeEngine.stateFor(Mood.NEUTRAL))
        assertEquals(LifeEngine.State.REACTING, LifeEngine.stateFor(Mood.HAPPY))
        assertEquals(LifeEngine.State.REACTING, LifeEngine.stateFor(Mood.ANGRY))
    }
}
