package hu.szemes.tars

import android.content.Context
import org.json.JSONObject
import java.util.Locale
import kotlin.random.Random

/**
 * A társ mesemondó világa (assets/mesek.json) és dalbankja (assets/dalok.json):
 * közkincs magyar népmesék tömör magjai és népdalok dallamtervezetei.
 * Külön modul, NEM része az állandó rendszerüzenetnek: egy mese teljes magja
 * csak arra az egy válaszra kerül be a promptba, amelyben a felhasználó mesét
 * kért (lásd [promptAddition] és a [pendingTale] mezőt). A knowledge.json
 * meglévő 20 történetét nem érinti.
 * A dalok elsődleges előadása a mese-dalbetét: a meséhez párosított dal első
 * sorait a társ ritmusosan, a meglévő TTS-hangján mondja el a mese végén.
 * A dallamlejátszó szintetizátor (SongPlayer) külön kísérlet, ettől a modultól
 * független. Hibás vagy hiányzó fájlnál üres mesevilág él, az app nem akad el.
 */
object TaleWorld {
    private const val TALES_FILE = "mesek.json"
    private const val SONGS_FILE = "dalok.json"

    /** Mesekérés kulcsszavai ékezet nélkül, kisbetűvel ("mesél", "mesét" alakok). */
    private val TALE_KEYWORDS = listOf("mesel", "meset")

    /** Dalkérés kulcsszavai ékezet nélkül, kisbetűvel ("énekel", "dalol", "dalt"). */
    private val SONG_KEYWORDS = listOf("enekel", "dalol", "dalt")

    data class Tale(
        val cim: String,
        val mag: String,
        val tanulsag: String,
        val mod: String,
        val tipus: String,
    )

    /** Egy dallamhang: hangfok ("5", "1'", "3_") és hossz ütemben. */
    data class Note(val degree: String, val beats: Double)

    data class Song(
        val cim: String,
        val szoveg: String,
        val dallam: List<Note>,
        val tempo: Int,
        val mod: String,
    )

    @Volatile
    var tales: List<Tale> = emptyList()
        private set

    @Volatile
    var songs: List<Song> = emptyList()
        private set

    /**
     * A folyamatban lévő mesekérés meséje. A MainActivity a brain.reply előtt
     * állítja be és utána azonnal törli, így a mese magja csak egyetlen válasz
     * promptjába kerül be (a SYSTEM_PROMPT ezen át olvassa, lásd promptAddition).
     */
    @Volatile
    var pendingTale: Tale? = null

    fun init(context: Context) {
        val app = context.applicationContext
        tales = try {
            parseTales(app.assets.open(TALES_FILE).bufferedReader().use { it.readText() })
        } catch (e: Exception) {
            DiagLog.add("mesevilág: üres (" + (e.message ?: e.javaClass.simpleName).take(80) + ")")
            emptyList()
        }
        songs = try {
            parseSongs(app.assets.open(SONGS_FILE).bufferedReader().use { it.readText() })
        } catch (e: Exception) {
            DiagLog.add("dalbank: üres (" + (e.message ?: e.javaClass.simpleName).take(80) + ")")
            emptyList()
        }
        DiagLog.add("mesevilág betöltve: ${tales.size} mese, ${songs.size} dal")
    }

