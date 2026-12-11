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
internal class MemoryDb(context: Context) : SQLiteOpenHelper(context, "szemes_tars_memory.db", null, 4) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE facts (id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL, created INTEGER NOT NULL, updated INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE events (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, kind TEXT NOT NULL, text TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS episodes (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, text TEXT NOT NULL, kind TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS moods (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, mood TEXT NOT NULL, note TEXT)")
        db.execSQL("CREATE TABLE IF NOT EXISTS notifications (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, pkg TEXT NOT NULL, app TEXT NOT NULL, sender TEXT, text TEXT, category TEXT, dedup TEXT NOT NULL UNIQUE)")
        db.execSQL("CREATE TABLE IF NOT EXISTS tasks (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, due INTEGER, created INTEGER NOT NULL, done INTEGER NOT NULL DEFAULT 0, done_ts INTEGER, remind_at INTEGER, notified INTEGER NOT NULL DEFAULT 0)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("CREATE TABLE IF NOT EXISTS episodes (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, text TEXT NOT NULL, kind TEXT NOT NULL)")
            db.execSQL("CREATE TABLE IF NOT EXISTS moods (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, mood TEXT NOT NULL, note TEXT)")
        }
        if (oldVersion < 3) {
            db.execSQL("CREATE TABLE IF NOT EXISTS notifications (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, pkg TEXT NOT NULL, app TEXT NOT NULL, sender TEXT, text TEXT, category TEXT, dedup TEXT NOT NULL UNIQUE)")
        }
        if (oldVersion < 4) {
            db.execSQL("CREATE TABLE IF NOT EXISTS tasks (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, due INTEGER, created INTEGER NOT NULL, done INTEGER NOT NULL DEFAULT 0, done_ts INTEGER, remind_at INTEGER, notified INTEGER NOT NULL DEFAULT 0)")
        }
    }
}

/**
 * A társ hosszú távú memóriája:
 * - jegyzetek a felhasználóról (dátumozva; az ismétlődők és a pontosított változatok összevonódnak),
 * - eseménymemória (milyen műveleteket végzett a társ: időzítő, ébresztő, naptár, alkalmazásnyitás),
 * - beszélgetés-emlékek (lezárt beszélgetések rövid összefoglalói, max 30 db, 60 napig),
 * - hangulat-memória (a felhasználó aktuális hangulata, 24 óráig érvényes, plusz hangulat-napló).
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
            if (tryDedup(f)) return "Megjegyezve."
            insertFact(f)
        }
        return "Megjegyezve."
    }

    /** A dedup-szabályok (pontos egyezés / részszöveg-tartalmazás) egy új jegyzetre. Igaz, ha kezelve lett. */
    private fun tryDedup(f: String): Boolean {
        val n = norm(f)
        val now = System.currentTimeMillis()
        for (r in rows()) {
            val e = norm(r.text)
            if (e == n || (n.length >= 8 && e.contains(n))) {
                // már tudjuk (vagy részletesebben tudjuk): csak frissítjük az időbélyeget
                db.update("facts", ContentValues().apply { put("updated", now) }, "id=?", arrayOf(r.id.toString()))
                return true
            }
            if (e.length >= 8 && n.contains(e)) {
                // a régi jegyzet pontosított változata: összevonjuk
                db.update("facts", ContentValues().apply { put("text", f); put("updated", now) }, "id=?", arrayOf(r.id.toString()))
                return true
            }
        }
        return false
    }

    /** Új jegyzet beszúrása (dedup nélkül), a 300-as korlát betartásával. */
    private fun insertFact(f: String) {
        insert(f, System.currentTimeMillis())
        val extra = rows().size - STORE_MAX
        if (extra > 0) {
            db.execSQL("DELETE FROM facts WHERE id IN (SELECT id FROM facts ORDER BY updated ASC, id ASC LIMIT ?)", arrayOf<Any>(extra))
        }
    }

    /* ---------- ellentmondó jegyzetek felismerése ---------- */

    /** Egy ellentmondó jegyzetpár: a régi jegyzet (id + szöveg) és az új szöveg. */
    data class Conflict(val oldId: Long, val oldText: String, val newText: String)

    /** Egy új jegyzet mentésének eredménye (ellentmondás-ellenőrzéssel). */
    sealed class AddResult {
        data class Saved(val message: String = "Megjegyezve.") : AddResult()
        data class ConflictHeld(val oldText: String, val newText: String) : AddResult()
    }

    /** Függőben lévő (még fel nem oldott) ellentmondás. */
    data class PendingFact(val text: String, val oldId: Long, val oldText: String, val ts: Long)

    /** Ismert nevek a tárgy-egyezéshez (kisbetűsítve, normálva). */
    private val KNOWN_NAMES = listOf("andi", "balázs", "kitti", "mari", "timi", "cuki", "zsolt", "zsolti")

    /** Tartalmi szavak szűréséhez: ezek nem számítanak közös szónak. */
    private val STOPWORDS = setOf(
        "egy", "az", "a", "és", "is", "van", "volt", "nem", "hogy", "aki", "ami", "ezt", "azt",
        "meg", "el", "ki", "be", "le", "fel", "nagyon", "sok", "kevés", "mindig", "néha",
        "neki", "neki", "ő", "ők", "én", "te", "mi", "ti", "vagy", "vagyok", "vagyunk"
    )

    /** Egyértelmű antonima-párok (csak ezek számítanak ellentmondásnak). */
    private val ANTONYMS = listOf(
        "dolgozik" to "nyugdíjas", "fiú" to "lány", "férfi" to "nő", "kutya" to "macska",
        "egyedülálló" to "házas", "szereti" to "utálja", "szeret" to "utál",
        "rendőr" to "katona", "tanár" to "diák", "orvos" to "beteg",
        "dohányzik" to "nemdohányzik", "iszik" to "nemiszik"
    )

    /** Állatfajták: ugyanaz az állat két különböző fajtával ellentmondás. */
    private val BREEDS = setOf(
        "maltipoo", "labrador", "golden", "retriever", "tacskó", "puli", "vizsla", "németjuhász",
        "bulldog", "csivava", "spániel", "terrier", "uszkár", "husky", "berni", "baltico",
        "perzsa", "maine", "coon", "bengáli", "sziámi", "brit", "rövidszőrű"
    )

    /** Igék, amelyeknél az állítás/tagadás ellentmondás (pl. szereti vs nem szereti). */
    private val VERB_STEMS = listOf(
        "szereti", "szeret", "dohányzik", "iszik", "eszik", "dolgozik", "tud", "lakik",
        "jár", "játszik", "olvas", "főz", "vezet", "tanul", "alszik", "fut", "úszik"
    )

    /** Függőben lévő jegyzet 7 nap után automatikusan mentődik (mindkettő megtartva). */
    private val PENDING_KEEP_MS = 7L * 24 * 3600 * 1000

    /** Egy jegyzet tartalmi szavai (kisbetűsítve, stopszó-szűrve, min. 3 betű). */
    private fun contentWords(text: String): Set<String> =
        norm(text).split(Regex("[^a-záéíóöőúüű]+")).filter { it.length >= 3 && it !in STOPWORDS }.toSet()

    /** A két jegyzet ugyanarról a tárgyról szól-e (azonos ismert név vagy legalább 2 közös tartalmi szó). */
    private fun sameSubject(a: String, b: String): Boolean {
        val na = norm(a)
        val nb = norm(b)
        if (KNOWN_NAMES.any { na.contains(it) && nb.contains(it) }) return true
        val common = contentWords(a).intersect(contentWords(b))
        return common.size >= 2
    }

    /** Szám + utána álló szó párok egy jegyzetből (pl. "77 éves" -> (77, "éves")). */
    private fun numberPairs(text: String): List<Pair<Int, String>> {
        val out = ArrayList<Pair<Int, String>>()
        val re = Regex("(\\d+)\\s+([a-záéíóöőúüű]+)")
        for (m in re.findAll(norm(text))) {
            val n = m.groupValues[1].toIntOrNull() ?: continue
            out += n to m.groupValues[2]
        }
        return out
    }

    /** Életkor-ellentmondás? Ha az új életkor kisebb a réginél: igen. Ha nagyobb: nem (az idő telt el). */
    private fun ageConflict(oldText: String, newText: String): Boolean? {
        val oldAge = numberPairs(oldText).firstOrNull { it.second == "éves" }?.first
        val newAge = numberPairs(newText).firstOrNull { it.second == "éves" }?.first
        if (oldAge == null || newAge == null || oldAge == newAge) return null
        return newAge < oldAge
    }

    /** Két jegyzet ellentmond-e egymásnak (csak egyértelmű, szabályalapú esetekben jelez). */
    private fun conflictsWith(oldText: String, newText: String): Boolean {
        if (!sameSubject(oldText, newText)) return false
        val oldN = norm(oldText)
        val newN = norm(newText)
        // A dedup-szabályok alá eső esetek nem ellentmondások.
        if (oldN == newN || (newN.length >= 8 && oldN.contains(newN)) || (oldN.length >= 8 && newN.contains(oldN))) return false
        // Életkor: külön szabály (kisebb = ellentmondás, nagyobb = csendes frissítés).
        ageConflict(oldText, newText)?.let { return it }
        // Szám-ellentmondás ugyanannál a szónál (pl. "2 kutyája" vs "1 kutyája").
        val oldNums = numberPairs(oldText)
        val newNums = numberPairs(newText)
        for ((n1, w1) in oldNums) {
            for ((n2, w2) in newNums) {
                if (w1 == w2 && n1 != n2) return true
            }
        }
        // Tagadás: ugyanaz az ige egyszer állítva, egyszer tagadva.
        for (stem in VERB_STEMS) {
            val oldNeg = oldN.contains("nem $stem") || oldN.contains("soha $stem") || oldN.contains("nincs $stem")
            val newNeg = newN.contains("nem $stem") || newN.contains("soha $stem") || newN.contains("nincs $stem")
            val oldPos = Regex("(^|[^a-záéíóöőúüű])$stem([^a-záéíóöőúüű]|$)").containsMatchIn(oldN) && !oldNeg
            val newPos = Regex("(^|[^a-záéíóöőúüű])$stem([^a-záéíóöőúüű]|$)").containsMatchIn(newN) && !newNeg
            if ((oldNeg && newPos) || (oldPos && newNeg)) return true
        }
        if ((oldN.contains("nincs") && newN.contains(" van ")) || (newN.contains("nincs") && oldN.contains(" van "))) {
            if (contentWords(oldText).intersect(contentWords(newText)).size >= 2) return true
        }
        // Antonima-párok (csak egyértelműek).
        val oldWords = contentWords(oldText)
        val newWords = contentWords(newText)
        for ((w1, w2) in ANTONYMS) {
            if ((w1 in oldWords && w2 in newWords) || (w2 in oldWords && w1 in newWords)) return true
        }
        // Állatfajta: ugyanaz az állat, két különböző fajta.
        val oldBreed = BREEDS.intersect(oldWords)
        val newBreed = BREEDS.intersect(newWords)
        if (oldBreed.isNotEmpty() && newBreed.isNotEmpty() && oldBreed != newBreed) return true
        return false
    }

    /** Egy feloldott (mindkettő igaz) pár kulcsa: a két normalizált szöveg rendezve. */
    private fun pairKey(a: String, b: String): String {
        val x = norm(a)
        val y = norm(b)
        return if (x <= y) "$x|$y" else "$y|$x"
    }

    private fun resolvedPairs(): Set<String> =
        prefs.getStringSet("resolved_conflict_pairs", emptySet()).orEmpty()

    private fun markPairResolved(a: String, b: String) {
        val set = resolvedPairs().toMutableSet()
        set += pairKey(a, b)
        prefs.edit().putStringSet("resolved_conflict_pairs", set).apply()
    }

    /** Az új jegyzetnek ellentmondó régi jegyzet (a legjobban illeszkedő), vagy null. */
    fun findConflict(newFact: String): Conflict? = synchronized(lock) { findConflictLocked(newFact) }

    private fun findConflictLocked(newFact: String): Conflict? {
        val rows = rows()
        var best: Conflict? = null
        var bestScore = -1
        for (r in rows) {
            if (pairKey(r.text, newFact) in resolvedPairs()) continue
            if (!conflictsWith(r.text, newFact)) continue
            val score = contentWords(r.text).intersect(contentWords(newFact)).size
            if (score >= bestScore) {
                bestScore = score
                best = Conflict(r.id, r.text, newFact.trim().take(200))
            }
        }
        return best
    }

    /** A meglévő jegyzetek közti első ellentmondás (a legrégebben frissített pártól), vagy null. */
    fun checkAllFacts(): Conflict? = synchronized(lock) {
        val rows = rows()
        for (i in rows.indices) {
            for (j in i + 1 until rows.size) {
                val a = rows[i]
                val b = rows[j]
                if (pairKey(a.text, b.text) in resolvedPairs()) continue
                // A később frissített jegyzet az "új" (az életkor-szabály így működik).
                if (conflictsWith(a.text, b.text)) return@synchronized Conflict(a.id, a.text, b.text)
            }
        }
        null
    }

    /** Új jegyzet mentése ellentmondás-ellenőrzéssel: mentés vagy függőben tartás. */
    fun addWithCheck(fact: String): AddResult = synchronized(lock) {
        val f = fact.trim().take(200)
        require(f.isNotBlank()) { "Üres jegyzet." }
        if (tryDedup(f)) return@synchronized AddResult.Saved()
        // Ha van függőben lévő jegyzet, az új jegyzet érkezésekor automatikusan mentődik (mindkettő marad).
        flushPendingAsBoth()
        val c = findConflictLocked(f)
        if (c == null) {
            insertFact(f)
            return@synchronized AddResult.Saved()
        }
        holdPending(c, f)
        val subject = KNOWN_NAMES.firstOrNull { norm(c.oldText).contains(it) || norm(f).contains(it) }.orEmpty()
        DiagLog.add(if (subject.isNotBlank()) "ellentmondás találva: $subject" else "ellentmondás találva")
        AddResult.ConflictHeld(c.oldText, f)
    }

    /** Függőben lévő jegyzet mentése a régi mellé (semmi nem törlődik). */
    private fun flushPendingAsBoth() {
        val p = pendingFactLocked() ?: return
        insertFact(p.text)
        markPairResolved(p.oldText, p.text)
        clearPendingLocked()
        DiagLog.add("ellentmondás: függőben maradt, mindkettő megtartva")
    }

    /** Függőben lévő jegyzet tárolása (SharedPreferences, nincs DB-migráció). */
    private fun holdPending(c: Conflict, newText: String) {
        prefs.edit()
            .putString("pending_fact", newText)
            .putLong("pending_old_id", c.oldId)
            .putString("pending_old_text", c.oldText)
            .putLong("pending_fact_ts", System.currentTimeMillis())
            .apply()
    }

    /** A függőben lévő jegyzet (lejárt: 7 nap után automatikusan mentődik, mindkettő marad). */
    fun pendingFact(): PendingFact? = synchronized(lock) { pendingFactLocked() }

    private fun pendingFactLocked(): PendingFact? {
        val text = prefs.getString("pending_fact", "").orEmpty()
        if (text.isBlank()) return null
        val ts = prefs.getLong("pending_fact_ts", 0L)
        if (ts != 0L && System.currentTimeMillis() - ts > PENDING_KEEP_MS) {
            // Lejárt: mentődik a régi mellé (nem hívjuk a flushPendingAsBoth()-ot,
            // mert az visszahívná ezt a függvényt).
            val oldText = prefs.getString("pending_old_text", "").orEmpty()
            insertFact(text)
            markPairResolved(oldText, text)
            clearPendingLocked()
            DiagLog.add("ellentmondás: lejárt, mindkettő megtartva")
            return null
        }
        return PendingFact(
            text,
            prefs.getLong("pending_old_id", -1L),
            prefs.getString("pending_old_text", "").orEmpty(),
            ts
        )
    }

    private fun clearPendingLocked() {
        prefs.edit()
            .remove("pending_fact").remove("pending_old_id")
            .remove("pending_old_text").remove("pending_fact_ts")
            .apply()
    }

    /** Függőben lévő jegyzet elvetése (a régi jegyzet marad, semmi nem törlődik). */
    fun clearPending(): String = synchronized(lock) {
        if (pendingFactLocked() == null) return@synchronized "Nincs függőben lévő ellentmondás."
        clearPendingLocked()
        "A függőben lévő kérdés elvetve, a régi jegyzet marad."
    }

    /**
     * A függőben lévő ellentmondás feloldása a felhasználó döntése alapján.
     * action: "regi" (a régi az igaz), "uj" (az új az igaz), "mindketto" (mindkettő igaz).
     */
    fun resolvePending(action: String): String = synchronized(lock) {
        val p = pendingFactLocked() ?: return@synchronized "Nincs függőben lévő ellentmondás."
        val a = action.trim().lowercase(Locale.forLanguageTag("hu-HU"))
            .replace('á', 'a').replace('é', 'e').replace('í', 'i')
            .replace('ó', 'o').replace('ö', 'o').replace('ő', 'o')
            .replace('ú', 'u').replace('ü', 'u').replace('ű', 'u')
        when (a) {
            "regi", "old", "regi az igaz" -> {
                clearPendingLocked()
                "A régi jegyzet marad, az újat nem jegyeztem meg."
            }
            "uj", "new", "uj az igaz" -> {
                if (p.oldId >= 0) db.delete("facts", "id=?", arrayOf(p.oldId.toString()))
                clearPendingLocked()
                insertFact(p.text)
                "Az új jegyzet mentve, a régi törölve."
            }
            "mindketto", "both", "mindketto igaz" -> {
                insertFact(p.text)
                markPairResolved(p.oldText, p.text)
                clearPendingLocked()
                "Mindkét jegyzet megmaradt."
            }
            else -> "Nem értem a választ: mondd azt, hogy a régi az igaz, az új az igaz, vagy mindkettő igaz."
        }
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

    /* ---------- beszélgetés-emlékek (epizódok) ---------- */

    /** Egy lezárt beszélgetés összefoglaló mondata. */
    data class Episode(val id: Long, val ts: Long, val text: String)

    /** Egy összefoglaló mondat mentése (max 200 karakter, max 30 db, max 60 nap). */
    fun addEpisode(text: String) = synchronized(lock) {
        val t = text.trim().take(200)
        if (t.isBlank()) return@synchronized
        val now = System.currentTimeMillis()
        db.insert("episodes", null, ContentValues().apply { put("ts", now); put("text", t); put("kind", "beszelgetes") })
        db.delete("episodes", "ts < ?", arrayOf((now - 60L * 24 * 3600 * 1000).toString()))
        db.execSQL("DELETE FROM episodes WHERE id NOT IN (SELECT id FROM episodes ORDER BY id DESC LIMIT 30)")
    }

    /** A legfrissebb epizódok, legújabb elöl. */
    fun recentEpisodes(max: Int = 5): List<Episode> = synchronized(lock) {
        db.rawQuery("SELECT id, ts, text FROM episodes ORDER BY ts DESC, id DESC LIMIT $max", null).use { c ->
            val out = ArrayList<Episode>()
            while (c.moveToNext()) out += Episode(c.getLong(0), c.getLong(1), c.getString(2))
            out
        }
    }

    /** Minden epizód a Beállítások listájához (legújabb elöl, max 30). */
    fun episodeList(): List<Episode> = recentEpisodes(30)

    fun removeEpisodeById(id: Long) = synchronized(lock) { db.delete("episodes", "id=?", arrayOf(id.toString())); Unit }

    /** Epizódok törlése kulcsszó alapján; a töröltek számát adja vissza. */
    fun removeEpisodesAbout(part: String): Int = synchronized(lock) {
        val p = part.trim().lowercase()
        if (p.isBlank()) return@synchronized 0
        val hits = recentEpisodes(30).filter { it.text.lowercase().contains(p) }
        hits.forEach { db.delete("episodes", "id=?", arrayOf(it.id.toString())) }
        hits.size
    }

    fun clearEpisodes() = synchronized(lock) { db.delete("episodes", null, null); Unit }

    /** A legfrissebb epizód, ha az elmúlt `hours` órában készült. */
    fun latestEpisodeWithin(hours: Int): Episode? = synchronized(lock) {
        val since = System.currentTimeMillis() - hours * 3600_000L
        db.rawQuery("SELECT id, ts, text FROM episodes WHERE ts > ? ORDER BY ts DESC, id DESC LIMIT 1", arrayOf(since.toString())).use { c ->
            if (c.moveToFirst()) Episode(c.getLong(0), c.getLong(1), c.getString(2)) else null
        }
    }

    /* ---------- hangulat-memória ---------- */

    /** A felhasználó aktuális hangulata. */
    data class UserMood(val label: String, val note: String, val ts: Long)

    /** Hangulat mentése: aktuális érték + naplóbejegyzés (a napló v1-ben csak gyűjtés). */
    fun setMood(label: String, note: String) = synchronized(lock) {
        val now = System.currentTimeMillis()
        prefs.edit().putString("mood_label", label).putLong("mood_ts", now).putString("mood_note", note.take(100)).apply()
        db.insert("moods", null, ContentValues().apply { put("ts", now); put("mood", label); put("note", note.take(100)) })
        db.execSQL("DELETE FROM moods WHERE id NOT IN (SELECT id FROM moods ORDER BY id DESC LIMIT 30)")
    }

    /** Az aktuális hangulat, ha még érvényes (24 órán belül); különben null. */
    fun currentMood(): UserMood? = synchronized(lock) {
        val label = prefs.getString("mood_label", "").orEmpty()
        val ts = prefs.getLong("mood_ts", 0L)
        if (label.isBlank() || ts == 0L) return@synchronized null
        if (System.currentTimeMillis() - ts > MOOD_VALID_MS) return@synchronized null
        UserMood(label, prefs.getString("mood_note", "").orEmpty(), ts)
    }

    /** Hangulat-napló, legújabb elöl (v1-ben csak gyűjtés, a promptba nem kerül be). */
    fun moodHistory(): List<UserMood> = synchronized(lock) {
        db.rawQuery("SELECT ts, mood, note FROM moods ORDER BY ts DESC, id DESC LIMIT 30", null).use { c ->
            val out = ArrayList<UserMood>()
            while (c.moveToNext()) out += UserMood(c.getString(1), c.getString(2).orEmpty(), c.getLong(0))
            out
        }
    }

    private fun todayString() = SimpleDateFormat("yyyy-MM-dd", Locale.forLanguageTag("hu-HU")).format(Date())

    /** Ma már köszönt-e a társ egy epizódra visszautalva (naponta max egyszer). */
    fun episodeGreetedToday(): Boolean = synchronized(lock) {
        prefs.getString("episode_greet_day", "") == todayString()
    }

    fun markEpisodeGreeted() = synchronized(lock) {
        prefs.edit().putString("episode_greet_day", todayString()).apply()
    }

    /* ---------- értesítések (csak kérésre olvasva, max 24 óra) ---------- */

    /** Egy eltárolt értesítés. */
    data class NotificationItem(val id: Long, val ts: Long, val pkg: String, val app: String, val sender: String, val text: String, val category: String)

    /** Értesítés mentése (max 200 karakter szöveg, max 50 db, max 24 óra; ismétlődés nem mentődik). */
    fun addNotification(pkg: String, app: String, sender: String, text: String, category: String, dedup: String) = synchronized(lock) {
        val t = text.replace('\n', ' ').trim().take(200)
        if (t.isBlank()) return@synchronized
        val now = System.currentTimeMillis()
        // Ugyanattól a feladótól 5 percen belüli, azonos szövegű értesítés nem duplikálódik.
        val dup = db.rawQuery(
            "SELECT COUNT(*) FROM notifications WHERE pkg=? AND sender=? AND text=? AND ts > ?",
            arrayOf(pkg, sender.take(100), t, (now - 5 * 60_000L).toString())
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        if (dup > 0) return@synchronized
        val cv = ContentValues().apply {
            put("ts", now); put("pkg", pkg); put("app", app.take(60))
            put("sender", sender.take(100)); put("text", t)
            put("category", category.take(30)); put("dedup", dedup)
        }
        db.insertWithOnConflict("notifications", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        db.delete("notifications", "ts < ?", arrayOf((now - NOTIF_KEEP_MS).toString()))
        db.execSQL("DELETE FROM notifications WHERE id NOT IN (SELECT id FROM notifications ORDER BY id DESC LIMIT $NOTIF_MAX)")
    }

    private fun notificationRows(where: String?, args: Array<String>?, max: Int): List<NotificationItem> {
        val sql = "SELECT id, ts, pkg, app, sender, text, category FROM notifications" +
            (if (where != null) " WHERE $where" else "") + " ORDER BY ts DESC, id DESC LIMIT $max"
        return db.rawQuery(sql, args).use { c ->
            val out = ArrayList<NotificationItem>()
            while (c.moveToNext()) out += NotificationItem(
                c.getLong(0), c.getLong(1), c.getString(2).orEmpty(), c.getString(3).orEmpty(),
                c.getString(4).orEmpty(), c.getString(5).orEmpty(), c.getString(6).orEmpty()
            )
            out
        }
    }

    /** A legfrissebb értesítések, legújabb elöl. */
    fun recentNotifications(max: Int = 5): List<NotificationItem> = synchronized(lock) { notificationRows(null, null, max) }

    /** Az olvasatlan (a legutóbbi lekérdezés óta érkezett) értesítések. */
    fun unreadNotifications(max: Int = 5): List<NotificationItem> = synchronized(lock) {
        notificationRows("ts > ?", arrayOf(prefs.getLong("notif_last_read_ts", 0L).toString()), max)
    }

    /** Az olvasatlan értesítések száma. */
    fun unreadCount(): Int = synchronized(lock) {
        db.rawQuery(
            "SELECT COUNT(*) FROM notifications WHERE ts > ?",
            arrayOf(prefs.getLong("notif_last_read_ts", 0L).toString())
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    /** Minden értesítés a Beállítások listájához (legújabb elöl, max 50). */
    fun notificationList(): List<NotificationItem> = recentNotifications(NOTIF_MAX)

    fun removeNotificationById(id: Long) = synchronized(lock) { db.delete("notifications", "id=?", arrayOf(id.toString())); Unit }

    /** Tárolt értesítés törlése a dedup-kulcs alapján (értesítés-sávból való elhúzáskor). */
    fun removeNotificationByDedup(dedup: String) = synchronized(lock) { db.delete("notifications", "dedup=?", arrayOf(dedup)); Unit }

    fun clearNotifications() = synchronized(lock) { db.delete("notifications", null, null); Unit }

    fun notificationCount(): Int = synchronized(lock) {
        db.rawQuery("SELECT COUNT(*) FROM notifications", null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    /** Minden eddigi értesítést olvasottnak jelöl (a lekérdezés vízjele). */
    fun markNotificationsRead() = synchronized(lock) {
        prefs.edit().putLong("notif_last_read_ts", System.currentTimeMillis()).apply()
    }


    /* ---------- feladatok (max 100 aktív, kész 30 nap után törlődik) ---------- */

    /** Egy feladat. */
    data class Task(val id: Long, val title: String, val due: Long?, val created: Long, val done: Boolean, val remindAt: Long?, val notified: Boolean)

    private fun taskRows(where: String?, args: Array<String>?, order: String, max: Int): List<Task> {
        val sql = "SELECT id, title, due, created, done, remind_at, notified FROM tasks" +
            (if (where != null) " WHERE $where" else "") + " ORDER BY $order LIMIT $max"
        return db.rawQuery(sql, args).use { c ->
            val out = ArrayList<Task>()
            while (c.moveToNext()) out += Task(
                c.getLong(0), c.getString(1).orEmpty(),
                if (c.isNull(2)) null else c.getLong(2), c.getLong(3), c.getInt(4) != 0,
                if (c.isNull(5)) null else c.getLong(5), c.getInt(6) != 0
            )
            out
        }
    }

    private fun pruneDoneTasks(now: Long) {
        db.delete("tasks", "done=1 AND done_ts IS NOT NULL AND done_ts < ?", arrayOf((now - TASK_DONE_KEEP_MS).toString()))
    }

    /** Feladat felvétele; visszaadja az id-t (az ütemezéshez kell). */
    fun addTask(title: String, due: Long?, remindAt: Long?): Long = synchronized(lock) {
        val t = title.trim().take(200)
        require(t.isNotBlank()) { "Üres feladat." }
        val now = System.currentTimeMillis()
        pruneDoneTasks(now)
        val id = db.insert("tasks", null, ContentValues().apply {
            put("title", t)
            if (due != null) put("due", due) else putNull("due")
            put("created", now)
            put("done", 0)
            if (remindAt != null) put("remind_at", remindAt) else putNull("remind_at")
            put("notified", 0)
        })
        val extra = db.rawQuery("SELECT COUNT(*) FROM tasks WHERE done=0", null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 } - TASK_MAX
        if (extra > 0) {
            // Túl sok aktív feladat: a legfrissebb kész feladatokat töröljük; aktív sosem törlődik magától.
            db.execSQL("DELETE FROM tasks WHERE id IN (SELECT id FROM tasks WHERE done=1 ORDER BY done_ts ASC LIMIT ?)", arrayOf<Any>(extra))
        }
        id
    }

    /** Aktív (nem kész) feladatok, határidő szerint, határidő nélküliek a végén. */
    fun openTasks(): List<Task> = synchronized(lock) {
        taskRows("done=0", null, "CASE WHEN due IS NULL THEN 1 ELSE 0 END, due ASC, created ASC", TASK_MAX)
    }

    /** Esedékes feladatok (emlékeztető ideje lejárt, még nem jelent meg, nem kész). */
    fun dueTasks(now: Long = System.currentTimeMillis()): List<Task> = synchronized(lock) {
        taskRows("done=0 AND notified=0 AND remind_at IS NOT NULL AND remind_at <= ?", arrayOf(now.toString()), "remind_at ASC", 10)
    }

    /** Lejárt, de még nem kész feladatok. */
    fun overdueTasks(now: Long = System.currentTimeMillis()): List<Task> = synchronized(lock) {
        taskRows("done=0 AND due IS NOT NULL AND due < ?", arrayOf(now.toString()), "due ASC", 10)
    }

    /** Mai határidejű + lejárt aktív feladatok. */
    fun todayTasks(now: Long = System.currentTimeMillis()): List<Task> = synchronized(lock) {
        val dayEnd = java.util.Calendar.getInstance().apply {
            timeInMillis = now
            set(java.util.Calendar.HOUR_OF_DAY, 23); set(java.util.Calendar.MINUTE, 59)
            set(java.util.Calendar.SECOND, 59); set(java.util.Calendar.MILLISECOND, 999)
        }.timeInMillis
        taskRows("done=0 AND due IS NOT NULL AND due <= ?", arrayOf(dayEnd.toString()), "due ASC", 10)
    }

    /** Minden feladat a Beállítások listájához (aktív elöl, kész utána, max 100). */
    fun taskList(): List<Task> = synchronized(lock) {
        taskRows(null, null, "done ASC, CASE WHEN due IS NULL THEN 1 ELSE 0 END, due ASC, created ASC", 100)
    }

    /** Aktív feladat id-k kulcsszó alapján (az emlékeztető törléséhez készre jelöléskor/törléskor). */
    fun taskIdsAbout(part: String): List<Long> = synchronized(lock) {
        val p = part.trim().lowercase()
        if (p.isBlank()) return@synchronized emptyList()
        openTasks().filter { it.title.lowercase().contains(p) }.map { it.id }
    }

    fun markTaskDone(id: Long): Boolean = synchronized(lock) {
        val n = db.update("tasks", ContentValues().apply {
            put("done", 1); put("done_ts", System.currentTimeMillis())
        }, "id=? AND done=0", arrayOf(id.toString()))
        n > 0
    }

    /** Készre jelölés kulcsszó alapján; a készre jelöltek számát adja vissza. */
    fun markTaskDoneAbout(part: String): Int = synchronized(lock) {
        var n = 0
        taskIdsAbout(part).forEach { if (markTaskDone(it)) n++ }
        n
    }

    fun removeTaskById(id: Long) = synchronized(lock) { db.delete("tasks", "id=?", arrayOf(id.toString())); Unit }

    /** Törlés kulcsszó alapján; a töröltek számát adja vissza. */
    fun removeTasksAbout(part: String): Int = synchronized(lock) {
        val ids = taskIdsAbout(part)
        ids.forEach { db.delete("tasks", "id=?", arrayOf(it.toString())) }
        ids.size
    }

    /** A kész feladatok törlése (Beállítások: „Kész feladatok törlése”). */
    fun clearDoneTasks(): Int = synchronized(lock) {
        db.delete("tasks", "done=1", null)
    }

    fun markTaskNotified(id: Long) = synchronized(lock) {
        db.update("tasks", ContentValues().apply { put("notified", 1) }, "id=?", arrayOf(id.toString())); Unit
    }

    /** Emlékeztető időpontjának átállítása („halaszd el”); a notified visszaáll 0-ra. */
    fun rescheduleTask(id: Long, remindAt: Long) = synchronized(lock) {
        db.update("tasks", ContentValues().apply { put("remind_at", remindAt); put("notified", 0) }, "id=? AND done=0", arrayOf(id.toString())); Unit
    }

    /** Már megjelent, de hanggal még ki nem mondott emlékeztetők (app-nyitáskor szólalnak meg). */
    fun pendingSpokenTasks(now: Long = System.currentTimeMillis()): List<Task> = synchronized(lock) {
        val spoken = prefs.getStringSet("spoken_task_ids", emptySet()).orEmpty()
        taskRows("done=0 AND notified=1 AND remind_at IS NOT NULL AND remind_at <= ?", arrayOf(now.toString()), "remind_at ASC", 10)
            .filter { it.id.toString() !in spoken }
    }

    fun markTaskSpoken(id: Long) = synchronized(lock) {
        val spoken = prefs.getStringSet("spoken_task_ids", emptySet()).orEmpty().toMutableSet()
        spoken.add(id.toString())
        while (spoken.size > 30) spoken.remove(spoken.first())
        prefs.edit().putStringSet("spoken_task_ids", spoken).apply()
    }

    /** Ma már említette-e a társ reggel a feladatokat (naponta max egyszer). */
    fun tasksGreetedToday(): Boolean = synchronized(lock) {
        prefs.getString("tasks_greet_day", "") == todayString()
    }

    fun markTasksGreeted() = synchronized(lock) {
        prefs.edit().putString("tasks_greet_day", todayString()).apply()
    }

    /* ---------- magától kezdeményezés (csak SharedPreferences-állapot, séma változatlan) ---------- */

    /** Ma hány hangos kezdeményezés volt már (arcos üdvözlés + reggeli beköszönés együtt). */
    fun initiativesToday(): Int = synchronized(lock) {
        if (prefs.getString("initiatives_day", "") != todayString()) 0
        else prefs.getInt("initiatives_count", 0)
    }

    /** Hány perce volt az utolsó hangos kezdeményezés; Int.MAX_VALUE, ha ma még nem volt. */
    fun minutesSinceLastInitiative(): Int = synchronized(lock) {
        val ts = prefs.getLong("last_initiative_ts", 0L)
        if (ts <= 0L) Int.MAX_VALUE
        else ((System.currentTimeMillis() - ts) / 60_000L).coerceAtLeast(0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    /** Hangos kezdeményezés rögzítése (napi számláló + időpont + szöveg). */
    fun markInitiative(text: String) = synchronized(lock) {
        val today = todayString()
        val count = if (prefs.getString("initiatives_day", "") == today) prefs.getInt("initiatives_count", 0) else 0
        prefs.edit()
            .putString("initiatives_day", today)
            .putInt("initiatives_count", count + 1)
            .putLong("last_initiative_ts", System.currentTimeMillis())
            .putString("last_greeting_text", text.take(200))
            .apply()
    }

    /** Az utoljára kimondott beköszönés szövege (aznapi ismétlés-szűréshez). */
    fun lastGreetingText(): String = synchronized(lock) {
        prefs.getString("last_greeting_text", "").orEmpty()
    }

    /** Ma már kimondta-e a társ a reggeli beköszönést az app megnyitásakor. */
    fun morningGreetedToday(): Boolean = synchronized(lock) {
        prefs.getString("morning_greet_day", "") == todayString()
    }

    fun markMorningGreeted() = synchronized(lock) {
        prefs.edit().putString("morning_greet_day", todayString()).apply()
    }

    /** A promptba kerülő rövid, szűrt feladatlista (mai + lejárt, max 5). */
    fun tasksPromptText(): String = synchronized(lock) {
        val list = todayTasks()
        if (list.isEmpty()) return@synchronized ""
        val fmt = SimpleDateFormat("MM. dd. HH:mm", Locale.forLanguageTag("hu-HU"))
        val now = System.currentTimeMillis()
        " Mai/lejárt feladataid (csak akkor hozd szóba, ha illik, vagy ha rákérdez): " +
            list.take(5).joinToString("; ") {
                (if (it.due != null && it.due < now) "lejárt: " else "") + it.title +
                    (if (it.due != null) " (" + fmt.format(Date(it.due)) + ")" else "")
            } + "."
    }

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
            out += " Amit a felhasználóról tudsz (a lista végén az újabb; ha két jegyzet ellentmond egymásnak, kérdezz rá, melyik az igaz, és ne dönts helyette): " +
                facts.joinToString("; ") + "."
        }
        if (pendingFactLocked() != null) {
            out += " Függőben lévő kérdésed van egy jegyzetről: a felhasználó még nem válaszolt, melyik az igaz. Kérdezz rá újra, röviden."
        }
        val eps = recentEpisodes(5)
        if (eps.isNotEmpty()) {
            val fmt = SimpleDateFormat("MM. dd.", Locale.forLanguageTag("hu-HU"))
            out += " Korábbi beszélgetésekből (csak akkor hozd szóba, ha illik a mostani témához, és ne ismételd szó szerint): " +
                eps.joinToString("; ") { fmt.format(Date(it.ts)) + ": " + it.text } + "."
        }
        currentMood()?.let { m ->
            val style = MOOD_STYLES[m.label].orEmpty()
            val whenText = SimpleDateFormat("MM. dd. HH:mm", Locale.forLanguageTag("hu-HU")).format(Date(m.ts))
            val notePart = if (m.note.isNotBlank()) " (ezt mondta: „${m.note}”)" else ""
            out += " A felhasználó hangulata: ${m.label} ($whenText óta)$notePart. $style"
        }
        val tasks = tasksPromptText()
        if (tasks.isNotEmpty()) out += tasks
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

        /** A hangulat ennyi ideig érvényes (utána semlegesnek számít). */
        const val MOOD_VALID_MS = 24L * 3600 * 1000

        /** Az értesítések ennyi ideig maradnak meg. */
        const val NOTIF_KEEP_MS = 24L * 3600 * 1000

        /** Ennyi értesítést tárolunk legfeljebb. */
        const val NOTIF_MAX = 50

        /** Ennyi aktív feladatot tárolunk legfeljebb. */
        const val TASK_MAX = 100

        /** A kész feladat ennyi ideig marad meg (utána automatikusan törlődik). */
        const val TASK_DONE_KEEP_MS = 30L * 24 * 3600 * 1000

        /** Hangulatcímke -> a válasz hangneme a promptban. */
        val MOOD_STYLES = mapOf(
            "fáradt" to "Válaszolj rövidebben és nyugodtabban, ne viccelődj.",
            "szomorú" to "Válaszolj kedvesen és együttérzően, kérdezz rá, hogy van.",
            "boldog" to "Osztozz az örömében, válaszolj vidáman.",
            "ideges" to "Válaszolj nyugodtan és röviden, ne vitatkozz és ne poénkodj.",
            "beteg" to "Válaszolj törődően, kérdezz rá, hogy van.",
            "izgatott" to "Válaszolj lelkesen.",
        )

        private val lock = Any()

        @Volatile
        private var helper: MemoryDb? = null

        private fun instance(ctx: Context): MemoryDb =
            helper ?: synchronized(lock) { helper ?: MemoryDb(ctx).also { helper = it } }
    }
}
