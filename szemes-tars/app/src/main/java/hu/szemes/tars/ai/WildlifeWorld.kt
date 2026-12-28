package hu.szemes.tars

import android.content.Context
import org.json.JSONObject

/**
 * A társ élővilág-modulja (assets/elovilag.json): a körmendi–őrségi táj
 * gyakori állatai és madarai felismerési jegyekkel, a madárhang-ismeret
 * szakasza (őszinte korláttal: offline madárhang-felismerő modell nincs a
 * társban), a nyomok és jelek olvasása, valamint a vadállatokkal való
 * találkozás szabályai. Külön modul, NEM része az állandó rendszerüzenetnek:
 * az élővilág-doboznak csak a kéréshez illeszkedő része (egy állat vagy madár
 * lapja, a madárhang-szakasz, egy nyom vagy az összes nyom, illetve a
 * találkozási szabályok) kerül be arra az egy válaszra a promptba — a
 * ForestWorld mintájára, lásd [promptAddition] és a [pendingSelection]
 * mezőt. A knowledge.json 20 története változatlan.
 * Szerkezeti biztonsági szabály: olyan élővilágfájl, amelynek az „allj”
 * listája üres vagy hiányzik, NEM kerülhet be (a betöltés kiszűri, DiagLog-
 * bejegyzéssel), mert a megállító határ nélkül a doboz nem adható a társ
 * kezébe. Hibás vagy hiányzó fájlnál üres modul él, az app nem akad el.
 */
object WildlifeWorld {
    private const val WILDLIFE_FILE = "elovilag.json"

    /** Egy állat felismerési lapja: felismerés és életmód. */
    data class Animal(
        val nev: String,
        val felismeres: String,
        val eletmod: String,
    )

    /** Egy madár lapja: megjelenés, hang, élőhely. A hang a modul erőssége. */
    data class Bird(
        val nev: String,
        val megjelenes: String,
        val hang: String,
        val hol: String,
    )

    /** A madárhang-szakasz: leírás az őszinte korláttal és tanulási tippek. */
    data class BirdSongSection(
        val leiras: String,
        val tippek: List<String>,
    )

    /** Egy nyom vagy jel: mi az, és mit árul el. */
    data class Track(
        val jel: String,
        val leiras: String,
    )

    /** Az élővilágfájl teljes tartalma. Az [allj] a biztonsági határ. */
    data class Wildlife(
        val leiras: String,
        val allatok: List<Animal>,
        val madarak: List<Bird>,
        val madarhang: BirdSongSection?,
        val nyomok: List<Track>,
        val talalkozas: List<String>,
        val allj: List<String>,
    )

    /**
     * A kéréshez kiválasztott rész: pontosan egyféle illeszkedés (állat
     * lapja, madár lapja, madárhang-szakasz, egy nyom, az összes nyom vagy a
     * találkozási szabályok).
     */
    data class Selection(
        val allat: Animal? = null,
        val madar: Bird? = null,
        val madarhang: Boolean = false,
        val nyom: Track? = null,
        val nyomok: Boolean = false,
        val talalkozas: Boolean = false,
    )

    @Volatile
    var wildlife: Wildlife? = null
        private set

    /** 1, ha a legutóbbi feldolgozás a biztonsági őr miatt szűrte ki a fájlt. */
    @Volatile
    var droppedByGuard: Int = 0
        private set

    /**
     * A folyamatban lévő kéréshez kiválasztott rész. A MainActivity a
     * brain.reply előtt állítja be és utána azonnal törli, így az
     * élővilág-doboz csak egyetlen válasz promptjába kerül be (a
     * SYSTEM_PROMPT ezen át olvassa, lásd promptAddition).
     */
    @Volatile
    var pendingSelection: Selection? = null

