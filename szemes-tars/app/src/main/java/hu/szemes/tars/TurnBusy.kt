package hu.szemes.tars

/**
 * A „foglalt” állapot döntése (tiszta, Android-függés nélkül, JVM-teszttel
 * ellenőrizhető). A társ akkor foglalt, ha a hangos kör, a gépelt kör vagy
 * egy önálló reakció fut. A gépelt kör (PR #58) bekerülésével minden
 * foglaltság-ellenőrzésnek a gépelt kört is néznie kell: különben a társ
 * a saját gépelt válasza közben is megszólalna (arcos köszönés,
 * emlékeztető), vagy új hallgatást nyitna rá.
 */
object TurnBusy {

    /** Foglalt-e a társ a három futó út bármelyike miatt. */
    fun isBusy(voiceActive: Boolean, typedActive: Boolean, reactActive: Boolean = false): Boolean =
        voiceActive || typedActive || reactActive
}
