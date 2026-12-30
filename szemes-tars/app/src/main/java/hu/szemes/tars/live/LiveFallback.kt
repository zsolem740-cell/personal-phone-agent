package hu.szemes.tars

/**
 * A visszaesés terve az élő mód lezárulásakor (tiszta, Android-függés
 * nélkül, JVM-teszttel ellenőrizhető). Hiba esetén a mostani körönkénti
 * lánc veszi át a beszélgetést, a még meg nem válaszolt (függő) mondattal
 * együtt — pontosan egyszer. Felhasználói vagy rendszerkilépésnél nincs
 * átadás: a beszélgetés egyszerűen véget ér. Hálózat nélkül a függő
 * mondatra a helyi agy válaszol, de hallgatás nem nyílik (a felismerő
 * offline nem tud magyarul), ezért ilyenkor csak a gépelős út marad.
 */
object LiveFallback {

    enum class Next {
        /** A lánc a függő mondat után hallgat tovább. */
        LISTEN,

        /** A lánc válaszol, de hallgatást nem nyit: csak a gépelős mező él. */
        TYPED_ONLY,

        /** Vége: a lánc nem indul. */
        STOP,
    }

    data class Plan(val replay: String?, val next: Next)

    fun plan(end: LiveEnd, pendingUser: String?, hasNet: Boolean): Plan = when (end) {
        LiveEnd.USER -> Plan(replay = null, next = Next.STOP)
        else -> Plan(
            replay = pendingUser,
            next = if (hasNet) Next.LISTEN else Next.TYPED_ONLY,
        )
    }
}
