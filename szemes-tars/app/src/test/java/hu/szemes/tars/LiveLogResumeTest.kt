package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A LiveLog PR C-s naplósorai, betűre pontosan (PR C specifikáció,
 * 6.5): a két goAway-sor az 1. PR-ben, a folytatási azonosító és az
 * újrakapcsolódás sorai a PR C-ben érkeztek.
 */
class LiveLogResumeTest {

    @Test
    fun `goAway sor ismert timeLeft eseten`() {
        assertEquals(
            "goAway jelzés: eltelt 603 mp, timeLeft 47 mp",
            LiveLog.goAwayLine(603, 47),
        )
    }

    @Test
    fun `goAway sor ismeretlen timeLeft eseten`() {
        assertEquals(
            "goAway jelzés: eltelt 603 mp, timeLeft ismeretlen",
            LiveLog.goAwayLine(603, null),
        )
    }

    @Test
    fun `folytathato sor az elso azonositorol`() {
        assertEquals(
            "élő mód folytatható: az első azonosító 1 mp után megjött (1. kapcsolat)",
            LiveLog.handleLine(1, 1),
        )
    }

    @Test
    fun `ujrakapcsolodott sor idotartammal`() {
        assertEquals(
            "élő mód újrakapcsolódott: 640 ms (2. kapcsolat)",
            LiveLog.resumedLine(2, 640),
        )
    }
}
