package hu.szemes.tars

/**
 * A Live hangút tiszta döntései (Android-függés nélkül, JVM-teszttel
 * ellenőrizhető): mikor kérünk kommunikációs módot, melyik mód számít
 * hívásnak, és melyik kimeneti eszközt jelöljük ki. A számok az
 * AudioManager mód- és az AudioDeviceInfo típusértékei.
 *
 * Háttér (hangút-javítás specifikáció, 2027-01-02): a hardveres
 * visszhangszűrés csak a kommunikációs hangúthoz kötődik; normál
 * módban a társ hangszórón a saját hangját is hallja, és a szerver
 * beszédnek véve félbeszakítja. A mód és a lejátszási használat
 * együtt áll át, a döntés táblája itt él, az Android-bekötés a
 * LiveAudioRoute dolga.
 */
object LiveRoute {

    const val MODE_NORMAL = 0
    const val MODE_IN_COMMUNICATION = 3

    /**
     * A kimenetválasztás sorrendje: vezetékes (3, 4), USB (22, 11),
     * Bluetooth LE (26), hallókészülék (23), Bluetooth hívásút (7),
     * végül a hangszóró (2). A fülhallgató-hangszóró (1) sosem
     * szerepel: azon nincs visszhang, a próba hamisan sikerülne.
     */
    private val OUTPUT_ORDER = listOf(3, 4, 22, 11, 26, 23, 7, 2)

    /** Módot csak normál módból kérünk: ha más hívás él, nem nyúlunk hozzá. */
    fun shouldSetMode(modeBefore: Int): Boolean = modeBefore == MODE_NORMAL

    /**
     * Hívásnak számít-e ez a mód a hívásfigyelés számára. A saját
     * kommunikációs módunk (amikor a held igaz, azaz a módkérésünk
     * él) nem hívás — különben a LiveCallWatch a saját ülésünket
     * léptetné ki. Ugyanez a mód a mi kérésünk nélkül viszont más
     * app internetes hívása is lehet: az hívásnak számít.
     */
    fun isCall(mode: Int, held: Boolean): Boolean = when {
        mode == MODE_NORMAL -> false
        mode == MODE_IN_COMMUNICATION && held -> false
        else -> true
    }

    /** A kijelölendő kimenet típusa a sorrend szerint, vagy null, ha egyik sincs. */
    fun pickOutput(available: List<Int>): Int? =
        OUTPUT_ORDER.firstOrNull { it in available }

    /** A mód naplóba való neve; ismeretlen érték a számával szerepel. */
    fun modeName(mode: Int): String = when (mode) {
        0 -> "NORMAL"
        1 -> "RINGTONE"
        2 -> "IN_CALL"
        3 -> "IN_COMMUNICATION"
        4 -> "CALL_SCREENING"
        5 -> "CALL_REDIRECT"
        else -> "egyéb ($mode)"
    }

    /** A kimeneti eszköz típusának naplóba való neve; null az „ismeretlen”. */
    fun outputName(type: Int?): String = when (type) {
        null -> "ismeretlen"
        1 -> "fülhallgató-hangszóró"
        2 -> "hangszóró"
        3, 4 -> "vezetékes"
        7, 8 -> "Bluetooth"
        9, 10 -> "HDMI"
        11, 12, 22 -> "USB"
        23 -> "hallókészülék"
        26, 27 -> "Bluetooth LE"
        else -> "egyéb ($type)"
    }
}
