package hu.szemes.tars

/**
 * Az élő újrakapcsolódás (PR C) döntési magja: a folytatási azonosító, a
 * goAway-határidő és a váltási döntés tiszta állapota (Android- és
 * JSON-függés nélkül, JVM-teszttel ellenőrizhető). Maga nem szinkronizál,
 * ahogy a [LiveJitter] sem: a hívó (LiveSession) zárral védi minden
 * elérését.
 *
 * A mért viselkedés (szerverpróba, 2027-01-02): az azonosító a
 * kapcsolódáskor, a setupComplete körül érkezik, és a munkamenetre mutat,
 * nem pillanatképre — a később mondott mondatot is visszahozza. Kör után
 * új azonosító nem feltétlenül jön, ezért friss azonosítóra várni tilos:
 * mindig a legutóbbi jó használandó, akármilyen régi. Az azonosító csak
 * itt, memóriában él; naplóba, toString-be sosem kerül az értéke.
 */
class LiveResume {

    enum class Action { WAIT, SWITCH, HAND_OVER }

    private var handle: String? = null
    private var lastResumable: Boolean = false
    private var deadlineMs: Long? = null
    private var switching: Boolean = false
    private var switchStartMs: Long = 0L

    val hasHandle: Boolean get() = handle != null
    val isSwitching: Boolean get() = switching

    /**
     * Egy sessionResumptionUpdate földolgozása. Igaz, ha ez az első
     * használható azonosító, amióta a tároló üres (a kapcsolat indulása
     * vagy egy váltás óta) — a hívó ilyenkor írja ki a „folytatható”
     * naplóvonalat, kapcsolatonként egyszer. Váltás közben is tárol: az
     * új kapcsolat azonosítója a setupComplete előtt is megjöhet.
     *
     * A resumable=false az utolsó jó azonosítót nem törli, csak azt
     * jelzi, hogy ez most nem nyugodt pillanat; az ilyen üzenetben jövő
     * azonosító nem tárolódik. Az üres azonosító nullnak számít.
     */
    fun onUpdate(newHandle: String?, resumable: Boolean): Boolean {
        lastResumable = resumable
        if (!resumable) return false
        val value = newHandle?.takeIf { it.isNotEmpty() } ?: return false
        val first = handle == null
        handle = value
        return first
    }

    /**
     * A goAway jelzés: a határidő az érkezés + timeLeft − 2 mp.
     * Hiányzó timeLeftnél 10 mp-cel számolunk, az érték 0 és 600 mp
     * közé szorítva. Ismételt goAwaynél a korábbi (hamarabb lejáró)
     * határidő marad érvényben. Váltás közben hatástalan.
     */
    fun onGoAway(nowMs: Long, timeLeftSeconds: Long?) {
        if (switching) return
        val seconds = (timeLeftSeconds ?: DEFAULT_TIME_LEFT_S).coerceIn(0L, MAX_TIME_LEFT_S)
        val candidate = nowMs + (seconds - MARGIN_MS / 1_000L) * 1_000L
        val existing = deadlineMs
        deadlineMs = if (existing == null) candidate else minOf(existing, candidate)
    }

    /**
     * A döntési tábla (specifikáció 3.1): felülről lefelé az első
     * illeszkedő sor érvényes. Nyugodt pillanat: nincs válasz
     * folyamatban, nem szól hang, nincs függő mondat, és a legutóbbi
     * állapot folytatható.
     */
    fun decide(nowMs: Long, responseInFlight: Boolean, speaking: Boolean, pendingUser: Boolean): Action {
        val deadline = deadlineMs ?: return Action.WAIT
        if (switching) return Action.WAIT
        val busy = responseInFlight || speaking
        if (handle == null) {
            // Azonosító nélkül nincs mivel folytatni: nyugodt pillanatban
            // a mai út (a lánc) veszi át, különben várunk.
            return if (busy) Action.WAIT else Action.HAND_OVER
        }
        if (!busy && !pendingUser && lastResumable) return Action.SWITCH
        if (nowMs < deadline) return Action.WAIT
        // Határidőn függő mondattal nem váltunk (E4): a mondat elveszne,
        // ezért a lánc válaszol rá.
        return if (pendingUser) Action.HAND_OVER else Action.SWITCH
    }

    /**
     * A váltás indítása: kiadja az azonosítót, és a tárolt példányt
     * törli — így az új kapcsolat sosem használhatja a régi, már
     * elavult azonosítót, és egy második goAway sem indíthat újabb
     * váltást ugyanazzal. Null, ha nincs goAway, nincs azonosító,
     * vagy már folyik váltás.
     */
    fun beginSwitch(nowMs: Long): String? {
        if (switching || deadlineMs == null) return null
        val value = handle ?: return null
        handle = null
        switching = true
        switchStartMs = nowMs
        return value
    }

    /**
     * A váltás kész: a váltás időtartama ms-ban, és a goAway állapot
     * nullázása; az azonosítóhoz nem nyúl (az új kapcsolaté már
     * megérkezhetett). Null, ha nem folyt váltás.
     */
    fun onResumed(nowMs: Long): Long? {
        if (!switching) return null
        switching = false
        deadlineMs = null
        return nowMs - switchStartMs
    }

    /** Az ülés vége: minden törlődik. */
    fun clear() {
        handle = null
        lastResumable = false
        deadlineMs = null
        switching = false
        switchStartMs = 0L
    }

    override fun toString(): String =
        "LiveResume(azonosító=${if (handle != null) "van" else "nincs"}, " +
            "folytatható=$lastResumable, határidő=${deadlineMs != null}, váltás=$switching)"

    companion object {
        const val MARGIN_MS = 2_000L
        const val TIMEOUT_MS = 5_000L
        const val CLOSE_WAIT_MS = 1_000L
        const val DEFAULT_TIME_LEFT_S = 10L
        const val MAX_TIME_LEFT_S = 600L
    }
}
