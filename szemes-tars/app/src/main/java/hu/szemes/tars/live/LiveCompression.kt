package hu.szemes.tars

/**
 * Az élő mód előzménytömörítésének korlátai (tiszta, Android-függés
 * nélkül, JVM-teszttel ellenőrizhető). A 0. szakasz próbáján mért
 * legnagyobb körbemenet 10 902 token volt, tömörítés nélkül növő
 * előzménnyel.
 *
 * A választott értékek:
 * - TRIGGER_TOKENS (10 000): a tömörítés e fölött indul, így egyetlen
 *   kör bemenete a mért csúcs közelében marad, nem nő túl rajta.
 * - TARGET_TOKENS (6 000): a tömörítés erre húzza vissza az ablakot —
 *   a rendszerüzenet (kb. 2–3 ezer token) mellé néhány kör előzménye
 *   fér bele.
 *
 * A 2027-01-01-i hosszú mérés (build #122, 54 kör, 13,5 perc)
 * tanulsága: a körbemenet fűrészfogban jár, a padló 10,5–12 ezer
 * token (a 6 000-es cél alá a rendszerüzenet és az utolsó körök
 * miatt nem megy), a csúcs 26 500; a naplóban összeadott legsűrűbb
 * perc 126 500 token volt, QUOTA-hiba nélkül. A naplóösszeg azonban
 * NEM azonos a Google által mért fogyasztással: az AI Studio
 * számlálója ugyanarra a napra kb. 85–90 ezer Live-tokent mutatott
 * összesen, mert a Google a jelek szerint csak az új tokeneket
 * számolja, nem a körönként újraküldött teljes előzményt. Az
 * 50 000-es percenkénti vonal ezért többé nem kapu; az értékek
 * maradnak, mert csökkentésük csak az emlékezetből venne el,
 * bizonyított haszon nélkül (Claude döntése a mérés után). A
 * MINUTE_BUDGET és a withinBudget a tervezési modell részei,
 * változatlanul.
 */
object LiveCompression {

    const val TRIGGER_TOKENS = 10_000
    const val TARGET_TOKENS = 6_000

    /** A 0. szakasz próbáján mért legsűrűbb perc köreinek száma. */
    const val MAX_TURNS_PER_MINUTE = 5

    /** Elfogadási vonal: egy percben átmenő bemeneti tokenek felső határa. */
    const val MINUTE_BUDGET = 50_000

    /** Érvényes-e a páros: a cél kisebb a kiváltónál, mindkettő pozitív. */
    fun valid(trigger: Int, target: Int): Boolean = target > 0 && trigger > target

    /**
     * A legrosszabb eset vetítése: ha minden kör a kiváltó határán fut,
     * a percenkénti bemenet belefér-e a keretbe.
     */
    fun withinBudget(trigger: Int, turnsPerMinute: Int, budget: Int): Boolean =
        trigger * turnsPerMinute <= budget
}
