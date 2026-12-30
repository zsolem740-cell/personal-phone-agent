package hu.szemes.tars

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tétlenségi határ (LiveIdle, 150 mp) és mikrofonküldés (LiveMic)
 * határértékei.
 */
class LiveIdleMicTest {

    @Test
    fun idleHatarertekek() {
        assertFalse(LiveIdle.shouldStop(lastUserMs = 100_000L, nowMs = 249_999L))
        assertTrue(LiveIdle.shouldStop(lastUserMs = 100_000L, nowMs = 250_000L))
        assertTrue(LiveIdle.shouldStop(lastUserMs = 100_000L, nowMs = 400_000L))
        assertFalse(LiveIdle.shouldStop(lastUserMs = 100_000L, nowMs = 100_000L))
    }

    @Test
    fun micKuldesSzabalyai() {
        // Nincs lejátszás: mindig megy a mikrofon.
        assertTrue(LiveMic.send(playing = false, interruptible = false))
        assertTrue(LiveMic.send(playing = false, interruptible = true))
        // Lejátszás közben csak félbeszakítható módban megy (szavába vágás).
        assertTrue(LiveMic.send(playing = true, interruptible = true))
        assertFalse(LiveMic.send(playing = true, interruptible = false))
    }
}
