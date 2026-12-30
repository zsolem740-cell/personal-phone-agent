package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A 10 perces beszélő-csend döntése (0.3 terv, 4. lépés, 6. pont):
 * határértékek a leírás szerint — 9:59-nél marad, 10:00-nál vált,
 * a gazdánál sosem.
 */
class SpeakerTimeoutTest {

    private val last = 1_000_000L

    @Test
    fun limitTizPerc() {
        assertEquals(600_000L, SpeakerTimeout.LIMIT_MS)
    }

    @Test
    fun kilencPercOtvenkilencnelMarad() {
        assertFalse(SpeakerTimeout.shouldResetToOwner(last + 599_000L, last, currentIsOwner = false))
    }

    @Test
    fun tizPercnelValt() {
        assertTrue(SpeakerTimeout.shouldResetToOwner(last + 600_000L, last, currentIsOwner = false))
    }

    @Test
    fun gazdanalSosemValt() {
        assertFalse(SpeakerTimeout.shouldResetToOwner(last + 3_600_000L, last, currentIsOwner = true))
    }

    @Test
    fun aktivitasNelkulNemValt() {
        assertFalse(SpeakerTimeout.shouldResetToOwner(last + 3_600_000L, 0L, currentIsOwner = false))
    }
}
