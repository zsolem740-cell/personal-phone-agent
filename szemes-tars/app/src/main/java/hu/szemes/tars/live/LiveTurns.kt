package hu.szemes.tars

/**
 * Egy élő kör átiratainak gyűjtője (tiszta, Android-függés nélkül,
 * JVM-teszttel ellenőrizhető). A két irány átirata darabokban érkezik;
 * a felhasználói átirat a társ válasza után is késhet, ezért a kör
 * lezárásáig mindkét oldal az aktuális körhöz tartozik. Kör végén a két
 * szöveg (felhasználó, társ) párként kerül az előzménybe; az üres kör
 * nem ír előzményt. Nyers hang sehol nem tárolódik, csak az átirat.
 */
class LiveTurns {

    private val userText = StringBuilder()
    private val modelText = StringBuilder()

    /** Szólt-e már a társ hangja ebben a körben. */
    private var modelAudioHeard = false

    fun onUserText(chunk: String) {
        userText.append(chunk)
    }

    fun onModelText(chunk: String) {
        modelText.append(chunk)
    }

    fun onModelAudio() {
        modelAudioHeard = true
    }

    /**
     * Félbeszakítás: az addig megérkezett szöveg kerül az előzménybe,
     * a kör ezzel lezárul. Ha még semmi nem érkezett, null.
     */
    fun onInterrupted(): Pair<String, String>? = finish()

    /**
     * Kör vége: a kész pár (felhasználó, társ), vagy null, ha a kör
     * üres volt — az üres kör nem ír előzményt.
     */
    fun onTurnComplete(): Pair<String, String>? = finish()

    /**
     * A függő mondat: a felhasználó szövege, amelyre a társ hangja még
     * nem szólalt meg. Visszaeséskor ezt kapja meg a lánc; ha a válasz
     * már elkezdődött, nincs ismétlés, ezért ilyenkor null.
     */
    fun pendingUser(): String? =
        if (!modelAudioHeard && userText.isNotBlank()) userText.toString() else null

    private fun finish(): Pair<String, String>? {
        val user = userText.toString()
        val model = modelText.toString()
        userText.setLength(0)
        modelText.setLength(0)
        modelAudioHeard = false
        return if (user.isBlank() && model.isBlank()) null else Pair(user, model)
    }
}
