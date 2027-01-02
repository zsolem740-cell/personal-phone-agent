package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A LiveResume döntési táblája (PR C specifikáció, 3.1 és 6.2).
 * Alaphelyzet, ha a teszt mást nem ír: onUpdate("A", true), majd
 * onGoAway(1000, 50), tehát a határidő 49 000 (1000 + 48 000).
 */
class LiveResumeTest {

    private fun base(): LiveResume {
        val r = LiveResume()
        r.onUpdate("A", true)
        r.onGoAway(1_000L, 50L)
        return r
    }

    private fun calm(r: LiveResume, t: Long) =
        r.decide(t, responseInFlight = false, speaking = false, pendingUser = false)

    @Test
    fun `1 - azonosito van, goAway nincs - var`() {
        val r = LiveResume()
        r.onUpdate("A", true)
        assertEquals(LiveResume.Action.WAIT, calm(r, 900_000L))
    }

    @Test
    fun `2 - nyugodt pillanat - valt`() {
        assertEquals(LiveResume.Action.SWITCH, calm(base(), 1_000L))
    }

    @Test
    fun `3 - hatarido elott foglalt allapotok - var`() {
        val r = base()
        assertEquals(LiveResume.Action.WAIT, r.decide(48_999L, true, false, false))
        assertEquals(LiveResume.Action.WAIT, r.decide(48_999L, false, true, false))
        assertEquals(LiveResume.Action.WAIT, r.decide(48_999L, false, false, true))
    }

    @Test
    fun `4 - nem folytathato jelzes - hataridoben valt, az azonosito megmarad`() {
        val r = base()
        r.onUpdate(null, false)
        assertEquals(LiveResume.Action.WAIT, calm(r, 48_999L))
        assertEquals(LiveResume.Action.SWITCH, calm(r, 49_000L))
        assertEquals("A", r.beginSwitch(49_000L))
    }

    @Test
    fun `5 - hataridon valasz vagy hang alatt is valt`() {
        val r = base()
        assertEquals(LiveResume.Action.SWITCH, r.decide(49_000L, true, false, false))
        assertEquals(LiveResume.Action.SWITCH, r.decide(49_000L, false, true, false))
    }

    @Test
    fun `6 - hataridon fuggo mondattal atadas`() {
        val r = base()
        assertEquals(LiveResume.Action.HAND_OVER, r.decide(49_000L, false, false, true))
        assertEquals(LiveResume.Action.HAND_OVER, r.decide(49_000L, true, false, true))
    }

    @Test
    fun `7 - nincs azonosito - nyugodtan atadas, foglalton var`() {
        val r = LiveResume()
        r.onGoAway(1_000L, 50L)
        assertEquals(LiveResume.Action.HAND_OVER, calm(r, 1_000L))
        assertEquals(LiveResume.Action.WAIT, r.decide(49_000L, true, false, false))
        assertEquals(LiveResume.Action.WAIT, r.decide(49_000L, false, true, false))
    }

    @Test
    fun `8 - kesobb erkezo azonositoval valthat`() {
        val r = LiveResume()
        r.onGoAway(1_000L, 50L)
        r.onUpdate("B", true)
        assertEquals("B", r.beginSwitch(2_000L))
    }

    @Test
    fun `9 - az elso hasznalhato azonosito jelez csak`() {
        val r = LiveResume()
        assertFalse(r.onUpdate("", true))
        assertFalse(r.hasHandle)
        assertFalse(r.onUpdate("A", false))
        assertFalse(r.hasHandle)
        assertTrue(r.onUpdate("A", true))
        assertTrue(r.hasHandle)
        assertFalse(r.onUpdate("B", true))
    }

    @Test
    fun `10 - hianyzo timeLeft - 10 mp a szamolas`() {
        val r = LiveResume()
        r.onUpdate("A", true)
        r.onGoAway(1_000L, null)
        assertEquals(LiveResume.Action.WAIT, r.decide(8_999L, true, false, false))
        assertEquals(LiveResume.Action.SWITCH, r.decide(9_000L, true, false, false))
    }

