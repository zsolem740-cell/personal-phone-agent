package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Micro Life első kör tesztek: súlyozott véletlen meglévő mozgásokból.
 * Seedelt véletlennel determinisztikusak.
 */
class MicroBehaviorTest {

    private fun next(
        micro: MicroBehavior,
        state: LifeEngine.State = LifeEngine.State.IDLE,
        alive: Boolean = true,
        paused: Boolean = false,
        sleepy: Boolean = false,
        hour: Int = 12,
    ) = micro.next(state, alive, paused, sleepy, hour)

    @Test
    fun sulyeloszlasAPihenesNegyvenSzazalek() {
        val micro = MicroBehavior(Random(42))
        val counts = mutableMapOf<MicroBehavior.Movement, Int>()
        val draws = 20000
        repeat(draws) {
            val d = next(micro)!!
            counts[d.movement] = (counts[d.movement] ?: 0) + 1
        }
        for ((movement, weight) in MicroBehavior.BASE_WEIGHTS) {
            val ratio = (counts[movement] ?: 0).toDouble() / draws
            val expected = weight / 100.0
            // Az ismétlés-kerülése torzít (a nagy súlyú mozgás ritkábban
            // ismételhető), ezért bő a tolerancia; a lényeg a nagyságrend
            // és a pihenés 40% körüli aránya.
            assertTrue(
                "$movement aránya $ratio, várt kb. $expected",
                kotlin.math.abs(ratio - expected) < 0.06,
            )
        }
        val restRatio = (counts[MicroBehavior.Movement.REST] ?: 0).toDouble() / draws
        assertTrue("pihenés aránya $restRatio", restRatio in 0.37..0.45)
    }

    @Test
    fun nincsKozvetlenIsmetlesPihenesKivetel() {
        val micro = MicroBehavior(Random(7))
        var prev: MicroBehavior.Movement? = null
        repeat(5000) {
            val d = next(micro)!!
            if (prev != null && prev != MicroBehavior.Movement.REST) {
                assertTrue(
                    "ismétlés: $prev után ${d.movement}",
                    d.movement != prev,
                )
            }
            prev = d.movement
        }
    }

    @Test
    fun beszelgetesiAllapotokbanSohaNincsMozgas() {
        val micro = MicroBehavior(Random(1))
        for (state in listOf(
            LifeEngine.State.LISTENING,
            LifeEngine.State.THINKING,
            LifeEngine.State.SPEAKING,
            LifeEngine.State.REACTING,
            LifeEngine.State.EXPRESSING,
        )) {
            assertNull("$state alatt mozgás indult", next(micro, state = state))
        }
    }

    @Test
    fun aliveKiEsPauseAlattSohaNincsMozgas() {
        val micro = MicroBehavior(Random(1))
        assertNull(next(micro, alive = false))
        assertNull(next(micro, paused = true))
        assertNull(next(micro, alive = false, paused = true, sleepy = true))
    }

    @Test
    fun estiLassulasEsEjszakaiUtem() {
        // Súlyok: este a játékos feleződik, éjszaka negyedelődik,
        // a pihenés súlya nő, az összeg 100 marad.
        val day = MicroBehavior.weights(12)
        val evening = MicroBehavior.weights(21)
        val night = MicroBehavior.weights(23)
        assertEquals(100, day.values.sum())
        assertEquals(100, evening.values.sum())
        assertEquals(100, night.values.sum())
        for (m in MicroBehavior.PLAYFUL) {
            assertTrue("$m este nem csökkent", (evening[m] ?: 0) < (day[m] ?: 0))
            assertTrue("$m éjszaka nem csökkent tovább", (night[m] ?: 0) <= (evening[m] ?: 0))
        }
        assertTrue((evening[MicroBehavior.Movement.REST] ?: 0) > 40)
        assertTrue(
            (night[MicroBehavior.Movement.REST] ?: 0) >
                (evening[MicroBehavior.Movement.REST] ?: 0),
        )
        assertEquals(1.0, MicroBehavior.waitMultiplier(12), 0.0)
        assertEquals(1.5, MicroBehavior.waitMultiplier(21), 0.0)
        assertEquals(2.0, MicroBehavior.waitMultiplier(23), 0.0)
        assertEquals(2.0, MicroBehavior.waitMultiplier(3), 0.0)
        // A várakozás este és éjszaka ténylegesen hosszabb tartományban van.
        val micro = MicroBehavior(Random(3))
        repeat(200) {
            val d = next(micro, hour = 21)!!
            assertTrue(d.waitMs in 3750..9750)
        }
        repeat(200) {
            val d = next(micro, hour = 23)!!
            assertTrue(d.waitMs in 5000..13000)
        }
    }

