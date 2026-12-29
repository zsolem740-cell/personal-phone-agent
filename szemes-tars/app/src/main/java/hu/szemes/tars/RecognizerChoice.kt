package hu.szemes.tars

/**
 * A beszédfelismerő megválasztása (tiszta, Android-függés nélkül, JVM-teszttel
 * ellenőrizhető). Online a szokásos rendszer-felismerő fut, offline-jelző
 * nélkül — az adja a legjobb minőséget. Hálózat nélkül viszont a rendszer-
 * felismerő internetre támaszkodó megvalósítása hálózati hibával elhal
 * (telefonos próba, 2026-12-29: repülő módban a társ némán nem reagált,
 * a mondat el sem jutott a feldolgozásig), ezért offline más a választás:
 * ha a készülék tud készüléken belüli felismerést (API 31+ és elérhető),
 * az az első; ha nem, a normál felismerő kap offline-előny jelzőt
 * (EXTRA_PREFER_OFFLINE), hátha van helyi nyelvi csomagja.
 *
 * Az elérhetőség azonban csak a felismerő meglétét jelzi, a magyar nyelv
 * támogatását nem: ha a készüléken belüli felismerő nyelvi hibával (12/13)
 * hal el, a fallbackAfter egyszeri visszaesést ad a normál felismerőre.
 */
object RecognizerChoice {

    /** Melyik felismerőpéldány készüljön. */
    enum class Kind { NORMAL, ON_DEVICE }

    /** A választás: felismerőfajta + az intent offline-előny jelzője. */
    data class Choice(val kind: Kind, val preferOffline: Boolean)

    /** API-szint, amelytől a készüléken belüli felismerő létezik. */
    const val ON_DEVICE_MIN_API = 31

    fun choose(apiLevel: Int, onDeviceAvailable: Boolean, hasNetwork: Boolean): Choice {
        if (hasNetwork) return Choice(Kind.NORMAL, preferOffline = false)
        return if (apiLevel >= ON_DEVICE_MIN_API && onDeviceAvailable) {
            Choice(Kind.ON_DEVICE, preferOffline = true)
        } else {
            Choice(Kind.NORMAL, preferOffline = true)
        }
    }

    /**
     * Visszaesés nyelvi hiba után. Az elérhetőség-lekérdezés csak a
     * készüléken belüli felismerő meglétét jelzi, a magyar nyelv
     * támogatását nem: ha az on-device felismerő nyelvi hibával (12/13)
     * hal el, egyszer a normál felismerő következik offline-előny
     * jelzővel — hátha annak van helyi magyar csomagja. Minden más
     * esetben nincs visszaesés (null). A visszaesés eredménye NORMAL,
     * arra ez a függvény már nullt ad, így a visszaesés szerkezetileg
     * is csak egyszer történhet meg, végtelen kör nem alakulhat ki.
     */
    fun fallbackAfter(used: Choice, errorCode: Int): Choice? =
        if (used.kind == Kind.ON_DEVICE && RecognitionError.isLanguageError(errorCode)) {
            Choice(Kind.NORMAL, preferOffline = true)
        } else {
            null
        }
}
