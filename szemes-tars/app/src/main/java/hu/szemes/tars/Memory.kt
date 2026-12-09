package hu.szemes.tars

import android.content.Context
import org.json.JSONArray

/** A társ hosszú távú jegyzetei a felhasználóról (csak a telefonon tárolódnak). */
class Memory(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("szemes_tars_memory", Context.MODE_PRIVATE)

    fun all(): List<String> {
        val arr = try { JSONArray(prefs.getString("facts", "[]")) } catch (_: Exception) { JSONArray() }
        return (0 until arr.length()).map { arr.getString(it) }
    }

    private fun save(list: List<String>) {
        prefs.edit().putString("facts", JSONArray(list).toString()).apply()
    }

    fun add(fact: String): String {
        val f = fact.trim().take(200)
        require(f.isNotBlank()) { "Üres jegyzet." }
        val list = all().toMutableList()
        if (list.none { it.equals(f, ignoreCase = true) }) list += f
        while (list.size > MAX) list.removeAt(0)
        save(list)
        return "Megjegyezve."
    }

    fun remove(part: String): String {
        val p = part.trim().lowercase()
        require(p.isNotBlank()) { "Üres keresés." }
        val list = all()
        val kept = list.filter { !it.lowercase().contains(p) }
        save(kept)
        return if (kept.size < list.size) "Elfelejtve (${list.size - kept.size} jegyzet)." else "Nem találtam ilyen jegyzetet."
    }

    fun clear() = save(emptyList())

    /** A rendszerüzenetbe fűzött szöveg (üres, ha nincs jegyzet). */
    fun promptText(): String {
        val l = all()
        return if (l.isEmpty()) "" else " Amit a felhasználóról tudsz: " + l.joinToString("; ") + "."
    }

    companion object { const val MAX = 60 }
}
