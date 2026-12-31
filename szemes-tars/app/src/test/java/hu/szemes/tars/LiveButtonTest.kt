package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Az Élő gomb feliratai állapotonként: a gomb csak feliratot és színt
 * vált, a szerkezet sosem — a feliratoknak ezért minden állapotot
 * meg kell különböztetniük (a statikus felirat, a naiv változat, nem
 * mutatná, hogy az ülés él vagy kapcsolódik).
 */
class LiveButtonTest {

    @Test
    fun `nyugalmi felirat nappal`() {
        assertEquals("élő", LiveButton.label(LiveButton.Phase.OFF, night = false))
    }

    @Test
    fun `nyugalmi felirat ejszaka a nema lancot jelzi`() {
        assertEquals("élő · éjjel szövegesen", LiveButton.label(LiveButton.Phase.OFF, night = true))
    }

    @Test
    fun `kapcsolodas kozben`() {
        assertEquals("élő…", LiveButton.label(LiveButton.Phase.CONNECTING, night = false))
    }

    @Test
    fun `elo ulesnel a kilepest jelzi`() {
        assertEquals(
            "● élő · koppints a kilépéshez",
            LiveButton.label(LiveButton.Phase.ACTIVE, night = false),
        )
    }

    @Test
    fun `az allapotok feliratai kulonboznek`() {
        val labels = LiveButton.Phase.values().map { LiveButton.label(it, night = false) }
        assertEquals(labels.size, labels.toSet().size)
        assertNotEquals(
            LiveButton.label(LiveButton.Phase.OFF, night = false),
            LiveButton.label(LiveButton.Phase.OFF, night = true),
        )
    }
}
