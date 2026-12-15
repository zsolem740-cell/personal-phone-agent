package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaitingSignalTest {

    @Test
    fun csakGondolkodasKozbenAktiv() {
        assertTrue(WaitingSignal.active(enabled = true, thinking = true))
        assertFalse(WaitingSignal.active(enabled = true, thinking = false))
        assertFalse(WaitingSignal.active(enabled = false, thinking = true))
        assertFalse(WaitingSignal.active(enabled = false, thinking = false))
    }

    @Test
    fun pislogasSurubbJelzesKozben() {
        assertEquals(WaitingSignal.BLINK_GAP_MS, WaitingSignal.blinkGapMs(true, true, 3000L))
        assertEquals(3000L, WaitingSignal.blinkGapMs(true, false, 3000L))
        assertEquals(3000L, WaitingSignal.blinkGapMs(false, true, 3000L))
    }

    @Test
    fun alapbolBeVanKapcsolva() {
        assertTrue(Settings.DEFAULT_WAITING_SIGNAL)
    }
}
