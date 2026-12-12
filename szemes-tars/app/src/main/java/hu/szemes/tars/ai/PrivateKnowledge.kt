package hu.szemes.tars

import org.json.JSONObject

/** Privát emlékek: csak a telefonon, importtal. Nyilvános repóba nem kerül. */
object PrivateKnowledge {
    const val FILE = "privat-emlekek.json"
    const val MAX_BYTES = 256 * 1024
    val REAL_CATEGORIES = listOf(
        "emlekek" to "Emlékek", "kepek" to "Képek", "barati_kor" to "Baráti kör",
        "szokasok" to "Szokások", "hobbi" to "Hobbi", "munkahely" to "Munkahely",
        "tervek" to "Tervek", "celok" to "Célok",
    )

    data class Data(
        val entries: Map<String, List<Map<String, String>>> = emptyMap(),
        val speakers: List<Speaker> = emptyList(),
    ) {
        val entryCount: Int get() = entries.values.sumOf { it.size }
    }

    sealed class Result {
        data class Ok(val data: Data) : Result()
        data class Error(val message: String) : Result()
    }

    fun validate(text: String): Result {
        if (text.toByteArray(Charsets.UTF_8).size > MAX_BYTES) return Result.Error("A fájl túl nagy (legfeljebb 256 KB).")
        val root = try { JSONObject(text) } catch (_: Exception) { return Result.Error("A fájl nem érvényes JSON.") }
        if (root.has("sajat_tortenetek")) return Result.Error("A privát fájl nem tartalmazhat saját történeteket.")
        val allowed = REAL_CATEGORIES.map { it.first }.toSet() + setOf("beszelok", "private_knowledge_version")
        val keys = root.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k !in allowed) return Result.Error("Ismeretlen kategória a privát fájlban: $k")
        }
        val entries = LinkedHashMap<String, List<Map<String, String>>>()
        for ((key, _) in REAL_CATEGORIES) {
            val arr = root.optJSONArray(key) ?: continue
            val list = ArrayList<Map<String, String>>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: return Result.Error("Hibás bejegyzés a privát fájlban.")
                val fields = LinkedHashMap<String, String>()
                val names = obj.keys()
                while (names.hasNext()) {
                    val n = names.next(); val v = obj.optString(n, "").trim()
                    if (v.isNotBlank() && v != "…") fields[n] = v
                }
                if (fields.isNotEmpty()) list.add(fields)
            }
            if (list.isNotEmpty()) entries[key] = list
        }
        val speakers = ArrayList<Speaker>()
        val sarr = root.optJSONArray("beszelok")
        if (sarr != null) for (i in 0 until sarr.length()) {
            val o = sarr.optJSONObject(i) ?: continue
            val name = o.optString("nev", "").trim()
            if (name.isBlank()) continue
            val aliases = ArrayList<String>()
            val a = o.optJSONArray("becenevek")
            if (a != null) for (j in 0 until a.length()) a.optString(j, "").trim().takeIf { it.isNotBlank() }?.let { aliases.add(it) }
            speakers.add(Speaker(name, aliases, o.optString("szerep", "").trim(), owner = speakers.isEmpty()))
        }
        if (entries.isEmpty() && speakers.isEmpty()) return Result.Error("A privát fájl üres.")
        return Result.Ok(Data(entries, speakers))
    }

    /** Egész bejegyzésekkel illeszt a keretbe; visszaadja a szöveget és a kimaradtak számát. */
    fun realPrompt(
        builtin: Map<String, List<Map<String, String>>>,
        private: Map<String, List<Map<String, String>>>,
        maxChars: Int,
    ): Pair<String, Int> {
        val intro = "Amit biztosan tudsz a gazdád életéről: "
        val parts = ArrayList<String>()
        var omitted = 0
        for ((key, title) in REAL_CATEGORIES) {
            // Privát bejegyzések elöl: azok a személyes tények.
            val all = (private[key].orEmpty()) + (builtin[key].orEmpty())
            val kept = ArrayList<String>()
            for (entry in all) {
                val rendered = entry.values.joinToString(", ")
                val candidateParts = parts + "$title: " + (kept + rendered).joinToString(" | ")
                val candidate = intro + candidateParts.joinToString("; ") + "."
                if (candidate.length <= maxChars) kept.add(rendered) else omitted++
            }
            if (kept.isNotEmpty()) parts.add("$title: " + kept.joinToString(" | "))
        }
        if (parts.isEmpty()) return "" to omitted
        return (intro + parts.joinToString("; ") + ".") to omitted
    }
}
