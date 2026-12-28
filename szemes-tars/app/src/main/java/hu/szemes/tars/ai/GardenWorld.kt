package hu.szemes.tars

import android.content.Context
import org.json.JSONObject

/**
 * A társ kertészeti modulja (assets/kert.json): vetési és ültetési naptár a
 * körmendi klímára, gyakori növények gondozási lapjai, kerti problémák
 * okkeresése és vezetett növényhatározás. Külön modul, NEM része az állandó
 * rendszerüzenetnek: a kert-doboznak csak a kéréshez illeszkedő része (egy
 * hónap, egy gondozási lap, egy probléma vagy a határozókulcs) kerül be arra
 * az egy válaszra a promptba — a TradeWorld mintájára, lásd [promptAddition]
 * és a [pendingSelection] mezőt. A knowledge.json 20 története változatlan.
 * A saját kert konkrét növényei nem részei a modulnak: azok a telefonon,
 * diktálással és jóváhagyással kerülnek be később.
 * Szerkezeti biztonsági szabály: olyan kertfájl, amelynek az „allj” listája
 * üres vagy hiányzik, NEM kerülhet be (a betöltés kiszűri, DiagLog-
 * bejegyzéssel), mert a megállító határ nélkül a doboz nem adható a társ
 * kezébe. Hibás vagy hiányzó fájlnál üres modul él, az app nem akad el.
 */
object GardenWorld {
    private const val GARDEN_FILE = "kert.json"

    /** Egy hónap teendői a vetési naptárból. */
    data class Month(
        val honap: String,
        val teendok: List<String>,
    )

    /** Egy növény gondozási lapja. */
    data class CareSheet(
        val noveny: String,
        val feny: String,
        val viz: String,
        val tapanyag: String,
        val megjegyzes: String,
    )

    /** Egy kerti probléma: tünet, valószínű okok, első biztonságos lépés. */
    data class Problem(
        val tunet: String,
        val okok: List<String>,
        val elsoLepes: String,
    )

    /** A vezetett növényhatározás kulcsa: leírás, kérdéssor, szabály. */
    data class GuideKey(
        val leiras: String,
        val kerdesek: List<String>,
        val szabaly: String,
    )

    /** A kertfájl teljes tartalma. Az [allj] a biztonsági határ. */
    data class Garden(
        val klima: String,
        val naptar: List<Month>,
        val gondozas: List<CareSheet>,
        val problemak: List<Problem>,
        val hatarozo: GuideKey?,
        val allj: List<String>,
    )

    /**
     * A kéréshez kiválasztott rész: pontosan egyféle illeszkedés (hónap,
     * gondozási lap, probléma vagy határozás), vagy az általános kerti
     * kérdéshez a teljes naptár.
     */
    data class Selection(
        val honap: Month? = null,
        val gondozas: CareSheet? = null,
        val problema: Problem? = null,
        val hatarozo: Boolean = false,
        val teljesNaptar: Boolean = false,
    )

    @Volatile
    var garden: Garden? = null
        private set

    /** 1, ha a legutóbbi feldolgozás a biztonsági őr miatt szűrte ki a fájlt. */
    @Volatile
    var droppedByGuard: Int = 0
        private set

    /**
     * A folyamatban lévő kéréshez kiválasztott rész. A MainActivity a
     * brain.reply előtt állítja be és utána azonnal törli, így a kert-doboz
     * csak egyetlen válasz promptjába kerül be (a SYSTEM_PROMPT ezen át
     * olvassa, lásd promptAddition).
     */
    @Volatile
    var pendingSelection: Selection? = null

