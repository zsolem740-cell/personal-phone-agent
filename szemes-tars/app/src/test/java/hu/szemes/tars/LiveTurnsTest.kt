package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A kör-átiratgyűjtő (LiveTurns): a darabokban érkező átirat összeáll,
 * a késve érkező felhasználói átirat a jó körbe kerül, az üres kör nem
 * ír előzményt, és hang után nincs függő mondat.
 */
class LiveTurnsTest {

    @Test
    fun darabokbanErkezoAtiratOsszeall() {
        val turns = LiveTurns()
        turns.onUserText("Szia, ")
        turns.onUserText("hogy vagy?")
        turns.onModelText("Köszönöm, ")
        turns.onModelText("jól.")
        assertEquals(Pair("Szia, hogy vagy?", "Köszönöm, jól."), turns.onTurnComplete())
    }

    @Test
    fun hangUtanKesveErkezoFelhasznaloiAtiratAJoKorbeKerul() {
        val turns = LiveTurns()
        turns.onUserText("Mesélj")
        turns.onModelAudio()
        turns.onUserText(" a téli erdőről")
        turns.onModelText("Egyszer volt...")
        assertEquals(Pair("Mesélj a téli erdőről", "Egyszer volt..."), turns.onTurnComplete())
    }

    @Test
    fun felbeszakitasAzAddigiSzovegetAdja() {
        val turns = LiveTurns()
        turns.onUserText("Mesélj a téli erdőről")
        turns.onModelText("Egyszer volt, hol nem volt...")
        turns.onModelAudio()
        assertEquals(
            Pair("Mesélj a téli erdőről", "Egyszer volt, hol nem volt..."),
            turns.onInterrupted(),
        )
        // A kör lezárult: újabb lezárás már nem ad semmit.
        assertNull(turns.onTurnComplete())
    }

    @Test
    fun uresKorNemIrElozmenyt() {
        val turns = LiveTurns()
        assertNull(turns.onTurnComplete())
        turns.onUserText("   ")
        assertNull(turns.onTurnComplete())
        assertNull(turns.onInterrupted())
    }

    @Test
    fun fuggoMondatCsakHangElottVan() {
        val turns = LiveTurns()
        assertNull(turns.pendingUser())
        turns.onUserText("Mennyi az idő?")
        assertEquals("Mennyi az idő?", turns.pendingUser())
        turns.onModelAudio()
        assertNull(turns.pendingUser())
    }

    @Test
    fun lezarasUtanUjKorIndul() {
        val turns = LiveTurns()
        turns.onUserText("Első kérdés")
        turns.onModelText("Első válasz")
        turns.onTurnComplete()
        assertNull(turns.pendingUser())
        turns.onUserText("Második kérdés")
        assertEquals("Második kérdés", turns.pendingUser())
    }
}
