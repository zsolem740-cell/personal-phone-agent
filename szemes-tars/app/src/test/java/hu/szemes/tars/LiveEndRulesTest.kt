package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A lezárás osztályozása (LiveEndRules): az 5. szakasz minden kódja a
 * helyére kerül; az ismeretlen kód SERVER.
 */
class LiveEndRulesTest {

    @Test
    fun keretKodokEsOkok() {
        assertEquals(LiveEnd.QUOTA, LiveEndRules.classify(429, "", timedOut = false))
        assertEquals(LiveEnd.QUOTA, LiveEndRules.classify(1000, "RESOURCE_EXHAUSTED", timedOut = false))
        assertEquals(LiveEnd.QUOTA, LiveEndRules.classify(1000, "quota_exceeded", timedOut = false))
        assertEquals(LiveEnd.QUOTA, LiveEndRules.classify(1000, "rate_limit_exceeded", timedOut = false))
    }

    @Test
    fun ezer11OnmagabanNemKeret() {
        // Az 1011 belső hibát, átmeneti kiesést és lejárt munkamenetet is
        // jelölhet: keretre utaló szöveg nélkül SERVER, szöveggel QUOTA.
        assertEquals(LiveEnd.SERVER, LiveEndRules.classify(1011, "", timedOut = false))
        assertEquals(LiveEnd.SERVER, LiveEndRules.classify(1011, "Internal error encountered", timedOut = false))
        assertEquals(LiveEnd.QUOTA, LiveEndRules.classify(1011, "RESOURCE_EXHAUSTED: quota exceeded", timedOut = false))
        assertEquals(LiveEnd.QUOTA, LiveEndRules.classify(1000, "too_many_requests", timedOut = false))
        assertEquals(LiveEnd.QUOTA, LiveEndRules.classify(1000, "Rate_Limit hit for the project", timedOut = false))
    }

    @Test
    fun idotullepesSetupTimeout() {
        assertEquals(LiveEnd.SETUP_TIMEOUT, LiveEndRules.classify(1006, "", timedOut = true))
        assertEquals(LiveEnd.SETUP_TIMEOUT, LiveEndRules.classify(0, "", timedOut = true))
    }

    @Test
    fun hitelesitesiEsBeallitasiKodok() {
        assertEquals(LiveEnd.AUTH, LiveEndRules.classify(401, "", timedOut = false))
        assertEquals(LiveEnd.AUTH, LiveEndRules.classify(403, "", timedOut = false))
        assertEquals(LiveEnd.AUTH, LiveEndRules.classify(1008, "", timedOut = false))
        assertEquals(LiveEnd.CONFIG, LiveEndRules.classify(1007, "", timedOut = false))
        assertEquals(LiveEnd.CONFIG, LiveEndRules.classify(404, "", timedOut = false))
    }

    @Test
    fun kapcsolatSzakadasNetwork() {
        assertEquals(LiveEnd.NETWORK, LiveEndRules.classify(1006, "", timedOut = false))
    }

    @Test
    fun ismeretlenKodServer() {
        assertEquals(LiveEnd.SERVER, LiveEndRules.classify(1000, "", timedOut = false))
        assertEquals(LiveEnd.SERVER, LiveEndRules.classify(1012, "", timedOut = false))
        assertEquals(LiveEnd.SERVER, LiveEndRules.classify(9999, "ismeretlen", timedOut = false))
    }
}
