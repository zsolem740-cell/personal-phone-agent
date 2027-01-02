package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A LiveLog PR C-s naplósorai, betűre pontosan (PR C specifikáció,
 * 6.5). Ebbe a PR-ba a két goAway-sor tartozik; a folytatási
 * azonosító és az újrakapcsolódás sorai a későbbi PR C-lépésekkel
 * érkeznek.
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
}
