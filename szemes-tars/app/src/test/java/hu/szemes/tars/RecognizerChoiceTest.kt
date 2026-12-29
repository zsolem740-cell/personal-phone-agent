package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    // --- Visszaesés nyelvi hiba után: csak az on-device felismerőről,
    // csak egyszer. ---

    private val onDevice = RecognizerChoice.Choice(RecognizerChoice.Kind.ON_DEVICE, preferOffline = true)

    @Test
    fun visszaeses_onDeviceNyelviHiba12_normalisOfflineJelzovel() {
        val fb = RecognizerChoice.fallbackAfter(onDevice, RecognitionError.LANGUAGE_NOT_SUPPORTED)
        assertEquals(RecognizerChoice.Kind.NORMAL, fb?.kind)
        assertTrue(fb?.preferOffline == true)
    }

    @Test
    fun visszaeses_onDeviceNyelviHiba13_normalisOfflineJelzovel() {
        val fb = RecognizerChoice.fallbackAfter(onDevice, RecognitionError.LANGUAGE_UNAVAILABLE)
        assertEquals(RecognizerChoice.Kind.NORMAL, fb?.kind)
        assertTrue(fb?.preferOffline == true)
    }

    @Test
    fun nincsVisszaeses_masodikKorben() {
        // A visszaesés eredménye a normál felismerő: arra már nincs
        // további visszaesés, ugyanazzal a nyelvi hibával sem — a
        // visszaesés így csak egyszer történhet meg.
        val elso = RecognizerChoice.fallbackAfter(onDevice, 12)
        assertTrue(elso != null)
        assertNull(RecognizerChoice.fallbackAfter(elso!!, 12))
        assertNull(RecognizerChoice.fallbackAfter(elso!!, 13))
    }

    @Test
    fun nincsVisszaeses_nemNyelviHibara() {
        assertNull(RecognizerChoice.fallbackAfter(onDevice, RecognitionError.NETWORK))
        assertNull(RecognizerChoice.fallbackAfter(onDevice, RecognitionError.NO_MATCH))
        assertNull(RecognizerChoice.fallbackAfter(onDevice, RecognitionError.NONE))
    }

    @Test
    fun nincsVisszaeses_normalisValasztasnal() {
        // Online választás (normál, jelző nélkül) nyelvi hibájára sincs
        // visszaesés: nincs másik felismerő, ahova esni lehetne.
        val online = RecognizerChoice.Choice(RecognizerChoice.Kind.NORMAL, preferOffline = false)
        assertNull(RecognizerChoice.fallbackAfter(online, 13))
    }
}
