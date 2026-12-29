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
}
