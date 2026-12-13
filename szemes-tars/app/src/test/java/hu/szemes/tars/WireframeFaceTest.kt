package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Drótvázas arc 1-3. kör tesztek: csak rajzolási réteg,
 * mozgásváltozás nélkül. Kikapcsolva nincs drótváz-adat, bekapcsolva
 * a kontúrok a szemnél nagyobbak, a rács nagyon halvány és
 * korlátozott vonalszámú, az arcforma vonalai korlátozottak, a
 * térbeli elmozdulás irányt követ és korlátozott, a szájívek a
 * nyitottsággal nőnek, a színárnyalat a zöld tartományban marad,
 * éjszaka tompább, rázáskor sem piros.
 */
class WireframeFaceTest {

    @Test
    fun kikapcsolvaNincsDrotvazAdat() {
        assertTrue(WireframeFace.grid(false).isEmpty())
        assertTrue(WireframeFace.contours(false, 100f, 200f, 80f, 240f).isEmpty())
        assertTrue(WireframeFace.face(false, WireframeFace.Pt(0f, 0f)).isEmpty())
        assertTrue(WireframeFace.nodes(false, WireframeFace.Pt(0f, 0f)).isEmpty())
        assertTrue(WireframeFace.mouthArcs(false, 100f, 300f, 90f, 0.5f).isEmpty())
        assertEquals(null, WireframeFace.browArc(false, 100f, 200f, 80f, 240f))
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

    @Test
    fun arcformaKorlatozottEsNormalizalt() {
        val lines = WireframeFace.face(true, WireframeFace.Pt(0f, 0f))
        assertTrue(lines.isNotEmpty())
        assertTrue(lines.size <= 40)
        for (poly in lines) {
            assertTrue(poly.points.size >= 2)
            assertTrue(poly.points.size <= 40)
            assertTrue(poly.alpha in 0f..0.25f)
            for (p in poly.points) {
                assertTrue(p.x in -0.05f..1.05f)
                assertTrue(p.y in -0.05f..1.05f)
            }
        }
        assertTrue(WireframeFace.nodes(true, WireframeFace.Pt(0f, 0f)).isNotEmpty())
    }

    @Test
    fun terbelElmozdulasIranytKovetEsKorlatozott() {
        val right = WireframeFace.shift(1f, 0f, 1f, 0f)
        val left = WireframeFace.shift(-1f, 0f, 1f, 0f)
        assertTrue(right.x > 0f)
        assertTrue(left.x < 0f)
        assertTrue(right.x <= WireframeFace.MAX_SHIFT)
        assertTrue(left.x >= -WireframeFace.MAX_SHIFT)
        // Arckövetés nélkül a körbenézés finom része mozdít.
        assertTrue(WireframeFace.shift(0f, 0f, 0f, 1f).x > 0f)
        assertTrue(WireframeFace.shift(0f, 0f, 0f, 1f).x < right.x)
        // Szélsőséges bemenet sem lép túl a korláton.
        val extreme = WireframeFace.shift(5f, 5f, 1f, 5f)
        assertTrue(extreme.x <= WireframeFace.MAX_SHIFT)
        assertTrue(extreme.y <= WireframeFace.MAX_SHIFT)
    }

    @Test
    fun arcformaAKovetesselMozdul() {
        val still = WireframeFace.face(true, WireframeFace.Pt(0f, 0f))
        val moved = WireframeFace.face(true, WireframeFace.shift(1f, 0f, 1f, 0f))
        assertEquals(still.size, moved.size)
        var anyMoved = false
        for (i in still.indices) {
            for (j in still[i].points.indices) {
                if (moved[i].points[j].x > still[i].points[j].x) anyMoved = true
            }
        }
        assertTrue(anyMoved)
    }

    @Test
    fun szajIvekANyitottsaggalNonek() {
        val closed = WireframeFace.mouthArcs(true, 100f, 300f, 90f, 0f)
        val open = WireframeFace.mouthArcs(true, 100f, 300f, 90f, 1f)
        assertEquals(3, closed.size)
        assertEquals(3, open.size)
        for (i in closed.indices) {
            assertTrue(open[i].height > closed[i].height)
            assertEquals(closed[i].width, open[i].width, 0.001f)
        }
        // A külső ív nagyobb és halványabb a belsőnél.
        assertTrue(closed[2].width > closed[0].width)
        assertTrue(closed[2].alpha < closed[0].alpha)
    }

    @Test
    fun arnyalatMindigZoldTartomanybanMarad() {
        for (mood in Mood.values()) {
            for (hour in listOf(0, 4, 12, 21, 23)) {
                val shade = WireframeFace.shade(mood, hour)
                assertTrue(shade.r in 0..255 && shade.g in 0..255 && shade.b in 0..255)
                // A zöld összetevő a legerősebb: sosem pirosodik.
                assertTrue(shade.g >= shade.r)
                assertTrue(shade.g >= shade.b)
                assertTrue(shade.alphaScale in 0.4f..1.3f)
                assertTrue(shade.strokeScale in 0.8f..1.3f)
            }
        }
    }

    @Test
    fun sulyKomolyTemanalNagyobb() {
        assertTrue(WireframeFace.weight(Mood.THINKING) > WireframeFace.weight(Mood.LAUGH))
        assertTrue(WireframeFace.weight(Mood.SAD) > WireframeFace.weight(Mood.HAPPY))
        for (mood in Mood.values()) {
            assertTrue(WireframeFace.weight(mood) in 0f..1f)
        }
        // Komoly témánál határozottabb vonal, könnyűnél halványabb.
        val serious = WireframeFace.shade(Mood.THINKING, 12)
        val light = WireframeFace.shade(Mood.LAUGH, 12)
        assertTrue(serious.strokeScale > light.strokeScale)
        assertTrue(serious.alphaScale > light.alphaScale)
        // Játékosnál világosabb, gondolkodásnál türkizesebb (több kék).
        assertTrue(light.g > serious.g)
        assertTrue(serious.b > WireframeFace.shade(Mood.NEUTRAL, 12).b)
    }

    @Test
    fun ejszakaEsAlmosanTompabb() {
        val day = WireframeFace.shade(Mood.NEUTRAL, 12)
        val evening = WireframeFace.shade(Mood.NEUTRAL, 22)
        val night = WireframeFace.shade(Mood.NEUTRAL, 2)
        assertTrue(evening.g < day.g)
        assertTrue(night.g < evening.g)
        assertTrue(night.alphaScale < day.alphaScale)
        val sleepy = WireframeFace.shade(Mood.SLEEPY, 12)
        assertTrue(sleepy.g < day.g)
    }

    @Test
    fun razaskorSemPiros() {
        // Rázáskor a piros szem a jelzés, a drótváz zöld marad.
        val shake = WireframeFace.shade(Mood.ANGRY, 12)
        assertTrue(shake.g > shake.r)
        assertTrue(shake.g > shake.b)
    }
}
