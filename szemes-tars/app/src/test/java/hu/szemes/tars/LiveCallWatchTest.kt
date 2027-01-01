package hu.szemes.tars

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A LiveCallWatch döntése: hívás miatti kilépés csak fókusz nélküli
 * ülésben, nem normál telefonmódban (Claude kis köre, PR #68).
 */
class LiveCallWatchTest {

    @Test
    fun `fokusz nelkuli ulesben hivasmodban kilep`() {
        assertTrue(LiveCallWatch.shouldExit(focusHeld = false, modeNormal = false))
    }

    @Test
    fun `fokusz nelkuli ulesben normal modban marad`() {
        assertFalse(LiveCallWatch.shouldExit(focusHeld = false, modeNormal = true))
    }

    @Test
    fun `fokuszos ulesben a szabaly sosem lep kozbe`() {
        // Hívásban a fókuszfigyelő léptet ki; normál módban nincs
        // teendő — a szabály mindkét esetben csendben marad.
        assertFalse(LiveCallWatch.shouldExit(focusHeld = true, modeNormal = false))
        assertFalse(LiveCallWatch.shouldExit(focusHeld = true, modeNormal = true))
    }
}
