package hu.szemes.tars

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * A társ beprogramozott tudásbázisa Zsolt életéről (emlékek, képek, baráti kör, szokások,
 * hobbi, munkahely, tervek, célok). Az assets/knowledge.json adja; ha a telefon app-tárhelyén
 * (files/knowledge.json) van ilyen fájl, az felülírja. Hibás vagy hiányzó fájlnál üres
 * tudásbázis él, az app nem akad el. A sablon-bejegyzések ("…" értékű mezők) nem kerülnek
 * a promptba: a társ nem hivatkozik rájuk tényként.
 */
object Knowledge {
    private const val FILE = "knowledge.json"
    private const val MAX_CHARS = 3000

    /** Kategória-kulcs -> magyar cím, a promptban is ebben a sorrendben. */
    private val CATEGORIES = listOf(
        "emlekek" to "Emlékek",
        "kepek" to "Képek",
        "barati_kor" to "Baráti kör",
        "szokasok" to "Szokások",
        "hobbi" to "Hobbi",
        "munkahely" to "Munkahely",
        "tervek" to "Tervek",
        "celok" to "Célok",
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

    private fun parse(text: String): Map<String, List<Map<String, String>>> {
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
                    val value = obj.optString(name, "").trim()
                    if (value.isNotBlank() && value != "…") fields[name] = value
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
     */
    fun promptText(): String {
        if (current.isEmpty()) return ""
        val parts = ArrayList<String>()
        for ((key, title) in CATEGORIES) {
            val entries = current[key] ?: continue
            if (entries.isEmpty()) continue
            val rendered = entries.joinToString(" | ") { it.values.joinToString(", ") }
            parts.add("$title: $rendered")
        }
        if (parts.isEmpty()) return ""
        val text = "Amit biztosan tudsz Zsolt életéről: " + parts.joinToString("; ") + "."
        return (" " + text).take(MAX_CHARS + 1)
    }
}
