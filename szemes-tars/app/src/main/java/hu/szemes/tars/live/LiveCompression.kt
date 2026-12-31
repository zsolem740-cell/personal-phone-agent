package hu.szemes.tars

/**
 * Az élő mód előzménytömörítésének korlátai (tiszta, Android-függés
 * nélkül, JVM-teszttel ellenőrizhető). A 0. szakasz próbáján mért
 * legnagyobb körbemenet 10 902 token volt, tömörítés nélkül növő
 * előzménnyel; az ingyenes keret 65 000 bemeneti token percenként,
 * az elfogadási vonal percenként 50 000.
 *
 * A választott értékek:
 * - TRIGGER_TOKENS (10 000): a tömörítés e fölött indul, így egyetlen
 *   kör bemenete a mért csúcs közelében marad, nem nő túl rajta.
 * - TARGET_TOKENS (6 000): a tömörítés erre húzza vissza az ablakot —
 *   a rendszerüzenet (kb. 2–3 ezer token) mellé néhány kör előzménye
 *   fér bele, az állandósult körbemenet így kb. 6–8 ezer token.
 * A legsűrűbb mért percben 5 kör futott: a vetített percenkénti bemenet
 * állandósult állapotban kb. 30–45 ezer token, a vonal alatt.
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
