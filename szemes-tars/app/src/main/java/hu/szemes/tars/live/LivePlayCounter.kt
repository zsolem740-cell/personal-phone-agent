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
 * A ByteArray-os track.write a beírt BÁJTOK számát adja vissza, a
 * számláló viszont képkockában számol: az átváltás is itt történik
 * (16 bites monó hangnál egy képkocka 2 bájt). Bájtértéket képkockaként
 * számolva az első válasz után a társ végig „beszélt” volna — a goAway
 * nem zárt és a 150 mp-es leállás sem futott le, a mikrofon nyitva
 * maradt (PR #64 2. javítókör, Claude 1. blokkolója).
 *
 * Ürítési sorszám: minden sorba kerülő hangdarab az éppen érvényes
 * sorszámot kapja; ürítéskor a sorszám nő, és a régi sorszámú darab
 * félbemaradt írása eldobandó — különben az ürítés után folytatódó
 * írás a számlálót megint a fejpozíció fölé tornázná (PR #64
 * 2. javítókör, Claude 2. blokkolója).
 *
 * Szálbiztonság: a hívó (LiveSession) a számláló minden elérését —
 * írás, ürítés, olvasás — egy közös zár alatt végzi, és a zár alatt
 * csak rövid, nem blokkoló művelet futhat.
 */
class LivePlayCounter {

    private var writtenFrames = 0L
    private var flushGeneration = 0L

    /** Az éppen érvényes ürítési sorszám: a sorba kerülő hangdarabok ezt kapják. */
    fun generation(): Long = flushGeneration

    /** Él-e még ez a sorszám: ürítés után a régi sorszámú darab maradéka eldobandó. */
    fun isCurrent(generation: Long): Boolean = generation == flushGeneration

    /** Egy write hívás eredménye: ennyi képkocka került be ténylegesen (hiba esetén ≤ 0: nem növel). */
    fun onWrite(resultFrames: Int) {
        if (resultFrames > 0) writtenFrames += resultFrames
    }

    /**
     * Egy ByteArray-os write hívás eredménye bájtban: az átváltás itt, a
     * tiszta osztályban történik — csak a ténylegesen beírt képkockák
     * számolnak (hiba esetén ≤ 0 bájt: nem növel).
     */
    fun onWriteBytes(resultBytes: Int) {
        val frames = framesForBytes(resultBytes)
        if (frames > 0) writtenFrames += frames
    }

    /** Ürítés: a számláló a track fejpozíciójára áll, a régi darab nem számít bele; a sorszám nő. */
    fun onFlush(headPosition: Long) {
        writtenFrames = headPosition
        flushGeneration++
    }

    /** Szól-e még a társ: van-e beírt, de le nem játszott képkocka. */
    fun isSpeaking(headPosition: Long): Boolean = writtenFrames > headPosition

    /** Az eddig beírt képkockák összege (a lejátszási tartalék becsléséhez). */
    fun writtenFrames(): Long = writtenFrames

    companion object {
        /** 16 bites monó PCM: egy képkocka 2 bájt. */
        const val BYTES_PER_FRAME = 2

        /** Bájtból képkocka: a fél képkocka nem írható, a tört rész nem számolható be. */
        fun framesForBytes(bytes: Int): Int =
            if (bytes > 0) bytes / BYTES_PER_FRAME else bytes
    }
}
