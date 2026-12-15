package hu.szemes.tars

/**
 * Várakozás-jelzés: amíg az agy válasza készül, a társ meglévő
 * mozgásaival (pulzálás, gyakoribb pislogás) jelzi, hogy hallotta
 * a kérdést és dolgozik rajta. Csak gondolkodás közben aktív,
 * a válasz érkezésekor magától megáll. Hangot nem ad, a
 * beszélgetés menetét nem változtatja.
 */
object WaitingSignal {

    /** Pislogási szünet jelzés közben (a szokásos 2–5,5 mp helyett). */
    const val BLINK_GAP_MS = 900L

    fun active(enabled: Boolean, thinking: Boolean): Boolean = enabled && thinking

    fun blinkGapMs(enabled: Boolean, thinking: Boolean, normalGapMs: Long): Long =
        if (active(enabled, thinking)) BLINK_GAP_MS else normalGapMs
}
