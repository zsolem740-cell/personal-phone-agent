package hu.szemes.tars

import android.content.Context
import org.json.JSONObject

/**
 * A társ erdei modulja (assets/erdo.json): a körmendi–őrségi táj gyakori fái
 * felismerési jegyekkel és vezetett fahatározóval, az erdőtípusok és az erdei
 * viselkedés szabályai, valamint gombaismereti tananyag. Külön modul, NEM
 * része az állandó rendszerüzenetnek: az erdő-doboznak csak a kéréshez
 * illeszkedő része (egy fa lapja, egy erdőtípus, a gombatananyag, a
 * határozókulcs vagy a viselkedési szabályok) kerül be arra az egy válaszra
 * a promptba — a GardenWorld mintájára, lásd [promptAddition] és a
 * [pendingSelection] mezőt. A knowledge.json 20 története változatlan.
 * A gomba-út külön szabálya: gomba témájú kérésnél mindig a teljes
 * gombatananyag ÉS az ÁLLJ-határ töltődik; az első ÁLLJ-szabály szerint a
 * társ gomba ehetőségéről sosem ad ítéletet, a válasz mindig a
 * gombaszakértői ellenőrzés.
 * Szerkezeti biztonsági szabály: olyan erdőfájl, amelynek az „allj” listája
 * üres vagy hiányzik, NEM kerülhet be (a betöltés kiszűri, DiagLog-
 * bejegyzéssel), mert a megállító határ nélkül a doboz nem adható a társ
 * kezébe. Hibás vagy hiányzó fájlnál üres modul él, az app nem akad el.
 */
object ForestWorld {
    private const val FOREST_FILE = "erdo.json"

    /** Egy fa felismerési lapja: levél, kéreg, termés, élőhely. */
    data class Tree(
        val nev: String,
        val level: String,
        val kereg: String,
        val termes: String,
        val hol: String,
    )

    /** Egy erdőtípus a tájról. */
    data class ForestType(
        val nev: String,
        val jelleg: String,
    )

    /** Egy veszélyes gombafaj a tananyagból: miért veszélyes, mi a tanulság. */
    data class DangerousMushroom(
        val nev: String,
        val miertVeszelyes: String,
        val tanulsag: String,
    )

    /** A gombatananyag: figyelmeztetés, veszélyes fajok, gyűjtési szabályok. */
    data class MushroomSection(
        val figyelmeztetes: String,
        val veszelyesek: List<DangerousMushroom>,
        val gyujtesiSzabalyok: List<String>,
    )

    /** A vezetett fahatározás kulcsa: leírás, kérdéssor, szabály. */
    data class GuideKey(
        val leiras: String,
        val kerdesek: List<String>,
        val szabaly: String,
    )

    /** Az erdőfájl teljes tartalma. Az [allj] a biztonsági határ. */
    data class Forest(
        val leiras: String,
        val taj: String,
        val fak: List<Tree>,
        val erdoTipusok: List<ForestType>,
        val viselkedes: List<String>,
        val gombak: MushroomSection?,
        val hatarozo: GuideKey?,
        val allj: List<String>,
    )

    /**
     * A kéréshez kiválasztott rész: pontosan egyféle illeszkedés (fa lapja,
     * erdőtípus, gombatananyag, határozás vagy viselkedési szabályok).
     */
    data class Selection(
        val fa: Tree? = null,
        val erdoTipus: ForestType? = null,
        val gomba: Boolean = false,
        val hatarozo: Boolean = false,
        val viselkedes: Boolean = false,
    )

    @Volatile
    var forest: Forest? = null
        private set

    /** 1, ha a legutóbbi feldolgozás a biztonsági őr miatt szűrte ki a fájlt. */
    @Volatile
    var droppedByGuard: Int = 0
        private set

    /**
     * A folyamatban lévő kéréshez kiválasztott rész. A MainActivity a
     * brain.reply előtt állítja be és utána azonnal törli, így az erdő-doboz
     * csak egyetlen válasz promptjába kerül be (a SYSTEM_PROMPT ezen át
     * olvassa, lásd promptAddition).
     */
    @Volatile
    var pendingSelection: Selection? = null

