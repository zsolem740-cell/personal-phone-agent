package hu.szemes.tars

/**
 * Egy élő kör átiratainak gyűjtője (tiszta, Android-függés nélkül,
 * JVM-teszttel ellenőrizhető). A két irány átirata darabokban érkezik;
 * a felhasználói átirat a társ válasza után is késhet, ezért a kör
 * lezárásáig mindkét oldal az aktuális körhöz tartozik. Kör végén a két
 * szöveg (felhasználó, társ) párként kerül az előzménybe; az üres kör
 * nem ír előzményt. Nyers hang sehol nem tárolódik, csak az átirat.
 *
 * Félbeszakításnál két sorrendbeli csapda van, mert a szerver a
 * félbeszakítás után még elküldi a régi kör turnComplete üzenetét is,
 * az átiratok érkezési sorrendjére pedig nincs garancia:
 * - A társ hangja után érkező felhasználói szöveg külön gyűlik:
 *   turnComplete-nél a mostani körhöz kerül, félbeszakításnál viszont
 *   az új kör eleje lesz — így az új kérdés nem íródik a régi körhöz,
 *   és függő mondatként sem vész el.
 * - Félbeszakítás után az első turnComplete a régi köré: azt elnyeljük
 *   (null, és nem törlünk semmit), különben az új kérdést üres válasszal
 *   zárná le. A jelzőt a társ új szövege vagy hangja is feloldja,
 *   különben ha a régi körzárás elmarad, a következő valódi kör
 *   lezárása veszne el.
 */
class LiveTurns {

    private val userText = StringBuilder()
    private val modelText = StringBuilder()

    /** A társ hangja után érkezett felhasználói szöveg: külön gyűlik. */
    private val lateUserText = StringBuilder()

    /** Szólt-e már a társ hangja ebben a körben. */
    private var modelAudioHeard = false

    /** Félbeszakítás után a régi kör turnComplete üzenetét várjuk: az elsőt elnyeljük. */
    private var swallowTurnComplete = false

    fun onUserText(chunk: String) {
        if (modelAudioHeard) lateUserText.append(chunk) else userText.append(chunk)
    }

    fun onModelText(chunk: String) {
        swallowTurnComplete = false
        modelText.append(chunk)
    }

    fun onModelAudio() {
        swallowTurnComplete = false
        modelAudioHeard = true
    }

    /**
     * Félbeszakítás: az addig megérkezett szöveg kerül az előzménybe,
     * a kör ezzel lezárul. Ha még semmi nem érkezett, null. A hang után
     * érkezett felhasználói szöveg nem része a párnak: az az új kör
     * eleje lesz.
     */
    fun onInterrupted(): Pair<String, String>? {
        val user = userText.toString()
        val model = modelText.toString()
        userText.setLength(0)
        userText.append(lateUserText)
        lateUserText.setLength(0)
        modelText.setLength(0)
        modelAudioHeard = false
        swallowTurnComplete = true
        return if (user.isBlank() && model.isBlank()) null else Pair(user, model)
    }

    /**
     * Kör vége: a kész pár (felhasználó, társ), vagy null, ha a kör
     * üres volt — az üres kör nem ír előzményt. Félbeszakítás után az
     * első hívás a régi kör késői zárása: null, és nem töröl semmit.
     */
    fun onTurnComplete(): Pair<String, String>? {
        if (swallowTurnComplete) {
            swallowTurnComplete = false
            return null
        }
        val user = userText.toString() + lateUserText.toString()
        val model = modelText.toString()
        userText.setLength(0)
        lateUserText.setLength(0)
        modelText.setLength(0)
        modelAudioHeard = false
        return if (user.isBlank() && model.isBlank()) null else Pair(user, model)
    }

    /**
     * A függő mondat: a felhasználó szövege, amelyre a társ hangja még
     * nem szólalt meg. Visszaeséskor ezt kapja meg a lánc; ha a válasz
     * már elkezdődött, nincs ismétlés, ezért ilyenkor null.
     */
    fun pendingUser(): String? =
        if (!modelAudioHeard && (userText.isNotBlank() || lateUserText.isNotBlank())) {
            userText.toString() + lateUserText.toString()
        } else {
            null
        }
}