    @Test
    fun `11 - timeLeft szoritas 0 es 600 koze`() {
        for (tl in listOf(0L, 1L, 2L, -5L)) {
            val r = LiveResume()
            r.onUpdate("A", true)
            r.onGoAway(1_000L, tl)
            assertEquals("timeLeft=$tl", LiveResume.Action.SWITCH, r.decide(1_000L, true, false, false))
        }
        val r = LiveResume()
        r.onUpdate("A", true)
        r.onGoAway(1_000L, Long.MAX_VALUE)
        assertEquals(LiveResume.Action.WAIT, r.decide(598_999L, true, false, false))
        assertEquals(LiveResume.Action.SWITCH, r.decide(599_000L, true, false, false))
    }

    @Test
    fun `12 - masodik goAway - a hamarabb lejaro hatarido ervenyes`() {
        val r1 = base()
        r1.onGoAway(5_000L, 600L)
        assertEquals(LiveResume.Action.SWITCH, r1.decide(49_000L, true, false, false))
        val r2 = base()
        r2.onGoAway(5_000L, 10L)
        assertEquals(LiveResume.Action.SWITCH, r2.decide(13_000L, true, false, false))
    }

    @Test
    fun `13 - valtas kozben nincs ujabb dontes`() {
        val r = base()
        assertEquals("A", r.beginSwitch(2_000L))
        assertTrue(r.isSwitching)
        assertFalse(r.hasHandle)
        assertNull(r.beginSwitch(3_000L))
        assertEquals(LiveResume.Action.WAIT, calm(r, 99_000L))
    }

    @Test
    fun `14 - sikeres valtas utan uj goAway uj azonositoval`() {
        val r = base()
        assertEquals("A", r.beginSwitch(2_000L))
        assertEquals(640L, r.onResumed(2_640L))
        r.onUpdate("B", true)
        assertEquals(LiveResume.Action.WAIT, calm(r, 3_000L))
        r.onGoAway(3_000L, 50L)
        assertEquals(LiveResume.Action.SWITCH, calm(r, 3_000L))
        assertEquals("B", r.beginSwitch(3_000L))
    }

    @Test
    fun `15 - siker utan uj azonosito nelkul atadas`() {
        val r = base()
        assertEquals("A", r.beginSwitch(2_000L))
        assertEquals(640L, r.onResumed(2_640L))
        r.onGoAway(3_000L, 50L)
        assertEquals(LiveResume.Action.HAND_OVER, calm(r, 3_000L))
    }

    @Test
    fun `16 - goAway nelkul nincs valtas`() {
        val r = LiveResume()
        r.onUpdate("A", true)
        assertNull(r.beginSwitch(2_000L))
        assertNull(r.onResumed(2_640L))
    }

    @Test
    fun `17 - torles utan minden ures`() {
        val r = base()
        r.clear()
        assertFalse(r.hasHandle)
        assertNull(r.beginSwitch(2_000L))
        assertEquals(LiveResume.Action.WAIT, calm(r, 99_000L))
    }

    @Test
    fun `18 - a toString nem tartalmazza az azonositot`() {
        val r = LiveResume()
        r.onUpdate("TITKOS-AZONOSITO", true)
        assertFalse(r.toString().contains("TITKOS-AZONOSITO"))
    }

    @Test
    fun `19 - valtas kozben erkezo azonosito tarolodik`() {
        val r = base()
        assertEquals("A", r.beginSwitch(2_000L))
        assertTrue(r.onUpdate("B", true))
        assertEquals(640L, r.onResumed(2_640L))
        assertTrue(r.hasHandle)
        r.onGoAway(3_000L, 50L)
        assertEquals("B", r.beginSwitch(3_000L))
    }
}
