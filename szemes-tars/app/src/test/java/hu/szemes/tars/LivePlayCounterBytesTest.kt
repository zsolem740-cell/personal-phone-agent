package hu.szemes.tars

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A lejátszási számláló bájt-alapú írásai és ürítési sorszáma (PR #64
 * 2. javítókör, Claude két blokkolója):
 *
 * 1. A track.write(ByteArray, …) a beírt BÁJTOK számát adja vissza, a
 *    számláló viszont képkockában számol — az 1. javítókör a bájtértéket
 *    adta át képkockaként, 16 bites monó hangnál ez kétszeres érték:
 *    az első válasz után a társ végig „beszélt" volna (az arc SPEAKING
 *    marad, kikapcsolt félbeszakításnál a mikrofon végig csendet küld,
 *    a goAway nem zár, a 150 mp-es leállás sem fut le). Az átváltás a
 *    tiszta osztályé: egy képkocka 2 bájt.
 *
 * 2. Minden sorba kerülő hangdarab ürítési sorszámot kap; ürítéskor a
 *    sorszám nő, és a régi sorszámú darab félbemaradt írása eldobandó —
 *    különben az ürítés után folytatódó írás a számlálót a fejpozíció
 *    fölé tornázza, és a beszédállapot megint beragad.
 */
class LivePlayCounterBytesTest {

    @Test
    fun `640 beirt bajt 320-as fejpozicional mar nem beszed`() {
        val counter = LivePlayCounter()
        // Claude esete: 640 bájt = 320 képkocka (16 bites monó).
        counter.onWriteBytes(640)
        assertTrue(counter.isSpeaking(headPosition = 319))
        assertFalse(counter.isSpeaking(headPosition = 320))
    }

    @Test
    fun `reszleges bajtiras csak a beirt kepkockakat szamolja`() {
        val counter = LivePlayCounter()
        counter.onWriteBytes(100)
        assertTrue(counter.isSpeaking(headPosition = 49))
        assertFalse(counter.isSpeaking(headPosition = 50))
    }

    @Test
    fun `hibas es nulla bajtiras nem novel`() {
        val counter = LivePlayCounter()
        counter.onWriteBytes(0)
        counter.onWriteBytes(-4)
        assertFalse(counter.isSpeaking(headPosition = 0))
    }

    @Test
    fun `paratlan bajtszam egesz kepkockara vagodik`() {
        val counter = LivePlayCounter()
        // Fél képkocka nem írható: a tört rész nem számolható be.
        counter.onWriteBytes(641)
        assertFalse(counter.isSpeaking(headPosition = 320))
    }

    @Test
    fun `urites utan a regi sorszam ervenytelen`() {
        val counter = LivePlayCounter()
        val regiSorszam = counter.generation()
        assertTrue(counter.isCurrent(regiSorszam))
        counter.onFlush(headPosition = 200)
        assertFalse(counter.isCurrent(regiSorszam))
        assertTrue(counter.isCurrent(counter.generation()))
    }

    @Test
    fun `urites a szamlalot is a fejre allitja, az uj sorszamu iras ujra szamol`() {
        val counter = LivePlayCounter()
        counter.onWriteBytes(1000)
        counter.onFlush(headPosition = 200)
        assertFalse(counter.isSpeaking(headPosition = 200))
        counter.onWriteBytes(100)
        assertTrue(counter.isSpeaking(headPosition = 200))
        assertFalse(counter.isSpeaking(headPosition = 250))
    }
}
