package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Tagmondatos hangulatfelismerés (0.3 terv, 4. lépés): csak a beszélő saját
 * hangulata számít. A táblázat a leírásból való, soronként.
 */
class MoodClauseTest {

    @Test
    fun masBetegsegeNemASajatja() {
        assertNull(detectUserMood("Anna beteg."))
    }

    @Test
    fun jokivansagNemHangulat() {
        assertNull(detectUserMood("Boldog karácsonyt!"))
    }

    @Test
    fun filmrolSzoloSzomorusagNemHangulat() {
        assertNull(detectUserMood("Szomorú filmet láttunk."))
    }

    @Test
    fun masFajdalmaNemHangulat() {
        assertNull(detectUserMood("Fáj a lába a nagymamának."))
    }

    @Test
    fun idezettKerdesNemHangulat() {
        assertNull(detectUserMood("Azt mondta, hogy fáradt vagyok?"))
    }

    @Test
    fun idezettAllitasSemHangulat() {
        assertNull(detectUserMood("Azt mondta, hogy fáradt vagyok."))
    }

    @Test
    fun deTagmondatbanASajatSzamit() {
        assertEquals("boldog", detectUserMood("Anna fáradt, de én boldog vagyok."))
    }

    @Test
    fun sajatFejfajasBeteg() {
        assertEquals("beteg", detectUserMood("Fáj a fejem."))
    }

    @Test
    fun idegesLettem() {
        assertEquals("ideges", detectUserMood("Ideges lettem."))
    }

    @Test
    fun egyszavasFaradt() {
        assertEquals("fáradt", detectUserMood("Fáradt."))
    }

    @Test
    fun fokozottFaradt() {
        assertEquals("fáradt", detectUserMood("Nagyon fáradt."))
    }

    @Test
    fun elsoSzemelyuMarad() {
        assertEquals("fáradt", detectUserMood("Fáradt vagyok."))
        assertEquals("boldog", detectUserMood("Jó kedvem van."))
    }

    @Test
    fun tagadottMaradNull() {
        assertNull(detectUserMood("Nem vagyok fáradt."))
    }

    // Javítókör (Claude-verdikt): a „fáj” ág a tagadást is nézi, és az
    // „az” névelős alak is számít.

    @Test
    fun tagadottFejfajasNemHangulat() {
        assertNull(detectUserMood("Nem fáj a fejem."))
    }

    @Test
    fun marNemFajNemHangulat() {
        assertNull(detectUserMood("Már nem fáj a fejem."))
    }

    @Test
    fun azNevelosFajdalomBeteg() {
        assertEquals("beteg", detectUserMood("Fáj az orrom."))
    }
}
