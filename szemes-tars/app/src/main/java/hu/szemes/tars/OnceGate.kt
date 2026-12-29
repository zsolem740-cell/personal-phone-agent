package hu.szemes.tars

/**
 * Egyszeri lezárás kapuja (tiszta, Android-függés nélkül, JVM-teszttel
 * ellenőrizhető). Az első tryFinish() hívás true-t ad — a lezárás
 * elvégezhető —, minden további false-t: a lezárás már megtörtént.
 *
 * A beszédfelismerés hallgatásánál (SpeechInput.listenRaw) ez védi azt,
 * hogy a három lehetséges lezáró közül — a felismerő visszahívása
 * (onResults/onError), a külső megszakítás (interruptListening) és a
 * korutin-megszakítás — csak az első zárjon le: a későbbi se ne zárjon
 * le kétszer, se ne írjon felül egy már lezárt eredményt.
 */
class OnceGate {

    private var done = false

    /** True, ha ez a hívás zárhat le (első hívás); false, ha már lezártak. */
    @Synchronized
    fun tryFinish(): Boolean {
        if (done) return false
        done = true
        return true
    }

    /** Lezártak-e már a kapun. */
    @Synchronized
    fun isDone(): Boolean = done
}
