package hu.szemes.tars

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * A társ beprogramozott tudásbázisa Zsolt életéről (emlékek, képek, baráti kör, szokások,
 * hobbi, munkahely, tervek, célok) és a társ saját, kitalált történeteiről
 * (sajat_tortenetek). Az assets/knowledge.json adja; ha a telefon app-tárhelyén
 * (files/knowledge.json) van ilyen fájl, az felülírja. Hibás vagy hiányzó fájlnál üres
 * tudásbázis él, az app nem akad el. A sablon-bejegyzések ("…" értékű mezők) nem kerülnek
 * a promptba: a társ nem hivatkozik rájuk tényként. A saját történetek külön mondatban,
 * kitaláltként szerepelnek a promptban, hogy a társ ne keverje őket Zsolt valós tényeivel.
 */
object Knowledge {
    private const val FILE = "knowledge.json"
    private const val MAX_CHARS = 3500

    /** A valós kategóriák prompt-kerete. */
    private const val REAL_MAX_CHARS = 2000

    /** A saját történetek prompt-kerete (címek + első mondatok). */
    private const val STORY_MAX_CHARS = 1500

    /** A saját történetek kategóriájának kulcsa. */
    private const val STORY_KEY = "sajat_tortenetek"

    /** A történetek "mod" mezőjének érvényes értékei; más érték "jatekos"-ra normalizálódik. */
    private val VALID_MODS = setOf("jatekos", "bolcs", "vagany")

    /** Kategória-kulcs -> magyar cím, a promptban is ebben a sorrendben. A saját történetek
     *  a lista végén szerepelnek, mert a vágás a végéről történik: a valós tények fontosabbak. */
    private val CATEGORIES = listOf(
        "emlekek" to "Emlékek",
        "kepek" to "Képek",
        "barati_kor" to "Baráti kör",
        "szokasok" to "Szokások",
        "hobbi" to "Hobbi",
        "munkahely" to "Munkahely",
        "tervek" to "Tervek",
        "celok" to "Célok",
        STORY_KEY to "Saját történetek",
    )

    /** Kategória-kulcs -> bejegyzések; egy bejegyzés a mezőnevek -> értékek térképe. */
    @Volatile
    var current: Map<String, List<Map<String, String>>> = emptyMap()
        private set

    @Volatile
    var version: String = "1.0"
        private set

    fun init(context: Context) {
        val app = context.applicationContext
        val custom = File(app.filesDir, FILE)
        val source = if (custom.exists()) "telefonon felülírt" else "beépített"
        try {
            val text = if (custom.exists()) custom.readText() else app.assets.open(FILE).bufferedReader().use { it.readText() }
            val parsed = parse(text)
            current = parsed
            version = JSONObject(text).optString("knowledge_version", version)
            DiagLog.add("tudásbázis betöltve ($source), v$version, ${entryCount()} bejegyzés")
        } catch (e: Exception) {
            current = emptyMap()
            DiagLog.add("tudásbázis: üres (" + (e.message ?: e.javaClass.simpleName).take(80) + ")")
        }
    }

    /** A nem üres bejegyzések száma (naplózáshoz, személyes adat nélkül). */
    fun entryCount(): Int {
        return current.values.sumOf { it.size }
    }

    /**
     * Ha a válasz egy saját történetet mesél el, a történet "mod" mezője.
     * A történet címének előfordulását keressük a szövegben (a címek egyediek);
     * ha a modell a címet nem írja ki szó szerint, null-t adunk, és a hangkarakter
     * a válasz hangulatából dől el.
     */
    fun storyModFor(text: String): String? = storyModFor(current, text)

    /** Paraméteres változat (tesztelhető, globális állapot nélkül). */
    internal fun storyModFor(entries: Map<String, List<Map<String, String>>>, text: String): String? {
        val stories = entries[STORY_KEY] ?: return null
        val lower = text.lowercase(Locale.forLanguageTag("hu-HU"))
        for (entry in stories) {
            val title = entry["cim"].orEmpty()
            if (title.length < 4) continue
            if (lower.contains(title.lowercase(Locale.forLanguageTag("hu-HU")))) return entry["mod"]
        }
        return null
    }

    internal fun parse(text: String): Map<String, List<Map<String, String>>> {
        val o = JSONObject(text)
        val out = LinkedHashMap<String, List<Map<String, String>>>()
        for ((key, _) in CATEGORIES) {
            val arr = o.optJSONArray(key) ?: continue
            val entries = ArrayList<Map<String, String>>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val fields = LinkedHashMap<String, String>()
                val names = obj.keys()
                while (names.hasNext()) {
                    val name = names.next()
                    var value = obj.optString(name, "").trim()
                    if (value.isNotBlank() && value != "…") {
                        if (key == STORY_KEY && name == "mod" && value !in VALID_MODS) value = "jatekos"
                        fields[name] = value
                    }
                }
                if (fields.isNotEmpty()) entries.add(fields)
            }
            if (entries.isNotEmpty()) out[key] = entries
        }
        return out
    }

    /**
     * A tudásbázis a rendszerüzenetbe: egy külön mondat a memória mellé.
     * Üres bázisnál üres szöveget ad vissza, hogy ne zavarja a promptot.
     * A valós kategóriák egy mondatban szerepelnek; a társ saját történetei külön,
     * kitaláltként megjelölt mondatban, csak címmel és az első mondattal (a teljes
     * történet a knowledge.json-ben lakik, a társ a váz alapján, a saját szavaival mesél).
     */
    fun promptText(): String = promptText(current)

    /** Paraméteres változat (tesztelhető, globális állapot nélkül). */
    internal fun promptText(entries: Map<String, List<Map<String, String>>>): String {
        if (entries.isEmpty()) return ""
        val realParts = ArrayList<String>()
        var storyPart: String? = null
        for ((key, title) in CATEGORIES) {
            val entries = entries[key] ?: continue
            if (entries.isEmpty()) continue
            if (key == STORY_KEY) {
                val rendered = entries.mapNotNull { entry ->
                    val cim = entry["cim"].orEmpty()
                    val first = firstSentence(entry["tortenet"].orEmpty())
                    when {
                        cim.isNotBlank() && first.isNotBlank() -> "$cim: $first"
                        first.isNotBlank() -> first
                        else -> null
                    }
                }
                if (rendered.isNotEmpty()) {
                    // A renderelt első mondatok ponttal végződnek, ezért a záró pont előtt
                    // a felesleges pontokat levágjuk, hogy ne legyen ".." a mondat végén.
                    val joined = ("A társ saját, kitalált történetei (ezek nem Zsolt életének valós eseményei): " +
                        rendered.joinToString("; ")).trimEnd('.') + "."
                    storyPart = joined.take(STORY_MAX_CHARS)
                }
                continue
            }
            val rendered = entries.joinToString(" | ") { it.values.joinToString(", ") }
            realParts.add("$title: $rendered")
        }
        if (realParts.isEmpty() && storyPart == null) return ""
        val realText = if (realParts.isEmpty()) "" else
            ("Amit biztosan tudsz Zsolt életéről: " + realParts.joinToString("; ") + ".").take(REAL_MAX_CHARS)
        val text = listOf(realText, storyPart).filter { !it.isNullOrBlank() }.joinToString(" ")
        return (" " + text).take(MAX_CHARS + 1)
    }

    /** Egy szöveg első mondata (az első mondatvégi írásjelig). */
    private fun firstSentence(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ""
        val end = trimmed.indexOfFirst { it == '.' || it == '!' || it == '?' }
        return if (end < 0) trimmed else trimmed.substring(0, end + 1)
    }
}

