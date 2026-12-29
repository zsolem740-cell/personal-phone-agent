package hu.szemes.tars

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Foglaltság-döntés: a hangos kör, a gépelt kör és a reakció egyformán
 * foglaltságot jelent; ha egyik sem fut, a társ szabad.
 */
class TurnBusyTest {

    @Test
    fun semmiNemFut_szabad() {
        assertFalse(TurnBusy.isBusy(voiceActive = false, typedActive = false, reactActive = false))
    }

    @Test
    fun hangosKorFut_foglalt() {
        assertTrue(TurnBusy.isBusy(voiceActive = true, typedActive = false, reactActive = false))
    }

    @Test
    fun gepeltKorFut_foglalt() {
        assertTrue(TurnBusy.isBusy(voiceActive = false, typedActive = true, reactActive = false))
    }

    @Test
    fun reakcioFut_foglalt() {
        assertTrue(TurnBusy.isBusy(voiceActive = false, typedActive = false, reactActive = true))
    }

    @Test
    fun reakcioNelkulIsFoglalt_gepeltKorAlatt() {
        // A kétparaméteres hívás (reakció nélkül) is foglaltnak látja a gépelt kört.
        assertTrue(TurnBusy.isBusy(voiceActive = false, typedActive = true))
        assertFalse(TurnBusy.isBusy(voiceActive = false, typedActive = false))
    }
}
