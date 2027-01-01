package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A LiveGoAwayTime kiolvasása: a goAway naplósor idejei csak valós,
 * jól formált üzenetből jönnek; hiányzó vagy hibás adatnál mindkét
 * érték null (Claude kis köre, PR #69).
 */
class LiveGoAwayTimeTest {

    @Test
    fun `jol formalt uzenetbol mindket ido kijon`() {
        val r = LiveGoAwayTime.read("""{"goAway":{"timeLeft":"47s"}}""", startedAtMs = 10_000, nowMs = 613_000)
        assertEquals(603L, r.elapsedSeconds)
        assertEquals(47L, r.timeLeftSeconds)
    }

    @Test
    fun `tizedes timeLeft kerekitve`() {
        val r = LiveGoAwayTime.read("""{"goAway":{"timeLeft":"47.5s"}}""", startedAtMs = 0, nowMs = 60_000)
        assertEquals(60L, r.elapsedSeconds)
        assertEquals(48L, r.timeLeftSeconds)
    }

    @Test
    fun `hianyzo goAway mezonel mindketto null`() {
        val r = LiveGoAwayTime.read("""{"setupComplete":{}}""", startedAtMs = 0, nowMs = 60_000)
        assertNull(r.elapsedSeconds)
        assertNull(r.timeLeftSeconds)
    }

    @Test
    fun `hianyzo timeLeft mezonel mindketto null`() {
        val r = LiveGoAwayTime.read("""{"goAway":{}}""", startedAtMs = 0, nowMs = 60_000)
        assertNull(r.elapsedSeconds)
        assertNull(r.timeLeftSeconds)
    }

    @Test
    fun `hibas timeLeft erteknel mindketto null`() {
        val r = LiveGoAwayTime.read("""{"goAway":{"timeLeft":"hamarosan"}}""", startedAtMs = 0, nowMs = 60_000)
        assertNull(r.elapsedSeconds)
        assertNull(r.timeLeftSeconds)
    }

    @Test
    fun `hibas JSON eseten mindketto null`() {
        val r = LiveGoAwayTime.read("ez nem json", startedAtMs = 0, nowMs = 60_000)
        assertNull(r.elapsedSeconds)
        assertNull(r.timeLeftSeconds)
    }
}
