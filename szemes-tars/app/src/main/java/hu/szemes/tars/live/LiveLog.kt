package hu.szemes.tars

/**
 * Az élő mód naplósorai (tiszta, Android-függés nélkül, JVM-teszttel
 * ellenőrizhető). A naplóba csak állapot, zárókód, időtartam, körszám
 * és tokenszám kerülhet — átirat, rendszerüzenet és URL sosem. Ezek a
 * sorok szerkezetüknél fogva nem tartalmazhatnak beszélgetés-szöveget:
 * csak számokból és a lezárulási ok nevéből állnak össze.
 */
object LiveLog {

    /**
     * A kulcs szó szerinti értékének kicserélése a szövegben (naplózás
     * előtt): a szerver záróoka vagy a hibaüzenet elvben tartalmazhatná,
     * a DiagLog mintája pedig csak a felsorolt kulcsformátumokat ismeri.
     * Üres kulcsnál a szöveg változatlan.
     */
    fun redact(text: String, apiKey: String): String =
        if (apiKey.isBlank()) text else text.replace(apiKey, "***")

    /** Egy kör bemeneti tokenszáma (a válasz usageMetadata-jából). */
    fun turnTokens(turn: Int, promptTokens: Int): String =
        "élő kör $turn: bemenet $promptTokens token"

    /**
     * Egy hangos kör lejátszási mérősora (a hangjavító kör mérése,
     * Claude iránya): csak számok — a körön belüli félbeszakítások
     * száma, a lejátszó kiürüléseinek (underrun) növekménye, a két
     * hangdarab érkezése közötti leghosszabb szünet és a legkisebb
     * lejátszási tartalék, ezredmásodpercben. Ebből olvasható ki,
     * hogy a hangakadás önmeghallás (sok félbeszakítás) vagy
     * pufferkiürülés (sok underrun, nagy szünetek)-e.
     */
    fun audioLine(
        turn: Int,
        interruptions: Int,
        underruns: Int,
        longestGapMs: Long,
        minReserveMs: Long,
    ): String =
        "élő hang $turn: félbeszakítás $interruptions, kiürülés $underruns, " +
            "szünet max $longestGapMs ms, tartalék min $minReserveMs ms"

    /**
     * Az ülés lezárulásának sora. A zárókód csak akkor szerepel, ha a
     * WebSocket adott ilyet (felhasználói kilépésnél nincs). A forrás a
     * zárást kiváltó ág rövid, kódban rögzített neve (sosem felhasználói
     * vagy szerveroldali szöveg): a USER-okú zárásoknál csak ebből derül
     * ki, hogy a fókusz, a háttérbe lépés vagy a gomb zárta-e az ülést.
     */
    fun endLine(end: LiveEnd, code: Int, turns: Int, durationMs: Long, source: String = ""): String =
        "élő mód vége: ${end.name}" +
            (if (code >= 0) " (kód $code)" else "") +
            ", $turns kör, ${durationMs / 1000} mp" +
            (if (source.isNotBlank()) " [forrás: $source]" else "")

    /**
     * A goAway-jelzés naplósora (PR C specifikáció, 4.2): az eltelt
     * idő mindig szerepel (a saját óránk méri); az „ismeretlen”
     * csak a timeLeft-re vonatkozhat. A folytatási azonosító
     * érkezését a PR C külön sorban naplózza majd — itt szándékosan
     * nincs „folytatható” rész, mert azonosító híján az mindig
     * „nem” lenne, és félrevezetné a napló olvasóját (Claude
     * pontosítása, 2027-01-02).
     */
    fun goAwayLine(elapsedSeconds: Long, timeLeftSeconds: Long?): String =
        "goAway jelzés: eltelt $elapsedSeconds mp, " +
            (if (timeLeftSeconds != null) "timeLeft $timeLeftSeconds mp" else "timeLeft ismeretlen")

    /**
     * Az első használható folytatási azonosító megérkezése (PR C):
     * kapcsolatonként egyszer íródik, az azonosító értéke nélkül.
     * Normál esetben az „élő mód indul” után 1–2 mp-cel megjelenik;
     * ha hiányzik, a goAway a mai úton zár.
     */
    fun handleLine(connection: Int, elapsedSeconds: Long): String =
        "élő mód folytatható: az első azonosító $elapsedSeconds mp után megjött ($connection. kapcsolat)"

    /** A sikeres újrakapcsolódás sora (PR C): csak időtartam és kapcsolatszám. */
    fun resumedLine(connection: Int, durationMs: Long): String =
        "élő mód újrakapcsolódott: $durationMs ms ($connection. kapcsolat)"
}
