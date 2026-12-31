package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A LiveNight éjszakai átadási döntése: 23:00 után új válasz nem indul,
 * de a folyamatban lévő mondat befejeződhet — legfeljebb 30 másodpercig.
 * Az azonnali vágás (a naiv változat) a futó mondatot is elvágná.
 */
class LiveNightTest {

    @Test
    fun `nappal minden megy tovabb`() {
        assertEquals(
            LiveNight.Action.CONTINUE,
            LiveNight.action(night = false, speaking = true, nightSinceMs = 0L, nowMs = 100_000L),
        )
    }

    @Test
    fun `ejszaka csendben azonnal atadas a lancnak`() {
        assertEquals(
            LiveNight.Action.HAND_OVER,
            LiveNight.action(night = true, speaking = false, nightSinceMs = 0L, nowMs = 1_000L),
        )
    }

    @Test
    fun `ejszaka a futo mondat befejezodhet`() {
        assertEquals(
            LiveNight.Action.FINISH_TURN,
            LiveNight.action(night = true, speaking = true, nightSinceMs = 10_000L, nowMs = 25_000L),
        )
    }

    @Test
    fun `ejszaka a frissen fordult ora is befejezesi ablakot ad`() {
        // nightSinceMs == 0: az éjszaka épp most kezdődött a munkamenetben.
        assertEquals(
            LiveNight.Action.FINISH_TURN,
            LiveNight.action(night = true, speaking = true, nightSinceMs = 0L, nowMs = 999_999L),
        )
    }

    @Test
    fun `harminc masodperc utan a futo mondat is atadodik`() {
        assertEquals(
            LiveNight.Action.HAND_OVER,
            LiveNight.action(
                night = true,
                speaking = true,
                nightSinceMs = 10_000L,
                nowMs = 10_000L + LiveNight.MAX_FINISH_MS,
            ),
        )
        assertEquals(
            LiveNight.Action.HAND_OVER,
            LiveNight.action(
                night = true,
                speaking = true,
                nightSinceMs = 10_000L,
                nowMs = 10_000L + LiveNight.MAX_FINISH_MS + 60_000L,
            ),
        )
    }
}
