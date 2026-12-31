package hu.szemes.tars

/**
 * Az élő mód zárolása hitelesítési vagy beállítási hiba után (tiszta,
 * Android-függés nélkül, JVM-teszttel ellenőrizhető). AUTH/CONFIG végén
 * a Live nem próbálkozik újra ugyanazzal a kulccsal és modellel: a
 * zárolás az app újraindításáig (csak memóriában él) vagy a kulcs,
 * illetve a modell módosításáig tart — a döntést a LiveGate blocked
 * jelzője kapja. A kulcs maga nem tárolódik itt, csak a lenyomata.
 */
class LiveBlock {

    private var keyHash: Int? = null
    private var model: String? = null

    /** Zárolás az adott kulcs + modell párosra. */
    fun block(apiKey: String, modelName: String) {
        keyHash = apiKey.hashCode()
        model = modelName
    }

    /** Zárolva van-e a Live az adott kulcs + modell párossal. */
    fun blocked(apiKey: String, modelName: String): Boolean =
        keyHash != null && keyHash == apiKey.hashCode() && model == modelName

    /** A zárolás feloldása (az újraindítás is ezt jelenti: új példány készül). */
    fun clear() {
        keyHash = null
        model = null
    }
}
