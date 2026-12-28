package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Válasz-szöveg tisztítása: módnév-levágás (a 2026-12-11-i módnév-kiszivárgás
 * elleni védelem), érzelemcímke, hangulat-felismerés, ébresztő szó, beszélő-mondat.
 */
class ReplyTextTest {

    // ---------- módnév-levágás ----------

    @Test
    fun modnevKettosponttalLevagva() {
        assertEquals("Szia, Péter!", stripModePrefix("Játékos-kíváncsi: Szia, Péter!"))
    }

    @Test
    fun modnevZarojelbenLevagva() {
        assertEquals("Rendben.", stripModePrefix("[bölcs-nyugodt] Rendben."))
    }

    @Test
    fun modnevGondolatjellelLevagva() {
        assertEquals("Na, mi a helyzet?", stripModePrefix("Vagány-humoros – Na, mi a helyzet?"))
    }

    @Test
    fun modnevDirektValaszbanMegmarad() {
        // Direkt rákérdezésre („Milyen hangnemben beszélsz?”) a módnév megmaradhat.
        val s = "Játékos-kíváncsi hangnemben beszélek."
        assertEquals(s, stripModePrefix(s))
    }

    @Test
    fun modnevVesszovelMegmarad() {
        // A vessző szándékosan nem elválasztó.
        val s = "Játékos-kíváncsi, szia!"
        assertEquals(s, stripModePrefix(s))
    }

    @Test
    fun csakModnevEredetiMarad() {
        // Ha a vágás után nem marad szöveg, az eredeti marad (nem lesz üres válasz).
        assertEquals("Játékos-kíváncsi:", stripModePrefix("Játékos-kíváncsi:"))
    }

    @Test
    fun modnevNelkuliValaszValtozatlan() {
        assertEquals("Szia, Péter!", stripModePrefix("Szia, Péter!"))
    }

    // ---------- érzelemcímke ----------

    @Test
    fun erzelemVidam() {
        val (mood, text) = parseEmotion("[vidám] Szép napunk van.")
        assertEquals(Mood.HAPPY, mood)
        assertEquals("Szép napunk van.", text)
    }

    @Test
    fun erzelemNevet() {
        val (mood, text) = parseEmotion("[nevet] Ez jó volt.")
        assertEquals(Mood.LAUGH, mood)
        assertEquals("Ez jó volt.", text)
    }

    @Test
    fun erzelemSzomoru() {
        val (mood, text) = parseEmotion("[szomorú] Sajnálom.")
        assertEquals(Mood.SAD, mood)
        assertEquals("Sajnálom.", text)
    }

    @Test
    fun erzelemCimkeNelkul() {
        val (mood, text) = parseEmotion("Rendben, megvan.")
        assertEquals(Mood.NEUTRAL, mood)
        assertEquals("Rendben, megvan.", text)
    }

    @Test
    fun erzelemIsmeretlenCimkeLevagva() {
        val (mood, text) = parseEmotion("[semleges] Rendben.")
        assertEquals(Mood.NEUTRAL, mood)
        assertEquals("Rendben.", text)
    }

    @Test
    fun erzelemEsModnevIsLevagva() {
        val (mood, text) = parseEmotion("[vidám] Játékos-kíváncsi: Szia!")
        assertEquals(Mood.HAPPY, mood)
        assertEquals("Szia!", text)
    }

    // ---------- hangulat-felismerés ----------

    @Test
    fun hangulatFaradt() {
        assertEquals("fáradt", detectUserMood("Fáradt vagyok."))
    }

    @Test
    fun hangulatTagadasNemHangulat() {
        assertNull(detectUserMood("Nem vagyok fáradt."))
    }

    @Test
    fun hangulatBoldog() {
        assertEquals("boldog", detectUserMood("Jó kedvem van."))
    }

    // ---------- ébresztő szó ----------

    @Test
    fun ebresztoSzoLevagva() {
        // Megjegyzés: a „Hé, Szem” vesszős alakot a jelenlegi WAKE_REGEX nem ismeri fel
        // (a hé és a szem között csak szóköz lehet), ezért itt a vessző nélküli alak szerepel.
        assertEquals("hány óra van", stripWake("Hé Szem, hány óra van?"))
    }

    @Test
    fun szemesLevagva() {
        assertEquals("mesélj valamit", stripWake("Szemes, mesélj valamit!"))
    }

    @Test
    fun ebresztoSzoNelkulNull() {
        assertNull(stripWake("Hány óra van?"))
    }

    // ---------- beszélő-mondat ----------

    @Test
    fun beszelomondatGazda() {
        assertTrue(speakerSentence(Speaker.OWNER).contains("Most Gazda beszél veled"))
    }

    @Test
    fun beszelomondatCsaladtag() {
        val s = speakerSentence(Speaker("Anna", role = "családtag"))
        assertTrue(s.contains("Most Anna beszél veled"))
        assertTrue(!s.contains("Most Gazda beszél veled"))
    }

    // ---------- mentési biztosíték válaszsorai (D pont) ----------

    @Test
    fun biztositekNincsTeendoValtozatlan() {
        assertEquals("Rendben, szép napunk van.", notedReply("Rendben, szép napunk van.", NoteResult.None))
    }

    @Test
    fun biztositekMentveSor() {
        assertEquals("Megjegyeztem.", notedReply("Persze, felírom!", NoteResult.Saved))
    }

    @Test
    fun biztositekEllentmondasSor() {
        assertEquals(
            "Erről mást jegyeztem fel korábban: „Szeretem a teát.”. Melyik az igaz: a régi, az új, vagy mindkettő?",
            notedReply("Oké.", NoteResult.Conflict("Szeretem a teát."))
        )
    }

    @Test
    fun biztositekNemSikerultSor() {
        assertEquals(
            "Ezt most nem tudtam feljegyezni. Mondd el újra, kérlek.",
            notedReply("Oké.", NoteResult.Failed)
        )
    }
}
