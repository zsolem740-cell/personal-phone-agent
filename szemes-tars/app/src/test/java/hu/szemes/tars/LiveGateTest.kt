package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Élő mód indítási kapuja (LiveGate): minden feltétel rendben → Live;
 * bármely hiány → a lánc; egyedül a mikrofon-engedély hiánya kérést jelent.
 */
class LiveGateTest {

    private fun decide(
        enabled: Boolean = true,
        hasKey: Boolean = true,
        hasMic: Boolean = true,
        hasNet: Boolean = true,
        night: Boolean = false,
        blocked: Boolean = false,
    ) = LiveGate.decide(enabled, hasKey, hasMic, hasNet, night, blocked)

    @Test
    fun mindenRendben_live() {
        assertEquals(LiveGate.Start.LIVE, decide())
    }

    @Test
    fun alapbolKikapcsolva_lanc() {
        assertEquals(LiveGate.Start.CHAIN, decide(enabled = false))
    }

    @Test
    fun ejjel_lanc() {
        assertEquals(LiveGate.Start.CHAIN, decide(night = true))
    }

    @Test
    fun kulcsNelkul_lanc() {
        assertEquals(LiveGate.Start.CHAIN, decide(hasKey = false))
    }

    @Test
    fun halozatNelkul_lanc() {
        assertEquals(LiveGate.Start.CHAIN, decide(hasNet = false))
    }

    @Test
    fun varakozasAlatt_lanc() {
        assertEquals(LiveGate.Start.CHAIN, decide(blocked = true))
    }

    @Test
    fun mikrofonNelkul_engedelykeres() {
        assertEquals(LiveGate.Start.NEED_MIC, decide(hasMic = false))
    }

    @Test
    fun mikrofonHianyEjjelAkkorIsLanc() {
        // Az éjszakai szabály erősebb az engedélykérésnél.
        assertEquals(LiveGate.Start.CHAIN, decide(hasMic = false, night = true))
    }
}
