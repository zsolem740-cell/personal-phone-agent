package hu.szemes.tars

/**
 * Az Élő gomb állapota és felirata (tiszta, Android-függés nélkül,
 * JVM-teszttel ellenőrizhető). A gomb állapotváltáskor csak feliratot és
 * színt vált, a szerkezet sosem változik (a #60 tanulsága). Éjszaka a
 * nyugalmi felirat jelzi, hogy a gomb a néma, szöveges láncot nyitja.
 */
object LiveButton {

    enum class Phase {
        /** Nincs futó ülés: a gomb indít. */
        OFF,

        /** Kapcsolódás folyamatban (a setup még nem kész). */
        CONNECTING,

        /** Az ülés él. */
        ACTIVE,
    }

    fun label(phase: Phase, night: Boolean): String = when (phase) {
        Phase.ACTIVE -> "● élő · koppints a kilépéshez"
        Phase.CONNECTING -> "élő…"
        Phase.OFF -> if (night) "élő · éjjel szövegesen" else "élő"
    }
}
