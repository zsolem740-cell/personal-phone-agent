package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A LiveRoute tiszta döntései (hangút-javítás specifikáció, 7. szakasz):
 * módkérés csak normál módból, a saját kommunikációs mód nem hívás,
 * a kimenetválasztás sorrendje, és a naplóba kerülő nevek. A számok az
 * AudioManager és az AudioDeviceInfo állandói.
 */
class LiveRouteTest {

    @Test
    fun `modkeres csak normal modbol`() {
        assertTrue(LiveRoute.shouldSetMode(0))
        for (mode in 1..6) {
            assertFalse("mód $mode", LiveRoute.shouldSetMode(mode))
        }
    }

    @Test
    fun `normal mod sosem hivas`() {
        assertFalse(LiveRoute.isCall(0, held = true))
        assertFalse(LiveRoute.isCall(0, held = false))
    }

    @Test
    fun `a sajat kommunikacios mod nem hivas, a masik igen`() {
        assertFalse(LiveRoute.isCall(3, held = true))
        assertTrue(LiveRoute.isCall(3, held = false))
    }

    @Test
    fun `csenges es hivas mindig hivas`() {
        for (held in listOf(true, false)) {
            assertTrue(LiveRoute.isCall(1, held))
            assertTrue(LiveRoute.isCall(2, held))
        }
    }

    @Test
    fun `hivasfigyeles fokusz nelkul sajat modban marad, mobilhivasnal kilep`() {
        // A ticker a LiveCallWatch döntését a LiveRoute.isCall alapján
        // számolt modeNormal értékkel hívja: a saját módunk nem
        // léptethet ki, a mobilhívás igen.
        val ownModeNormal = !LiveRoute.isCall(3, held = true)
        assertFalse(LiveCallWatch.shouldExit(focusHeld = false, modeNormal = ownModeNormal))
        val mobileCallNormal = !LiveRoute.isCall(2, held = false)
        assertTrue(LiveCallWatch.shouldExit(focusHeld = false, modeNormal = mobileCallNormal))
    }

    @Test
    fun `kimenet belso hangszorok kozul a hangszoro`() {
        assertEquals(2, LiveRoute.pickOutput(listOf(1, 2)))
    }

    @Test
    fun `kimenet kulso eszkoz mindig nyer a belsokkel szemben`() {
        for (external in listOf(3, 4, 22, 11, 26, 23, 7)) {
            assertEquals(
                "külső típus $external",
                external,
                LiveRoute.pickOutput(listOf(1, 2, external)),
            )
        }
    }

    @Test
    fun `kimenet sorrend usb a bluetooth le elott, az a hivas-bluetooth elott`() {
        assertEquals(22, LiveRoute.pickOutput(listOf(2, 7, 26, 22)))
        assertEquals(26, LiveRoute.pickOutput(listOf(2, 7, 26)))
    }

    @Test
    fun `kimenet nincs valaszthato eszkoz`() {
        assertNull(LiveRoute.pickOutput(listOf(1)))
        assertNull(LiveRoute.pickOutput(emptyList()))
        assertNull(LiveRoute.pickOutput(listOf(9, 18)))
    }

    @Test
    fun `nevek a naplosorokba`() {
        assertEquals("IN_COMMUNICATION", LiveRoute.modeName(3))
        assertEquals("egyéb (9)", LiveRoute.modeName(9))
        assertEquals("hangszóró", LiveRoute.outputName(2))
        assertEquals("ismeretlen", LiveRoute.outputName(null))
    }
}
