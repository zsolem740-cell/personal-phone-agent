package hu.szemes.tars

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Helyi SQLite adatbázis a társ emlékeinek (csak a telefonon tárolódik). */
internal class MemoryDb(context: Context) : SQLiteOpenHelper(context, "szemes_tars_memory.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE facts (id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL, created INTEGER NOT NULL, updated INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE events (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, kind TEXT NOT NULL, text TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
}

/**
 * A társ hosszú távú memóriája:
 * - jegyzetek a felhasználóról (dátumozva; az ismétlődők és a pontosított változatok összevonódnak),
 * - eseménymemória (milyen műveleteket végzett a társ: időzítő, ébresztő, naptár, alkalmazásnyitás).
 * A régi SharedPreferences-jegyzeteket az első indításkor átveszi, a régieket nem törli (visszaállhatsz a régi verzióra).
 */
class Memory(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("szemes_tars_memory", Context.MODE_PRIVATE)
    private val db: SQLiteDatabase get() = instance(app).writableDatabase

    private class Row(val id: Long, val text: String)

    init { migrateOld() }

    private fun norm(s: String) =
        s.lowercase(Locale.forLanguageTag("hu-HU")).replace(Regex("\\s+"), " ").trim().trimEnd('.', '!', ' ')

    private fun rows(): List<Row> =
        db.rawQuery("SELECT id, text FROM facts ORDER BY updated ASC, id ASC", null).use { c ->
            val out = ArrayList<Row>()
            while (c.moveToNext()) out += Row(c.getLong(0), c.getString(1))
            out
        }

    private fun migrateOld() = synchronized(lock) {
        if (prefs.getBoolean("migrated_v2", false)) return@synchronized
        val arr = try { JSONArray(prefs.getString("facts", "[]")) } catch (_: Exception) { JSONArray() }
        val now = System.currentTimeMillis()
        for (i in 0 until arr.length()) {
            val t = arr.optString(i).trim()
            if (t.isNotBlank()) insert(t, now - (arr.length() - i) * 1000L)
        }
        prefs.edit().putBoolean("migrated_v2", true).apply()
    }

    private fun insert(text: String, ts: Long) {
        db.insert("facts", null, ContentValues().apply { put("text", text); put("created", ts); put("updated", ts) })
    }

    fun all(): List<String> = synchronized(lock) { rows().map { it.text } }

    fun add(fact: String): String {
        val f = fact.trim().take(200)
        require(f.isNotBlank()) { "Üres jegyzet." }
        synchronized(lock) {
            val n = norm(f)
            val now = System.currentTimeMillis()
            for (r in rows()) {
                val e = norm(r.text)
                if (e == n || (n.length >= 8 && e.contains(n))) {
                    // már tudjuk (vagy részletesebben tudjuk): csak frissítjük az időbélyeget
                    db.update("facts", ContentValues().apply { put("updated", now) }, "id=?", arrayOf(r.id.toString()))
                    return "Megjegyezve."
                }
                if (e.length >= 8 && n.contains(e)) {
                    // a régi jegyzet pontosított változata: összevonjuk
                    db.update("facts", ContentValues().apply { put("text", f); put("updated", now) }, "id=?", arrayOf(r.id.toString()))
                    return "Megjegyezve."
                }
            }
            insert(f, now)
            val extra = rows().size - STORE_MAX
            if (extra > 0) {
                db.execSQL("DELETE FROM facts WHERE id IN (SELECT id FROM facts ORDER BY updated ASC, id ASC LIMIT ?)", arrayOf<Any>(extra))
            }
        }
        return "Megjegyezve."
    }

    fun remove(part: String): String {
        val p = part.trim().lowercase()
        require(p.isNotBlank()) { "Üres keresés." }
        return synchronized(lock) {
            val hit = rows().filter { it.text.lowercase().contains(p) }
            hit.forEach { db.delete("facts", "id=?", arrayOf(it.id.toString())) }
            if (hit.isNotEmpty()) "Elfelejtve (${hit.size} jegyzet)." else "Nem találtam ilyen jegyzetet."
        }
    }

    fun clear() = synchronized(lock) { db.delete("facts", null, null); Unit }

    /* ---------- eseménymemória ---------- */

    /** Egy elvégzett művelet rövid feljegyzése (csak a telefonon marad, 30 napig, legfeljebb 200 db). */
    fun addEvent(kind: String, text: String) = synchronized(lock) {
        val now = System.currentTimeMillis()
        db.insert("events", null, ContentValues().apply {
            put("ts", now); put("kind", kind.take(30)); put("text", text.replace('\n', ' ').take(80))
        })
        db.delete("events", "ts < ?", arrayOf((now - 30L * 24 * 3600 * 1000).toString()))
        db.execSQL("DELETE FROM events WHERE id NOT IN (SELECT id FROM events ORDER BY id DESC LIMIT 200)")
    }

    private fun recentEvents(): List<String> {
        val since = System.currentTimeMillis() - 48L * 3600 * 1000
        val fmt = SimpleDateFormat("MM. dd. HH:mm", Locale.forLanguageTag("hu-HU"))
        val out = ArrayList<String>()
        db.rawQuery("SELECT ts, kind, text FROM events WHERE ts > ? ORDER BY ts DESC LIMIT 5", arrayOf(since.toString())).use { c ->
            while (c.moveToNext()) out += fmt.format(Date(c.getLong(0))) + " " + c.getString(1) + ": " + c.getString(2)
        }
        return out.reversed()
    }

    fun eventCount(): Int = synchronized(lock) {
        db.rawQuery("SELECT COUNT(*) FROM events", null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    fun clearEvents() = synchronized(lock) { db.delete("events", null, null); Unit }

    /** A rendszerüzenetbe fűzött szöveg (üres, ha nincs mit hozzáfűzni). */
    fun promptText(): String = synchronized(lock) {
        val facts = rows().takeLast(MAX).map { it.text }
        val ev = recentEvents()
        var out = ""
        if (facts.isNotEmpty()) {
            out += " Amit a felhasználóról tudsz (a lista végén az újabb, ellentmondásnál az újabb az érvényes): " +
                facts.joinToString("; ") + "."
        }
        if (ev.isNotEmpty()) {
            out += " Legutóbbi tevékenységeid (háttér, kérdés nélkül ne hozd szóba): " + ev.joinToString("; ") + "."
        }
        out
    }

    companion object {
        /** Ennyi (legfrissebb) jegyzet kerül a promptba. */
        const val MAX = 60

        /** Ennyi jegyzetet tárol az adatbázis. */
        const val STORE_MAX = 300

        private val lock = Any()

        @Volatile
        private var helper: MemoryDb? = null

        private fun instance(ctx: Context): MemoryDb =
            helper ?: synchronized(lock) { helper ?: MemoryDb(ctx).also { helper = it } }
    }
}
