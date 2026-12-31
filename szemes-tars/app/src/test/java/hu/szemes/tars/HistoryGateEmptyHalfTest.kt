package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Az előzmény-felek kapuja (PR #64 javítókör, Claude 7. pontja): a
 * LiveTurns adhat olyan párt, amelynek egyik fele üres — üres
 * szövegrészre a Gemini hibát adhat, és az a láncot is elronthatja.
 * Az addToHistory ezért az üres felet kihagyja.
 */
class HistoryGateEmptyHalfTest {

    @Test
    fun `mindket fel toltott - mindketto bekerul`() {
        assertEquals(Pair(true, true), HistoryGate.halvesToAdd("Kérdés", "Válasz"))
    }

    @Test
    fun `ures felhasznaloi fel kimarad`() {
        assertEquals(Pair(false, true), HistoryGate.halvesToAdd("", "Válasz"))
    }

    @Test
    fun `ures valaszfel kimarad`() {
        assertEquals(Pair(true, false), HistoryGate.halvesToAdd("Kérdés", ""))
    }

    @Test
    fun `szokozos fel is uresnek szamit`() {
        assertEquals(Pair(false, true), HistoryGate.halvesToAdd("   ", "Válasz"))
        assertEquals(Pair(true, false), HistoryGate.halvesToAdd("Kérdés", "  "))
    }

    @Test
    fun `mindket fel ures - semmi sem kerul be`() {
        assertEquals(Pair(false, false), HistoryGate.halvesToAdd("", ""))
    }
}