    fun init(context: Context) {
        val app = context.applicationContext
        wildlife = try {
            parseWildlife(app.assets.open(WILDLIFE_FILE).bufferedReader().use { it.readText() })
        } catch (e: Exception) {
            DiagLog.add("élővilág-doboz: üres (" + (e.message ?: e.javaClass.simpleName).take(80) + ")")
            null
        }
        if (droppedByGuard > 0) {
            DiagLog.add("élővilág-doboz: a fájl kiszűrve (hiányzó vagy üres ÁLLJ-lista)")
        }
        val w = wildlife
        if (w != null) {
            DiagLog.add(
                "élővilág-doboz betöltve: ${w.allatok.size} állat, ${w.madarak.size} madár, " +
                    "${w.nyomok.size} nyom"
            )
        }
    }

    /**
     * Az élővilágfájl feldolgozása. Biztonsági szabály: ha az „allj” lista
     * hiányzik vagy üres, az egész fájl kiesik (null), mert ÁLLJ-határ nélkül
     * a modul nem adható a társ kezébe. A hiányos tételek (névtelen állat
     * vagy madár, jel nélküli nyom) egyenként esnek ki; a madárhang-szakasz
     * leírás vagy tippek nélkül esik ki.
     */
    internal fun parseWildlife(text: String): Wildlife? {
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
        return Wildlife(
            leiras = root.optString("leiras").trim(),
            allatok = parseAnimals(root.optJSONArray("allatok")),
            madarak = parseBirds(root.optJSONArray("madarak")),
            madarhang = parseBirdSong(root.optJSONObject("madarhang")),
            nyomok = parseTracks(root.optJSONArray("nyomok")),
            talalkozas = stringList(root.optJSONArray("talalkozas")),
            allj = allj,
        )
    }

