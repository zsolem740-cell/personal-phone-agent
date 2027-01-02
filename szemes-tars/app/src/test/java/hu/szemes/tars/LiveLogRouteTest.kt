package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A hangút hat naplósora betűre pontosan (hangút-javítás specifikáció,
 * 6. szakasz): ezekből olvasható ki a telefonos próbán, hogy a módváltást
 * a rendszer átvette-e, hol szól valójában a hang, és a mód kilépéskor
 * visszaállt-e. A sorok csak mód- és eszközneveket és számokat
 * tartalmaznak, beszélgetés-szöveget sosem.
 */
class LiveLogRouteTest {

    @Test
    fun `a belepessor az atvetelt mutatja`() {
        assertEquals(
            "hangút belépés: mód NORMAL → IN_COMMUNICATION, engedély: igen",
            LiveLog.routeEnterLine("NORMAL", "IN_COMMUNICATION", permitted = true),
        )
    }

    @Test
    fun `a mod el sor az eltelt idot is adja`() {
        assertEquals(
            "hangút mód él: IN_COMMUNICATION (42 ms)",
            LiveLog.routeModeLiveLine("IN_COMMUNICATION", 42L),
        )
    }

    @Test
    fun `a kimenetsor a hivas-hangerot is adja`() {
        assertEquals(
            "hangút kimenet: hangszóró, elfogadva: igen, hívás-hangerő 6/8",
            LiveLog.routeOutputLine("hangszóró", accepted = true, volume = 6, volumeMax = 8),
        )
    }

    @Test
    fun `a visszhangszuro sor minden allapotot megnevez`() {
        assertEquals(
            "hangút visszhangszűrő: elérhető: igen, csatolva: igen, bekapcsolva: igen",
            LiveLog.routeAecLine(available = true, attached = true, enabled = true),
        )
        assertEquals(
            "hangút visszhangszűrő: elérhető: igen, csatolva: nem, bekapcsolva: nem",
            LiveLog.routeAecLine(available = true, attached = false, enabled = false),
        )
    }

    @Test
    fun `a lejatszassor a tenyleges kimenetet nevezi meg`() {
        assertEquals(
            "hangút lejátszás: hangszóró",
            LiveLog.routePlaybackLine("hangszóró"),
        )
    }

    @Test
    fun `a kilepessor a visszaallast mutatja`() {
        assertEquals(
            "hangút kilépés: mód IN_COMMUNICATION → NORMAL",
            LiveLog.routeExitLine("IN_COMMUNICATION", "NORMAL"),
        )
    }
}
