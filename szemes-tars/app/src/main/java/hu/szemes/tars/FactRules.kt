package hu.szemes.tars

import java.util.Locale

/**
 * A jegyzetek szabályalapú logikája (ellentmondás-felismerés, dedup-döntés),
 * Android-függőség nélkül, hogy JVM unit teszttel ellenőrizhető legyen.
 * A Memory osztályból kiemelve, viselkedésváltozás nélkül (2026-12-12, tesztek ág).
 * A Memory az adatbázis-műveleteket végzi, a döntéseket innen kérdezi.
 */
object FactRules {

    /** Egy új jegyzet dedup-döntése egy meglévő jegyzethez képest. */
    enum class DedupDecision { KNOWN, MERGE, NEW }

    fun norm(s: String) =
        s.lowercase(Locale.forLanguageTag("hu-HU")).replace(Regex("\\s+"), " ").trim().trimEnd('.', '!', ' ')

    // Az ismert nevek a privát import beszélőlistájából jönnek paraméterként;
    // a nyilvános kódban nincs személyes név.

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

    private val EXPLICIT_NOTE = Regex(
        "^(?:kérlek,?\\s+)?jegyezd\\s+(?:meg|fel)(?:\\s+kérlek)?\\s*[,:]?\\s*(?:azt\\s*,?\\s*)?(?:hogy\\s+)?(.{4,})$",
        RegexOption.IGNORE_CASE
    )

    /**
     * A kimondott „jegyezd meg, hogy …” kérés tartalma, vagy null, ha a mondat nem
     * ilyen kérés. A „jegyezd fel a feladataim közé …” feladatfelvétel, nem jegyzet.
     */
    fun explicitNote(text: String): String? {
        val t = text.trim()
        if (t.endsWith("?") || t.lowercase(Locale.forLanguageTag("hu-HU")).contains("feladataim közé")) return null
        return EXPLICIT_NOTE.find(t)?.groupValues?.get(1)?.trim()?.trimEnd('.', '!', ' ')?.takeIf { it.length >= 4 }
    }

    /** Egy jegyzet tartalmi szavai (kisbetűsítve, stopszó-szűrve, min. 3 betű). */
    fun contentWords(text: String): Set<String> =
        norm(text).split(Regex("[^a-záéíóöőúüű]+")).filter { it.length >= 3 && it !in STOPWORDS }.toSet()

    /** A két jegyzet ugyanarról a tárgyról szól-e (azonos ismert név vagy legalább 2 közös tartalmi szó). */
    fun sameSubject(a: String, b: String, knownNames: List<String> = emptyList()): Boolean {
        val na = norm(a)
        val nb = norm(b)
        if (knownNames.any { val n = norm(it); n.isNotBlank() && na.contains(n) && nb.contains(n) }) return true
        val common = contentWords(a).intersect(contentWords(b))
        return common.size >= 2
    }

    /** Szám + utána álló szó párok egy jegyzetből (pl. "77 éves" -> (77, "éves")). */
    fun numberPairs(text: String): List<Pair<Int, String>> {
        val out = ArrayList<Pair<Int, String>>()
        val re = Regex("(\\d+)\\s+([a-záéíóöőúüű]+)")
        for (m in re.findAll(norm(text))) {
            val n = m.groupValues[1].toIntOrNull() ?: continue
            out += n to m.groupValues[2]
        }
        return out
    }

    /** Életkor-ellentmondás? Ha az új életkor kisebb a réginél: igen. Ha nagyobb: nem (az idő telt el). */
    fun ageConflict(oldText: String, newText: String): Boolean? {
        val oldAge = numberPairs(oldText).firstOrNull { it.second == "éves" }?.first
        val newAge = numberPairs(newText).firstOrNull { it.second == "éves" }?.first
        if (oldAge == null || newAge == null || oldAge == newAge) return null
        return newAge < oldAge
    }

    /** Két jegyzet ellentmond-e egymásnak (csak egyértelmű, szabályalapú esetekben jelez). */
    fun conflictsWith(oldText: String, newText: String, knownNames: List<String> = emptyList()): Boolean {
        if (!sameSubject(oldText, newText, knownNames)) return false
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
    fun pairKey(a: String, b: String): String {
        val x = norm(a)
        val y = norm(b)
        return if (x <= y) "$x|$y" else "$y|$x"
    }

    /**
     * Dedup-döntés egy meglévő és egy új jegyzet között:
     * KNOWN = már tudjuk (pontos egyezés, vagy az új a régi részszövege) — csak időbélyeg frissül;
     * MERGE = a régi az új részszövege (pontosított változat) — összevonás, az új szöveg marad;
     * NEW = független jegyzet — új beszúrás.
     * A 8 karakternél rövidebb részszöveg nem von össze (téves egyezés ellen).
     */
    fun dedupDecision(existing: String, newFact: String): DedupDecision {
        val e = norm(existing)
        val n = norm(newFact)
        if (e == n || (n.length >= 8 && e.contains(n))) return DedupDecision.KNOWN
        if (e.length >= 8 && n.contains(e)) return DedupDecision.MERGE
        return DedupDecision.NEW
    }
}
