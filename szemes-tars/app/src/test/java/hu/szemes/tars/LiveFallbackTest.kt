package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A visszaesés terve (LiveFallback): minden hibás lezárásnál a lánc vesz
 * át, a függő mondat pontosan egyszer megy át; felhasználói kilépésnél
 * sosem indul lánc; hálózat nélkül csak a gépelős út marad.
 */
class LiveFallbackTest {

    @Test
    fun felhasznaloiKilepesnelNincsLanc() {
        assertEquals(
            LiveFallback.Plan(null, LiveFallback.Next.STOP),
            LiveFallback.plan(LiveEnd.USER, "Függő mondat", hasNet = true),
        )
        assertEquals(
            LiveFallback.Plan(null, LiveFallback.Next.STOP),
            LiveFallback.plan(LiveEnd.USER, null, hasNet = false),
        )
    }

    @Test
    fun mindenHibaLancotKapAFuggoMondattal() {
        for (end in LiveEnd.values()) {
            if (end == LiveEnd.USER) continue
            assertEquals(
                "hibás terv: $end",
                LiveFallback.Plan("Függő mondat", LiveFallback.Next.LISTEN),
                LiveFallback.plan(end, "Függő mondat", hasNet = true),
            )
        }
    }

    @Test
    fun halozatNelkulCsakGepeles() {
        for (end in LiveEnd.values()) {
            if (end == LiveEnd.USER) continue
            assertEquals(
                "hibás terv: $end",
                LiveFallback.Plan("Függő mondat", LiveFallback.Next.TYPED_ONLY),
                LiveFallback.plan(end, "Függő mondat", hasNet = false),
            )
        }
    }

    @Test
    fun fuggoMondatNelkulIsLancIndul() {
        assertEquals(
            LiveFallback.Plan(null, LiveFallback.Next.LISTEN),
            LiveFallback.plan(LiveEnd.NETWORK, null, hasNet = true),
        )
        assertEquals(
            LiveFallback.Plan(null, LiveFallback.Next.TYPED_ONLY),
            LiveFallback.plan(LiveEnd.QUOTA, null, hasNet = false),
        )
    }
}
