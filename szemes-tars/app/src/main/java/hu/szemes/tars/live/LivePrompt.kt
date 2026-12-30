package hu.szemes.tars

/**
 * Az élő mód rendszerüzenetének összeállítása (tiszta, Android-függés
 * nélkül, JVM-teszttel ellenőrizhető). Ugyanazokból a forrásokból és
 * ugyanabban a sorrendben épül, mint a mostani láncé: személyiség (Live
 * módban a LIVE_RULES szabályokkal), tudás, beszélő-mondat, szerep,
 * mostani idő, emlékek. A témamodulok kiegészítései kimaradnak.
 * A részeket a hívó adja készen; itt csak a sorrend és az összefűzés él.
 */
object LivePrompt {

    fun build(
        persona: String,
        knowledge: String,
        speaker: String,
        role: String,
        now: String,
        memory: String,
    ): String = persona + knowledge + speaker + role + now + memory
}
