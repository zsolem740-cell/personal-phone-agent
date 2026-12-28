package hu.szemes.tars

import kotlin.random.Random

/**
 * Közös témafelismerő segéd a tudásdobozokhoz (szakma, kert, erdő, élővilág).
 *
 * A régi felismerés minden modulban szóeleji egyezést használt (startsWith),
 * ezért hétköznapi mondatokra is oda nem illő doboz került a promptba:
 * a „Fáradt vagyok” az asztalost hozta (fa), a „Borzasztó napom volt” a
 * borzot, a „Nagyon jó napom volt” a Nagy fakopáncsot. Ez a segéd adja az
 * egységes, szigorúbb illesztési szabályokat, amelyeket mind a négy modul
 * használ, és a teljes elsőbbségi sorrendet is egy tiszta, tesztelhető
 * függvénybe szervezi ([select]).
 *
 * Szabályok:
 * - 5 betűs vagy hosszabb kulcs: szóeleji egyezés (a magyar ragozást ez fedi).
 * - Legfeljebb 4 betűs kulcs (fa, víz, cső, csap, fal, égő, szék, őz, fűz,
 *   borz...): csak teljes szó, felsorolt ragos alak vagy felsorolt összetétel
 *   talál. A ragok közül az „at” szándékosan hiányzik (csap+at = csapat,
 *   fal+at = falat). A ragos alak ellenőrzése maradék-egyezés: a szó a
 *   kulcsból és pontosan egy ragból állhat, hosszabb szó nem talál.
 * - A fajnevek jelzője önmagában nem talál (nagy, fehér, fekete, vörös,
 *   mezei, korai, rezgő, mézgás, kislevelű, kocsányos, kocsánytalan) —
 *   lásd [nameParts]. A faj főneve talál (rigó, róka, fakopáncs).
 * - A kétértelmű tövek (hónapnevek, nyár, „mit tegyek”, találkoz-, megfog-,
 *   határoz-, viselked-) csak témaszóval együtt találnak; ezt a kapuzást az
 *   egyes modulok végzik a saját témaszó-listáikkal, ezen segéd primitívjeire
 *   építve.
 * - A szakma-dobozok kétértelmű kulcsai (fa, víz, fal, ajtó, asztal, szék,
 *   polc, fiók, bútor, lámpa, wc) csak javításra utaló szóval együtt
 *   találnak ([hasAmbiguousKey]): a „Kérek egy pohár vizet” és az „Az
 *   asztalnál vacsoráztunk” hétköznapi mondat, a „Billeg az asztal” és a
 *   „Nincs víz” viszont javítási kérdés. A veszélyes és egyértelmű kulcsok
 *   (áram, konnektor, kapcsoló, biztosíték, zárlat, égő, csap, cső,
 *   vakolat, csempe) kapu nélkül találnak továbbra is.
 * - A „nyom” és a „természet” szócsalád-egyezéssel talál ([matchesWordFamily]):
 *   a kulcs csak szóhatáron, ragos alakban szerepelhet, szó belsejében nem
 *   (nyomtató, nyomás, vérnyomás, természetesen kizárva).
 * - Kivételek (Claude PR #54-es átnézése, 2026-12-28): az „áram” kulcs
 *   szóeleji egyezéssel talál ([PREFIX_KEYS]), mert a rövidkulcs-szabály a
 *   biztonsági témát gyengítette („Áramütés ért” nem hozott villanyt);
 *   kivétel csak az áramlás/áramlat/áramvonal, amelyek nem villany-témák.
 *   A rövid kulcs hasonult -val/-vel alakja is talál (csappal, fallal,
 *   borzzal: a rag első betűje a tő utolsó betűjéhez hasonul). A „víz”
 *   felsorolt erős összetételei (vízvezeték, vízcsap, vízóra, vízszerelő,
 *   vízszivárgás) önmagukban is szakma-szavak, ezért a kétértelmű kapun
 *   kívül találnak ([hasStrongCompound]).
 */
object TopicMatch {

    /**
     * Ragok (ékezet-normalizált végződések), amelyekkel egy rövid kulcs ragos
     * alakja még találat. Az „at” szándékosan NINCS köztük.
     */
    private val RAGS = setOf(
        "t", "ot", "et", "k", "ok", "ek", "ak",
        "nak", "nek", "bol", "rol", "tol", "ra", "re",
        "ban", "ben", "ba", "be", "hoz", "hez", "ig",
        "val", "vel", "nal", "nel", "va", "ve",
        "n", "on", "en", "ni", "aban", "eben",
    )

