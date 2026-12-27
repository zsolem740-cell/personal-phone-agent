package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A dúdoló szintetizátor kísérlet (SongPlayer) tiszta része: a dalbank
 * hangfok-formátumának átszámítása lejátszható hangokká (frekvencia, hossz).
 * Maga a lejátszás Android AudioTrackot használ, JVM-ben nem tesztelhető —
 * a telefonos próba ítéli meg. Ez a tesztfájl a kísérlettel együtt törölhető,
 * a mesevilág tesztjeit (TaleWorldTest) nem érinti.
 */
class SongPlayerTest {

    @Test
    fun hangokFrekvenciaiEsHosszuk() {
        val song = TaleWorld.Song(
            cim = "Teszt",
            szoveg = "Szöveg.",
            dallam = listOf(
                TaleWorld.Note("1", 1.0),
                TaleWorld.Note("5", 0.5),
                TaleWorld.Note("1'", 1.0),
                TaleWorld.Note("1_", 2.0),
            ),
            tempo = 60,
            mod = "jatekos",
        )
        val tones = SongPlayer.tones(song)
        assertEquals(4, tones.size)
        assertEquals(261.63, tones[0].freqHz, 0.5)
        assertEquals(1000L, tones[0].durationMs)
        assertEquals(392.0, tones[1].freqHz, 1.0)
        assertEquals(500L, tones[1].durationMs)
        assertEquals(523.25, tones[2].freqHz, 0.5)
        assertEquals(130.81, tones[3].freqHz, 0.5)
        assertEquals(2000L, tones[3].durationMs)
    }

    @Test
    fun ervenytelenHangfokKimarad() {
        val song = TaleWorld.Song(
            cim = "Teszt",
            szoveg = "Szöveg.",
            dallam = listOf(TaleWorld.Note("9", 1.0), TaleWorld.Note("2", 1.0)),
            tempo = 120,
            mod = "jatekos",
        )
        val tones = SongPlayer.tones(song)
        assertEquals(1, tones.size)
        assertTrue(tones[0].freqHz > 261.63) // a 2-es hangfok az alaphang fölött van
        assertEquals(500L, tones[0].durationMs)
    }
}