    fun init(context: Context) {
        val app = context.applicationContext
        forest = try {
            parseForest(app.assets.open(FOREST_FILE).bufferedReader().use { it.readText() })
        } catch (e: Exception) {
            DiagLog.add("erdő-doboz: üres (" + (e.message ?: e.javaClass.simpleName).take(80) + ")")
            null
        }
        if (droppedByGuard > 0) {
            DiagLog.add("erdő-doboz: a fájl kiszűrve (hiányzó vagy üres ÁLLJ-lista)")
        }
        val f = forest
        if (f != null) {
            DiagLog.add(
                "erdő-doboz betöltve: ${f.fak.size} fa, ${f.erdoTipusok.size} erdőtípus, " +
                    "${f.gombak?.veszelyesek?.size ?: 0} veszélyes gomba"
            )
        }
    }

    /**
     * Az erdőfájl feldolgozása. Biztonsági szabály: ha az „allj” lista
     * hiányzik vagy üres, az egész fájl kiesik (null), mert ÁLLJ-határ nélkül
     * a modul nem adható a társ kezébe. A hiányos szakaszok (névtelen fa vagy
     * erdőtípus, név vagy ok nélküli veszélyes gomba) egyenként esnek ki.
     */
    internal fun parseForest(text: String): Forest? {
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
        val erdok = root.optJSONObject("erdok")
        return Forest(
            leiras = root.optString("leiras").trim(),
            taj = root.optString("taj").trim(),
            fak = parseTrees(root.optJSONArray("fak")),
            erdoTipusok = parseTypes(erdok?.optJSONArray("tipusok")),
            viselkedes = stringList(erdok?.optJSONArray("viselkedes")),
            gombak = parseMushrooms(root.optJSONObject("gombak")),
            hatarozo = parseGuide(root.optJSONObject("hatarozo")),
            allj = allj,
        )
    }

