package hu.szemes.tars

/**
 * A mikrofonküldés kapuja az élő módban (tiszta, Android-függés
 * nélkül, JVM-teszttel ellenőrizhető): a LiveMic alapszabálya mellé
 * utócsend-ablakot tesz. A társ hangja a lejátszás vége után is
 * lecseng a szobában és a készülékben; ha a mikrofon azonnal valódi
 * hangot küld, a szerver a lecsengést is beszédnek veheti, és a
 * következő kört is félbeszakítja. A #121-es telefonos próba
 * mérősora minden körben pontosan egy félbeszakítást mutatott
 * kiürülés nélkül — ez az önmeghallás mintája (Claude 6. pontja).
 *
 * A szabály KI módban: az alapszabály (LiveMic.send) dönt, de a
 * beszéd vége után még [TAIL_MS] ideig csend megy akkor is, ha az
 * alapszabály már valódi hangot engedne. Beszéd közben az ablak
 * mindig újraindul (a kapu az utolsó beszédpillanatot jegyzi).
 * Félbeszakítható (BE) módban nincs utóablak: ott a valódi hang
 * mindig megy — közbevágáskor a lejátszás ürülése után a kapu
 * csendje a gazda mondatának közepébe vágna bele, és a szerver a
 * csendet a mondat végének vehetné (Claude javítópontja a PR #67
 * átnézésében). BE mód fülhallgatóval hasznos, ahol önmeghallás
 * nincs.
 */
class LiveMicGate {

    /** Az utolsó pillanat, amikor a társ beszélt; -1, ha még sosem. */
    private var lastSpeakingAtMs = -1L

    /**
     * Küldhet-e a mikrofon valódi hangot. A speaking az aktuális
     * beszédállapot, a nowMs az aktuális idő (a hívó órája szerint).
     */
    fun sendReal(speaking: Boolean, interruptible: Boolean, nowMs: Long): Boolean {
        if (speaking) lastSpeakingAtMs = nowMs
        // BE módban nincs utóablak: a valódi hang mindig megy.
        if (interruptible) return true
        if (!LiveMic.send(speaking, interruptible)) return false
        return lastSpeakingAtMs < 0 || nowMs - lastSpeakingAtMs >= TAIL_MS
    }

    companion object {
        /** A beszéd vége utáni csendtartás hossza ezredmásodpercben. */
        const val TAIL_MS = 400L
    }
}
