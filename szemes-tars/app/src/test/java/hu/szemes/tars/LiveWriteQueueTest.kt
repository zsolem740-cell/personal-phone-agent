package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A LiveWriteQueue írási sora: Claude bukás-előbb esete a PR #66
 * javítóköréhez — több darab, kis puffer, a kiírt bájtok pontosan
 * egyezzenek a küldöttekkel (sorrendben, ismétlés nélkül). A régi,
 * menet-lokális offsetes író ezen a teszten megbukik: tele puffernél
 * a darabot elölről írná.
 */
class LiveWriteQueueTest {

    /**
     * Az íróhurok modellje: a „lejátszó” menetenként legfeljebb
     * capacity bájtót fogad (0 = tele puffer, az írás elakad, a darab
     * a sorban marad, és a következő menetnek a félbemaradt pozícióról
     * kell folytatnia). A kimenet a fogadott bájtok sorozata.
     */
    private fun drain(queue: LiveWriteQueue, capacities: List<Int>): ByteArray {
        val out = mutableListOf<Byte>()
        var pass = 0
        while (!queue.isEmpty() && pass < capacities.size * 4 + 16) {
            val capacity = capacities[pass % capacities.size]
            pass++
            var budget = capacity
            while (budget > 0 && !queue.isEmpty()) {
                val head = queue.head()!!
                val n = minOf(head.remaining, budget)
                for (i in 0 until n) out += head.bytes[head.offset + i]
                queue.onWritten(n)
                budget -= n
            }
        }
        return out.toByteArray()
    }

    @Test
    fun `tobb darab kis pufferrel pontosan a kuldott bajtok jonnek ki`() {
        val a = ByteArray(100) { it.toByte() }
        val b = ByteArray(50) { (100 + it).toByte() }
        val c = ByteArray(70) { (200 + it).toByte() }
        val queue = LiveWriteQueue()
        queue.offer(a, 1)
        queue.offer(b, 1)
        queue.offer(c, 1)
        // Kis, változó puffer: elakadás (0) is van köztük.
        val written = drain(queue, listOf(30, 0, 45, 10, 0, 60))
        assertTrue(queue.isEmpty())
        assertEquals(0, queue.queuedBytes())
        assertTrue((a + b + c).contentEquals(written))
    }

    @Test
    fun `a sorban allo bajtok a tenyleges irassal fogynak`() {
        val queue = LiveWriteQueue()
        queue.offer(ByteArray(100), 1)
        queue.offer(ByteArray(50), 1)
        assertEquals(150, queue.queuedBytes())
        queue.onWritten(40)
        assertEquals(110, queue.queuedBytes())
        assertEquals(60, queue.head()!!.remaining)
        queue.onWritten(60)
        assertEquals(50, queue.queuedBytes())
        assertEquals(50, queue.head()!!.remaining)
    }

    @Test
    fun `a regi sorszamu darabok eldobodnak, az ujak maradnak`() {
        val queue = LiveWriteQueue()
        queue.offer(ByteArray(100) { 1 }, 1)
        queue.offer(ByteArray(50) { 2 }, 2)
        queue.onWritten(30) // az első darab részben beírva
        queue.dropStale(2)
        assertEquals(50, queue.queuedBytes())
        assertEquals(2L, queue.head()!!.generation)
    }

    @Test
    fun `a fej darab eldobhato irasi hibanal`() {
        val queue = LiveWriteQueue()
        queue.offer(ByteArray(100) { 1 }, 1)
        queue.offer(ByteArray(50) { 2 }, 1)
        queue.onWritten(30)
        queue.dropHead()
        assertEquals(50, queue.queuedBytes())
        assertEquals(50, queue.head()!!.remaining)
        queue.dropHead()
        assertTrue(queue.isEmpty())
        // Üres soron is biztonságos hívni.
        queue.dropHead()
        assertTrue(queue.isEmpty())
    }

    @Test
    fun `az urites a teljes sort eldobja`() {
        val queue = LiveWriteQueue()
        queue.offer(ByteArray(100), 1)
        queue.offer(ByteArray(50), 1)
        queue.onWritten(25)
        queue.clear()
        assertTrue(queue.isEmpty())
        assertEquals(0, queue.queuedBytes())
    }
}
