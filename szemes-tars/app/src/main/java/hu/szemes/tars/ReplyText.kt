package hu.szemes.tars

import java.util.Locale

/**
 * A válasz-szöveg és a beszélő tiszta, Android-függőség nélküli logikája:
 * érzelemcímke, módnév-levágás, hangulat-felismerés, ébresztő szó, beszélő-mondat.
 * A MainActivity tetejéről kiemelve, viselkedésváltozás nélkül (2026-12-12, tesztek ág),
 * hogy JVM unit teszttel ellenőrizhető legyen.
 */

enum class Mood { NEUTRAL, LISTENING, THINKING, SPEAKING, HAPPY, SAD, SURPRISED, LOVE, LAUGH, WINK, SLEEPY, ANGRY }

/** A válasz elején álló [hangulat] címke leválasztása; visszaadja a hangulatot és a tiszta szöveget. */
fun parseEmotion(raw: String): Pair<Mood, String> {
    val m = Regex("^\\s*\\[([^\\]]{2,14})\\]\\s*").find(raw) ?: return Mood.NEUTRAL to stripModePrefix(raw)
    val mood = when (m.groupValues[1].trim().lowercase()) {
        "vidám", "vidam", "boldog" -> Mood.HAPPY
        "szomorú", "szomoru" -> Mood.SAD
        "meglepett" -> Mood.SURPRISED
        "szeretet", "szerelem" -> Mood.LOVE
        "nevet", "kacag" -> Mood.LAUGH
        "kacsint" -> Mood.WINK
        "morcos", "dühös", "duhos" -> Mood.ANGRY
        "gondolkodó", "gondolkodo" -> Mood.THINKING
        else -> Mood.NEUTRAL
    }
    val rest = raw.removeRange(m.range).trim()
    val cleaned = stripModePrefix(rest)
    return mood to cleaned.ifBlank { rest.ifBlank { raw } }
}

// Vezető módnév levágása a válasz elejéről, ha a modell a tiltás ellenére kiírná
// ("Játékos-kíváncsi: ...", "[bölcs-nyugodt] ...", "Vagány-humoros – ...").
// Csak akkor vág, ha a név zárójelben áll, vagy elválasztó (kettőspont, gondolatjel,
// pont) követi: a „Játékos-kíváncsi hangnemben beszélek” mondatot nem bántja,
// mert direkt rákérdezésnél megengedett a módnév. Ha a vágás után nem marad
// szöveg, az eredeti marad.
private val MODE_PREFIX_REGEX = Regex(
    "^\\s*(?:\\[\\s*(játékos-kíváncsi|bölcs-nyugodt|vagány-humoros)\\s*\\]\\s*|(?:játékos-kíváncsi|bölcs-nyugodt|vagány-humoros)\\s*[:.\\-–]\\s*)",
    RegexOption.IGNORE_CASE
)

fun stripModePrefix(text: String): String {
    val cleaned = text.replace(MODE_PREFIX_REGEX, "")
    return if (cleaned.isBlank()) text else cleaned
}

/** A felhasználó hangulatának szabályalapú felismerése magyar kulcsszavakból (offline, azonnali).
 *  Csak egyértelmű kifejezésekre lő; null, ha nem derül ki a hangulat. Az iróniát nem érti. */
private val MOOD_KEYWORDS = listOf(
    "fáradt" to listOf("fáradt", "kimerült", "álmos", "fáradtság"),
    "szomorú" to listOf("szomorú", "rossz kedvem", "elsírom", "szomorúság"),
    "boldog" to listOf("boldog", "jó kedvem", "örülök", "öröm", "nagyszerűen érzem"),
    "ideges" to listOf("ideges", "dühös", "feszült", "mérges", "idegesség"),
    "beteg" to listOf("beteg", "fáj a", "rosszul vagyok", "lázas"),
    "izgatott" to listOf("izgatott", "alig várom", "izgalom"),
)

/** Első személyű jelölők: a hangulatszó csak akkor a beszélőé, ha a tagmondatban szerepelnek. */
private val MOOD_FIRST_PERSON = listOf(
    "vagyok", "voltam", "lettem", "érzem", "kedvem", "örülök", "alig várom", "elsírom"
)

/** Fokozók a „csak hangulatszó + fokozó” tagmondathoz („Nagyon fáradt.”). */
private val MOOD_INTENSIFIERS = setOf("nagyon", "kicsit", "igazán", "teljesen", "borzasztóan", "rettenetesen")