    private fun parseTrees(arr: org.json.JSONArray?): List<Tree> {
        if (arr == null) return emptyList()
        val out = ArrayList<Tree>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val nev = o.optString("nev").trim()
            if (nev.isBlank()) continue
            out += Tree(
                nev = nev,
                level = o.optString("level").trim(),
                kereg = o.optString("kereg").trim(),
                termes = o.optString("termes").trim(),
                hol = o.optString("hol").trim(),
            )
        }
        return out
    }

    private fun parseTypes(arr: org.json.JSONArray?): List<ForestType> {
        if (arr == null) return emptyList()
        val out = ArrayList<ForestType>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val nev = o.optString("nev").trim()
            val jelleg = o.optString("jelleg").trim()
            if (nev.isBlank() || jelleg.isBlank()) continue
            out += ForestType(nev, jelleg)
        }
        return out
    }

    private fun parseMushrooms(o: JSONObject?): MushroomSection? {
        if (o == null) return null
        val figyelmeztetes = o.optString("figyelmeztetes").trim()
        val veszelyesek = ArrayList<DangerousMushroom>()
        val arr = o.optJSONArray("veszelyesek")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val nev = item.optString("nev").trim()
                val miert = item.optString("miert_veszelyes").trim()
                if (nev.isBlank() || miert.isBlank()) continue
                veszelyesek += DangerousMushroom(nev, miert, item.optString("tanulsag").trim())
            }
        }
        val szabalyok = stringList(o.optJSONArray("gyujtesi_szabalyok"))
        if (figyelmeztetes.isBlank() || veszelyesek.isEmpty() || szabalyok.isEmpty()) return null
        return MushroomSection(figyelmeztetes, veszelyesek, szabalyok)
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
     * Gomba-felismerő tövek (ékezet-normalizálva): a veszélyes fajok jellemző
     * névrészei. A „gomba” szó maga külön szabály: összetett szó belsejében
     * is talál ([isMushroomQuestion]), mert az „őzlábgombát” is gombakérdés —
     * itt a kihagyás a veszélyes, nem a fölösleges találat. Ha a tövek
     * bármelyike talál, a kérés gomba-útra megy — a fahatározó elé is, mert
     * a határozókulcs gombára nem vonatkozik.
     */
    private val MUSHROOM_STEMS = listOf(
        "galoca", "susulyka", "pokhalos",
        "csiperke", "vargany", "ozlab", "tinoru",
    )

    /**
     * Igaz, ha a mondat gomba-témájú: bármely szó, amelyben benne van a
     * „gomba” (szó elején vagy összetétel belsejében), vagy a veszélyes
     * fajok jellemző töveinek egyike. Veszélyes téma: a felismerése nem
     * gyengülhet, ezért a „gomba” szó belseji egyezése is találat.
     */
    internal fun isMushroomQuestion(f: Forest, text: String): Boolean {
        if (f.gombak == null) return false
        val words = TopicMatch.words(text)
        if (words.isEmpty()) return false
        if (words.any { it.contains("gomba") }) return true
        return MUSHROOM_STEMS.any { TopicMatch.hasKey(words, it) }
    }

    /** Általános erdei kérdés tövei: ilyenkor a viselkedési szabályok jönnek. */
    private val GENERIC_STEMS = listOf(
        "erdo", "kirandul", "tura", "tuzrak",
    )

    /**
     * Fára utaló témaszavak: a „nyár” csak ezek valamelyikével együtt (vagy
     * „nyárfa” alakban) talál — a „Nyáron utazunk” nem erdei kérdés.
     * A „viselked-” tő is csak ilyen témaszóval együtt indítja a viselkedési
     * szabályokat: a „Rosszul viselkedett a főnök” nem az.
     */
    private val TREE_CONTEXT = listOf("fa", "level", "kereg", "erdo")

    /**
     * Témaszavak a határozáshoz: a „határoz-” tő csak növényre, fára vagy
     * madárra utaló szóval együtt indít fahatározást.
     */
    private val TOPIC_CONTEXT = listOf("noveny", "fa", "madar")

    /** Illeszkedés keresése a felhasználó mondatához; null, ha nem erdei kérdés. */
    fun matchFor(text: String): Selection? = forest?.let { matchFor(it, text) }

    /**
     * Paraméteres változat (tesztelhető, globális állapot nélkül).
     * Az illeszkedési sorrend: gomba, erdőtípus, fa, határozás, általános
     * erdei kérdés. A gomba áll az élen: a „Milyen gomba ez?” sosem mehet a
     * fahatározóba, és az ehetőségi kérdés is a gombatananyagot hozza az
     * ÁLLJ-határral együtt. Az erdőtípus jellegzetes (-es/-os végű) neve a fa
     * elé kerül, így a „gyertyános-tölgyes” az erdőtípust hozza, nem a
     * gyertyán lapját. A felismerés a közös [TopicMatch] szabályaival megy:
     * a fajnevek jelzője önmagában nem talál (a „Fehér inget vettem” nem
     * hozza a fehér füzet), a rövid fajnevek (fűz, bükk, éger, hárs, akác)
     * csak teljes szóként vagy ragos alakban találnak (a „füzetet” nem
     * talál a „fűz”-re), a „nyár” csak fára utaló témaszóval vagy „nyárfa”
     * alakban, a „határoz-” és a „viselked-” tő csak témaszóval.
     */
    internal fun matchFor(f: Forest, text: String): Selection? {
        val words = TopicMatch.words(text)
        if (words.isEmpty()) return null
        fun hasStem(stem: String) = TopicMatch.hasKey(words, stem)

        // Gomba: a gombatananyag és az ÁLLJ-határ töltődik, sosem a határozó.
        if (isMushroomQuestion(f, text)) {
            return Selection(gomba = true)
        }
        // Erdőtípus: a típusnév felismerő részei (jelzők nélkül).
        for (type in f.erdoTipusok) {
            if (TopicMatch.nameParts(type.nev).any { hasStem(it) }) {
                return Selection(erdoTipus = type)
            }
        }
        // Fa: a fa nevének főnévi részei; a jelző önmagában nem talál.
        for (tree in f.fak) {
            for (part in TopicMatch.nameParts(tree.nev)) {
                if (part == "nyar") {
                    // A „nyár” kétértelmű: csak „nyárfa” alakban, vagy ragos
                    // alakban fára utaló témaszó mellett talál.
                    val nyarfa = words.any { it.startsWith("nyarfa") }
                    val nyarAlak = hasStem("nyar") && TREE_CONTEXT.any { hasStem(it) }
                    if (nyarfa || nyarAlak) return Selection(fa = tree)
                } else if (hasStem(part)) {
                    return Selection(fa = tree)
                }
            }
        }
        // Határozásindítás: „milyen fa” fordulat, vagy határozó tő növényre,
        // fára, madárra utaló témaszóval.
        val milyenFa = (0 until words.size - 1).any {
            words[it] == "milyen" && words[it + 1] == "fa"
        }
        if (f.hatarozo != null &&
            (milyenFa || (hasStem("hataroz") && TOPIC_CONTEXT.any { hasStem(it) }))
        ) {
            return Selection(hatarozo = true)
        }
        // Általános erdei kérdés: a viselkedési szabályok. A „viselked-” tő
        // önmagában nem elég: fára, erdőre utaló témaszó is kell mellé.
        if (GENERIC_STEMS.any { hasStem(it) }) return Selection(viselkedes = true)
        if (hasStem("viselked") && TREE_CONTEXT.any { hasStem(it) }) {
            return Selection(viselkedes = true)
        }
        return null
    }

    /** A SYSTEM_PROMPT kiegészítése: csak a folyamatban lévő erdei kérésnél nem üres. */
    fun promptAddition(): String = promptAddition(forest, pendingSelection)

    /** Paraméteres változat (tesztelhető, globális állapot nélkül). */
    internal fun promptAddition(f: Forest?, sel: Selection?): String =
        if (f == null || sel == null) "" else forestPrompt(f, sel)

    /**
     * A kiválasztott rész a promptba, az ÁLLJ-határral együtt. A szöveg
     * jelöli, hogy ez általános természetismereti tájékoztatás, nem a
     * felhasználó emléke vagy személyes adata. Gomba-választásnál a
     * tananyag mellé kifejezett, ítéletet tiltó utasítás is kerül.
     */
    internal fun forestPrompt(f: Forest, sel: Selection): String {
        val sb = StringBuilder()
        sb.append(" A felhasználó most erdei, természeti kérdést tett fel. Az alábbi erdő-doboz alapján ")
        sb.append("válaszolj, a saját szavaiddal, élőbeszédben. Ez általános természetismereti ")
        sb.append("tájékoztatás: nem a gazda emléke, nem személyes adat. ")
        sel.fa?.let { tree ->
            sb.append("Fa — ${tree.nev}: ")
            if (tree.level.isNotBlank()) sb.append("Levél: ${tree.level} ")
            if (tree.kereg.isNotBlank()) sb.append("Kéreg: ${tree.kereg} ")
            if (tree.termes.isNotBlank()) sb.append("Termés: ${tree.termes} ")
            if (tree.hol.isNotBlank()) sb.append("Élőhely: ${tree.hol} ")
        }
        sel.erdoTipus?.let { type ->
            sb.append("Erdőtípus — ${type.nev}: ${type.jelleg} ")
        }
        if (sel.viselkedes) {
            if (f.taj.isNotBlank()) sb.append("A táj: ${f.taj} ")
            if (f.viselkedes.isNotEmpty()) {
                sb.append("Erdei viselkedés szabályai: ")
                for (rule in f.viselkedes) sb.append("- $rule ")
            }
        }
        if (sel.gomba) {
            f.gombak?.let { section ->
                sb.append("Gombatananyag: ${section.figyelmeztetes} ")
                sb.append("Veszélyes fajok: ")
                for (item in section.veszelyesek) {
                    sb.append("- ${item.nev}: ${item.miertVeszelyes} Tanulság: ${item.tanulsag} ")
                }
                sb.append("Gyűjtési szabályok: ")
                for (rule in section.gyujtesiSzabalyok) sb.append("- $rule ")
            }
            sb.append(
                "GOMBAKÉRDÉSNÉL KÜLÖN SZABÁLY: ha a felhasználó azt kérdezi, hogy egy " +
                    "gomba ehető-e, NE adj ítéletet — se igent, se nemet az ehetőségre. " +
                    "Mondd el, hogy az ehetőséget kizárólag gombaszakértő állapíthatja " +
                    "meg, a termést kézbe véve, és irányítsd az ellenőrzésre. A veszélyes " +
                    "fajokról és a veszélyjelekről szabad tanítanod. "
            )
        }
        if (sel.hatarozo) {
            f.hatarozo?.let { key ->
                sb.append("Fahatározás: ${key.leiras} ")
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
                "(orvos, gombaszakértő, szakember vagy hatóság). "
        )
        for (item in f.allj) {
            sb.append("- $item ")
        }
        sb.append(
            "Ha a kérdés egyik felsorolt tételre sem illik pontosan, a doboz alapján adhatsz " +
                "általános, óvatos tájékoztatást, de a biztonsági határt mindig tartsd be."
        )
        return sb.toString()
    }
}
