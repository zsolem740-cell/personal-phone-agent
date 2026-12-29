package hu.szemes.tars

/**
 * Az „offline nem hallak” jelzés kapuja (tiszta, Android-függés nélkül,
 * JVM-teszttel ellenőrizhető). Ha a hallgatás valódi felismerési hibával
 * ér véget és nincs hálózat, a társ egyszer szól, hogy nem hall, és a
 * gépelős mezőt javasolja — nem minden hallgatási körben, különben
 * ismételgetné. A jelzés akkor élesedik újra, ha közben volt sikeres
 * hallás, vagy visszajött a hálózat (a hívó minden hallgatási körben
 * jelzi a hálózat állapotát a noteNetwork hívással).
 *
 * Hogy mely hibakód „valódi” a jelzés szempontjából, azt a
 * RecognitionError.isNotifiable dönti el: hálózat nélkül minden valódi
 * felismerési hibára szól (nem csak hálózatira — a nyelvi hiba, 12/13,
 * is ilyen), a csendre, a foglalt felismerőre, az engedélyhiányra és a
 * szándékos megszakításra viszont nem.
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
     * Hibakóddal zárult hallgatás után kell-e most szólni: csak ha a hiba
     * a jelzés szempontjából valódi felismerési hiba (RecognitionError),
     * most sincs hálózat, és a jelzés az utolsó újraélesedés óta még nem
     * hangzott el. Ha szólni kell, a kapu egyben el is könyveli a jelzést
     * (a következő ugyanilyen eset már nem szól).
     */
    @Synchronized
    fun shouldAnnounceForError(errorCode: Int, hasNetwork: Boolean): Boolean {
        if (hasNetwork || announced) return false
        if (!RecognitionError.isNotifiable(errorCode)) return false
        announced = true
        return true
    }

    /**
     * A korábbi, hálózati-hiba-jelzős belépési pont: a viselkedése
     * változatlan (hálózati hibára, hálózat nélkül, egyszer szól) — a
     * hibakódos döntésre vezet át (a hálózati hiba a jelzés szempontjából
     * valódi hiba, a „nem hálózati hiba” pedig a kód nélküli eset).
     */
    @Synchronized
    fun shouldAnnounce(networkError: Boolean, hasNetwork: Boolean): Boolean =
        shouldAnnounceForError(
            if (networkError) RecognitionError.NETWORK else RecognitionError.NONE,
            hasNetwork,
        )

    /** Elhangzott-e már a jelzés az utolsó újraélesedés óta (tesztekhez). */
    @Synchronized
    fun wasAnnounced(): Boolean = announced
}
