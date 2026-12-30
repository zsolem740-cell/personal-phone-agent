package hu.szemes.tars

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Gyakori parancsok helyi felismerése, modell és internet nélkül (azonnali és offline).
 * A handle() null-t ad, ha a mondat nem helyi parancs: ilyenkor az agy válaszol.
 * A beszélőváltó parancsok az onSpeaker visszahíváson át állítják a beszélőt (lásd MainActivity).
 * Az eszközhívás végrehajtó függvényen át megy (élesben Tools::execute), hogy a felismerés
 * JVM unit teszttel, valódi Intent nélkül is ellenőrizhető legyen.
 */
class LocalCommands(
    private val execute: (String, JSONObject) -> String,
    private val onSpeaker: (Speaker) -> Unit = {},
    private val speakers: () -> List<Speaker> = { listOf(Speaker.OWNER, Speaker.GUEST) },
) {

    private val hu = Locale.forLanguageTag("hu-HU")

    /** „Hány óra (van)”: a „hány órakor kelek” és a „hány óra alatt érek oda” nem időkérdés. */
    private fun asksTime(t: String): Boolean =
        Regex("hány óra(?!\\p{L})(?!\\s+(?:alatt|múlva))").containsMatchIn(t)

    /** Van-e a kérdésnek saját témája („rólam”, „a munkámról”, „erről”). */
    private fun hasTopic(t: String): Boolean =
        t.split(' ').any { it.startsWith("rólam") || it.startsWith("rólunk") || it.endsWith("ról") || it.endsWith("ről") }

    fun handle(raw: String): String? {
        val t = raw.lowercase(hu).trim().trimEnd('.', '!', '?', ' ')
        // Tanítás: a jegyzet szövegében lévő szó („ébresztő”, „segítség”) nem indíthat parancsot.
        if (FactRules.explicitNote(raw) != null) return null
        if (t.isBlank() || t.split(' ').size > 14) return null
        speakerIntro(t)?.let { return it }
        return when {
            t.contains("időzít") || t.contains("visszaszámol") -> timer(t)
            t.contains("ébressz") || t.contains("ébresztő") || t.contains("kelts") -> alarm(t)
            t.contains("emlékeztess") -> remind(t)
            t.contains("feladataim közé") || t.startsWith("vedd fel") -> addTaskNoDue(t)
            asksTime(t) || t.contains("mennyi az idő") || t.contains("mennyi idő van") -> time()
            t.contains("hányadika") || t.contains("milyen nap van") || t.contains("melyik nap van") ||
                t.contains("mai dátum") -> date()
            // „Mit tudsz rólam?”, „Mit tudsz a gombákról?”: tartalmi kérdés, az agyé, nem a súgóé.
            t.contains("mit tudsz") && hasTopic(t) -> null
            t.contains("mit tudsz") || t.contains("mire vagy képes") || t.contains("mire képes") ||
                t.contains("mit tud a társ") || (t.contains("segítség") && t.split(' ').size <= 3) || t.contains("súgó") ||
                t.contains("sugo") -> HelpContent.spokenAnswer
            else -> openApp(t)
        }
    }

    /** Bemutatkozás („X vagyok”, „Most X beszél”): a nevek a privát listából jönnek.
     *  Tagadás és harmadik személy említése nem vált. A „beszél/kérdez” alakok
     *  csak a mondat végén, vessző előtt vagy „veled/hozzád” folytatással
     *  váltanak: a „Most Anna beszél telefonon” említés, nem bemutatkozás
     *  (0.3 terv, 4. lépés). Az „X vagyok” alakok a régiek maradnak. */
    private fun speakerIntro(t: String): String? {
        if (t.startsWith("nem ") || t.contains(" nem vagyok")) return null
        if (t == "most én beszélek" || t == "én beszélek") {
            val owner = speakers().firstOrNull { it.owner } ?: Speaker.OWNER
            return switchSpeaker(owner)
        }
        for (speaker in speakers()) {
            for (name in speaker.allNames) {
                val n = name.lowercase(hu)
                val vagyokForms = listOf("$n vagyok", "én vagyok $n", "én $n vagyok")
                if (vagyokForms.any { t == it || t.startsWith("$it,") || t.startsWith("$it ") }) {
                    return switchSpeaker(speaker)
                }
                val beszelForms = listOf("most $n beszél", "most $n kérdez", "$n kérdez")
                if (beszelForms.any {
                        t == it || t.startsWith("$it,") || t.startsWith("$it veled") || t.startsWith("$it hozzád")
                    }
                ) {
                    return switchSpeaker(speaker)
                }
            }
        }
        return null
    }

    private fun switchSpeaker(speaker: Speaker): String {
        onSpeaker(speaker)
        return "Rendben, most veled beszélek, ${speaker.name}."
    }

    private fun time(): String {
        val c = Calendar.getInstance()
        val h = c.get(Calendar.HOUR_OF_DAY)
        val m = c.get(Calendar.MINUTE)
        return if (m == 0) "Pontosan $h óra van." else "Most $h óra $m perc van."
    }

    private fun date(): String =
        "Ma " + SimpleDateFormat("yyyy. MMMM d., EEEE", hu).format(Date()) + " van."

    private val words = mapOf(
        "egy" to 1, "egyet" to 1, "két" to 2, "kettő" to 2, "kettőt" to 2, "három" to 3, "négy" to 4, "öt" to 5,
        "hat" to 6, "hét" to 7, "nyolc" to 8, "kilenc" to 9, "tíz" to 10, "tizenegy" to 11, "tizenkét" to 12,
        "tizenkettő" to 12, "tizenöt" to 15, "húsz" to 20, "huszonöt" to 25, "harminc" to 30, "negyven" to 40,
        "negyvenöt" to 45, "ötven" to 50, "hatvan" to 60,
    )

    private fun number(s: String): Int? = s.toIntOrNull() ?: words[s]

    private fun parseDuration(t: String): Int? {
        when {
            t.contains("háromnegyed óra") -> return 2700
            t.contains("negyed óra") -> return 900
            t.contains("fél óra") -> return 1800
        }
        var total = 0
        var found = false
        Regex("(\\d+|\\p{L}+)\\s*(másodperc|perc|óra)").findAll(t).forEach { m ->
            val n = number(m.groupValues[1]) ?: return@forEach
            val mult = when (m.groupValues[2]) {
                "másodperc" -> 1
                "perc" -> 60
                else -> 3600
            }
            total += n * mult
            found = true
        }
        return if (found && total > 0) total else null
    }

    private fun spokenDuration(sec: Int): String {
        val h = sec / 3600
        val m = sec % 3600 / 60
        val s = sec % 60
        return listOfNotNull(
            if (h > 0) "$h óra" else null,
            if (m > 0) "$m perc" else null,
            if (s > 0) "$s másodperc" else null,
        ).joinToString(" ")
    }

    private fun timer(t: String): String {
        val sec = parseDuration(t) ?: return "Mennyi időre állítsam be az időzítőt?"
        val r = execute("set_timer", JSONObject().put("seconds", sec))
        return if (r.startsWith("Időzítő elindítva")) "Rendben, ${spokenDuration(sec)} időzítő elindítva." else r
    }

    private fun parseTime(t: String): Pair<Int, Int>? {
        var h: Int
        var m = 0
        val colon = Regex("(\\d{1,2})[:.](\\d{2})").find(t)
        val hourWord = Regex("(\\d{1,2})\\s*(?:órá?ra|órakor|óra)(?:\\s*(\\d{1,2})\\s*perc(?:re)?)?").find(t)
        val suffix = Regex("(\\d{1,2})\\s*-?\\s*(?:kor|re|ra)\\b").find(t)
        val korWord = Regex("(egy|két|kettő|három|négy|öt|hat|hét|nyolc|kilenc|tíz|tizenegy|tizenkettő|tizenkét)\\s*-?\\s*kor\\b").find(t)
        val half = Regex("(háromnegyed|negyed|fél)\\s*(\\d{1,2})").find(t)
        when {
            half != null -> {
                val base = half.groupValues[2].toInt()
                when (half.groupValues[1]) {
                    "fél" -> { h = base - 1; m = 30 }
                    "negyed" -> { h = base - 1; m = 15 }
                    else -> { h = base - 1; m = 45 }
                }
            }
            colon != null -> { h = colon.groupValues[1].toInt(); m = colon.groupValues[2].toInt() }
            hourWord != null -> {
                h = hourWord.groupValues[1].toInt()
                m = hourWord.groupValues[2].toIntOrNull() ?: 0
            }
            suffix != null -> h = suffix.groupValues[1].toInt()
            korWord != null -> h = number(korWord.groupValues[1]) ?: return null
            else -> return null
        }
        if ((t.contains("este") || t.contains("délután")) && h in 1..11) h += 12
        if (h == 24) h = 0
        return if (h in 0..23 && m in 0..59) h to m else null
    }

    private fun alarm(t: String): String {
        val (h, m) = parseTime(t) ?: return "Hány órára állítsam be az ébresztőt?"
        val r = execute("set_alarm", JSONObject().put("hour", h).put("minute", m))
        return if (r.startsWith("Ébresztő beállítva")) "Rendben, ébresztő beállítva %d óra %02d percre.".format(h, m) else r
    }

    /** Offline emlékeztető: „emlékeztess X perc/óra múlva, hogy …” (bonyolult időpontnál null -> az agy veszi át). */
    private fun remind(t: String): String? {
        val sec = parseDuration(t) ?: return null
        var title = t
            .replace(Regex("(\\d+|\\p{L}+)\\s*(másodperc|perc|óra)"), " ")
            .replace("háromnegyed óra", " ").replace("negyed óra", " ").replace("fél óra", " ")
            .replace("emlékeztess", " ").replace("múlva", " ")
            .replace(Regex("\\s+"), " ").trim().trimStart(',', ' ')
            .removePrefix("hogy ").removePrefix("arra, hogy ").removePrefix("arról, hogy ").removePrefix("majd ")
            .trim().trimEnd('.', '!', '?', ' ', ',')
        if (title.isBlank()) title = "Emlékeztető"
        val due = SimpleDateFormat("yyyy-MM-dd HH:mm", hu).format(Date(System.currentTimeMillis() + sec * 1000L))
        val r = execute("add_task", JSONObject().put("title", title).put("due", due))
        return if (r.startsWith("Felvettem")) "Rendben, ${spokenDuration(sec)} múlva szólok: $title." else r
    }

    /** Offline feladatfelvétel határidő nélkül: „vedd fel a feladataim közé, hogy …”. */
    private fun addTaskNoDue(t: String): String? {
        var title = t
            .replace("vedd fel", " ").replace("feladataim közé", " ").replace("feladataid közé", " ")
            .replace(Regex("\\s+"), " ").trim().trimStart(',', ' ')
            .removePrefix("hogy ").removePrefix("azt, hogy ").removePrefix("azt ").removePrefix("majd ")
            .trim().trimEnd('.', '!', '?', ' ', ',')
        if (title.isBlank()) return "Mit vegyek fel a feladataid közé?"
        val r = execute("add_task", JSONObject().put("title", title))
        return if (r.startsWith("Felvettem")) r else r
    }

    private fun openApp(t: String): String? {
        val m = Regex("^(?:kérlek\\s+)?(?:nyisd|nyiss|indítsd|indíts|kapcsold)\\s+(?:meg\\s+|el\\s+|be\\s+)?(?:a\\s+|az\\s+)?(.{2,30})$")
            .find(t) ?: return null
        val name = m.groupValues[1].trim()
        // Kötőjeles tárgyrag is lehet idegen appnévnél („YouTube-ot”, „Spotify-t”),
        // ezért a kötőjeles ragokat is levágjuk, különben „youtube-” maradna.
        val variants = listOf(name) + listOf("-et", "-ot", "-at", "-öt", "-t", "et", "ot", "at", "öt", "t")
            .filter { name.endsWith(it) && name.length > it.length + 2 }
            .map { name.removeSuffix(it) }
        for (v in variants) {
            val r = execute("open_app", JSONObject().put("name", v))
            if (r.startsWith("Megnyitva")) return r
        }
        return "Nem találtam ilyen alkalmazást: $name."
    }
}
