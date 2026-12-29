package hu.szemes.tars

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Az „offline nem hallak” jelzés kapuja: hálózati hibánál, hálózat nélkül
 * egyszer szól; sikeres hallás vagy a hálózat visszatérése újraélesíti.
 */
class OfflineNoticeGateTest {

    @Test
    fun halozatiHibaHalozatNelkul_szol() {
        val gate = OfflineNoticeGate()
        assertTrue(gate.shouldAnnounce(networkError = true, hasNetwork = false))
        assertTrue(gate.wasAnnounced())
    }

    @Test
    fun masodszorMarNemSzol() {
        val gate = OfflineNoticeGate()
        assertTrue(gate.shouldAnnounce(networkError = true, hasNetwork = false))
        assertFalse(gate.shouldAnnounce(networkError = true, hasNetwork = false))
    }

    @Test
    fun nemHalozatiHibaraNemSzol() {
        val gate = OfflineNoticeGate()
        assertFalse(gate.shouldAnnounce(networkError = false, hasNetwork = false))
        assertFalse(gate.wasAnnounced())
    }

    @Test
    fun halozattalNemSzol() {
        val gate = OfflineNoticeGate()
        assertFalse(gate.shouldAnnounce(networkError = true, hasNetwork = true))
        assertFalse(gate.wasAnnounced())
    }

    @Test
    fun sikeresHallasUjraelesiti() {
        val gate = OfflineNoticeGate()
        assertTrue(gate.shouldAnnounce(networkError = true, hasNetwork = false))
        gate.onHeard()
        assertFalse(gate.wasAnnounced())
        assertTrue(gate.shouldAnnounce(networkError = true, hasNetwork = false))
    }

    @Test
    fun halozatVisszajotteUjraelesiti() {
        val gate = OfflineNoticeGate()
        assertTrue(gate.shouldAnnounce(networkError = true, hasNetwork = false))
        gate.noteNetwork(hasNetwork = true)
        assertFalse(gate.wasAnnounced())
        assertTrue(gate.shouldAnnounce(networkError = true, hasNetwork = false))
    }

    @Test
    fun halozatNelkulJelzesNemElesitiUjra() {
        val gate = OfflineNoticeGate()
        assertTrue(gate.shouldAnnounce(networkError = true, hasNetwork = false))
        gate.noteNetwork(hasNetwork = false)
        assertTrue(gate.wasAnnounced())
        assertFalse(gate.shouldAnnounce(networkError = true, hasNetwork = false))
    }

    // --- Hibakódos belépési pont: a jelzés minden valódi felismerési
    // hibára szól hálózat nélkül, nem csak hálózatiira. ---

    @Test
    fun nyelviHiba12_halozatNelkul_szol() {
        val gate = OfflineNoticeGate()
        assertTrue(gate.shouldAnnounceForError(RecognitionError.LANGUAGE_NOT_SUPPORTED, hasNetwork = false))
        assertTrue(gate.wasAnnounced())
    }

    @Test
    fun nyelviHiba13_halozatNelkul_szol() {
        val gate = OfflineNoticeGate()
        assertTrue(gate.shouldAnnounceForError(RecognitionError.LANGUAGE_UNAVAILABLE, hasNetwork = false))
        assertTrue(gate.wasAnnounced())
    }

    @Test
    fun szerverHiba_halozatNelkul_szol() {
        // A jelzés már nem csak a hálózati hibákra él: bármely valódi
        // felismerési hiba (itt: szerverhiba) ugyanúgy szót kap.
        val gate = OfflineNoticeGate()
        assertTrue(gate.shouldAnnounceForError(RecognitionError.SERVER, hasNetwork = false))
    }

    @Test
    fun csend_halozatNelkul_nemSzol() {
        val gate = OfflineNoticeGate()
        assertFalse(gate.shouldAnnounceForError(RecognitionError.NO_MATCH, hasNetwork = false))
        assertFalse(gate.shouldAnnounceForError(RecognitionError.SPEECH_TIMEOUT, hasNetwork = false))
        assertFalse(gate.wasAnnounced())
    }

    @Test
    fun foglaltFelismero_halozatNelkul_nemSzol() {
        val gate = OfflineNoticeGate()
        assertFalse(gate.shouldAnnounceForError(RecognitionError.RECOGNIZER_BUSY, hasNetwork = false))
        assertFalse(gate.wasAnnounced())
    }

    @Test
    fun engedelyHianyEsMegszakitas_nemSzol() {
        val gate = OfflineNoticeGate()
        assertFalse(gate.shouldAnnounceForError(RecognitionError.INSUFFICIENT_PERMISSIONS, hasNetwork = false))
        // A szándékos megszakításnál nincs hibakód (NONE): arra sem szól.
        assertFalse(gate.shouldAnnounceForError(RecognitionError.NONE, hasNetwork = false))
        assertFalse(gate.wasAnnounced())
    }

    @Test
    fun hibakoddalIsCsakEgyszerSzol_esUjraelesedik() {
        val gate = OfflineNoticeGate()
        assertTrue(gate.shouldAnnounceForError(RecognitionError.LANGUAGE_NOT_SUPPORTED, hasNetwork = false))
        assertFalse(gate.shouldAnnounceForError(RecognitionError.LANGUAGE_UNAVAILABLE, hasNetwork = false))
        gate.onHeard()
        assertTrue(gate.shouldAnnounceForError(RecognitionError.LANGUAGE_UNAVAILABLE, hasNetwork = false))
        gate.noteNetwork(hasNetwork = true)
        assertTrue(gate.shouldAnnounceForError(RecognitionError.NETWORK, hasNetwork = false))
    }

    @Test
    fun halozattal_nyelviHibaraSemSzol() {
        val gate = OfflineNoticeGate()
        assertFalse(gate.shouldAnnounceForError(RecognitionError.LANGUAGE_NOT_SUPPORTED, hasNetwork = true))
        assertFalse(gate.wasAnnounced())
    }
}
