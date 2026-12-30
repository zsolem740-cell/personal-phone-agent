package hu.szemes.tars

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Előzmény-írási kapu (0.3 terv, 4. lépés, javítókör): a körpár csak
 * változatlan beszélgetés-generációnál kerül az előzménybe. A korábbi,
 * név alapú őr oda-vissza koppintásnál átengedte volna a régi kört (a név
 * a kör végén már újra egyezett), a generációs kapu nem engedi át.
 */
class HistoryGateTest {

    @Test
    fun valtozatlanGeneracioAtenged() {
        assertTrue(HistoryGate.sameConversation(3, 3))
    }

    @Test
    fun egyValtasMegallit() {
        assertFalse(HistoryGate.sameConversation(3, 4))
    }

    @Test
    fun odaVisszaKoppintasIsMegallit() {
        // A kör az 5-ös generációban indult; közben másik beszélő (6),
        // majd vissza az eredetire (7): a beszélő neve a kör végén újra
        // a régi, a generáció viszont nem.
        assertFalse(HistoryGate.sameConversation(5, 7))
    }
}
