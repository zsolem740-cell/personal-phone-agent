package hu.szemes.tars

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Egyszeri lezárás: csak az első lezáró zárhat le — a felismerő késői
 * visszahívása, egy második megszakítás vagy a korutin-megszakítás már
 * nem írhatja felül a lezárt eredményt.
 */
class OnceGateTest {

    @Test
    fun elsoLezaras_sikerul() {
        val gate = OnceGate()
        assertFalse(gate.isDone())
        assertTrue(gate.tryFinish())
        assertTrue(gate.isDone())
    }

    @Test
    fun masodikLezaras_nemSikerul() {
        val gate = OnceGate()
        assertTrue(gate.tryFinish())
        assertFalse(gate.tryFinish())
    }

    @Test
    fun sokadikLezaras_semSikerul() {
        val gate = OnceGate()
        assertTrue(gate.tryFinish())
        repeat(5) { assertFalse(gate.tryFinish()) }
        assertTrue(gate.isDone())
    }

    @Test
    fun kulonKapuk_fuggetlenek() {
        val a = OnceGate()
        val b = OnceGate()
        assertTrue(a.tryFinish())
        // A másik kapu állapota független: az még zárhat.
        assertFalse(b.isDone())
        assertTrue(b.tryFinish())
    }
}
