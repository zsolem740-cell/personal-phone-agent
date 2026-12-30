package hu.szemes.tars

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Élő mód leállító szava (LiveStop): csak a teljes mondat állít le,
 * legfeljebb névvel, „most”, „köszi” vagy „köszönöm” szóval kiegészülve.
 * A hétköznapi „elég jó volt” jellegű mondatok nem lépnek ki.
 */
class LiveStopTest {

    @Test
    fun onalloLeallitoSzavak() {
        assertTrue(LiveStop.isStop("állj"))
        assertTrue(LiveStop.isStop("Állj!"))
        assertTrue(LiveStop.isStop("Elég!"))
        assertTrue(LiveStop.isStop("stop"))
        assertTrue(LiveStop.isStop("csend"))
        assertTrue(LiveStop.isStop("hallgass"))
    }

    @Test
    fun nevvelEsUdvariasanIsLeall() {
        assertTrue(LiveStop.isStop("Szem Társ, állj"))
        assertTrue(LiveStop.isStop("Szemes, elég"))
        assertTrue(LiveStop.isStop("elég, köszi"))
        assertTrue(LiveStop.isStop("állj, köszönöm"))
        assertTrue(LiveStop.isStop("most állj"))
    }

    @Test
    fun hetkoznapiMondatokNemAllitanakLe() {
        assertFalse(LiveStop.isStop("elég jó volt"))
        assertFalse(LiveStop.isStop("ne állj meg"))
        assertFalse(LiveStop.isStop("csendes este volt"))
        assertFalse(LiveStop.isStop("elég volt mára"))
        assertFalse(LiveStop.isStop("gyere ide"))
    }

    @Test
    fun uresNemAllitLe() {
        assertFalse(LiveStop.isStop(""))
        assertFalse(LiveStop.isStop("   "))
    }
}
