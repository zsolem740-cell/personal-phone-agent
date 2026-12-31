package hu.szemes.tars

/**
 * Tétlenségi leállítás az élő módban (tiszta, Android-függés nélkül,
 * JVM-teszttel ellenőrizhető). A Live API klienscsendre vonatkozó
 * korlátja 120 másodperc; 150 másodperc felhasználói csend után a mód
 * magától lezárul, hogy a mikrofon ne maradjon nyitva fölöslegesen.
 */
object LiveIdle {

    const val LIMIT_MS = 150_000L

    fun shouldStop(lastUserMs: Long, nowMs: Long): Boolean =
        nowMs - lastUserMs >= LIMIT_MS

    /**
     * A leállás beszédfigyelemmel (PR #64 javítókör, Claude ajánlott
     * 10. pontja): a határ nem jár le, amíg a társ beszél — a hosszú
     * válasz közbeni felhasználói csend nem tétlenség.
     */
    fun shouldStop(lastUserMs: Long, nowMs: Long, speaking: Boolean): Boolean =
        !speaking && shouldStop(lastUserMs, nowMs)
}
