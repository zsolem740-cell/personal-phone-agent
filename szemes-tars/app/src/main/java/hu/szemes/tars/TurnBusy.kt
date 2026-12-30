package hu.szemes.tars

/**
 * A „foglalt” állapot döntése (tiszta, Android-függés nélkül, JVM-teszttel
 * ellenőrizhető). A társ akkor foglalt, ha a hangos kör, a gépelt kör vagy
 * egy önálló reakció fut. A gépelt kör (PR #58) bekerülésével minden
 * foglaltság-ellenőrzésnek a gépelt kört is néznie kell: különben a társ
 * a saját gépelt válasza közben is megszólalna (arcos köszönés,
 * emlékeztető), vagy új hallgatást nyitna rá. Az élő mód (Gemini Live)
 * bekötésekor a liveActive is foglaltságot jelent: minden hívó adja át,
 * különben a társ köszönése vagy egy emlékeztető az élő beszélgetésbe
 * szólna bele.
 */
object TurnBusy {

    /** Foglalt-e a társ a futó utak bármelyike miatt. */
    fun isBusy(
        voiceActive: Boolean,
        typedActive: Boolean,
        reactActive: Boolean = false,
        liveActive: Boolean = false,
    ): Boolean =
        voiceActive || typedActive || reactActive || liveActive
}
