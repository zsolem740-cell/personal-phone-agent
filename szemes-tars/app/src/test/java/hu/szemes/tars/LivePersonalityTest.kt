package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A Personality.promptFor szabály-paramétere: az alapértelmezett kimenet
 * betűre a mostani prompt (a TOOL_RULES az alap), a LIVE_RULES csak a záró
 * szabályblokkot cseréli, a személyiség része változatlan.
 */
class LivePersonalityTest {

    @Test
    fun alapertelmezettBetureAToolRules() {
        val p = Persona()
        assertEquals(Personality.promptFor(p, TOOL_RULES), Personality.promptFor(p))
        assertTrue(Personality.promptFor(p).endsWith(TOOL_RULES))
    }

    @Test
    fun liveRulesCsakAZaroBlokkotCsereli() {
        val p = Persona()
        val live = Personality.promptFor(p, LIVE_RULES)
        assertTrue(live.endsWith(LIVE_RULES))
        assertFalse(live.contains("remember_fact"))
        // A személyiség része a szabályblokk előtt azonos a mostani promptéval.
        val head = Personality.promptFor(p).removeSuffix(TOOL_RULES)
        assertTrue(live.removeSuffix(LIVE_RULES) == head)
    }
}
