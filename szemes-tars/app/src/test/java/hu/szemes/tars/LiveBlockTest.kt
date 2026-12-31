package hu.szemes.tars

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A LiveBlock zárolása: AUTH/CONFIG után ugyanaz a kulcs + modell nem
 * próbálkozik újra, de a kulcs vagy a modell módosítása feloldja — az
 * örök zárolás (a naiv változat) javítás után is blokkolna.
 */
class LiveBlockTest {

    @Test
    fun `zarolas nelkul nincs tiltas`() {
        val block = LiveBlock()
        assertFalse(block.blocked("kulcs-a", "gemini-4-live"))
    }

    @Test
    fun `ugyanaz a kulcs es modell zarolva van`() {
        val block = LiveBlock()
        block.block("kulcs-a", "gemini-4-live")
        assertTrue(block.blocked("kulcs-a", "gemini-4-live"))
    }

    @Test
    fun `uj kulcs feloldja a zarolast`() {
        val block = LiveBlock()
        block.block("kulcs-a", "gemini-4-live")
        assertFalse(block.blocked("kulcs-b", "gemini-4-live"))
    }

    @Test
    fun `uj modell feloldja a zarolast`() {
        val block = LiveBlock()
        block.block("kulcs-a", "gemini-4-live")
        assertFalse(block.blocked("kulcs-a", "gemini-live-1"))
    }

    @Test
    fun `a feloldas utan nincs tiltas`() {
        val block = LiveBlock()
        block.block("kulcs-a", "gemini-4-live")
        block.clear()
        assertFalse(block.blocked("kulcs-a", "gemini-4-live"))
    }
}
