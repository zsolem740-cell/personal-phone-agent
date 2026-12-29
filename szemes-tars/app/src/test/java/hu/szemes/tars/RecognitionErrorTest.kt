package hu.szemes.tars

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Felismerési hibakódok osztályozása: a nyelvi hiba (12/13) felismerése a
 * visszaeséshez, a „valódi hiba” döntés az offline-jelzéshez. A kódok az
 * android.speech.SpeechRecognizer ERROR_* állandóinak számértékei.
 */
class RecognitionErrorTest {

    @Test
    fun nyelviHiba_a12Es13() {
        assertTrue(RecognitionError.isLanguageError(RecognitionError.LANGUAGE_NOT_SUPPORTED))
        assertTrue(RecognitionError.isLanguageError(RecognitionError.LANGUAGE_UNAVAILABLE))
        assertTrue(RecognitionError.isLanguageError(12))
        assertTrue(RecognitionError.isLanguageError(13))
    }

    @Test
    fun nemNyelviHiba_aTobbi() {
        assertFalse(RecognitionError.isLanguageError(RecognitionError.NETWORK))
        assertFalse(RecognitionError.isLanguageError(RecognitionError.NO_MATCH))
        assertFalse(RecognitionError.isLanguageError(RecognitionError.SERVER))
        assertFalse(RecognitionError.isLanguageError(RecognitionError.NONE))
    }

    @Test
    fun valodiHibakraSzolhat_halozatiSzerverEsNyelvi() {
        // Hálózati, hang-, szerver- és klienshibák, és a nyelvi hibák is:
        // hálózat nélkül ezekre a jelzésnek szólnia kell.
        for (code in listOf(
            RecognitionError.NETWORK_TIMEOUT,
            RecognitionError.NETWORK,
            RecognitionError.AUDIO,
            RecognitionError.SERVER,
            RecognitionError.CLIENT,
            RecognitionError.LANGUAGE_NOT_SUPPORTED,
            RecognitionError.LANGUAGE_UNAVAILABLE,
        )) {
            assertTrue("hibakód $code", RecognitionError.isNotifiable(code))
        }
    }

    @Test
    fun ismeretlenHibakodIsValodi() {
        // Amit nem ismerünk név szerint, az is valódi hiba: inkább szóljon
        // a társ, mint némán ne reagáljon.
        assertTrue(RecognitionError.isNotifiable(11))
        assertTrue(RecognitionError.isNotifiable(99))
    }

    @Test
    fun csendreNemSzolhat() {
        assertFalse(RecognitionError.isNotifiable(RecognitionError.NO_MATCH))
        assertFalse(RecognitionError.isNotifiable(RecognitionError.SPEECH_TIMEOUT))
        assertFalse(RecognitionError.isNotifiable(7))
        assertFalse(RecognitionError.isNotifiable(6))
    }

    @Test
    fun foglaltEngedelyhianyEsKodNelkulNemSzolhat() {
        assertFalse(RecognitionError.isNotifiable(RecognitionError.RECOGNIZER_BUSY))
        assertFalse(RecognitionError.isNotifiable(RecognitionError.INSUFFICIENT_PERMISSIONS))
        assertFalse(RecognitionError.isNotifiable(RecognitionError.NONE))
        assertFalse(RecognitionError.isNotifiable(8))
        assertFalse(RecognitionError.isNotifiable(9))
        assertFalse(RecognitionError.isNotifiable(-1))
    }
}
