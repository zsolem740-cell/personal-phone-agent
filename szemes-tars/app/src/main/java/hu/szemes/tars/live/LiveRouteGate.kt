package hu.szemes.tars

/**
 * A hangút egyszeri kapuja (tiszta, Android-függés nélkül): a belépés
 * és a kilépés is legfeljebb egyszer futhat le, és kilépés után
 * belépni már sosem lehet. Így egyidejű zárásnál sem maradhat bent
 * a kommunikációs mód: vagy a belépés fut le előbb és a kilépés
 * visszavonja, vagy a belépés már el sem indul. Nem szinkronizál —
 * a hívó (LiveAudioRoute) zárja minden elérését.
 */
class LiveRouteGate {

    private var entered = false
    private var exited = false

    /** Igaz, ha most kell belépni: ez az első belépés, és kilépés még nem volt. */
    fun beginEnter(): Boolean {
        if (entered || exited) return false
        entered = true
        return true
    }

    /**
     * Igaz, ha volt belépés és ez az első kilépés. A hívás belépés
     * nélkül is lezárja a kaput: utána belépni már nem lehet.
     */
    fun beginExit(): Boolean {
        val first = entered && !exited
        exited = true
        return first
    }
}
