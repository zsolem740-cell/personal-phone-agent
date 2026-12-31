package hu.szemes.tars

/**
 * Az élő mód beállítási döntései (tiszta, Android-függés nélkül,
 * JVM-teszttel ellenőrizhető): a választható hangok listája, a hatályos
 * hang feloldása és az előzmény-magozás modellfeltétele.
 */
object LiveConfig {

    /**
     * A nyolc Live-hang, a meglévő Gemini-hangbeállítás rendjében (Zsolt
     * döntése, 2026-12-30: mind a nyolc választható beállítás marad; a
     * váltás a következő Live-munkamenettől él, mert a hang ülésen belül
     * nem cserélhető).
     */
    val VOICES: List<String> =
        listOf("Kore", "Puck", "Zephyr", "Charon", "Leda", "Aoede", "Fenrir", "Orus")

    /**
     * A hatályos Live-hang: a külön élő-hang beállítás, ha üres, a Gemini
     * TTS hangja (a specifikáció 3. szakasza: liveVoice üresen a
     * geminiVoice értéke).
     */
    fun effectiveVoice(stored: String, fallback: String): String =
        stored.ifBlank { fallback }

    /**
     * Előzmény-magozás induláskor csak a gemini-4-live modellnél van
     * (csak az tudja a historyConfig átadását); más beállított modellnél
     * a lépés kimarad. A „models/” előtag és a szóközök nem számítanak.
     */
    fun seedsHistory(model: String): Boolean =
        model.trim().removePrefix("models/") == Settings.DEFAULT_LIVE_MODEL
}
