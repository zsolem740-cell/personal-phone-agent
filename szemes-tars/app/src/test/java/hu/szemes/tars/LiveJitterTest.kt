package hu.szemes.tars

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A LiveJitter indítási tartaléka: a lejátszás csak elég összegyűlt
 * hanggal, korlátozott várakozás után, vagy lezárt körnél indul;
 * kiürülés után újratölt, félbeszakítás után nullázódik (Claude
 * iránya a hangjavító körhöz).
 */
class LiveJitterTest {

    @Test
    fun `ures sorral sosem indul`() {
        val j = LiveJitter()
        j.onChunk(0)
        assertFalse(j.shouldStart(10_000, 0, turnClosed = true))
        assertFalse(j.shouldStart(10_000, 0, turnClosed = false))
    }

    @Test
    fun `haromszaz ms hangnal azonnal indul`() {
        val j = LiveJitter()
        j.onChunk(1_000)
        assertFalse(j.shouldStart(1_000, 299, turnClosed = false))
        assertTrue(j.shouldStart(1_000, 300, turnClosed = false))
    }

    @Test
    fun `negyszaz ms varakozas utan kevesebb hanggal is indul`() {
        val j = LiveJitter()
        j.onChunk(1_000)
        assertFalse(j.shouldStart(1_399, 50, turnClosed = false))
        assertTrue(j.shouldStart(1_400, 50, turnClosed = false))
    }

    @Test
    fun `lezart kornel a rovid valasz is megszolal`() {
        val j = LiveJitter()
        j.onChunk(1_000)
        assertTrue(j.shouldStart(1_010, 40, turnClosed = true))
    }

    @Test
    fun `nyitott kapunal mindig indul`() {
        val j = LiveJitter()
        j.onChunk(0)
        assertTrue(j.shouldStart(0, 300, turnClosed = false))
        j.onStarted()
        assertTrue(j.shouldStart(10, 10, turnClosed = false))
    }

    @Test
    fun `kiurules utan ujra gyujt`() {
        val j = LiveJitter()
        j.onChunk(0)
        assertTrue(j.shouldStart(0, 350, turnClosed = false))
        j.onStarted()
        j.onUnderrun()
        // A régi időzítő nem él: kevés hanggal, frissen nem indul.
        assertFalse(j.shouldStart(100, 50, turnClosed = false))
        // Az új gyűjtés első darabjától ketyeg újra az időzítő.
        j.onChunk(1_000)
        assertFalse(j.shouldStart(1_399, 50, turnClosed = false))
        assertTrue(j.shouldStart(1_400, 50, turnClosed = false))
        // Elég hanggal viszont várakozás nélkül indul.
        assertTrue(j.shouldStart(1_100, 300, turnClosed = false))
    }

    @Test
    fun `felbeszakitas nullaz`() {
        val j = LiveJitter()
        j.onChunk(0)
        assertTrue(j.shouldStart(0, 350, turnClosed = false))
        j.onStarted()
        j.onFlush()
        // A flush előtti időzítő és állapot nem szivárog át.
        assertFalse(j.shouldStart(10_000, 50, turnClosed = false))
        j.onChunk(20_000)
        assertTrue(j.shouldStart(20_000, 300, turnClosed = false))
    }
}
