package hu.szemes.tars

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A „nincs internet” jelzés időzítése a Live visszaesés TYPED_ONLY
 * ágában (PR #64 2. javítókör, Claude kisebb pontja): ha van függő
 * mondat, a jelzést a válasz UTÁN kell kitenni — a processHeard
 * állapotírásai (UiState notice nélkül) a közben kitett jelzést azonnal
 * felülírnák, és a jelzés eltűnne, mielőtt a felhasználó látná. Függő
 * mondat nélkül nincs válasz, ami felülírná: a jelzés azonnal kimehet.
 * A LISTEN és STOP ágban nincs ilyen fejléc-jelzés.
 */
class LiveNoticeTimingTest {

    @Test
    fun `typed only fuggo mondattal a jelzes a valasz utane`() {
        val plan = LiveFallback.plan(LiveEnd.NETWORK, "Függő mondat", hasNet = false)
        assertTrue(LiveFallback.noticeAfterAnswer(plan))
    }

    @Test
    fun `typed only fuggo mondat nelkul a jelzes azonnal kimehet`() {
        val plan = LiveFallback.plan(LiveEnd.QUOTA, null, hasNet = false)
        assertFalse(LiveFallback.noticeAfterAnswer(plan))
    }

    @Test
    fun `listen agban nincs fejlec-jelzes idozites`() {
        val plan = LiveFallback.plan(LiveEnd.NETWORK, "Függő mondat", hasNet = true)
        assertFalse(LiveFallback.noticeAfterAnswer(plan))
    }

    @Test
    fun `stop agban nincs jelzes`() {
        val plan = LiveFallback.plan(LiveEnd.USER, "Függő mondat", hasNet = false)
        assertFalse(LiveFallback.noticeAfterAnswer(plan))
    }
}
