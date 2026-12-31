package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A LiveCompression korlátai: a választott kiváltó- és célérték érvényes
 * páros, és a legsűrűbb mért perc vetítése a percenkénti vonal alatt
 * marad — tömörítés nélkül (a 0. szakasz 10 902 tokenes csúcsköre és
 * növő előzmény) ez nem teljesülne tartósan.
 */
class LiveCompressionTest {

    @Test
    fun `a valasztott ertekek ervenyes parost adnak`() {
        assertTrue(LiveCompression.valid(LiveCompression.TRIGGER_TOKENS, LiveCompression.TARGET_TOKENS))
    }

    @Test
    fun `a cel kisebb a kivaltotol, kulonben a paros ervenytelen`() {
        assertFalse(LiveCompression.valid(6_000, 10_000))
        assertFalse(LiveCompression.valid(10_000, 10_000))
        assertFalse(LiveCompression.valid(10_000, 0))
    }

    @Test
    fun `a legsurubb mert perc vetitese a vonal alatt marad`() {
        assertTrue(
            LiveCompression.withinBudget(
                LiveCompression.TRIGGER_TOKENS,
                LiveCompression.MAX_TURNS_PER_MINUTE,
                LiveCompression.MINUTE_BUDGET,
            )
        )
        assertEquals(50_000, LiveCompression.TRIGGER_TOKENS * LiveCompression.MAX_TURNS_PER_MINUTE)
    }

    @Test
    fun `a keret folotti kivalto atlepne a vonalat`() {
        // A naiv változat: ha a kiváltó a teljes percenkénti keret (65 000)
        // körül lenne, már egyetlen sűrű perc is átlépné a vonalat.
        assertFalse(LiveCompression.withinBudget(65_000, 5, LiveCompression.MINUTE_BUDGET))
        assertFalse(LiveCompression.withinBudget(20_000, 5, LiveCompression.MINUTE_BUDGET))
    }
}