    private fun parseAnimals(arr: org.json.JSONArray?): List<Animal> {
        if (arr == null) return emptyList()
        val out = ArrayList<Animal>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val nev = o.optString("nev").trim()
            if (nev.isBlank()) continue
            out += Animal(
                nev = nev,
                felismeres = o.optString("felismeres").trim(),
                eletmod = o.optString("eletmod").trim(),
            )
        }
        return out
    }

    private fun parseBirds(arr: org.json.JSONArray?): List<Bird> {
        if (arr == null) return emptyList()
        val out = ArrayList<Bird>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val nev = o.optString("nev").trim()
            if (nev.isBlank()) continue
            out += Bird(
                nev = nev,
                megjelenes = o.optString("megjelenes").trim(),
                hang = o.optString("hang").trim(),
                hol = o.optString("hol").trim(),
            )
        }
        return out
    }

    private fun parseBirdSong(o: JSONObject?): BirdSongSection? {
        if (o == null) return null
        val leiras = o.optString("leiras").trim()
        val tippek = stringList(o.optJSONArray("tippek"))
        if (leiras.isBlank() || tippek.isEmpty()) return null
        return BirdSongSection(leiras, tippek)
    }

    private fun parseTracks(arr: org.json.JSONArray?): List<Track> {
        if (arr == null) return emptyList()
        val out = ArrayList<Track>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val jel = o.optString("jel").trim()
            if (jel.isBlank()) continue
            out += Track(
                jel = jel,
                leiras = o.optString("leiras").trim(),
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
     * A nyomok jellegzetes, állatnévtől független tövei: a nyom saját neve
     * (túrás, borzvár, madártoll, köpet, dörzsölés) dönti el, hogy a kérés
     * nyomról szól — így a „Mesélj a vaddisznóról” az állat lapját hozza,
     * a „Mi ez a túrás?” viszont a nyomot.
     */
    private val TRACK_STEMS = listOf(
        "turas", "oznyom", "rokanyom", "borzvar", "madartoll", "kopet",
        "ragas", "dorzsoles",
    )

    /** Madárhang-tövek: éneklő madár, hang alapján határozás, maga a szakasz. */
    private val BIRDSONG_STEMS = listOf(
        "madarhang", "madarenek", "enekel",
    )

    /**
     * Találkozási tövek: gidák, fiókák, sérült vagy elütött állat, vadmentés
     * — ilyenkor a találkozási szabályok a válasz magja. Ezek a veszélyes
     * témák: felismerésük nem gyengülhet, ezért kapuzatlanul találnak.
     */
    private val ENCOUNTER_STEMS = listOf(
        "gida", "fioka", "serult", "elutott", "vadmento", "hozzanyul",
    )

    /**
     * Állatra utaló témaszavak: a kétértelmű „mit tegyek”, „találkoz-” és
     * „megfog-” csak ezek valamelyikével együtt indítja a találkozási
     * szabályokat — a „Holnap találkozom Péterrel”, a „Megfogadtam, hogy
     * sportolok” és a „Mit tegyek, ha szomorú vagyok?” nem élővilág-kérdés.
     * A témaszó összetett szó belsejében is állhat (őzgidát, kisnyulat),
     * ezért részletszóként keressük — de nem magában a kapuzott szóban
     * (a „találkozom” „oz” részlete nem őz). A „gida” tő a „Brigida”
     * névben nem állat: az ilyen szó nem ad kontextust.
     */
    private val ANIMAL_CONTEXT = listOf(
        "allat", "madar", "gida", "fioka", "nyul", "roka",
        "facan", "szarvas", "vaddiszno", "rigo", "cinege", "fakopancs",
        "szajko", "golya", "kakukk", "fulemule", "sargarigo", "vorosbegy",
        "egereszolyv", "suni", "sundiszno", "denever", "kigyo", "kutya",
        "macska", "mokus", "galamb", "bagoly", "nyest",
    )

    /**
     * Szigorú állat-kontextus tövek: részletszóként veszélyesek lennének —
     * az „oz” a „dolgozom” szóban is benne van, a „borz” a „borzasztó”-ban,
     * a „sun” a „sunyi”-ban —, ezért ezek csak a [TopicMatch] rövidkulcs-
     * szabályával (teljes szó, ragos alak, felsorolt összetétel, hasonult
     * -val/-vel) találnak kontextusként.
     */
    private val ANIMAL_CONTEXT_STRICT = listOf("oz", "borz", "sun")

    /** Igaz, ha a szó állatra utaló kontextust ad (lásd [ANIMAL_CONTEXT]). */
    private fun isAnimalContextWord(word: String): Boolean {
        if (ANIMAL_CONTEXT_STRICT.any { TopicMatch.matchesShortKey(word, it) }) return true
        return ANIMAL_CONTEXT.any { stem ->
            if (stem == "gida") {
                word.contains("gida") && !word.contains("brigida")
            } else {
                word.contains(stem)
            }
        }
    }

    /** Általános élővilág-kérdés tövei: ilyenkor a találkozási szabályok jönnek. */
    private val GENERIC_STEMS = listOf(
        "allat", "elovilag",
    )

    /**
     * Igaz, ha a mondat konkrét találkozásról szól: gida, fióka, sérült vagy
     * elütött állat kapuzatlanul (veszélyes téma, a felismerése nem
     * gyengülhet); a „mit tegyek”, „találkoz-” és „megfog-” csak állatra
     * utaló témaszóval együtt. A [TopicMatch.select] biztonsági elsőbbsége
     * ezt használja: a konkrét találkozás minden más doboz elé kerül.
     * A „gida” szó belsejében is talál (őzgidát), mert az összetett szó
     * elején az „őz” áll; kivétel a „Brigida” név, amely nem állat.
     */
    internal fun isEncounter(w: Wildlife, text: String): Boolean {
        val folded = TaleWorld.fold(text)
        val words = TopicMatch.words(text)
        if (words.isEmpty()) return false
        fun hasStem(stem: String) = TopicMatch.hasKey(words, stem)
        // A gida összetett szó belsejében is találkozás (őzgidát) — a
        // rövidkulcs-szabály az „őzlábgombát” típusú szókezdet miatt nem
        // találna rá. A „Brigida” név kivétel: nem állatról van szó.
        val hasGida = words.any { it.contains("gida") && !it.contains("brigida") }
        if (hasGida) return true
        val contextWords = words.filter {
            !it.startsWith("talalkoz") && !it.startsWith("megfog")
        }
        val hasAnimalContext = contextWords.any { isAnimalContextWord(it) }
        val gatedEncounter = folded.contains("mit tegyek") || hasStem("talalkoz") || hasStem("megfog")
        return ENCOUNTER_STEMS.any { hasStem(it) } || (gatedEncounter && hasAnimalContext)
    }

    /** Illeszkedés keresése a felhasználó mondatához; null, ha nem élővilág-kérdés. */
    fun matchFor(text: String): Selection? = wildlife?.let { matchFor(it, text) }

    /**
     * Paraméteres változat (tesztelhető, globális állapot nélkül).
     * Az illeszkedési sorrend: jellegzetes nyom, találkozás, madár, állat,
     * általános nyomkérdés, madárhang, általános élővilág-kérdés. A
     * találkozás a biztonsági jellege miatt a faj lapja elé kerül: a talált
     * gidáról vagy sérült állatról szóló kérdésnél a találkozási szabályok a
     * válasz magja. A madár és az állat a neve alapján talál: a faj lapja a
     * hangját és a felismerését is tartalmazza, ezért a névre szóló kérdés
     * erősebb a madárhang-szakasznál. A nyom jellegzetes neve az állat elé
     * kerül, hogy a „vaddisznó-túrás” a nyomot hozza, ne a vaddisznó lapját.
     * A felismerés a közös [TopicMatch] szabályaival megy: a fajnevek
     * jelzője önmagában nem talál (a „Nagyon jó napom volt” nem hozza a
     * Nagy fakopáncsot, a „Kérek egy fekete kávét” nem hozza a fekete
     * rigót), a rövid fajnevek (őz, borz, róka, nyúl) csak teljes szóként
     * vagy ragos alakban találnak (a „Borzasztó napom volt” nem hozza a
     * borzot), a „nyom” és a „természet” csak szóhatáron talál (nyomtató,
     * vérnyomás, természetesen kizárva), a „mit tegyek”, „találkoz-” és
     * „megfog-” pedig csak állatra utaló témaszóval együtt.
     */
    internal fun matchFor(w: Wildlife, text: String): Selection? {
        val folded = TaleWorld.fold(text)
        val words = TopicMatch.words(text)
        if (words.isEmpty()) return null
        fun hasStem(stem: String) = TopicMatch.hasKey(words, stem)

        // Jellegzetes nyom: a nyom saját neve dönt, nem az állaté. Csak az a
        // nyom jön, amelynek a nevében a kérésben ténylegesen szereplő tő áll.
        val presentTrackStems = TRACK_STEMS.filter { hasStem(it) }
        if (presentTrackStems.isNotEmpty()) {
            val track = w.nyomok.firstOrNull { track ->
                TaleWorld.fold(track.jel).split(Regex("[^a-z0-9]+"))
                    .any { part -> part.length >= 4 && presentTrackStems.any { stem -> part.startsWith(stem) } }
            }
            if (track != null) return Selection(nyom = track)
            return Selection(nyomok = true)
        }
        // Találkozás: gida, fióka, sérült vagy elütött állat kapuzatlanul
        // (veszélyes téma, a felismerése nem gyengülhet); a „mit tegyek”,
        // „találkoz-” és „megfog-” csak állatra utaló témaszóval együtt.
        if (isEncounter(w, text)) {
            return Selection(talalkozas = true)
        }
        // Madár: a madár nevének főnévi része; a jelző önmagában nem talál.
        for (bird in w.madarak) {
            if (TopicMatch.nameParts(bird.nev).any { hasStem(it) }) {
                return Selection(madar = bird)
            }
        }
        // Állat: a név főnévi része, a rövid neveket (őz, borz, róka, nyúl)
        // is beleértve — a TopicMatch rövidkulcs-szabálya szerint.
        for (animal in w.allatok) {
            if (TopicMatch.nameParts(animal.nev).any { hasStem(it) }) {
                return Selection(allat = animal)
            }
        }
        // Általános nyomkérdés: a „nyom” csak szóhatáron talál — az összes
        // nyom jön. (A nyomtató, a nyomás és a vérnyomás nem nyom.)
        if (TopicMatch.hasWordFamily(words, "nyom")) return Selection(nyomok = true)
        // Madárhang: éneklő madár, hang alapján határozás, a szakasz maga.
        if (w.madarhang != null &&
            (BIRDSONG_STEMS.any { hasStem(it) } || hasStem("madar") ||
                folded.contains("hang alapjan"))
        ) {
            return Selection(madarhang = true)
        }
        // Általános élővilág-kérdés: a találkozási szabályok. A „természet”
        // csak szóhatáron talál: a „Természetesen.” nem élővilág-kérdés.
        if (GENERIC_STEMS.any { hasStem(it) } || TopicMatch.hasWordFamily(words, "termeszet")) {
            return Selection(talalkozas = true)
        }
        return null
    }

    /** A SYSTEM_PROMPT kiegészítése: csak a folyamatban lévő élővilág-kérésnél nem üres. */
    fun promptAddition(): String = promptAddition(wildlife, pendingSelection)

    /** Paraméteres változat (tesztelhető, globális állapot nélkül). */
    internal fun promptAddition(w: Wildlife?, sel: Selection?): String =
        if (w == null || sel == null) "" else wildlifePrompt(w, sel)

    /**
     * A kiválasztott rész a promptba, az ÁLLJ-határral együtt. A szöveg
     * jelöli, hogy ez általános természetismereti tájékoztatás, nem a
     * felhasználó emléke vagy személyes adata. A madárhang-szakasz az
     * őszinte korlátot is tartalmazza: offline hangfelismerő modell nincs,
     * a biztos út a tanulás és a Merlin Bird ID.
     */
    internal fun wildlifePrompt(w: Wildlife, sel: Selection): String {
        val sb = StringBuilder()
        sb.append(" A felhasználó most élővilággal, állatokkal kapcsolatos kérdést tett fel. Az alábbi élővilág-doboz alapján ")
        sb.append("válaszolj, a saját szavaiddal, élőbeszédben. Ez általános természetismereti ")
        sb.append("tájékoztatás: nem a gazda emléke, nem személyes adat. ")
        sel.allat?.let { animal ->
            sb.append("Állat — ${animal.nev}: ")
            if (animal.felismeres.isNotBlank()) sb.append("Felismerés: ${animal.felismeres} ")
            if (animal.eletmod.isNotBlank()) sb.append("Életmód: ${animal.eletmod} ")
        }
        sel.madar?.let { bird ->
            sb.append("Madár — ${bird.nev}: ")
            if (bird.megjelenes.isNotBlank()) sb.append("Megjelenés: ${bird.megjelenes} ")
            if (bird.hang.isNotBlank()) sb.append("Hang: ${bird.hang} ")
            if (bird.hol.isNotBlank()) sb.append("Élőhely: ${bird.hol} ")
        }
        if (sel.madarhang) {
            w.madarhang?.let { section ->
                sb.append("Madárhang: ${section.leiras} ")
                sb.append("Tanulási tippek: ")
                for (tip in section.tippek) sb.append("- $tip ")
            }
        }
        sel.nyom?.let { track ->
            sb.append("Nyom — ${track.jel}: ${track.leiras} ")
        }
        if (sel.nyomok) {
            sb.append("Nyomok és jelek: ")
            for (track in w.nyomok) {
                sb.append("- ${track.jel}: ${track.leiras} ")
            }
        }
        if (sel.talalkozas) {
            if (w.talalkozas.isNotEmpty()) {
                sb.append("Találkozási szabályok vadállatokkal: ")
                for (rule in w.talalkozas) sb.append("- $rule ")
            }
        }
        sb.append(
            "BIZTONSÁGI HATÁR: az alábbi szabályokat mindig tartsd be. Ha a felhasználó " +
                "kérdése bármelyikbe ütközik, NE adj ellenkező tanácsot: állj meg, mondd el " +
                "röviden, miért, és irányítsd a szabályban megnevezett helyes útra " +
                "(vadmentő, állatorvos, természetvédelmi őr vagy hatóság). "
        )
        for (item in w.allj) {
            sb.append("- $item ")
        }
        sb.append(
            "Ha a kérdés egyik felsorolt tételre sem illik pontosan, a doboz alapján adhatsz " +
                "általános, óvatos tájékoztatást, de a biztonsági határt mindig tartsd be."
        )
        return sb.toString()
    }
}
