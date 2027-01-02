package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A LiveGoAwayTime kiolvasása: az eltelt idő mindig kijön, mert a
 * saját óránk méri; a timeLeft csak valós, jól formált üzenetből
 * jön — hiányzó, hibás vagy nem véges értéknél null (PR C
 * specifikáció, 1. pont; a négy korábbi „mindketto null” elvárás
 * változását Claude előre jóváhagyta).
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
    fun `hianyzo goAway mezonel csak a timeLeft null`() {
        val r = LiveGoAwayTime.read("""{"setupComplete":{}}""", startedAtMs = 0, nowMs = 60_000)
        assertEquals(60L, r.elapsedSeconds)
        assertNull(r.timeLeftSeconds)
    }

    @Test
    fun `hianyzo timeLeft mezonel csak a timeLeft null`() {
        val r = LiveGoAwayTime.read("""{"goAway":{}}""", startedAtMs = 0, nowMs = 60_000)
        assertEquals(60L, r.elapsedSeconds)
        assertNull(r.timeLeftSeconds)
    }

    @Test
    fun `hibas timeLeft erteknel csak a timeLeft null`() {
        val r = LiveGoAwayTime.read("""{"goAway":{"timeLeft":"hamarosan"}}""", startedAtMs = 0, nowMs = 60_000)
        assertEquals(60L, r.elapsedSeconds)
        assertNull(r.timeLeftSeconds)
    }

    @Test
    fun `hibas JSON eseten csak a timeLeft null`() {
        val r = LiveGoAwayTime.read("ez nem json", startedAtMs = 0, nowMs = 60_000)
        assertEquals(60L, r.elapsedSeconds)
        assertNull(r.timeLeftSeconds)
    }

    @Test
    fun `nem veges timeLeft eseten csak a timeLeft null`() {
        val nan = LiveGoAwayTime.read("""{"goAway":{"timeLeft":"NaNs"}}""", startedAtMs = 0, nowMs = 60_000)
        assertEquals(60L, nan.elapsedSeconds)
        assertNull(nan.timeLeftSeconds)
        val inf = LiveGoAwayTime.read("""{"goAway":{"timeLeft":"Infinitys"}}""", startedAtMs = 0, nowMs = 60_000)
        assertEquals(60L, inf.elapsedSeconds)
        assertNull(inf.timeLeftSeconds)
    }
}