    @Test
    fun almosAllapotbanCsakLassuPislogas() {
        val micro = MicroBehavior(Random(5))
        repeat(100) {
            val d = next(micro, sleepy = true)!!
            assertEquals(MicroBehavior.Movement.SLOW_BLINK, d.movement)
            assertEquals(MicroBehavior.BlinkMode.SLOW, d.blinkMode)
            assertNull(d.flashMood)
            assertNull(d.gazeX)
        }
        val d = next(micro, state = LifeEngine.State.SLEEPY)!!
        assertEquals(MicroBehavior.Movement.SLOW_BLINK, d.movement)
    }

    @Test
    fun idokozokEsIdotartamokHatarokonBelul() {
        val micro = MicroBehavior(Random(9))
        repeat(5000) {
            val d = next(micro)!!
            assertTrue("várakozás ${d.waitMs}", d.waitMs in 2500..6500)
            when (d.movement) {
                MicroBehavior.Movement.REST ->
                    assertTrue(d.durationMs in 4000..10000)
                MicroBehavior.Movement.LOOK_AROUND -> {
                    assertTrue(d.durationMs in 1200..2500)
                    assertTrue((d.gazeX ?: 2f) in -1f..1f)
                    assertTrue((d.gazeY ?: 2f) in -0.5f..0.5f)
                }
                MicroBehavior.Movement.CURIOUS -> {
                    assertEquals(1600L, d.durationMs)
                    assertEquals(Mood.THINKING, d.flashMood)
                    assertTrue(kotlin.math.abs(d.gazeX ?: 0f) in 0.6f..1.0f)
                }
                MicroBehavior.Movement.WINK ->
                    assertEquals(Mood.WINK, d.flashMood)
                MicroBehavior.Movement.HAPPY ->
                    assertEquals(Mood.HAPPY, d.flashMood)
                MicroBehavior.Movement.THINKING ->
                    assertEquals(Mood.THINKING, d.flashMood)
                MicroBehavior.Movement.SURPRISED ->
                    assertEquals(Mood.SURPRISED, d.flashMood)
                MicroBehavior.Movement.DOUBLE_BLINK -> {
                    assertEquals(500L, d.durationMs)
                    assertEquals(MicroBehavior.BlinkMode.DOUBLE, d.blinkMode)
                }
                MicroBehavior.Movement.SLOW_BLINK -> {
                    assertEquals(600L, d.durationMs)
                    assertEquals(MicroBehavior.BlinkMode.SLOW, d.blinkMode)
                }
            }
        }
    }

    @Test
    fun szivEsRazasNincsAKeszletben() {
        // A dobogó szív (LOVE) és a rázás-reakció (ANGRY piros szem)
        // eseményvezérelt marad: véletlen villanásként soha nem jöhet.
        val micro = MicroBehavior(Random(11))
        repeat(10000) {
            val d = next(micro)!!
            assertTrue(d.flashMood != Mood.LOVE)
            assertTrue(d.flashMood != Mood.ANGRY)
            assertTrue(d.flashMood != Mood.LAUGH)
            assertTrue(d.flashMood != Mood.SAD)
            assertTrue(d.flashMood != Mood.SLEEPY)
        }
        assertTrue(
            MicroBehavior.BASE_WEIGHTS.keys.none {
                it.name.contains("LOVE") || it.name.contains("SHAKE")
            },
        )
    }

    @Test
    fun ejszakaAblak_23tol5ig() {
        // A csendes órák ablaka — a ConversationViewModel isNight() döntése
        // is ezen a függvényen át megy, többek közt az offline-jelzés
        // éjszakai, csak szöveges formája is erre épül.
        assertFalse(MicroBehavior.isNight(22))
        assertTrue(MicroBehavior.isNight(23))
        assertTrue(MicroBehavior.isNight(0))
        assertTrue(MicroBehavior.isNight(4))
        assertFalse(MicroBehavior.isNight(5))
    }

    @Test
    fun nappalEsEste_nemEjszaka() {
        assertFalse(MicroBehavior.isNight(12))
        assertFalse(MicroBehavior.isNight(18))
        assertFalse(MicroBehavior.isNight(21))
    }
}
