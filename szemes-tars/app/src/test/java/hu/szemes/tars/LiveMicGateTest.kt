package hu.szemes.tars

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A LiveMicGate utócsend-ablaka: a beszéd vége után 400 ms-ig még
 * csend megy (a lecsengő saját hang ne szakítsa félbe a következő
 * kört), a határértékeken pontosan (Claude 6. pontja).
 */
class LiveMicGateTest {

    @Test
    fun `sosem beszelt, mehet a valodi hang`() {
        val gate = LiveMicGate()
        assertTrue(gate.sendReal(speaking = false, interruptible = false, nowMs = 1_000))
        assertTrue(gate.sendReal(speaking = false, interruptible = true, nowMs = 1_000))
    }

    @Test
    fun `beszed kozben az alapszabaly dont`() {
        val gate = LiveMicGate()
        // KI állásban beszéd közben csend megy (változatlan alapszabály).
        assertFalse(gate.sendReal(speaking = true, interruptible = false, nowMs = 1_000))
        // BE állásban beszéd közben megy a valódi hang (közbeszólás).
        assertTrue(gate.sendReal(speaking = true, interruptible = true, nowMs = 1_100))
    }

    @Test
    fun `a beszed vege utan 400 ms-ig csend megy`() {
        val gate = LiveMicGate()
        assertFalse(gate.sendReal(speaking = true, interruptible = false, nowMs = 1_000))
        assertFalse(gate.sendReal(speaking = false, interruptible = false, nowMs = 1_399))
        assertTrue(gate.sendReal(speaking = false, interruptible = false, nowMs = 1_400))
    }

    @Test
    fun `felbeszakithato modban nincs utoablak`() {
        // Közbevágáskor a kapu csendje a gazda mondatába vágna bele:
        // BE módban a beszéd vége után 1 ms-mal is valódi hang megy
        // (Claude javítópontja a PR #67 átnézésében).
        val gate = LiveMicGate()
        assertTrue(gate.sendReal(speaking = true, interruptible = true, nowMs = 2_000))
        assertTrue(gate.sendReal(speaking = false, interruptible = true, nowMs = 2_001))
        assertTrue(gate.sendReal(speaking = false, interruptible = true, nowMs = 2_399))
    }

    @Test
    fun `az uj beszed ujrainditja az ablakot`() {
        val gate = LiveMicGate()
        assertFalse(gate.sendReal(speaking = true, interruptible = false, nowMs = 1_000))
        assertTrue(gate.sendReal(speaking = false, interruptible = false, nowMs = 1_400))
        // Rövid újabb beszéd később: az ablak az új végéhez igazodik.
        assertFalse(gate.sendReal(speaking = true, interruptible = false, nowMs = 5_000))
        assertFalse(gate.sendReal(speaking = false, interruptible = false, nowMs = 5_399))
        assertTrue(gate.sendReal(speaking = false, interruptible = false, nowMs = 5_400))
    }
}
