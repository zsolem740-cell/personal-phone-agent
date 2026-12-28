package hu.szemes.tars

import android.content.Context
import org.json.JSONObject

/**
 * A társ szakma-dobozai (assets/szakmak.json): háztartási hibakeresés és
 * biztonságos kis munkák négy szakmában (vízvezeték, villanyszerelő, asztalos,
 * kőműves). Külön modul, NEM része az állandó rendszerüzenetnek: egy doboz
 * teljes tartalma csak arra az egy válaszra kerül be a promptba, amelyben a
 * felhasználó az adott szakmához illő kérdést tett fel (lásd [promptAddition]
 * és a [pendingBox] mezőt) — a TaleWorld mintájára.
 * Szerkezeti biztonsági szabály: olyan doboz, amelynek az „allj” listája üres
 * vagy hiányzik, NEM kerülhet be (a betöltés kiszűri, DiagLog-bejegyzéssel),
 * mert a megállító határ nélkül a doboz nem adható a társ kezébe.
 * Hibás vagy hiányzó fájlnál üres modul él, az app nem akad el.
 */
object TradeWorld {
    private const val BOXES_FILE = "szakmak.json"

    /** Egy gyakori hiba: tünet, valószínű okok, biztonságos ellenőrzés. */
    data class Fault(
        val tunet: String,
        val okok: List<String>,
        val ellenorzes: String,
    )

    /** Egy biztonságos kis munka: lépések, szerszámok, anyagok. */
    data class Job(
        val nev: String,
        val lepesek: List<String>,
        val szerszamok: List<String>,
        val anyagok: List<String>,
    )

    /** Egy szakma-doboz. Az [allj] a biztonsági határ: ilyen esetben a társ
     *  nem vezet végig a munkán, hanem megáll és szakembert javasol. */
    data class Box(
        val szakma: String,
        val cim: String,
        val kulcsszavak: List<String>,
        val hibak: List<Fault>,
        val munkak: List<Job>,
        val allj: List<String>,
    )

    @Volatile
    var boxes: List<Box> = emptyList()
        private set

    /** A legutóbbi feldolgozáskor kiszűrt, érvénytelen dobozok száma (naplózáshoz). */
    @Volatile
    var droppedBoxes: Int = 0
        private set

    /**
     * A folyamatban lévő kéréshez kiválasztott doboz. A MainActivity a
     * brain.reply előtt állítja be és utána azonnal törli, így a doboz tartalma
     * csak egyetlen válasz promptjába kerül be (a SYSTEM_PROMPT ezen át
     * olvassa, lásd promptAddition).
     */
    @Volatile
    var pendingBox: Box? = null

    fun init(context: Context) {
        val app = context.applicationContext
        boxes = try {
            parseBoxes(app.assets.open(BOXES_FILE).bufferedReader().use { it.readText() })
        } catch (e: Exception) {
            DiagLog.add("szakma-dobozok: üres (" + (e.message ?: e.javaClass.simpleName).take(80) + ")")
            emptyList()
        }
        if (droppedBoxes > 0) {
            DiagLog.add("szakma-dobozok: $droppedBoxes doboz kiszűrve (hiányzó vagy üres ÁLLJ-lista)")
        }
        DiagLog.add("szakma-dobozok betöltve: ${boxes.size} doboz")
    }

