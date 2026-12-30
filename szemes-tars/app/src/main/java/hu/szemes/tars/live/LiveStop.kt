package hu.szemes.tars

/**
 * Leállító szó az élő módban (tiszta, Android-függés nélkül, JVM-teszttel
 * ellenőrizhető). Szigorúbb, mint a mostani isStopExit: csak akkor állítja
 * le a beszélgetést, ha a teljes mondat maga a leállító szó, előtte vagy
 * utána legfeljebb a társ nevével, „most”, „köszi” vagy „köszönöm” szóval.
 * Az „elég jó volt” tehát nem lép ki, és a „ne állj meg” sem.
 */
object LiveStop {

    private val STOP_WORDS = setOf("állj", "elég", "stop", "csend", "hallgass")

    /** A leállító szó mellett egyedül ezek állhatnak a mondatban. */
    private val FILLERS = setOf("szem", "társ", "szemes", "most", "köszi", "köszönöm")

    fun isStop(transcript: String): Boolean {
        val tokens = transcript.lowercase()
            .replace(Regex("[.!?,;:…]+"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        if (tokens.isEmpty() || tokens.size > 4) return false
        if (tokens.count { it in STOP_WORDS } != 1) return false
        return tokens.all { it in STOP_WORDS || it in FILLERS }
    }
}
