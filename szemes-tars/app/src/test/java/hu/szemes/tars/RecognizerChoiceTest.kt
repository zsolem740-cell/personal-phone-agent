package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Felismerő-választás: online mindig a normál felismerő jelző nélkül;
 * offline a készüléken belüli az első (API 31+ és elérhető esetén),
 * különben a normál felismerő offline-előny jelzővel.
 */
class RecognizerChoiceTest {

    @Test
    fun online_normalisJelzoNelkul_megHaVanOnDeviceIs() {
        val c = RecognizerChoice.choose(apiLevel = 35, onDeviceAvailable = true, hasNetwork = true)
        assertEquals(RecognizerChoice.Kind.NORMAL, c.kind)
        assertFalse(c.preferOffline)
    }

    @Test
    fun online_normalisJelzoNelkul_onDeviceNelkulIs() {
        val c = RecognizerChoice.choose(apiLevel = 35, onDeviceAvailable = false, hasNetwork = true)
        assertEquals(RecognizerChoice.Kind.NORMAL, c.kind)
        assertFalse(c.preferOffline)
    }

    @Test
    fun offline_onDeviceHaElerheto() {
        val c = RecognizerChoice.choose(apiLevel = 35, onDeviceAvailable = true, hasNetwork = false)
        assertEquals(RecognizerChoice.Kind.ON_DEVICE, c.kind)
        assertTrue(c.preferOffline)
    }

    @Test
    fun offline_onDeviceApi31HataranIs() {
        val c = RecognizerChoice.choose(apiLevel = 31, onDeviceAvailable = true, hasNetwork = false)
        assertEquals(RecognizerChoice.Kind.ON_DEVICE, c.kind)
        assertTrue(c.preferOffline)
    }

    @Test
    fun offline_nincsOnDevice_normalisOfflineJelzovel() {
        val c = RecognizerChoice.choose(apiLevel = 35, onDeviceAvailable = false, hasNetwork = false)
        assertEquals(RecognizerChoice.Kind.NORMAL, c.kind)
        assertTrue(c.preferOffline)
    }

    @Test
    fun offline_regiApi_onDeviceJelentesEllenereIsNormalis() {
        // API 31 alatt a készüléken belüli felismerő nem létezik: az
        // elérhetőségi jelzés önmagában nem választhatja.
        val c = RecognizerChoice.choose(apiLevel = 30, onDeviceAvailable = true, hasNetwork = false)
        assertEquals(RecognizerChoice.Kind.NORMAL, c.kind)
        assertTrue(c.preferOffline)
    }
}
