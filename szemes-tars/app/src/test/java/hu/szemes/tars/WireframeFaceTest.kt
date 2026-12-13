package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Drótvázas arc 1. kör tesztek: csak rajzolási réteg, mozgásváltozás
 * nélkül. Kikapcsolva nincs drótváz-adat, bekapcsolva a kontúrok a
 * szemnél nagyobbak, a rács nagyon halvány és korlátozott vonalszámú.
 */
class WireframeFaceTest {

    @Test
    fun kikapcsolvaNincsDrotvazAdat() {
        assertTrue(WireframeFace.grid(false).isEmpty())
        assertTrue(WireframeFace.contours(false, 100f, 200f, 80f, 240f).isEmpty())
    }

    @Test
    fun konturokASzemnelNagyobbakEsKozeppontosak() {
        val contours = WireframeFace.contours(true, 100f, 200f, 80f, 240f)
        assertEquals(2, contours.size)
        for (c in contours) {
            assertEquals(100f, c.cx, 0.001f)
            assertEquals(200f, c.cy, 0.001f)
            assertTrue(c.width > 80f)
            assertTrue(c.height > 240f)
            assertTrue(c.alpha in 0f..1f)
        }
        // A külső ív nagyobb és halványabb a belsőnél.
        assertTrue(contours[1].width > contours[0].width)
        assertTrue(contours[1].height > contours[0].height)
        assertTrue(contours[1].alpha < contours[0].alpha)
    }

    @Test
    fun racsNagyonHalvanyEsKorlatozott() {
        val lines = WireframeFace.grid(true)
        assertTrue(lines.isNotEmpty())
        assertTrue(lines.size <= 40)
        for (line in lines) {
            assertTrue(line.alpha >= 0f)
            assertTrue(line.alpha <= WireframeFace.GRID_MAX_ALPHA)
            assertTrue(line.x1 in 0f..1f && line.x2 in 0f..1f)
            assertTrue(line.y1 in 0f..1f && line.y2 in 0f..1f)
        }
    }

    @Test
    fun racsASzelekFeleElhalvanyul() {
        assertTrue(WireframeFace.alphaAt(0.5f) > WireframeFace.alphaAt(0.05f))
        assertTrue(WireframeFace.alphaAt(0.5f) > WireframeFace.alphaAt(0.95f))
        assertEquals(0f, WireframeFace.alphaAt(0f), 0.001f)
        assertEquals(0f, WireframeFace.alphaAt(1f), 0.001f)
    }
}