    /** Rövid kulcsok felsorolt összetételei: az összetétel szóeleji egyezéssel talál. */
    private val COMPOUNDS = mapOf(
        "cso" to listOf("csotores", "csovezetek", "csovek", "csorep"),
        "viz" to listOf("vizvezetek", "vizszivargas", "vizes", "vizet"),
        "csap" to listOf("csaptelep"),
        "fal" to listOf("falap"),
        "fa" to listOf("faanyag"),
    )

    /**
     * Erős összetételek: önmagukban is egyértelmű szakma-szavak, ezért a
     * kétértelmű kulcs kapuja (javításra utaló szó) nélkül is találnak —
     * a „Nem jó a vízcsap” vízvezeték-kérdés javítási tő nélkül is.
     * A hétköznapi alakok (vizes, vizet) szándékosan nem szerepelnek itt:
     * azok továbbra is csak a kapuval találnak.
     */
    private val STRONG_COMPOUNDS = mapOf(
        "viz" to listOf("vizvezetek", "vizcsap", "vizora", "vizszerel", "vizszivargas"),
    )

    /**
     * Szóeleji egyezésű kulcsok és kivételeik: az „áram” a rövidkulcs-szabály
     * szerint nem találna az „áramütés” és „áramszünet” szavakra, pedig
     * biztonsági téma — a felismerése nem gyengülhet. Kivétel csak az
     * áramlás, áramlat és áramvonal: ezek nem a villany-doboz témái.
     */
    private val PREFIX_KEYS = mapOf(
        "aram" to listOf("aramlas", "aramlat", "aramvonal"),
    )

    /**
     * Rövid kulcsok külön felsorolt teljes alakjai, amelyeket a ragszabály
     * nem fed le: a „nyulat” alak az „at” rag tiltása miatt csak így találhat
     * (a nyúl rendes tárgyesete, nem a csapat/falat típusú tévesztés).
     */
    private val EXTRA_FORMS = mapOf(
        "nyul" to listOf("nyulat"),
    )

    /** Fajnevek jelzői: önmagukban sosem találnak, csak a faj főneve. */
    private val SPECIES_ADJECTIVES = setOf(
        "nagy", "feher", "fekete", "voros", "mezei", "korai", "rezgo",
        "mezgas", "kislevelu", "kocsanyos", "kocsanytalan",
    )

    /**
     * Kétértelmű szakma-kulcsok (ékezet-normalizálva): hétköznapi mondatokban
     * is előfordulnak (asztal, szék, fal, víz...), ezért önmagukban nem
     * tölthetnek dobozt — csak javításra utaló szóval együtt ([hasAmbiguousKey]).
     */
    val AMBIGUOUS_KEYS = setOf(
        "fa", "viz", "fal", "ajto", "asztal", "szek", "polc", "fiok",
        "butor", "lampa", "wc",
    )

    /**
     * Javításra utaló tövek (ékezet-normalizálva, szóeleji egyezéssel): ezek
     * valamelyike mellett a kétértelmű kulcs is szakma-kérdést jelez. A
     * „nincs”, „elment”, „jön” is elég: a „Nincs víz” és a „Nem jön víz”
     * javítási helyzet. A „ragassz” a „ragaszt” ige tárgyas ragozású alakja
     * (ragasszam) miatt szerepel külön is.
     */
    private val REPAIR_STEMS = listOf(
        "nyikorog", "csopog", "folyik", "torott", "eltor", "reped", "billeg",
        "lotyog", "javit", "szerel", "csavar", "ragaszt", "ragassz", "csiszol",
        "penesz", "beazik", "szorul", "beszorul", "cserel", "kiegett",
        "mukod", "elromlott", "rossz", "dugul", "szivarog", "keszit",
        "keszul", "pereg", "nincs", "elment", "jon",
    )

    /** Ékezet- és kisbetű-normalizálás (a TaleWorld.fold közös használata). */
    fun fold(text: String): String = TaleWorld.fold(text)

