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
        "szeretem" to "utálom", "szeretek" to "utálok",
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
        "jár", "játszik", "olvas", "főz", "vezet", "tanul", "alszik", "fut", "úszik",
        "szeretem", "szeretek", "dohányzom", "iszom", "eszem", "dolgozom", "tudok", "lakom",
        "járok", "játszom", "olvasok", "főzök", "vezetek", "tanulok", "alszom", "futok", "úszom"
    )

    /** Tagadószavak: ha két jegyzet csak ezekben tér el, az ellentmondás, nem ismétlés. */
    private val NEGATIONS = setOf("nem", "ne", "soha", "sosem", "nincs")

    /** Kedvelést kifejező szavak: ezeknél a tárgy dönti el, hogy ugyanarról van-e szó. */
    private val LIKE_WORDS = setOf("szereti", "szeret", "szeretem", "szeretek", "utálja", "utál", "utálom", "utálok")

    /** Mértékszavak: két külön dologról is mondhatunk „3 éve” és „30 éve” adatot. */
    private val MEASURE_WORDS = setOf(
        "éve", "évig", "évet", "hónapja", "hónapig", "hónapot", "hete", "hétig", "hetet", "napja", "napig", "napot", "nap",
        "óra", "órát", "órája", "órakor", "perc", "percet", "perce", "kilométer", "kilométert", "forint", "forintot"
    )

    /** Személyt vagy gyakoriságot jelölő szavak: ezek közössége még nem jelent azonos tárgyat. */
    private val NEUTRAL_WORDS = setOf(
        "felhasználó", "felhasználónak", "gazda", "gazdának", "naponta", "hetente", "havonta", "évente"
    )

    private fun wordList(text: String): List<String> =
        norm(text).split(Regex("[^0-9a-záéíóöőúüű]+")).filter { it.isNotBlank() }

    private fun negationCount(text: String): Int = wordList(text).count { it in NEGATIONS }

    /** A jegyzet szavai tagadás nélkül, rendezve: a szórend nem számít („ne válaszolj röviden”). */
    private fun withoutNegation(text: String): List<String> = wordList(text).filter { it !in NEGATIONS }.sorted()

    /**
     * Egész szavas tartalmazás, azonos tagadással. A „nem szeretem a kávét” nem
     * tartalmazza a „szeretem a kávét” állítást, a „16 órát” pedig a „6 órát”-ot.
     */
    private fun containsNote(longer: String, shorter: String): Boolean {
        if (negationCount(longer) != negationCount(shorter)) return false
        val l = " " + wordList(longer).joinToString(" ") + " "
        val s = " " + wordList(shorter).joinToString(" ") + " "
        return l.contains(s)
    }

    /** Azonos szótő ékezet nélkül: az egyik a másik eleje, vagy legalább 5 közös kezdőbetű. */
    private fun sameStem(a: String, b: String): Boolean {
        val x = TaleWorld.fold(a)
        val y = TaleWorld.fold(b)
        return x.startsWith(y) || y.startsWith(x) || x.commonPrefixWith(y).length >= 5
    }

    /**
     * Ugyanarra a dologra vonatkozik-e két állítás a személyen túl: „Péter szereti a
     * kávét” és „Péter nem szereti a halat” nem ellentmondás. Ha valamelyikben nincs
     * tárgy („Péter dohányzik”), az azonos ige dönt. [verbsCount] esetén az ige is
     * tárgynak számít (mértékeknél: „8 órát dolgozom” és „2 órát edzek” külön dolog).
     */
    private fun sameObject(a: String, b: String, knownNames: List<String>, verbsCount: Boolean): Boolean {
        val names = knownNames.flatMap { wordList(it) }.filter { it.length >= 3 }
        fun objects(text: String) = contentWords(text).filter { w ->
            w !in NEUTRAL_WORDS && w !in MEASURE_WORDS && w !in NEGATIONS &&
                (verbsCount || (w !in VERB_STEMS && w !in LIKE_WORDS)) && names.none { w.startsWith(it) }
        }
        val oa = objects(a)
        val ob = objects(b)
        if (oa.isEmpty() || ob.isEmpty()) return true
        return oa.any { x -> ob.any { y -> sameStem(x, y) } }
    }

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

    /* ---------- a mentési biztosíték döntései (D lépés, PR #57 javítókör) ---------- */

    /**
     * A biztosíték által mentett jegyzet szövege: nem-gazda beszélőnél a
     * jegyzet elé a beszélő neve kerül („Anna mondta: …”), ahogy az agy is
     * menti más szavait — különben a más jegyzete a gazdáé lenne. A gazda
     * jegyzete előtag nélkül marad (Claude PR #57-es átnézése, 1. pont).
     */
    fun notedFactText(note: String, speakerName: String, speakerIsOwner: Boolean): String =
        if (speakerIsOwner) note else "$speakerName mondta: $note"

    /* ---------- beszélő szerinti jegyzetek (0.3 terv, 4. lépés) ---------- */

    private val SAID_PREFIX = Regex("^([\\p{L}]+(?: [\\p{L}]+){0,2}) mondta:\\s*(.+)$", RegexOption.IGNORE_CASE)

    /**
     * A „Név mondta: …” előtag szétbontása beszélőre és tartalomra.
     * Előtag nélkül (null, az eredeti szöveg) a jegyzet a gazdáé.
     */
    fun speakerSplit(text: String): Pair<String?, String> {
        val m = SAID_PREFIX.find(text.trim()) ?: return null to text
        val content = m.groupValues[2].trim()
        if (content.isBlank()) return null to text
        return m.groupValues[1].trim() to content
    }

    /** Két jegyzet ugyanattól a beszélőtől van-e (az előtag nélküli a gazdáé). */
    fun sameSpeaker(a: String?, b: String?): Boolean =
        if (a == null || b == null) a == null && b == null else norm(a) == norm(b)

    /** Az első szó a beszélő neve-e (legfeljebb rövid raggal: „Annának”). */
    private fun startsWithName(firstWord: String, speakerName: String): Boolean {
        val name = wordList(speakerName).firstOrNull() ?: return false
        val a = TaleWorld.fold(firstWord)
        val b = TaleWorld.fold(name)
        if (a == b) return true
        val (longer, shorter) = if (a.length >= b.length) a to b else b to a
        return longer.startsWith(shorter) && shorter.length >= 3 && longer.length - shorter.length <= 3
    }

    /**
     * Egy mentendő jegyzet szövege beszélő szerint: nem-gazda beszélőnél a
     * jegyzet a „Név mondta:” előtagot kapja — kivéve, ha már előtagos, vagy
     * már a beszélő nevével kezdődik („Anna szereti a halat”). A gazda
     * jegyzete előtag nélkül marad. Az agy remember_fact hívására és a
     * mentési biztosítékra is ez vonatkozik (0.3 terv, 4. lépés).
     */
    fun factTextForSpeaker(fact: String, speakerName: String, speakerIsOwner: Boolean): String {
        if (speakerIsOwner) return fact
        if (speakerSplit(fact).first != null) return fact
        val first = wordList(fact).firstOrNull() ?: return fact
        if (startsWithName(first, speakerName)) return fact
        return "$speakerName mondta: $fact"
    }

    /**
     * Egy eszközhívás eredménye mentésnek számít-e a biztosíték
     * számlálójában. Az add_task csak „Felvettem” kezdetű eredménynél mentett
     * tényleg: a „feladatkövetés ki van kapcsolva” és a „Nem tudtam
     * értelmezni a határidőt” válasz nem „Hiba”-kezdetű, mégis kudarc — a
     * régi szabály ezeket is mentésnek számolta, így a biztosíték tévesen
     * hallgatott (Claude PR #57-es átnézése, 4. pont).
     */
    fun countsAsSave(tool: String, result: String): Boolean {
        if (result.startsWith("Hiba")) return false
        return when (tool) {
            "remember_fact", "add_event" -> true
            "add_task" -> result.startsWith("Felvettem")
            else -> false
        }
    }

    /** Egy jegyzet tartalmi szavai (kisbetűsítve, stopszó-szűrve, min. 3 betű). */
    fun contentWords(text: String): Set<String> =
        norm(text).split(Regex("[^a-záéíóöőúüű]+")).filter { it.length >= 3 && it !in STOPWORDS }.toSet()

    /* ---------- kiválasztás törléshez / készre jelöléshez (C lépés) ---------- */

    /** Ennél több találatnál semmi nem törlődik és nem lesz kész, a társ visszakérdez. */
    const val MAX_PICK = 3

    /** Szavak, amelyek önmagukban nem mondják meg, melyik jegyzetről vagy feladatról van szó (ékezet nélkül). */
    private val GENERAL_WORDS = setOf(
        "minden", "mindent", "mindet", "mindegyik", "mindegyiket", "osszes", "osszeset", "valami", "valamit", "dolog", "dolgot",
        "jegyzet", "jegyzetet", "jegyzetek", "jegyzeteket", "feladat", "feladatot", "feladatok", "feladatokat",
        "emlek", "emleket", "emlekek", "emlekeket", "rolam", "ezeket", "azokat", "ma", "tegnap"
    )

    private val STOPWORDS_FOLDED = STOPWORDS.map { TopicMatch.fold(it) }.toSet()

    /** Egy törlési vagy készre jelölési kérés eredménye. */
    sealed class Pick<out T> {
        /** A kérésben nincs használható szó („mindent”): vissza kell kérdezni. */
        object TooGeneral : Pick<Nothing>()

        /** Túl sok találat: egyik sem módosul, vissza kell kérdezni. */
        data class TooMany<out T>(val items: List<T>) : Pick<T>()

        /** A kiválasztott elemek (lehet üres). */
        data class Hits<out T>(val items: List<T>) : Pick<T>()
    }

    /** A kérés használható szavai ékezet nélkül; csupa szám önmagában nem elég. */
    private fun pickWords(about: String): List<String> {
        val words = TopicMatch.words(about).filter { it !in STOPWORDS_FOLDED && it !in GENERAL_WORDS && (it.length >= 2 || it[0].isDigit()) }
        return if (words.all { w -> w.all { c -> c.isDigit() } }) emptyList() else words
    }

    /** Túl általános-e a kérés (nincs benne használható szó)? */
    fun isTooGeneral(about: String): Boolean = pickWords(about).isEmpty()

    /** Két kérés ugyanarra a témára vonatkozik-e (van közös használható szavuk)? */
    fun samePickTopic(a: String, b: String): Boolean {
        val wa = pickWords(a)
        val wb = pickWords(b)
        return wa.any { x -> wb.any { y -> pickWordMatches(x, y) || pickWordMatches(y, x) } }
    }

    /**
     * Két kérés szigorúan ugyanarra a témára vonatkozik-e: minden használható
     * szavuknak meg kell egyeznie, legfeljebb ragban térhetnek el
     * ([TopicMatch.matchesWordFamily]). A „kávéfőző” nem a „kávé” ragos
     * alakja, és a „reggeli kávé” sem csak a „kávé”: a „mindet” kapu ezekre
     * nem nyílik, a „kávét” viszont igen. A laza [samePickTopic] szóeleji
     * egyezése itt túl engedékeny volt (Claude PR #57-es átnézése, 2. pont).
     */
    fun samePickTopicStrict(a: String, b: String): Boolean {
        val wa = pickWords(a)
        val wb = pickWords(b)
        if (wa.isEmpty() || wb.isEmpty()) return false
        fun family(x: String, y: String) =
            TopicMatch.matchesWordFamily(x, y) || TopicMatch.matchesWordFamily(y, x)
        return wa.all { x -> wb.any { y -> family(x, y) } } &&
            wb.all { y -> wa.any { x -> family(x, y) } }
    }

    /**
     * Egy kért szó és egy szövegbeli szó egyezése: szóeleji, bármelyik irányban ragozva
     * („kávét” – „kávé”). Két betűnél és számnál csak a teljes szó számít, három betűnél
     * legfeljebb három betűs toldás („kar” nem „karácsony”).
     */
    private fun pickWordMatches(word: String, wanted: String): Boolean {
        if (word == wanted) return true
        if (wanted.length < 3 || wanted[0].isDigit()) return false
        if (word.startsWith(wanted)) return wanted.length >= 4 || word.length - wanted.length <= 3
        return word.length >= 3 && wanted.startsWith(word) && wanted.length - word.length <= 4
    }

    /**
     * Melyik elemekre vonatkozik a kérés. Sorrend: pontosan ez a szöveg; ez a több szavas
     * kifejezés szerepel benne azonos tagadással; végül minden kért szó szóeleji egyezése
     * (tagadott kérésnél csak tagadott elem). A korábbi részszöveg-keresésnél a kulcsszó
     * szó belsejében is talált, és bármennyi elem egyszerre törlődött.
     */
    fun <T> pickFor(items: List<T>, about: String, text: (T) -> String): Pick<T> {
        val exact = items.filter { norm(about).isNotEmpty() && norm(text(it)) == norm(about) }
        if (exact.isNotEmpty()) return Pick.Hits(exact)
        val wanted = pickWords(about)
        if (wanted.isEmpty()) return Pick.TooGeneral
        val phrase = if (wanted.size >= 2) items.filter { containsNote(text(it), about) } else emptyList()
        val hits = phrase.ifEmpty {
            items.filter { item ->
                val words = TopicMatch.words(text(item))
                (negationCount(about) == 0 || negationCount(text(item)) > 0) &&
                    wanted.all { w -> words.any { pickWordMatches(it, w) } }
            }
        }
        return if (hits.size > MAX_PICK) Pick.TooMany(hits) else Pick.Hits(hits)
    }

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

    /**
     * Két első személyű kedvelés-jegyzet („szeretem a halat” és „utálom a halat”): itt a
     * beszélő azonos, ezért a közös tárgy önmagában is elég, nem kell két közös szó.
     */
    private fun firstPersonLikes(a: String, b: String): Boolean {
        val firstPerson = setOf("szeretem", "szeretek", "utálom", "utálok")
        val wa = contentWords(a)
        val wb = contentWords(b)
        return wa.any { it in firstPerson } && wb.any { it in firstPerson } &&
            (wa - firstPerson).any { x -> (wb - firstPerson).any { y -> sameStem(x, y) } }
    }

    /** Egy „kedvenc” jegyzet részei: kié, micsoda (szín, étel…), és mi az. */
    private data class Favorite(val owner: Set<String>, val thing: String, val value: Set<String>)

    /**
     * „Anna kedvenc étele a dödöle” → Anna, étele, dödöle. Az első személyű fordított
     * szórendet is érti („A kék a kedvenc színem”); ami nem egyértelmű, arra null.
     */
    private fun favorite(text: String): Favorite? {
        val words = wordList(text)
        val i = words.indexOf("kedvenc")
        if (i < 0 || i == words.lastIndex || words.any { it in NEGATIONS }) return null
        fun content(list: List<String>) = list.filter { it !in STOPWORDS && it !in NEUTRAL_WORDS }.toSet()
        val thing = words[i + 1]
        val before = content(words.take(i))
        val after = content(words.drop(i + 2))
        return when {
            after.isNotEmpty() -> Favorite(before, thing, after)
            before.isNotEmpty() && thing.endsWith("m") -> Favorite(emptySet(), thing, before)
            else -> null
        }
    }

    /** Ugyanannak ugyanaz a kedvence két különböző értékkel; ha az egyik csak bővebb, az nem ellentmondás. */
    private fun favoriteConflict(a: String, b: String): Boolean {
        val x = favorite(a) ?: return false
        val y = favorite(b) ?: return false
        return x.owner == y.owner && x.thing == y.thing && !x.value.containsAll(y.value) && !y.value.containsAll(x.value)
    }

    /**
     * Két jegyzet ellentmond-e egymásnak (csak egyértelmű, szabályalapú
     * esetekben jelez). Eltérő beszélők jegyzetei sosem mondanak ellent
     * egymásnak: Anna véleménye nem ütközhet a gazdáéval. Azonos beszélőnél
     * a szabályok a tartalomra (előtag nélkül) futnak (0.3 terv, 4. lépés).
     */
    fun conflictsWith(oldText: String, newText: String, knownNames: List<String> = emptyList()): Boolean {
        val (oldSpeaker, oldContent) = speakerSplit(oldText)
        val (newSpeaker, newContent) = speakerSplit(newText)
        if (!sameSpeaker(oldSpeaker, newSpeaker)) return false
        return conflictsOnContent(oldContent, newContent, knownNames)
    }

    /** Az ellentmondás-szabályok magja, azonos beszélő tartalmaira. */
    private fun conflictsOnContent(oldText: String, newText: String, knownNames: List<String>): Boolean {
        if (!sameSubject(oldText, newText, knownNames) && !firstPersonLikes(oldText, newText)) return false
        val oldN = norm(oldText)
        val newN = norm(newText)
        // A dedup-szabályok alá eső esetek nem ellentmondások.
        if (oldN == newN || (newN.length >= 8 && containsNote(oldN, newN)) || (oldN.length >= 8 && containsNote(newN, oldN))) return false
        // Ugyanaz a mondat, csak az egyik tagadva: mindig ellentmondás.
        if (negationCount(oldN) != negationCount(newN) && withoutNegation(oldN) == withoutNegation(newN)) return true
        // Megváltozott kedvenc: „a kedvenc színem a kék” után „a kedvenc színem a zöld”.
        if (favoriteConflict(oldText, newText)) return true
        // Életkor: külön szabály (kisebb = ellentmondás, nagyobb = csendes frissítés).
        ageConflict(oldText, newText)?.let { return it }
        // Szám-ellentmondás ugyanannál a szónál (pl. "2 kutyája" vs "1 kutyája").
        val oldNums = numberPairs(oldText)
        val newNums = numberPairs(newText)
        for ((n1, w1) in oldNums) {
            for ((n2, w2) in newNums) {
                if (w1 == w2 && n1 != n2 &&
                    (w1 !in MEASURE_WORDS || sameObject(oldText, newText, knownNames, verbsCount = true))
                ) return true
            }
        }
        // Tagadás: ugyanaz az ige egyszer állítva, egyszer tagadva, ugyanarról a dologról.
        val sameObject = sameObject(oldText, newText, knownNames, verbsCount = false)
        for (stem in VERB_STEMS) {
            val oldNeg = oldN.contains("nem $stem") || oldN.contains("soha $stem") || oldN.contains("nincs $stem")
            val newNeg = newN.contains("nem $stem") || newN.contains("soha $stem") || newN.contains("nincs $stem")
            val oldPos = Regex("(^|[^a-záéíóöőúüű])$stem([^a-záéíóöőúüű]|$)").containsMatchIn(oldN) && !oldNeg
            val newPos = Regex("(^|[^a-záéíóöőúüű])$stem([^a-záéíóöőúüű]|$)").containsMatchIn(newN) && !newNeg
            if (sameObject && ((oldNeg && newPos) || (oldPos && newNeg))) return true
        }
        if ((oldN.contains("nincs") && newN.contains(" van ")) || (newN.contains("nincs") && oldN.contains(" van "))) {
            if (contentWords(oldText).intersect(contentWords(newText)).size >= 2) return true
        }
        // Antonima-párok (csak egyértelműek).
        val oldWords = contentWords(oldText)
        val newWords = contentWords(newText)
        for ((w1, w2) in ANTONYMS) {
            if (w1 in LIKE_WORDS && !sameObject) continue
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
     * A függőben lévő jegyzet és az újonnan érkezett ugyanaz-e (normalizálva)?
     * Ha igen, a függőben lévő kérdésnek függőben kell maradnia: az egyik agy
     * időtúllépése után a másik agy ugyanazt a jegyzetet küldheti újra, és az
     * nem mentődhet „mindkettő igaz” feloldásként.
     */
    fun isPendingDuplicate(pendingText: String, newText: String): Boolean =
        norm(pendingText) == norm(newText)

    /**
     * Dedup-döntés egy meglévő és egy új jegyzet között:
     * KNOWN = már tudjuk (pontos egyezés, vagy az új a régi részszövege) — csak időbélyeg frissül;
     * MERGE = a régi az új részszövege (pontosított változat) — összevonás, az új szöveg marad;
     * NEW = független jegyzet — új beszúrás.
     * A 8 karakternél rövidebb részszöveg nem von össze (téves egyezés ellen).
     * Eltérő beszélőnél a döntés mindig NEW: Anna mondata nem írhatja felül
     * a gazdáét, és a gazda mondata sem veszhet el „már ismert” okkal
     * (0.3 terv, 4. lépés — az élő hiba javítása). Azonos beszélőnél a
     * szabályok a tartalomra (előtag nélkül) futnak.
     */
    fun dedupDecision(existing: String, newFact: String): DedupDecision {
        val (eSpeaker, eContent) = speakerSplit(existing)
        val (nSpeaker, nContent) = speakerSplit(newFact)
        if (!sameSpeaker(eSpeaker, nSpeaker)) return DedupDecision.NEW
        return dedupOnContent(eContent, nContent)
    }

    /** A dedup-szabályok magja, azonos beszélő tartalmaira. */
    private fun dedupOnContent(existing: String, newFact: String): DedupDecision {
        val e = norm(existing)
        val n = norm(newFact)
        if (e == n || (n.length >= 8 && containsNote(e, n))) return DedupDecision.KNOWN
        if (e.length >= 8 && containsNote(n, e)) return DedupDecision.MERGE
        return DedupDecision.NEW
    }
}

/**
 * A „mindet” válasz elfogadása a felejtés visszakérdezése után (D lépés).
 * Tiszta állapotgép: csak akkor fogad el, ha a „több is illik” elutasítás egy
 * korábbi körben, legfeljebb két körrel ezelőtt történt, és a kérés nem túl
 * általános; elfogadni mindig az eredetileg elutasított kulcsszóval lehet.
 */
class ForgetAllGate {
    private var turn = 0
    private var refusedTurn = -1
    private var refusedAbout: String? = null

    /** Új beszélgetési kör kezdődött. */
    fun startTurn() {
        turn++
    }

    /** A társ ebben a körben „több is illik” okkal nem törölt semmit. */
    fun recordRefusal(about: String) {
        refusedTurn = turn
        refusedAbout = about
    }

    /**
     * Ha a „mindet” kérés most elfogadható: az eredetileg elutasított kulcsszó,
     * amellyel törölni kell; különben null. A túl általános („mindent”) eredeti
     * kérés sosem lehet az elfogadás alapja — „felejts el mindent” így nem
     * törölhető egyszerre —, a felhasználó „mindet” válasza viszont éppen az
     * általános szóval érkezik, ezért az elfogadható; más témájú kérésre a
     * kapu nem nyílik. A témát a szigorú [FactRules.samePickTopicStrict]
     * dönti el: a visszautasított „kávé” után a „kávéfőző” vagy a „reggeli
     * kávé” nem nyitja a kaput, csak a „kávé” szócsaládja (pl. „kávét”).
     */
    fun acceptedKeyword(requestedAbout: String): String? {
        val about = refusedAbout ?: return null
        if (FactRules.isTooGeneral(about)) return null
        if (refusedTurn == turn) return null
        if (turn - refusedTurn > 2) return null
        if (FactRules.isTooGeneral(requestedAbout)) return about
        return if (FactRules.samePickTopicStrict(requestedAbout, about)) about else null
    }

    /** Sikeres „mindet”-törlés után az elutasítás elhasználódott. */
    fun consume() {
        refusedTurn = -1
        refusedAbout = null
    }
}
