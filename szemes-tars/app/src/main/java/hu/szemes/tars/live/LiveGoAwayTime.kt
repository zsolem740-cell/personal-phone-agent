package hu.szemes.tars

import org.json.JSONObject

/**
 * A goAway üzenet idejének kiolvasása (tiszta, Android-függés nélkül,
 * JVM-teszttel ellenőrizhető). A LiveEvent.GoAway esemény maga
 * objektum marad (régi teszt épül rá), ezért az időt ez a függvény
 * olvassa ki a nyers üzenetből a naplósorhoz (Claude kis köre,
 * PR #69): a munkamenet indulásától eltelt idő és a szerver által
 * jelzett hátralévő idő (timeLeft) kerül a naplóba, hogy a PR C
 * újrakapcsolódásának időzítése mért adatra épüljön.
 *
 * Az eltelt időt a saját óránk méri, ezért az mindig megvan;
 * az „ismeretlen” csak a timeLeft-re vonatkozhat: hiányzó, hibás
 * vagy nem véges timeLeft esetén az null (PR C specifikáció,
 * 1. pont — Claude előre jóváhagyott javítása a #69-verdiktből).
 */
object LiveGoAwayTime {

    /** A kiolvasott idők másodpercben; a timeLeft lehet null. */
    data class Reading(val elapsedSeconds: Long, val timeLeftSeconds: Long?)

    /**
     * A [rawMessage] goAway-mezejének timeLeft értéke és az
     * indulástól ([startedAtMs]) a [nowMs]-ig eltelt idő. A timeLeft
     * a szerver üzenetében időtartam-szöveg („47s", „47.5s").
     */
    fun read(rawMessage: String, startedAtMs: Long, nowMs: Long): Reading =
        Reading((nowMs - startedAtMs) / 1000, parseTimeLeft(rawMessage))

    /** A timeLeft másodpercre kerekítve; null, ha nincs, hibás vagy nem véges. */
    private fun parseTimeLeft(rawMessage: String): Long? {
        val root = try {
            JSONObject(rawMessage)
        } catch (e: Exception) {
            return null
        }
        val text = root.optJSONObject("goAway")?.optString("timeLeft")
            ?.trim()?.removeSuffix("s")
            ?: return null
        return text.toDoubleOrNull()?.takeIf { it.isFinite() }?.let { Math.round(it) }
    }
}
