package hu.szemes.tars

/**
 * A főképernyő gépelt bevitelének őre (tiszta, Android-függés nélkül,
 * JVM-teszttel ellenőrizhető). A beküldött szöveg pontosan ugyanarra a
 * feldolgozó útra kerül, mint a kimondott mondat (MainActivity.processHeard),
 * de üres vagy csak szóközből álló bevitel sosem indulhat el.
 */
object TypedInput {

    /** Beküldhető alak: a széleken vágott szöveg; ha nem marad tartalom, null. */
    fun clean(raw: String): String? = raw.trim().takeIf { it.isNotEmpty() }
}
