package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A folytató kapcsolat hibaosztályozása (PR C specifikáció, 6.4, E6):
 * amíg az új kapcsolat nem kész, minden hibája GO_AWAY — különben egy
 * lejárt azonosító az újraindításig zárolná a Live-ot.
 */
class LiveEndRulesResumeTest {

    @Test
    fun `1 - folytatas kozben minden kod GO_AWAY`() {
        for (code in listOf(401, 404, 429, 1006, 1007, 1008, 1011)) {
            assertEquals("kód $code", LiveEnd.GO_AWAY, LiveEndRules.classifyFor(true, code, ""))
        }
        assertEquals(
            LiveEnd.GO_AWAY,
            LiveEndRules.classifyFor(true, 1011, "RESOURCE_EXHAUSTED"),
        )
    }

    @Test
    fun `2 - nem folytatasnal a regi osztalyozas marad`() {
        assertEquals(LiveEnd.AUTH, LiveEndRules.classifyFor(false, 1008, ""))
        assertEquals(LiveEnd.CONFIG, LiveEndRules.classifyFor(false, 1007, ""))
        assertEquals(LiveEnd.QUOTA, LiveEndRules.classifyFor(false, 429, ""))
        assertEquals(LiveEnd.NETWORK, LiveEndRules.classifyFor(false, 1006, ""))
    }
}