/** Hangulatcímke egy szóhoz, ha az önmagában hangulatszó. */
private fun moodLabelForWord(word: String): String? {
    for ((label, kws) in MOOD_KEYWORDS) for (kw in kws) if (kw == word) return label
    return null
}

private fun containsPhrase(words: List<String>, phrase: List<String>): Boolean {
    if (phrase.size > words.size) return false
    return (0..words.size - phrase.size).any { i -> words.subList(i, i + phrase.size) == phrase }
}

/** Egy tagmondat hangulata, ha az egyértelműen a beszélőé (0.3 terv, 4. lépés). */
private fun moodInClause(clause: String): String? {
    val words = clause.split(Regex("[^\\p{L}]+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return null
    // „fáj a/az …m” alak: a beszélő saját testrésze fáj (beteg). A „fáj”
    // előtti „nem” kizárja a találatot („Nem fáj a fejem.” nem hangulat),
    // ezért a tagadás vizsgálata megelőzi a visszatérést; az „az” névelős
    // alak is számít („Fáj az orrom.”) — javítókör, Claude-verdikt alapján.
    val faj = words.indexOf("fáj")
    if (faj >= 0 && "nem" !in words.subList(0, faj) &&
        (words.getOrNull(faj + 1) == "a" || words.getOrNull(faj + 1) == "az") &&
        words.getOrNull(faj + 2)?.endsWith("m") == true
    ) {
        return "beteg"
    }
    // Csak hangulatszóból és fokozóból álló tagmondat („Nagyon fáradt.”).
    if (words.all { it in MOOD_INTENSIFIERS || moodLabelForWord(it) != null }) {
        return words.firstNotNullOfOrNull { moodLabelForWord(it) }
    }
    // Kulcsszó + első személyű jelölő ugyanabban a tagmondatban.
    val hasMarker = MOOD_FIRST_PERSON.any { marker ->
        val mw = marker.split(' ')
        if (mw.size == 1) marker in words else containsPhrase(words, mw)
    }
    if (!hasMarker) return null
    val t = " " + words.joinToString(" ") + " "
    for ((label, kws) in MOOD_KEYWORDS) {
        for (kw in kws) {
            val idx = t.indexOf(kw)
            if (idx < 0) continue
            // Egyszerű tagadás-szűrés: "nem vagyok fáradt" nem hangulat.
            val before = t.substring(0, idx).takeLast(14)
            if (before.contains("nem ") || before.contains("nincs ")) continue
            return label
        }
    }
    return null
}

/**
 * A felhasználó hangulatának szabályalapú felismerése (0.3 terv, 4. lépés:
 * tagmondatonként, csak a beszélő saját hangulata számít). Korábban a puszta
 * kulcsszó is elég volt, így más hangulata („Anna beteg.”), a jókívánság
 * („Boldog karácsonyt!”) és az idézet is a gazdáé lett. Most: kérdés és
 * idézett mondat („azt mondta, hogy …”) nem számít; a tagmondat csak akkor
 * számít, ha első személyű, „fáj a …m” alakú, vagy csak hangulatszóból és
 * fokozóból áll.
 */
fun detectUserMood(text: String): String? {
    val hu = Locale.forLanguageTag("hu-HU")
    val sentences = Regex("[^.!?]+[.!?]*").findAll(text).map { it.value.trim() }.filter { it.isNotBlank() }
    for (sentence in sentences) {
        if (sentence.endsWith("?")) continue
        var quoted = false
        val clauses = sentence.split(Regex("[,;:!?]+")).flatMap { part ->
            part.split(Regex("\\s+de\\s+", RegexOption.IGNORE_CASE))
        }
        for (clause in clauses) {
            val c = clause.trim().lowercase(hu)
            if (c.isBlank()) continue
            if (c.contains("mondta")) { quoted = true; continue }
            if (quoted) continue
            moodInClause(c)?.let { return it }
        }
    }
    return null
}

/**
 * A beszélő-csend döntése: nem-gazda beszélőnél ennyi tétlenség után a társ
 * visszaáll a gazdára (0.3 terv, 4. lépés). Tiszta döntés; az idő alapja az
 * elapsedRealtime, az időzítőt a MainActivity futtatja.
 */
object SpeakerTimeout {
    const val LIMIT_MS = 10 * 60_000L

    fun shouldResetToOwner(nowMs: Long, lastActivityMs: Long, currentIsOwner: Boolean): Boolean =
        !currentIsOwner && lastActivityMs > 0L && nowMs - lastActivityMs >= LIMIT_MS
}

/**
 * Előzmény-írási kapu (0.3 terv, 4. lépés, javítókör): a körpár csak akkor
 * kerül az előzménybe, ha a kör közben nem volt beszélőváltás. A döntés a
 * kör elején rögzített beszélgetés-generációt hasonlítja, nem a beszélő
 * nevét: oda-vissza koppintásnál (másik beszélő, majd vissza az eredetire)
 * a név a kör végén már újra egyezne, a generáció viszont nem — a régi kör
 * így nem szivárog be az új beszélgetés előzményébe. Tiszta döntés; a
 * generációt a MainActivity lépteti minden tényleges váltáskor.
 */
object HistoryGate {
    fun sameConversation(turnGen: Int, currentGen: Int): Boolean = turnGen == currentGen

    /**
     * Melyik fél kerüljön az előzménybe (PR #64 javítókör, Claude
     * 7. pontja): az üres fél kimarad. A LiveTurns adhat olyan párt,
     * amelynek egyik fele üres; üres szövegrészre a Gemini hibát
     * adhat, és az a láncot is elronthatja. A szóközös fél is üres.
     */
    fun halvesToAdd(user: String, assistant: String): Pair<Boolean, Boolean> =
        Pair(user.isNotBlank(), assistant.isNotBlank())
}

private val WAKE_REGEX = Regex(
    "(?<![\\p{L}])(hé|he|hey|szia|hello|helló)\\s+szem(es)?(?![\\p{L}])|(?<![\\p{L}])szemes(?![\\p{L}])",
    setOf(RegexOption.IGNORE_CASE),
)

/** Az ébresztő szó utáni szöveg; null, ha nem hangzott el ébresztő szó. */
fun stripWake(text: String): String? {
    val m = WAKE_REGEX.find(text) ?: return null
    return text.substring(m.range.last + 1).trim(' ', ',', '.', '!', '?')
}

/** Ki beszél most a társsal. A nevek a privát importból jönnek; alapból általános. */
data class Speaker(
    val name: String,
    val aliases: List<String> = emptyList(),
    val role: String = "",
    val owner: Boolean = false,
) {
    val allNames: List<String> get() = listOf(name) + aliases
    companion object {
        val OWNER = Speaker("Gazda", role = "a gazdád", owner = true)
        val GUEST = Speaker("Vendég", role = "vendég")
    }
}

/** A beszélő mondata a rendszerüzenet végére: kihez beszél most a társ. */
fun speakerSentence(speaker: Speaker): String {
    val role = if (speaker.role.isNotBlank()) " (${speaker.role})" else ""
    return " Most ${speaker.name} beszél veled$role. Őt szólítsd meg, és ne keverd össze mással: amit ő mond, az az ő véleménye."
}

/** A mentési biztosíték (D lépés) eredménye egy körben. */
sealed class NoteResult {
    /** Nem volt kimondott jegyzetkérés, vagy az agy maga mentett: nincs teendő. */
    object None : NoteResult()

    /** A biztosíték mentette a jegyzetet. */
    object Saved : NoteResult()

    /** A biztosíték mentése ellentmondásba ütközött; a régi jegyzet szövege. */
    data class Conflict(val oldText: String) : NoteResult()

    /** A mentés nem sikerült. */
    object Failed : NoteResult()
}

/**
 * A végső válasz szövege a biztosíték eredményével. Ha a biztosíték mentett,
 * az ő sora hangzik el (az agy esetleges téves „megjegyeztem” állítását nem
 * ismételjük); ha nincs teendő, az agy válasza változatlanul megy ki.
 */
fun notedReply(brainAnswer: String, result: NoteResult): String = when (result) {
    NoteResult.None -> brainAnswer
    NoteResult.Saved -> "Megjegyeztem."
    is NoteResult.Conflict -> "Erről mást jegyeztem fel korábban: „" + result.oldText +
        "”. Melyik az igaz: a régi, az új, vagy mindkettő?"
    NoteResult.Failed -> "Ezt most nem tudtam feljegyezni. Mondd el újra, kérlek."
}
