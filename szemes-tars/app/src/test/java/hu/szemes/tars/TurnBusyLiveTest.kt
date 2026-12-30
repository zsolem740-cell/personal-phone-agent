package hu.szemes.tars

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Foglaltság élő módban (TurnBusy.liveActive): az élő beszélgetés is
 * foglaltságot jelent — különben a társ köszönése vagy egy emlékeztető
 * beleszólna. A régi esetek a liveActive=false mellett változatlanok.
 * (A korábbi esetek a TurnBusyTest fájlban élnek, változatlanul.)
 */
class TurnBusyLiveTest {

    @Test
    fun eloModFoglalt() {
        assertTrue(
            TurnBusy.isBusy(
                voiceActive = false,
                typedActive = false,
                reactActive = false,
                liveActive = true,
            ),
        )
    }

    @Test
    fun regiEsetekValtozatlanok() {
        assertFalse(
            TurnBusy.isBusy(
                voiceActive = false,
                typedActive = false,
                reactActive = false,
                liveActive = false,
            ),
        )
        assertTrue(
            TurnBusy.isBusy(
                voiceActive = true,
                typedActive = false,
                reactActive = false,
                liveActive = false,
            ),
        )
        assertTrue(
            TurnBusy.isBusy(
                voiceActive = false,
                typedActive = true,
                reactActive = true,
                liveActive = false,
            ),
        )
    }
}
