package hu.szemes.tars

/**
 * A szerver goAway jelzésének zárási döntése (tiszta, Android-függés
 * nélkül, JVM-teszttel ellenőrizhető). A goAway és a kör vége csak
 * jelez: a zárás az őr (ticker) dolga, és csak akkor szabad zárni, ha
 * a válasz már kész és a hangja is lement — a régi kód a goAway-nél és
 * a turnComplete-nél azonnal zárt, így az utolsó válasz lejátszásra
 * váró része levágódott (PR #64 javítókör, Claude 5. pontja).
 */
object LiveGoAway {

    fun shouldClose(goAway: Boolean, responseInFlight: Boolean, speaking: Boolean): Boolean =
        goAway && !responseInFlight && !speaking
}
