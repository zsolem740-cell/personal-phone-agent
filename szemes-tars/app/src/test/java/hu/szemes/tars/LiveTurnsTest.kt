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
    fun felbeszakitasUtanUjKerdesTuleliARegiKorZarasat() {
        // (a) eset: az új kérdés a félbeszakítás UTÁN érkezik, és csak
        // utána jön meg a régi kör turnComplete üzenete. A régi logika az
        // új kérdést üres válasszal zárta le, és a függő mondat elveszett.
        val turns = LiveTurns()
        turns.onUserText("Mesélj a téli erdőről")
        turns.onModelText("Egyszer volt...")
        turns.onModelAudio()
        assertEquals(Pair("Mesélj a téli erdőről", "Egyszer volt..."), turns.onInterrupted())
        turns.onUserText("És mi történt a medvével?")
        // A régi kör késői zárása: elnyelődik, nem töröl semmit.
        assertNull(turns.onTurnComplete())
        assertEquals("És mi történt a medvével?", turns.pendingUser())
        turns.onModelText("A medve...")
        assertEquals(Pair("És mi történt a medvével?", "A medve..."), turns.onTurnComplete())
    }

    @Test
    fun felbeszakitasElottErkezettUjKerdesAzUjKorElejeLesz() {
        // (b) eset: az új kérdés átirata még a félbeszakítás ELŐTT, a társ
        // hangja után érkezik. A régi logika a régi körhöz írta, és függő
        // mondat sem maradt utána.
        val turns = LiveTurns()
        turns.onUserText("Mesélj a téli erdőről")
        turns.onModelAudio()
        turns.onUserText("És mi történt a medvével?")
        turns.onModelText("Egyszer volt...")
        assertEquals(Pair("Mesélj a téli erdőről", "Egyszer volt..."), turns.onInterrupted())
        assertEquals("És mi történt a medvével?", turns.pendingUser())
        assertNull(turns.onTurnComplete())
        turns.onModelText("A medve...")
        assertEquals(Pair("És mi történt a medvével?", "A medve..."), turns.onTurnComplete())
    }

    @Test
    fun regiKorZarasanakElmaradasakorAzUjValaszOldjaAJelzot() {
        // Ha a régi kör turnComplete üzenete elmarad, a társ új szövege
        // oldja a jelzőt, különben az új kör valódi zárása is elnyelődne.
        val turns = LiveTurns()
        turns.onUserText("Első kérdés")
        turns.onModelAudio()
        assertEquals(Pair("Első kérdés", ""), turns.onInterrupted())
        turns.onUserText("Második kérdés")
        turns.onModelText("Második válasz")
        assertEquals(Pair("Második kérdés", "Második válasz"), turns.onTurnComplete())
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
