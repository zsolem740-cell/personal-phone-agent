package hu.szemes.tars

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A lejátszási számláló (PR #64 javítókör, Claude 4. pontja): a track
 * write visszatérési értéke számít — részleges írásnál a régi kód a
 * teljes darabot számolta, a számláló tartósan a fejpozíció fölött
 * maradt, az arc SPEAKING állásban ragadt, kikapcsolt félbeszakításnál
 * pedig a mikrofon végig csendet küldött. Ürítés után a számláló a
 * fejpozícióra áll: a régi darab nem számít bele.
 */
class LivePlayCounterTest {

    @Test
    fun `teljes iras beszédet jelez, a fej utoleresével elhallgat`() {
        val counter = LivePlayCounter()
        counter.onWrite(100)
        assertTrue(counter.isSpeaking(headPosition = 40))
        assertFalse(counter.isSpeaking(headPosition = 100))
    }

    @Test
    fun `reszleges irasnal csak a beirt kepkocka szamit`() {
        val counter = LivePlayCounter()
        // 100 képkockás darabból csak 60 fért a track pufferébe.
        counter.onWrite(resultFrames = 60)
        assertFalse(counter.isSpeaking(headPosition = 60))
    }

    @Test
    fun `hibas iras nem novel`() {
        val counter = LivePlayCounter()
        counter.onWrite(resultFrames = -2)
        counter.onWrite(resultFrames = 0)
        assertFalse(counter.isSpeaking(headPosition = 0))
    }

    @Test
    fun `urites utan a regi darab nem szamit bele`() {
        val counter = LivePlayCounter()
        counter.onWrite(500)
        counter.onFlush(headPosition = 200)
        assertFalse(counter.isSpeaking(headPosition = 200))
    }

    @Test
    fun `urites utan az uj iras ujra beszédet jelez`() {
        val counter = LivePlayCounter()
        counter.onWrite(500)
        counter.onFlush(headPosition = 200)
        counter.onWrite(50)
        assertTrue(counter.isSpeaking(headPosition = 200))
        assertFalse(counter.isSpeaking(headPosition = 250))
    }
}
