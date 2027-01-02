package hu.szemes.tars

/** Az élő beszélgetés lezárulásának oka; a visszaesést a LiveFallback tervezi rá. */
enum class LiveEnd {
    /** Keret kimerült vagy túl gyors kérés: a lánc veszi át, várakozási idővel. */
    QUOTA,

    /** A kapcsolat megszakadt: a lánc veszi át. */
    NETWORK,

    /** A setup 6 másodperc alatt nem készült el: a lánc veszi át. */
    SETUP_TIMEOUT,

    /** Egyéb szerverhiba: a lánc veszi át. */
    SERVER,

    /** Hitelesítési hiba (401/403/1008): a lánc veszi át, a Live zárolva az újraindításig vagy kulcs-/modell-módosításig. */
    AUTH,

    /** Beállítási hiba (1007/404): a lánc veszi át, a Live zárolva az újraindításig vagy kulcs-/modell-módosításig. */
    CONFIG,

    /** A szerver bontást jelzett: a kör végén a lánc veszi át (a PR C-től újrakapcsolódás). */
    GO_AWAY,

    /** Elmúlt 23:00: a futó mondat befejeződik, utána a lánc, hang nélkül. */
    NIGHT,

    /** Felhasználói vagy rendszerkilépés (gomb, hosszú nyomás, leállító szó, gépelés, háttér, beállítások, hangfókusz elvesztése, 150 mp csend): vége, nincs átadás. */
    USER,
}

/**
 * A kapcsolat lezárulásának osztályozása zárókód, záróok és időtúllépés
 * alapján (tiszta, Android-függés nélkül, JVM-teszttel ellenőrizhető).
 * Az ismeretlen kód SERVER: a lánc minden hibánál átveszi, a társ sosem
 * marad néma.
 *
 * Keret csak a 429-es kódnál, vagy ha a záróok szövege keretre utal. Az
 * 1011 önmagában NEM keret: a Google hibatáblája szerint belső hibát,
 * átmeneti kiesést és lejárt munkamenetet is jelölhet — ilyen szöveg
 * nélkül SERVER, különben két átmeneti hiba a várakozási szabály miatt
 * csendes-óceáni éjfélig letiltaná a Live-ot.
 */
object LiveEndRules {

    fun classify(code: Int, reason: String, timedOut: Boolean): LiveEnd {
        if (timedOut) return LiveEnd.SETUP_TIMEOUT
        val r = reason.lowercase()
        if (code == 429 || "quota" in r || "resource_exhausted" in r ||
            "rate_limit" in r || "too_many_requests" in r
        ) {
            return LiveEnd.QUOTA
        }
        return when (code) {
            401, 403, 1008 -> LiveEnd.AUTH
            404, 1007 -> LiveEnd.CONFIG
            1006 -> LiveEnd.NETWORK
            else -> LiveEnd.SERVER
        }
    }

    /**
     * A folytató kapcsolat osztályozása (PR C, E6): amíg az új kapcsolat
     * nem kész (resuming), minden hibája GO_AWAY, kódtól függetlenül —
     * különben egy lejárt azonosító 1008/1007 kódja AUTH/CONFIG ágra
     * futna, és mindkettő az újraindításig zárolná a Live-ot.
     */
    fun classifyFor(resuming: Boolean, code: Int, reason: String): LiveEnd {
        if (resuming) return LiveEnd.GO_AWAY
        return classify(code, reason, timedOut = false)
    }
}
