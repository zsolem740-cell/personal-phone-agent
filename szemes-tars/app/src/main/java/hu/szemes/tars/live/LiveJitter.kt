package hu.szemes.tars

/**
 * A lejátszás indítási tartaléka (tiszta, Android-függés nélkül,
 * JVM-teszttel ellenőrizhető). A szerver a hangot szónyi darabokban
 * küldi; tartalék nélkül a lejátszás minden darab után kiürül, és a
 * társ hangja szavanként akad (Zsolt telefonos próbája, build #120).
 * A kapu ezért a darabokat addig tartja vissza, amíg elég hang össze
 * nem gyűlik, és kiürülés után ugyanígy tölt újra (Claude iránya,
 * a hangjavító javítókör).
 *
 * Az indítás három feltétele közül bármelyik elég:
 * - legalább [START_MS] hang összegyűlt a sorban,
 * - legalább [MAX_WAIT_MS] eltelt az első várakozó darab óta
 *   (lassú érkezésnél sem nő a késés e fölé),
 * - a kör lezárult és van még sorban álló hang (a rövid válasz,
 *   pl. „Igen.”, a tartalék kivárása nélkül is megszólal).
 *
 * Szálbiztonság: a hívó (LiveSession) minden elérést a lejátszási
 * zárral véd; az osztály maga nem szinkronizál.
 */
class LiveJitter {

    /** Az aktuális gyűjtés első darabjának ideje; -1, ha nincs függő gyűjtés. */
    private var firstChunkAtMs = -1L

    /** Nyitva van-e a kapu: a hang írható a lejátszóba. */
    private var playing = false

    /** Egy darab érkezett a sorba: ha gyűjtés indul, az időzítő innen ketyeg. */
    fun onChunk(nowMs: Long) {
        if (!playing && firstChunkAtMs < 0) firstChunkAtMs = nowMs
    }

    /**
     * Indulhat-e a lejátszás. Nyitott kapunál mindig igen; zárt kapunál
     * a három feltétel egyike kell, és sorban álló hang nélkül sosem
     * indul (üres sorral nincs mit lejátszani).
     */
    fun shouldStart(nowMs: Long, queuedMs: Long, turnClosed: Boolean): Boolean {
        if (playing) return true
        if (queuedMs <= 0) return false
        if (queuedMs >= START_MS) return true
        if (turnClosed) return true
        return firstChunkAtMs >= 0 && nowMs - firstChunkAtMs >= MAX_WAIT_MS
    }

    /** Nyitva van-e a kapu (a hívó ezzel olvassa az állapotot a zár alatt). */
    fun isPlaying(): Boolean = playing

    /** A kapu kinyílt: a lejátszás folyik, a gyűjtési időzítő leáll. */
    fun onStarted() {
        playing = true
        firstChunkAtMs = -1
    }

    /**
     * Kiürülés nyitott kör közben: a kapu bezár, és a tartalék a
     * következő darabtól újra gyűlik (az időzítő ahhoz igazodik).
     */
    fun onUnderrun() {
        playing = false
        firstChunkAtMs = -1
    }

    /** Félbeszakítás: minden nullázódik, a következő kör tiszta gyűjtéssel indul. */
    fun onFlush() {
        playing = false
        firstChunkAtMs = -1
    }

    companion object {
        /** Ennyi összegyűlt hangnál a lejátszás késés nélkül indul. */
        const val START_MS = 300L

        /** Az első darabtól számított leghosszabb várakozás az indulásig. */
        const val MAX_WAIT_MS = 400L
    }
}
