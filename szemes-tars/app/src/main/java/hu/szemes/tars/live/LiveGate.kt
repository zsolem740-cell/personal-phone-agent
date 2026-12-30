package hu.szemes.tars

/**
 * Az Élő gomb indítási döntése (tiszta, Android-függés nélkül, JVM-teszttel
 * ellenőrizhető). Az élő beszélgetés csak minden feltétel együttes
 * meglétével indulhat; bármi hiányzik, a mostani körönkénti lánc nyílik,
 * kivéve a mikrofon-engedélyt: az nem hiba, hanem kérni kell.
 */
object LiveGate {

    enum class Start { LIVE, CHAIN, NEED_MIC }

    /**
     * - kikapcsolt beállítás, éjszaka (23–05), hiányzó kulcs, hálózat
     *   nélkül vagy tiltás alatt (keret-várakozás, illetve hitelesítési /
     *   beállítási hiba utáni zárolás) → CHAIN;
     * - minden más rendben, csak a mikrofon-engedély hiányzik → NEED_MIC;
     * - minden rendben → LIVE.
     */
    fun decide(
        enabled: Boolean,
        hasKey: Boolean,
        hasMic: Boolean,
        hasNet: Boolean,
        night: Boolean,
        blocked: Boolean,
    ): Start = when {
        !enabled -> Start.CHAIN
        night -> Start.CHAIN
        !hasKey -> Start.CHAIN
        blocked -> Start.CHAIN
        !hasNet -> Start.CHAIN
        !hasMic -> Start.NEED_MIC
        else -> Start.LIVE
    }
}
