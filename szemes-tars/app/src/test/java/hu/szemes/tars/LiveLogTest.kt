package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * A LiveLog naplósorai: a kulcs szó szerinti értéke sosem kerülhet a
 * naplóba (a szerver záróoka elvben tartalmazhatná), a kör- és zárósorok
 * pedig szerkezetüknél fogva csak számokat és az ok nevét tartalmazzák —
 * beszélgetés-szöveget nem.
 */
class LiveLogTest {

    @Test
    fun `a kulcs szo szerinti erteke kicserelodik`() {
        val key = "AIza-pelda-kulcs-ertek"
        val cleaned = LiveLog.redact("hiba tortent: $key miatt", key)
        assertFalse(cleaned.contains(key))
        assertEquals("hiba tortent: *** miatt", cleaned)
    }

    @Test
    fun `ures kulcsnal a szoveg valtozatlan`() {
        assertEquals("bármi", LiveLog.redact("bármi", ""))
        assertEquals("bármi", LiveLog.redact("bármi", "   "))
    }

    @Test
    fun `a kulcs minden elofordulasa kicserelodik`() {
        val cleaned = LiveLog.redact("x kulcs y kulcs", "kulcs")
        assertFalse(cleaned.contains("kulcs"))
    }

    @Test
    fun `a korsor csak a kort es a tokenszamot tartalmazza`() {
        assertEquals("élő kör 3: bemenet 8123 token", LiveLog.turnTokens(3, 8123))
    }

    @Test
    fun `a hangsor csak szamokat tartalmaz`() {
        assertEquals(
            "élő hang 3: félbeszakítás 1, kiürülés 2, szünet max 240 ms, tartalék min 35 ms",
            LiveLog.audioLine(3, 1, 2, 240L, 35L),
        )
        assertEquals(
            "élő hang 1: félbeszakítás 0, kiürülés 0, szünet max 0 ms, tartalék min 0 ms",
            LiveLog.audioLine(1, 0, 0, 0L, 0L),
        )
    }

    @Test
    fun `a zarosor forrassal es forras nelkul`() {
        assertEquals(
            "élő mód vége: USER, 0 kör, 0 mp [forrás: hangfókusz elutasítva]",
            LiveLog.endLine(LiveEnd.USER, -1, 0, 400L, "hangfókusz elutasítva"),
        )
        assertEquals(
            "élő mód vége: USER, 2 kör, 61 mp",
            LiveLog.endLine(LiveEnd.USER, -1, 2, 61_000L, "   "),
        )
    }

    @Test
    fun `a zarosor koddal es kod nelkul`() {
        assertEquals(
            "élő mód vége: QUOTA (kód 1011), 4 kör, 65 mp",
            LiveLog.endLine(LiveEnd.QUOTA, 1011, 4, 65_000L),
        )
        assertEquals(
            "élő mód vége: USER, 0 kör, 3 mp",
            LiveLog.endLine(LiveEnd.USER, -1, 0, 3_400L),
        )
    }
}
