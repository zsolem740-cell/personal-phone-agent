package hu.szemes.tars

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A tétlenségi leállás beszéd közben (PR #64 javítókör, Claude ajánlott
 * 10. pontja): a 150 mp-es határ nem jár le, amíg a társ beszél — a
 * hosszú válasz közbeni felhasználói csend nem felhasználói kilépés.
 */
class LiveIdleSpeakingTest {

    @Test
    fun `hatar atlepve, csendben leall`() {
        assertTrue(LiveIdle.shouldStop(lastUserMs = 0L, nowMs = 200_000L, speaking = false))
    }

    @Test
    fun `hatar atlepve, de a tars beszel - nem all le`() {
        assertFalse(LiveIdle.shouldStop(lastUserMs = 0L, nowMs = 200_000L, speaking = true))
        assertFalse(LiveIdle.shouldStop(lastUserMs = 0L, nowMs = 600_000L, speaking = true))
    }

    @Test
    fun `hatar alatt beszed nelkul sem all le`() {
        assertFalse(LiveIdle.shouldStop(lastUserMs = 0L, nowMs = 100_000L, speaking = false))
    }

    @Test
    fun `pont a hataron csendben leall, beszed kozben nem`() {
        assertTrue(LiveIdle.shouldStop(lastUserMs = 100_000L, nowMs = 250_000L, speaking = false))
        assertFalse(LiveIdle.shouldStop(lastUserMs = 100_000L, nowMs = 250_000L, speaking = true))
    }
}
