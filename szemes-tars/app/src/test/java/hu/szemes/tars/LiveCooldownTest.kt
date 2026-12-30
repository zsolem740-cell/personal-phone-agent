package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kerethiba utáni várakozás (LiveCooldown): először 60 másodperc; 10
 * percen belüli ismétlődésnél a következő csendes-óceáni éjfél — téli és
 * nyári időszámításban is (a téli most-pont 04:00 PST, a nyári 05:00 PDT).
 */
class LiveCooldownTest {

    // 2026-01-15T12:00:00Z (tél, PST = UTC-8); a következő éjfél 2026-01-16T08:00:00Z.
    private val winterNow = 1_768_478_400_000L
    private val winterMidnight = 1_768_550_400_000L

    // 2026-07-15T12:00:00Z (nyár, PDT = UTC-7); a következő éjfél 2026-07-16T07:00:00Z.
    private val summerNow = 1_784_116_800_000L
    private val summerMidnight = 1_784_185_200_000L

    @Test
    fun elsoHiba60Masodperc() {
        val cooldown = LiveCooldown()
        assertFalse(cooldown.blocked(winterNow))
        assertEquals(winterNow + 60_000L, cooldown.onQuota(winterNow))
        assertTrue(cooldown.blocked(winterNow + 59_999L))
        assertFalse(cooldown.blocked(winterNow + 60_000L))
    }

    @Test
    fun masodikHiba10PercenBelulEjfeligTart() {
        val cooldown = LiveCooldown()
        cooldown.onQuota(winterNow)
        val until = cooldown.onQuota(winterNow + 5 * 60_000L)
        assertEquals(winterMidnight, until)
        assertTrue(cooldown.blocked(winterMidnight - 1))
        assertFalse(cooldown.blocked(winterMidnight))
    }

    @Test
    fun masodikHibaNyariIdoszamitasbanIsEjfeligTart() {
        val cooldown = LiveCooldown()
        cooldown.onQuota(summerNow)
        assertEquals(summerMidnight, cooldown.onQuota(summerNow + 60_000L))
    }

    @Test
    fun tizPercUtanUjraElsoHiba() {
        val cooldown = LiveCooldown()
        cooldown.onQuota(winterNow)
        val later = winterNow + 11 * 60_000L
        assertEquals(later + 60_000L, cooldown.onQuota(later))
    }

    @Test
    fun kovetkezoCsendesOceaniEjfel() {
        assertEquals(winterMidnight, LiveCooldown.nextPacificMidnight(winterNow))
        assertEquals(summerMidnight, LiveCooldown.nextPacificMidnight(summerNow))
    }
}
