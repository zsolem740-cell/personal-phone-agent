package hu.szemes.tars

/**
 * Az „offline nem hallak” jelzés kapuja (tiszta, Android-függés nélkül,
 * JVM-teszttel ellenőrizhető). Ha a hallgatás hálózati hibával ér véget és
 * nincs hálózat, a társ egyszer szól, hogy nem hall, és a gépelős mezőt
 * javasolja — nem minden hallgatási körben, különben ismételgetné. A
 * jelzés akkor élesedik újra, ha közben volt sikeres hallás, vagy
 * visszajött a hálózat (a hívó minden hallgatási körben jelzi a hálózat
 * állapotát a noteNetwork hívással).
 */
class OfflineNoticeGate {

    private var announced = false

    /** Minden hallgatási körben hívandó: ha a hálózat visszajött, a jelzés újraélesedik. */
    @Synchronized
    fun noteNetwork(hasNetwork: Boolean) {
        if (hasNetwork) announced = false
    }

    /** Sikeres hallás után hívandó: a jelzés újraélesedik. */
    @Synchronized
    fun onHeard() {
        announced = false
    }

    /**
     * Hálózati hibával zárult hallgatás után kell-e most szólni: csak ha
     * valóban hálózati hiba volt, most sincs hálózat, és a jelzés az utolsó
     * újraélesedés óta még nem hangzott el. Ha szólni kell, a kapu egyben
     * el is könyveli a jelzést (a következő ugyanilyen eset már nem szól).
     */
    @Synchronized
    fun shouldAnnounce(networkError: Boolean, hasNetwork: Boolean): Boolean {
        if (!networkError || hasNetwork || announced) return false
        announced = true
        return true
    }

    /** Elhangzott-e már a jelzés az utolsó újraélesedés óta (tesztekhez). */
    @Synchronized
    fun wasAnnounced(): Boolean = announced
}