    /** A mondat szavai, ékezet-normalizálva. */
    fun words(text: String): List<String> =
        fold(text).split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }

    /**
     * Egy szó és egy kulcs egyezése: hosszú kulcsnál szóeleji egyezés,
     * rövid kulcsnál a szigorú szabály ([matchesShortKey]); a [PREFIX_KEYS]
     * kulcsainál szóeleji egyezés a felsorolt kivételek nélkül.
     */
    fun matchesKey(word: String, key: String): Boolean {
        val exceptions = PREFIX_KEYS[key]
        if (exceptions != null) {
            return word.startsWith(key) && exceptions.none { word.startsWith(it) }
        }
        return if (key.length >= 5) word.startsWith(key) else matchesShortKey(word, key)
    }

    /** Igaz, ha a mondat bármely szava talál a kulcsra. */
    fun hasKey(words: List<String>, key: String): Boolean =
        words.any { matchesKey(it, key) }

    /** Igaz, ha a mondat javításra utaló szót tartalmaz (lásd [REPAIR_STEMS]). */
    fun hasRepairContext(words: List<String>): Boolean =
        words.any { word -> REPAIR_STEMS.any { word.startsWith(it) } }

    /**
     * Kétértelmű kulcs egyezése: a kulcsnak is találnia kell, és a mondatban
     * javításra utaló szónak is szerepelnie kell. Így a „pohár vizet” és az
     * „asztalnál vacsoráztunk” nem tölt dobozt, a „Billeg az asztal” és a
     * „Nincs víz” viszont igen.
     */
    fun hasAmbiguousKey(words: List<String>, key: String): Boolean =
        hasKey(words, key) && hasRepairContext(words)

    /**
     * Rövid (legfeljebb 4 betűs) kulcs egyezése: teljes szó, felsorolt
     * összetétel szóeleje, külön felsorolt teljes alak, vagy kulcs + pontosan
     * egy rag. Így a „csapat” nem talál a „csap”-ra, a „falat” nem talál a
     * „fal”-ra, a „füzetet” nem talál a „fűz”-re.
     */
    fun matchesShortKey(word: String, key: String): Boolean {
        if (word == key) return true
        if (COMPOUNDS[key]?.any { word.startsWith(it) } == true) return true
        if (EXTRA_FORMS[key]?.contains(word) == true) return true
        // Hasonult -val/-vel: a rag első betűje a tő utolsó betűjéhez
        // hasonul (csap+val = csappal, fal+val = fallal, borz+val =
        // borzzal, szék+vel = székkel). Pontos egyezés, nem szókezdet:
        // a „borzalom” ezért nem talál a „borz”-ra.
        val last = key.lastOrNull()
        if (last != null && (word == key + last + "al" || word == key + last + "el")) return true
        if (!word.startsWith(key)) return false
        return word.substring(key.length) in RAGS
    }

    /**
     * Igaz, ha a mondat valamely szava a kulcs erős összetételével kezdődik
     * (lásd [STRONG_COMPOUNDS]): az ilyen összetétel önmagában szakma-szó,
     * ezért a kétértelmű kulcs kapuja nélkül is talál.
     */
    fun hasStrongCompound(words: List<String>, key: String): Boolean =
        STRONG_COMPOUNDS[key]?.any { compound ->
            words.any { it.startsWith(compound) }
        } == true

    /**
     * Szócsalád-egyezés bármely hosszra: a kulcs csak teljes szóként vagy
     * pontosan egy raggal toldva találhat, szó belsejében nem. Erre épül a
     * „nyom” (nyomtató, nyomás, vérnyomás kizárva) és a „természet”
     * (természetesen kizárva) felismerése.
     */
    fun matchesWordFamily(word: String, key: String): Boolean {
        if (word == key) return true
        if (!word.startsWith(key)) return false
        return word.substring(key.length) in RAGS
    }

    /** Igaz, ha a mondat bármely szava a kulcs szócsaládjába tartozik. */
    fun hasWordFamily(words: List<String>, key: String): Boolean =
        words.any { matchesWordFamily(it, key) }

    /**
     * Egy fajnév felismerő részei: a név szavai ékezet-normalizálva, a
     * jelzők és a 3 betűnél rövidebb töredékek nélkül. Ha a szűrés mindent
     * elvinne (pl. az egytagú „Őz”), a leghosszabb rész marad meg.
     */
    fun nameParts(name: String): List<String> {
        val parts = fold(name).split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
        val kept = parts.filter { it !in SPECIES_ADJECTIVES && it.length >= 3 }.distinct()
        if (kept.isNotEmpty()) return kept
        val longest = parts.maxByOrNull { it.length }
        return if (longest != null) listOf(longest) else emptyList()
    }

    /**
     * Fahatározó-kérdés: „Milyen fa ez?” / „Milyen fa az?” — három egymást
     * követő szó. Az ilyen kérdés az erdő-dobozhoz megy, a szakma elé
     * (a „Milyen fából készüljön a polc?” nem ez: ott a „fa” nem önálló szó,
     * az asztalosé marad).
     */
    fun isTreeIdQuestion(words: List<String>): Boolean {
        for (i in 0 until words.size - 2) {
            if (words[i] == "milyen" && words[i + 1] == "fa" &&
                (words[i + 2] == "ez" || words[i + 2] == "az")
            ) {
                return true
            }
        }
        return false
    }

    /** A témaválasztás eredménye: pontosan egy doboz, vagy egyik sem. */
    sealed class Selection {
        data class Tale(val tale: TaleWorld.Tale) : Selection()
        data class Trade(val box: TradeWorld.Box) : Selection()
        data class Garden(val selection: GardenWorld.Selection) : Selection()
        data class Forest(val selection: ForestWorld.Selection) : Selection()
        data class Wildlife(val selection: WildlifeWorld.Selection) : Selection()
    }

    /**
     * A teljes témasorrend egy tiszta függvényben: mese, utána a biztonsági
     * elsőbbség — a gomba és a konkrét találkozás (sérült vagy talált állat)
     * minden más doboz elé kerül —, majd a fahatározó-kérdés (erdő), szakma,
     * kert, erdő, élővilág. A biztonsági lépések csak a konkrét veszélyes
     * témát emelik előre: az általános „állat” vagy „természet” szó nem.
     * A MainActivity ezt hívja, és a választott dobozt teszi a megfelelő
     * modul pending mezőjébe egyetlen válasz erejéig.
     */
    fun select(text: String): Selection? = select(
        text,
        TaleWorld.tales,
        { n -> Random.nextInt(n) },
        TradeWorld.boxes,
        GardenWorld.garden,
        ForestWorld.forest,
        WildlifeWorld.wildlife,
    )

    /** Paraméteres változat (tesztelhető, globális állapot nélkül). */
    internal fun select(
        text: String,
        tales: List<TaleWorld.Tale>,
        pick: (Int) -> Int,
        boxes: List<TradeWorld.Box>,
        garden: GardenWorld.Garden?,
        forest: ForestWorld.Forest?,
        wildlife: WildlifeWorld.Wildlife?,
    ): Selection? {
        TaleWorld.taleFor(tales, text, pick)?.let { return Selection.Tale(it) }
        // Biztonsági elsőbbség: a gomba a szakma és a kert elé kerül — a
        // „Gombát találtam a kertben” nem kerti kérdés, és a fal mellett nőtt
        // gombáról sem a kőműves dönt.
        if (forest != null && ForestWorld.isMushroomQuestion(forest, text)) {
            ForestWorld.matchFor(forest, text)?.let { return Selection.Forest(it) }
        }
        // Biztonsági elsőbbség: a konkrét találkozás (sérült vagy talált
        // állat) is minden más doboz elé kerül — a kertben talált sérült
        // süniről a találkozási szabályok szólnak, nem a kert-doboz.
        if (wildlife != null && WildlifeWorld.isEncounter(wildlife, text)) {
            return Selection.Wildlife(WildlifeWorld.Selection(talalkozas = true))
        }
        // A „Milyen fa ez?” fahatározó az erdőé, a szakma előtt.
        if (forest != null && isTreeIdQuestion(words(text))) {
            ForestWorld.matchFor(forest, text)?.let { return Selection.Forest(it) }
        }
        TradeWorld.boxFor(boxes, text)?.let { return Selection.Trade(it) }
        if (garden != null) {
            GardenWorld.matchFor(garden, text)?.let { return Selection.Garden(it) }
        }
        if (forest != null) {
            ForestWorld.matchFor(forest, text)?.let { return Selection.Forest(it) }
        }
        if (wildlife != null) {
            WildlifeWorld.matchFor(wildlife, text)?.let { return Selection.Wildlife(it) }
        }
        return null
    }
}
