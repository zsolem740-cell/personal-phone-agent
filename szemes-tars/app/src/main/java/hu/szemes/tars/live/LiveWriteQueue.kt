package hu.szemes.tars

/**
 * A lejátszásra váró hangdarabok sora (tiszta, Android-függés nélkül,
 * JVM-teszttel ellenőrizhető). Minden darab a saját írási pozícióját
 * (offset) hordozza: részleges írás után a folytatás pontosan onnan
 * megy tovább, ahol a lejátszó puffere megtelt. A PR #66 első
 * változatában az offset az íróhurok helyi változója volt, és tele
 * puffernél a darab a következő menetben elölről íródott — a már
 * lejátszott rész ismétlődött, a darab vége sosem íródott be
 * (Claude blokkolója, kis modellen igazolva).
 *
 * A sor a be nem írt bájtok könyvelését is vezeti: a beszédállapot
 * és a tartalékmérés ebből dolgozik, és a számláló mindig a
 * ténylegesen beírt bájtokkal csökken (Claude előírása).
 *
 * Szálbiztonság: a hívó (LiveSession) minden elérést a lejátszási
 * zárral (playLock) véd; az osztály maga nem szinkronizál.
 */
class LiveWriteQueue {

    /** Egy hangdarab a saját írási pozíciójával. */
    class Chunk(val bytes: ByteArray, val generation: Long) {
        /** Az eddig beírt bájtok száma; a folytatás innen megy tovább. */
        var offset: Int = 0
            private set

        /** A még be nem írt bájtok száma. */
        val remaining: Int get() = bytes.size - offset

        /** Írási előrelépés rögzítése (a hívó a ténylegesen beírt számot adja). */
        fun advance(written: Int) {
            if (written > 0) offset = minOf(bytes.size, offset + written)
        }
    }

    private val chunks = ArrayDeque<Chunk>()

    /** Új darab a sor végére. */
    fun offer(bytes: ByteArray, generation: Long) {
        chunks.addLast(Chunk(bytes, generation))
    }

    /** A sor elején álló darab, vagy null, ha a sor üres. */
    fun head(): Chunk? = chunks.firstOrNull()

    /** Üres-e a sor. */
    fun isEmpty(): Boolean = chunks.isEmpty()

    /** A sorban álló, még be nem írt bájtok összege. */
    fun queuedBytes(): Int = chunks.sumOf { it.remaining }

    /**
     * Egy írás eredménye a sor elején: a pozíció előrelép, és a
     * készre írt darab kikerül a sorból.
     */
    fun onWritten(written: Int) {
        val head = chunks.firstOrNull() ?: return
        head.advance(written)
        if (head.remaining == 0) chunks.removeFirst()
    }

    /**
     * A sor elején álló darab eldobása. Írási hibánál kell: a hibás
     * darab a sorban maradva a beszédállapotot is beragasztaná, mert
     * a sorban álló hang beszédnek számít (Claude ajánlása a PR #66
     * RENDBEN verdiktjében).
     */
    fun dropHead() {
        if (chunks.isNotEmpty()) chunks.removeFirst()
    }

    /** A régi ürítési sorszámú darabok eldobása (félbeszakítás után). */
    fun dropStale(currentGeneration: Long) {
        val iter = chunks.iterator()
        while (iter.hasNext()) {
            if (iter.next().generation != currentGeneration) iter.remove()
        }
    }

    /** A teljes sor eldobása (félbeszakítás). */
    fun clear() {
        chunks.clear()
    }
}
