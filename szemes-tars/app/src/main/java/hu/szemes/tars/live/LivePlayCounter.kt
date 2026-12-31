package hu.szemes.tars

/**
 * A lejátszás képkocka-számlálója (tiszta, Android-függés nélkül,
 * JVM-teszttel ellenőrizhető): ebből derül ki, szól-e még a társ hangja
 * (az arc LISTENING/SPEAKING állapota és a mikrofon csendküldése múlik
 * rajta). A számlálót csak a track.write visszatérési értéke növeli —
 * részleges írásnál a régi kód a teljes darabot számolta, így a
 * számláló tartósan a fejpozíció fölött maradt: az arc SPEAKING
 * állásban ragadt, kikapcsolt félbeszakításnál a mikrofon végig
 * csendet küldött (PR #64 javítókör, Claude 4. pontja). Ürítés után a
 * számláló a fejpozícióra áll: az eldobott régi darab nem számít bele.
 *
 * Szálbiztonság: a hívó (LiveSession) a számláló minden elérését —
 * írás, ürítés, olvasás — egy közös zár alatt végzi.
 */
class LivePlayCounter {

    private var writtenFrames = 0L

    /** Egy write hívás eredménye: ennyi képkocka került be ténylegesen (hiba esetén ≤ 0: nem növel). */
    fun onWrite(resultFrames: Int) {
        if (resultFrames > 0) writtenFrames += resultFrames
    }

    /** Ürítés: a számláló a track fejpozíciójára áll, a régi darab nem számít bele. */
    fun onFlush(headPosition: Long) {
        writtenFrames = headPosition
    }

    /** Szól-e még a társ: van-e beírt, de le nem játszott képkocka. */
    fun isSpeaking(headPosition: Long): Boolean = writtenFrames > headPosition
}
