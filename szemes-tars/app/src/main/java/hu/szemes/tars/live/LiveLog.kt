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
     * Az ülés lezárulásának sora. A zárókód csak akkor szerepel, ha a
     * WebSocket adott ilyet (felhasználói kilépésnél nincs).
     */
    fun endLine(end: LiveEnd, code: Int, turns: Int, durationMs: Long): String =
        "élő mód vége: ${end.name}" +
            (if (code >= 0) " (kód $code)" else "") +
            ", $turns kör, ${durationMs / 1000} mp"
}
