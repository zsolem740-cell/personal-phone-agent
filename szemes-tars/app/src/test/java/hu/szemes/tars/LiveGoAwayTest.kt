package hu.szemes.tars

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A goAway zárási döntése (PR #64 javítókör, Claude 5. pontja): a
 * goAway és a turnComplete csak jelez — zárni akkor szabad, ha a válasz
 * kész és a hangja is lement. A régi kód a goAway-nél azonnal zárt,
 * így az utolsó válasz lejátszásra váró része levágódott.
 */
class LiveGoAwayTest {

    @Test
    fun `goaway es minden kesz - zarni kell`() {
        assertTrue(LiveGoAway.shouldClose(goAway = true, responseInFlight = false, speaking = false))
    }

    @Test
    fun `goaway, de a valasz meg szol - nem zar`() {
        assertFalse(LiveGoAway.shouldClose(goAway = true, responseInFlight = false, speaking = true))
    }

    @Test
    fun `goaway, de a valasz meg uton van - nem zar`() {
        assertFalse(LiveGoAway.shouldClose(goAway = true, responseInFlight = true, speaking = false))
        assertFalse(LiveGoAway.shouldClose(goAway = true, responseInFlight = true, speaking = true))
    }

    @Test
    fun `goaway nelkul emiatt sosem zar`() {
        assertFalse(LiveGoAway.shouldClose(goAway = false, responseInFlight = false, speaking = false))
    }
}