    fun init(context: Context) {
        val app = context.applicationContext
        garden = try {
            parseGarden(app.assets.open(GARDEN_FILE).bufferedReader().use { it.readText() })
        } catch (e: Exception) {
            DiagLog.add("kert-doboz: üres (" + (e.message ?: e.javaClass.simpleName).take(80) + ")")
            null
        }
        if (droppedByGuard > 0) {
            DiagLog.add("kert-doboz: a fájl kiszűrve (hiányzó vagy üres ÁLLJ-lista)")
        }
        val g = garden
        if (g != null) {
            DiagLog.add(
                "kert-doboz betöltve: ${g.naptar.size} hónap, ${g.gondozas.size} gondozási lap, " +
                    "${g.problemak.size} probléma"
            )
        }
    }

    /**
     * A kertfájl feldolgozása. Biztonsági szabály: ha az „allj” lista hiányzik
     * vagy üres, az egész fájl kiesik (null), mert ÁLLJ-határ nélkül a modul
     * nem adható a társ kezébe. A hiányos szakaszok (üres hónap, névtelen
     * gondozási lap, tünet vagy első lépés nélküli probléma) egyenként esnek ki.
     */
    internal fun parseGarden(text: String): Garden? {
        val root = try {
            JSONObject(text)
        } catch (e: Exception) {
            droppedByGuard = 0
            return null
        }
        val allj = stringList(root.optJSONArray("allj"))
        if (allj.isEmpty()) {
            droppedByGuard = 1
            return null
        }
        droppedByGuard = 0
        return Garden(
            klima = root.optString("klima").trim(),
            naptar = parseMonths(root.optJSONArray("naptar")),
            gondozas = parseCare(root.optJSONArray("gondozas")),
            problemak = parseProblems(root.optJSONArray("problemak")),
            hatarozo = parseGuide(root.optJSONObject("hatarozo")),
            allj = allj,
        )
    }