    internal fun parseTales(text: String): List<Tale> {
        val arr = JSONObject(text).optJSONArray("mesek") ?: return emptyList()
        val out = ArrayList<Tale>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val cim = o.optString("cim").trim()
            val mag = o.optString("mag").trim()
            if (cim.isBlank() || mag.isBlank()) continue
            out += Tale(
                cim = cim,
                mag = mag,
                tanulsag = o.optString("tanulsag").trim(),
                mod = o.optString("mod").trim(),
                tipus = o.optString("tipus").trim(),
            )
        }
        return out
    }

    internal fun parseSongs(text: String): List<Song> {
        val arr = JSONObject(text).optJSONArray("dalok") ?: return emptyList()
        val out = ArrayList<Song>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val cim = o.optString("cim").trim()
            val szoveg = o.optString("szoveg").trim()
            val notes = ArrayList<Note>()
            val mel = o.optJSONArray("dallam_tervezet")
            if (mel != null) {
                for (j in 0 until mel.length()) {
                    val pair = mel.optJSONArray(j) ?: continue
                    if (pair.length() < 2) continue
                    val degree = pair.opt(0)?.toString()?.trim().orEmpty()
                    val beats = pair.optDouble(1, 0.0)
                    if (isValidNote(degree, beats)) notes += Note(degree, beats)
                }
            }
            // Dallam nélküli vagy szöveg nélküli dal nem kerül be: nem lehet előadni.
            if (cim.isBlank() || szoveg.isBlank() || notes.isEmpty()) continue
            out += Song(
                cim = cim,
                szoveg = szoveg,
                dallam = notes,
                tempo = o.optInt("tempo", 90).coerceIn(40, 200),
                mod = o.optString("mod").trim(),
            )
        }
        return out
    }

    /** Érvényes hangfok: 1-7, opcionális ' (oktávval feljebb) vagy _ (oktávval lejjebb); a hossz pozitív. */
    internal fun isValidNote(degree: String, beats: Double): Boolean =
        degree.matches(Regex("[1-7]['_]?")) && beats > 0.0

    /** Ékezet- és kisbetű-normalizálás a kérések és a címek egyeztetéséhez. */
    internal fun fold(text: String): String {
        val lower = text.lowercase(Locale.forLanguageTag("hu-HU"))
        val sb = StringBuilder(lower.length)
        for (c in lower) {
            sb.append(
                when (c) {
                    'á' -> 'a'
                    'é' -> 'e'
                    'í' -> 'i'
                    'ó', 'ö', 'ő' -> 'o'
                    'ú', 'ü', 'ű' -> 'u'
                    else -> c
                }
            )
        }
        return sb.toString()
    }

    /** Jellegzetes cím-töredékek: a cím legalább 5 betűs szavai, ékezet nélkül
     *  (pl. "gomboc", "kiskakas") — ezekkel a mese beszélt, rövid említése is felismerhető. */
    private fun fragments(title: String): List<String> =
        fold(title).split(Regex("[^a-z0-9]+")).filter { it.length >= 5 }

    /**
     * Címegyezés: a teljes cím előfordulása önmagában is találat; jellegzetes
     * töredék csak kulcsszóval együtt (különben egy köznapi szó is mesét indítana).
     */
    private fun <T> matchByTitle(items: List<T>, title: (T) -> String, foldedText: String, hasKeyword: Boolean): T? {
        for (item in items) {
            val t = fold(title(item))
            if (t.length >= 4 && foldedText.contains(t)) return item
        }
        if (hasKeyword) {
            for (item in items) {
                if (fragments(title(item)).any { foldedText.contains(it) }) return item
            }
        }
        return null
    }

    /** Meseválasztás a felhasználó mondatához; null, ha nem mesekérés. */
    fun taleFor(text: String): Tale? = taleFor(tales, text) { n -> Random.nextInt(n) }

    /** Paraméteres változat (tesztelhető: a véletlen választás kívülről adható). */
    internal fun taleFor(list: List<Tale>, text: String, pick: (Int) -> Int): Tale? {
        if (list.isEmpty()) return null
        val folded = fold(text)
        val hasKeyword = TALE_KEYWORDS.any { folded.contains(it) }
        matchByTitle(list, { it.cim }, folded, hasKeyword)?.let { return it }
        if (hasKeyword) return list[pick(list.size).coerceIn(0, list.size - 1)]
        return null
    }

    /** Dalválasztás a felhasználó mondatához; null, ha nem dalkérés. */
    fun songFor(text: String): Song? = songFor(songs, text) { n -> Random.nextInt(n) }

    /** Paraméteres változat (tesztelhető: a véletlen választás kívülről adható). */
    internal fun songFor(list: List<Song>, text: String, pick: (Int) -> Int): Song? {
        if (list.isEmpty()) return null
        val folded = fold(text)
        val hasKeyword = SONG_KEYWORDS.any { folded.contains(it) }
        matchByTitle(list, { it.cim }, folded, hasKeyword)?.let { return it }
        if (hasKeyword) return list[pick(list.size).coerceIn(0, list.size - 1)]
        return null
    }

    /**
     * Ha a válasz egy mesevilág-mesét mesél el, a mese "mod" mezője
     * (a Knowledge.storyModFor mintájára, a hangkarakter választásához).
     */
    fun taleModFor(text: String): String? = taleModFor(tales, text)

    /** Paraméteres változat (tesztelhető, globális állapot nélkül). */
    internal fun taleModFor(list: List<Tale>, text: String): String? {
        val lower = text.lowercase(Locale.forLanguageTag("hu-HU"))
        for (tale in list) {
            if (tale.cim.length >= 4 && lower.contains(tale.cim.lowercase(Locale.forLanguageTag("hu-HU")))) {
                return tale.mod
            }
        }
        return null
    }

    /** A SYSTEM_PROMPT kiegészítése: csak a folyamatban lévő mesekérésnél nem üres. */
    fun promptAddition(): String = pendingTale?.let { talePrompt(it) } ?: ""

    /** A mese teljes magja a promptba, kifejezetten meseként, kitaláltként jelölve. */
    internal fun talePrompt(tale: Tale): String =
        " A felhasználó most mesét kért. Meséld el neki a következő magyar népmesét a saját " +
            "szavaiddal, élőbeszédben, kerek egészként. Ez kitalált mese: nem valós esemény, " +
            "és nem a gazda emléke. Cím: ${tale.cim}. A mese magja: ${tale.mag}" +
            (if (tale.tanulsag.isNotBlank()) " Tanulság: ${tale.tanulsag}" else "")

    /**
     * Mese -> dalbetét párosítás (egyszerű megfeleltetés a mese hangulata alapján):
     * komoly, esti meséhez a Kis kece lányom, játékos meséhez a Bújj, bújj, zöld ág.
     * Más hangulathoz nincs betét. A betét a mese végén hangzik el, ritmusosan,
     * a társ meglévő TTS-hangján — ez az elsődleges „éneklés”.
     */
    private val TALE_SONG_TITLES = mapOf(
        "komoly" to "Kis kece lányom",
        "jatekos" to "Bújj, bújj, zöld ág",
    )

    /** A meséhez párosított dal a dalbankból; null, ha a meséhez nem tartozik betét. */
    fun songForTale(tale: Tale): Song? = songForTale(songs, tale)

    /** Paraméteres változat (tesztelhető, globális állapot nélkül). */
    internal fun songForTale(songList: List<Song>, tale: Tale): Song? {
        val title = TALE_SONG_TITLES[tale.mod] ?: return null
        return songList.firstOrNull { it.cim == title }
    }

    /** A dalbetét sorai: a dal első [count] nem üres sora, ritmusos elmondásra. */
    internal fun interludeLines(song: Song, count: Int = 2): List<String> =
        song.szoveg.lines().map { it.trim() }.filter { it.isNotBlank() }.take(count)
}
