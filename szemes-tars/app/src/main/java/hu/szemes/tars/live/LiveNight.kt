package hu.szemes.tars

/**
 * A futó élő beszélgetés éjszakai átadási döntése (tiszta, Android-függés
 * nélkül, JVM-teszttel ellenőrizhető). 23:00 után új Live-válasz nem
 * indul: a folyamatban lévő mondat befejeződhet, de legfeljebb
 * 30 másodpercig szólhat; utána a lánc veszi át (a LiveEnd.NIGHT úton,
 * éjszaka hang nélkül). Amíg a befejezés tart, a mikrofon már csendet
 * küld, hogy új kör ne indulhasson.
 */
object LiveNight {

    /** A futó mondat ennyi ideig fejeződhet be 23:00 után. */
    const val MAX_FINISH_MS = 30_000L

    enum class Action {
        /** Minden megy tovább (nincs éjszaka). */
        CONTINUE,

        /** A futó mondat fejeződjön be; új kör már nem indul (a mikrofon csendet küld). */
        FINISH_TURN,

        /** Átadás a láncnak most. */
        HAND_OVER,
    }

    /**
     * @param night éjszaka van-e (23–05, a MicroBehavior.isNight döntése).
     * @param speaking szól-e éppen a társ hangja.
     * @param nightSinceMs mióta tart az éjszaka ebben az ülésben
     *        (0, ha az éjszaka most kezdődött vagy még nem kezdődött el).
     */
    fun action(night: Boolean, speaking: Boolean, nightSinceMs: Long, nowMs: Long): Action {
        if (!night) return Action.CONTINUE
        if (!speaking) return Action.HAND_OVER
        val elapsed = if (nightSinceMs == 0L) 0L else nowMs - nightSinceMs
        return if (elapsed < MAX_FINISH_MS) Action.FINISH_TURN else Action.HAND_OVER
    }
}