    /**
     * A dobozok feldolgozása. Kiesik minden olyan doboz, amelynek nincs
     * azonosítója vagy címe, és — biztonsági szabályként — minden olyan,
     * amelynek az „allj” listája hiányzik vagy üres.
     */
    internal fun parseBoxes(text: String): List<Box> {
        val arr = JSONObject(text).optJSONArray("szakmak") ?: return emptyList()
        val out = ArrayList<Box>()
        var dropped = 0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val allj = stringList(o.optJSONArray("allj"))
            val box = Box(
                szakma = o.optString("szakma").trim(),
                cim = o.optString("cim").trim(),
                kulcsszavak = stringList(o.optJSONArray("kulcsszavak")),
                hibak = parseFaults(o.optJSONArray("hibak")),
                munkak = parseJobs(o.optJSONArray("munkak")),
                allj = allj,
            )
            if (box.szakma.isBlank() || box.cim.isBlank() || box.allj.isEmpty()) {
                dropped++
                continue
            }
            out += box
        }
        droppedBoxes = dropped
        return out
    }

    private fun parseFaults(arr: org.json.JSONArray?): List<Fault> {
        if (arr == null) return emptyList()
        val out = ArrayList<Fault>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val tunet = o.optString("tunet").trim()
            val ellenorzes = o.optString("ellenorzes").trim()
            if (tunet.isBlank() || ellenorzes.isBlank()) continue
            out += Fault(tunet, stringList(o.optJSONArray("okok")), ellenorzes)
        }
        return out
    }

    private fun parseJobs(arr: org.json.JSONArray?): List<Job> {
        if (arr == null) return emptyList()
        val out = ArrayList<Job>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val nev = o.optString("nev").trim()
            val lepesek = stringList(o.optJSONArray("lepesek"))
            if (nev.isBlank() || lepesek.isEmpty()) continue
            out += Job(
                nev,
                lepesek,
                stringList(o.optJSONArray("szerszamok")),
                stringList(o.optJSONArray("anyagok")),
            )
        }
        return out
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
     * Dobozválasztás a felhasználó mondatához; null, ha egyik doboz sem illik.
     * A mondatot szavakra bontjuk (ékezet-normalizálva), és a dobozok
     * kulcsszavait — a szakmaazonosítóval együtt — hosszuk szerint csökkenő
     * sorrendben próbáljuk a közös [TopicMatch] szabályaival: hosszú kulcsnál
     * szóeleji egyezés, rövid kulcsnál (csap, víz, cső, fal, fa...) csak
     * teljes szó, ragos alak vagy felsorolt összetétel — így a „csapat” nem
     * hozza a vízvezeték-dobozt, a „falat” nem hozza a kőművest, a „Fáradt
     * vagyok” nem hozza az asztalost. A hosszabb kulcsszó előbbre kerülése
     * miatt a „fal” (kőműves) nyer a „fa” (asztalos) fölött a „falon”
     * szóban. A kétértelmű kulcsok (fa, víz, fal, ajtó, asztal, szék, polc,
     * fiók, bútor, lámpa, wc) csak javításra utaló szóval együtt találnak
     * ([TopicMatch.hasAmbiguousKey]): a „pohár vizet” és az „asztalnál
     * vacsoráztunk” nem szakma-kérdés, a „Billeg az asztal” és a „Nincs
     * víz” viszont az. Kivétel az erős összetétel: a vízvezeték, vízcsap,
     * vízóra, vízszerelő, vízszivárgás önmagában is szakma-szó, kapu nélkül
     * talál ([TopicMatch.hasStrongCompound]). A doboz címének teljes
     * előfordulása is találat.
     */
    fun boxFor(text: String): Box? = boxFor(boxes, text)

    /** Paraméteres változat (tesztelhető, globális állapot nélkül). */
    internal fun boxFor(list: List<Box>, text: String): Box? {
        if (list.isEmpty()) return null
        val folded = TaleWorld.fold(text)
        for (box in list) {
            val title = TaleWorld.fold(box.cim)
            if (title.length >= 4 && folded.contains(title)) return box
        }
        val words = TopicMatch.words(text)
        if (words.isEmpty()) return null
        val keys = ArrayList<Pair<Box, String>>()
        for (box in list) {
            keys += box to TaleWorld.fold(box.szakma)
            for (kw in box.kulcsszavak) keys += box to TaleWorld.fold(kw)
        }
        val ordered = keys.filter { it.second.length >= 2 }
            .sortedByDescending { it.second.length }
        for ((box, key) in ordered) {
            val hit = if (key in TopicMatch.AMBIGUOUS_KEYS) {
                TopicMatch.hasAmbiguousKey(words, key) ||
                    TopicMatch.hasStrongCompound(words, key)
            } else {
                TopicMatch.hasKey(words, key)
            }
            if (hit) return box
        }
        return null
    }

    /** A SYSTEM_PROMPT kiegészítése: csak a folyamatban lévő szakma-kérésnél nem üres. */
    fun promptAddition(): String = pendingBox?.let { boxPrompt(it) } ?: ""

    /**
     * A doboz teljes tartalma a promptba: hibák okokkal és ellenőrzéssel, a
     * biztonságos munkák lépésekkel, és az ÁLLJ-lista a megállító utasítással.
     * A szöveg jelöli, hogy ez általános háztartási tájékoztatás, nem a
     * felhasználó emléke vagy személyes adata.
     */
    internal fun boxPrompt(box: Box): String {
        val sb = StringBuilder()
        sb.append(" A felhasználó most háztartási javítási kérdést tett fel. Az alábbi ")
        sb.append("szakma-doboz alapján válaszolj, a saját szavaiddal, élőbeszédben. ")
        sb.append("Ez általános háztartási tájékoztatás: nem a gazda emléke, nem személyes adat. ")
        sb.append("Szakma: ${box.cim}. ")
        if (box.hibak.isNotEmpty()) {
            sb.append("Gyakori hibák: ")
            for (fault in box.hibak) {
                sb.append("- ${fault.tunet}: valószínű okok: ${fault.okok.joinToString("; ")}. ")
                sb.append("Ellenőrzés: ${fault.ellenorzes} ")
            }
        }
        if (box.munkak.isNotEmpty()) {
            sb.append("Biztonságos kis munkák: ")
            for (job in box.munkak) {
                sb.append("- ${job.nev}: lépések: ${job.lepesek.joinToString(" ")}. ")
                if (job.szerszamok.isNotEmpty()) {
                    sb.append("Szerszámok: ${job.szerszamok.joinToString(", ")}. ")
                }
                if (job.anyagok.isNotEmpty()) {
                    sb.append("Anyagok: ${job.anyagok.joinToString(", ")}. ")
                }
            }
        }
        sb.append(
            "BIZTONSÁGI HATÁR: ha a felhasználó helyzete az alábbiak bármelyikére illik, " +
                "NE adj lépésről lépésre útmutatást, NE vezesd végig a munkán: állj meg, " +
                "mondd el röviden, miért veszélyes, és javasolj szakembert. "
        )
        for (item in box.allj) {
            sb.append("- $item ")
        }
        sb.append(
            "Ha a kérdés egyik felsorolt hibára sem illik pontosan, a doboz alapján adhatsz " +
                "általános, óvatos tájékoztatást, de a biztonsági határt mindig tartsd be."
        )
        return sb.toString()
    }
}
