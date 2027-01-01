package hu.szemes.tars

/**
 * Hívásfigyelés az élő módban (tiszta, Android-függés nélkül,
 * JVM-teszttel ellenőrizhető). Fókusszal futó ülésben a
 * hangfókusz-figyelő lépteti ki a társat, ha hívás érkezik.
 * Fókusz nélküli ülésben (második fókuszelutasítás utáni indulás)
 * nincs ilyen figyelő: ott a társ a hívásba is bebeszélhetne.
 * Claude kis köre (a PR #67 utáni irány): ilyen ülésben az őr
 * (ticker) nézi a telefon hívásmódját, és kiléptet.
 *
 * A döntés: kilépés csak fókusz nélküli ülésben és nem normál
 * módban. Fókuszos ülésben ez a szabály sosem lép közbe — ott a
 * fókuszfigyelő az illetékes, a két út nem ütközhet.
 */
object LiveCallWatch {

    /**
     * Ki kell-e lépnie az élő módnak hívás miatt ebben az ütemben.
     * A focusHeld a fókusz megszerzésének eredménye, a modeNormal
     * a telefon aktuális módja (MODE_NORMAL-e).
     */
    fun shouldExit(focusHeld: Boolean, modeNormal: Boolean): Boolean =
        !focusHeld && !modeNormal
}