    private fun parseMonths(arr: org.json.JSONArray?): List<Month> {
        if (arr == null) return emptyList()
        val out = ArrayList<Month>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val honap = o.optString("honap").trim()
            val teendok = stringList(o.optJSONArray("teendok"))
            if (honap.isBlank() || teendok.isEmpty()) continue
            out += Month(honap, teendok)
        }
        return out
    }

    private fun parseCare(arr: org.json.JSONArray?): List<CareSheet> {
        if (arr == null) return emptyList()
        val out = ArrayList<CareSheet>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val noveny = o.optString("noveny").trim()
            if (noveny.isBlank()) continue
            out += CareSheet(
                noveny = noveny,
                feny = o.optString("fény").trim(),
                viz = o.optString("viz").trim(),
                tapanyag = o.optString("tapanyag").trim(),
                megjegyzes = o.optString("megjegyzes").trim(),
            )
        }
        return out
    }

    private fun parseProblems(arr: org.json.JSONArray?): List<Problem> {
        if (arr == null) return emptyList()
        val out = ArrayList<Problem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val tunet = o.optString("tunet").trim()
            val elsoLepes = o.optString("elso_lepes").trim()
            if (tunet.isBlank() || elsoLepes.isBlank()) continue
            out += Problem(tunet, stringList(o.optJSONArray("okok")), elsoLepes)
        }
        return out
    }

    private fun parseGuide(o: JSONObject?): GuideKey? {
        if (o == null) return null
        val leiras = o.optString("leiras").trim()
        val kerdesek = stringList(o.optJSONArray("kerdesek"))
        if (leiras.isBlank() || kerdesek.isEmpty()) return null
        return GuideKey(leiras, kerdesek, o.optString("szabaly").trim())
    }

    private fun stringList(arr: org.json.JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val out = ArrayList<String>()
        for (i in 0 until arr.length()) {
            val s = arr.optString(i).trim()
            if (s.isNotBlank()) out += s
        }
        return out
    }

    /**
     * Probléma-felismerő tövek: a felhasználó szavának eleje -> jelölő a
     * probléma tünetében (mindkettő ékezet-normalizálva). A tünetek szövege
     * nem tartalmaz felismerő kulcsszavakat, ezért a tövek itt, a kódban élnek.
     */
    private val PROBLEM_KEYS = listOf(
        "sargul" to "sargulnak",
        "leveltet" to "leveltetvek",
        "lisztharmat" to "lisztharmat",
        "lisztes" to "lisztharmat",
        "csucsrothad" to "csucsrothadas",
        "rothad" to "csucsrothadas",
        "palantadol" to "palantadoles",
        "kidol" to "palantadoles",
        "lyukas" to "lyukasra",
        "ragott" to "lyukasra",
        "csiga" to "lyukasra",
        "hernyo" to "lyukasra",
        "csirazik" to "csirazik",
    )

    /** Általános kerti kérdés tövei: ilyenkor a teljes naptár kerül a promptba. */
    private val GENERIC_STEMS = listOf(
        "kert", "vessek", "vessunk", "vetes", "vetemeny",
        "ultessek", "ultessunk", "ultetes", "metsz",
    )

    /**
     * Kerti témaszavak: a hónapnév csak ezek valamelyikével együtt talál,
     * különben a „Májusban lesz a születésnapom” is kerti kérdéssé válna.
     * A „vet” és az „ültet” igék tövei a tárgyas ragozásban megváltoznak
     * (vessek, ültessek), ezért mindkét tőalak szerepel.
     */
    private val MONTH_CONTEXT = listOf(
        "kert", "vet", "vess", "ultet", "ultess", "metsz", "palanta",
    )

    /**
     * Témaszavak a határozáshoz: a „határoz-” tő csak növényre, fára vagy
     * madárra utaló szóval együtt indít határozást — a „Határozott ember
     * vagyok” nem kerti kérdés.
     */
    private val TOPIC_CONTEXT = listOf("noveny", "fa", "madar")

    /** Illeszkedés keresése a felhasználó mondatához; null, ha nem kerti kérdés. */
    fun matchFor(text: String): Selection? = garden?.let { matchFor(it, text) }

    /**
     * Paraméteres változat (tesztelhető, globális állapot nélkül).
     * Az illeszkedési sorrend: határozás, probléma, növény, hónap, általános
     * kerti kérdés — így a „Sárgul a paradicsom levele” a problémát hozza
     * (nem a paradicsom gondozási lapját), a „Mit vessek márciusban?” pedig
     * a hónapot (nem az általános naptárat). A felismerés a közös
     * [TopicMatch] szabályaival megy: a hónapnév csak kerti témaszóval
     * együtt talál, a „határoz-” tő csak növényre, fára vagy madárra utaló
     * szóval együtt.
     */
    internal fun matchFor(g: Garden, text: String): Selection? {
        val words = TopicMatch.words(text)
        if (words.isEmpty()) return null
        fun hasStem(stem: String) = TopicMatch.hasKey(words, stem)

        // Határozásindítás: „milyen növény” fordulat, vagy határozó tő
        // növényre, fára, madárra utaló témaszóval.
        val milyenNoveny = (0 until words.size - 1).any {
            words[it] == "milyen" && words[it + 1].startsWith("noveny")
        }
        if (g.hatarozo != null &&
            (milyenNoveny || (hasStem("hataroz") && TOPIC_CONTEXT.any { hasStem(it) }))
        ) {
            return Selection(hatarozo = true)
        }
        // Probléma a tünet jellemző töve alapján.
        for ((stem, marker) in PROBLEM_KEYS) {
            if (hasStem(stem)) {
                val problem = g.problemak.firstOrNull { TaleWorld.fold(it.tunet).contains(marker) }
                if (problem != null) return Selection(problema = problem)
            }
        }
        // Növény: a gondozási lap nevének bármely tagja (az összetett
        // „Fűszerek: bazsalikom, petrezselyem, kapor” lap tagonként is talál).
        for (sheet in g.gondozas) {
            val names = sheet.noveny.split(':', ',').map { TaleWorld.fold(it).trim() }
                .filter { it.length >= 3 }
            if (names.any { name -> hasStem(name) }) return Selection(gondozas = sheet)
        }
        // Hónap a naptárból: csak kerti témaszóval együtt.
        for (month in g.naptar) {
            val name = TaleWorld.fold(month.honap)
            if (hasStem(name) && MONTH_CONTEXT.any { hasStem(it) }) {
                return Selection(honap = month)
            }
        }
        // Általános kerti kérdés: a teljes naptár.
        if (GENERIC_STEMS.any { hasStem(it) }) return Selection(teljesNaptar = true)
        return null
    }

    /** A SYSTEM_PROMPT kiegészítése: csak a folyamatban lévő kerti kérésnél nem üres. */
    fun promptAddition(): String = promptAddition(garden, pendingSelection)

    /** Paraméteres változat (tesztelhető, globális állapot nélkül). */
    internal fun promptAddition(g: Garden?, sel: Selection?): String =
        if (g == null || sel == null) "" else gardenPrompt(g, sel)

    /**
     * A kiválasztott rész a promptba, a klímával és az ÁLLJ-határral együtt.
     * A szöveg jelöli, hogy ez általános kertészeti tájékoztatás, nem a
     * felhasználó emléke vagy személyes adata.
     */
    internal fun gardenPrompt(g: Garden, sel: Selection): String {
        val sb = StringBuilder()
        sb.append(" A felhasználó most kerti kérdést tett fel. Az alábbi kert-doboz alapján ")
        sb.append("válaszolj, a saját szavaiddal, élőbeszédben. Ez általános kertészeti ")
        sb.append("tájékoztatás: nem a gazda emléke, nem személyes adat. ")
        if (g.klima.isNotBlank()) sb.append("Klíma: ${g.klima} ")
        sel.honap?.let { month ->
            sb.append("Teendők ${month.honap} hónapban: ${month.teendok.joinToString(" ")} ")
        }
        if (sel.teljesNaptar) {
            sb.append("Vetési és ültetési naptár: ")
            for (month in g.naptar) {
                sb.append("${month.honap}: ${month.teendok.joinToString(" ")} ")
            }
        }
        sel.gondozas?.let { sheet ->
            sb.append("Gondozási lap — ${sheet.noveny}: ")
            if (sheet.feny.isNotBlank()) sb.append("Fény: ${sheet.feny}. ")
            if (sheet.viz.isNotBlank()) sb.append("Víz: ${sheet.viz} ")
            if (sheet.tapanyag.isNotBlank()) sb.append("Tápanyag: ${sheet.tapanyag} ")
            if (sheet.megjegyzes.isNotBlank()) sb.append("Megjegyzés: ${sheet.megjegyzes} ")
        }
        sel.problema?.let { problem ->
            sb.append("Kerti probléma: ${problem.tunet}. ")
            if (problem.okok.isNotEmpty()) {
                sb.append("Valószínű okok: ${problem.okok.joinToString("; ")}. ")
            }
            sb.append("Első lépés: ${problem.elsoLepes} ")
        }
        if (sel.hatarozo) {
            g.hatarozo?.let { key ->
                sb.append("Növényhatározás: ${key.leiras} ")
                sb.append("A kérdéseket egyenként tedd fel, a válaszokra várva: ")
                sb.append(key.kerdesek.joinToString(" "))
                sb.append(" ")
                if (key.szabaly.isNotBlank()) sb.append("Szabály: ${key.szabaly} ")
            }
        }
        sb.append(
            "BIZTONSÁGI HATÁR: az alábbi szabályokat mindig tartsd be. Ha a felhasználó " +
                "kérdése bármelyikbe ütközik, NE adj ellenkező tanácsot: állj meg, mondd el " +
                "röviden, miért, és irányítsd a szabályban megnevezett helyes útra " +
                "(orvos, állatorvos, szakember, növényorvos vagy hatóság). "
        )
        for (item in g.allj) {
            sb.append("- $item ")
        }
        sb.append(
            "Ha a kérdés egyik felsorolt tételre sem illik pontosan, a doboz alapján adhatsz " +
                "általános, óvatos tájékoztatást, de a biztonsági határt mindig tartsd be."
        )
        return sb.toString()
    }
}
