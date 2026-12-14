package hu.szemes.tars

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * A társ beprogramozott tudásbázisa a gazda életéről (emlékek, képek, baráti kör, szokások,
 * hobbi, munkahely, tervek, célok) és a társ saját, kitalált történeteiről
 * (sajat_tortenetek). Az assets/knowledge.json adja; ha a telefon app-tárhelyén
 * (files/knowledge.json) van ilyen fájl, az felülírja. Hibás vagy hiányzó fájlnál üres
 * tudásbázis él, az app nem akad el. A sablon-bejegyzések ("…" értékű mezők) nem kerülnek
 * a promptba: a társ nem hivatkozik rájuk tényként. A saját történetek külön mondatban,
 * kitaláltként szerepelnek a promptban, hogy a társ ne keverje őket valós tényekkel.
 */
object Knowledge {
    private const val FILE = "knowledge.json"
    private const val MAX_CHARS = 3500

    /** A valós kategóriák prompt-kerete. */
    private const val REAL_MAX_CHARS = 2000

    /** A saját történetek prompt-kerete (címek + első mondatok). */
    private const val STORY_MAX_CHARS = 1500

    /** A saját történetek kategóriájának kulcsa. */
    private const val STORY_KEY = "sajat_tortenetek"

    /** A történetek "mod" mezőjének érvényes értékei; más érték "jatekos"-ra normalizálódik. */
    private val VALID_MODS = setOf("jatekos", "bolcs", "vagany")

    /** Kategória-kulcs -> magyar cím, a promptban is ebben a sorrendben. A saját történetek
     *  a lista végén szerepelnek, mert a vágás a végéről történik: a valós tények fontosabbak. */
    private val CATEGORIES = listOf(
        "emlekek" to "Emlékek",
        "kepek" to "Képek",
        "barati_kor" to "Baráti kör",
        "szokasok" to "Szokások",
        "hobbi" to "Hobbi",
        "munkahely" to "Munkahely",
        "tervek" to "Tervek",
        "celok" to "Célok",
        STORY_KEY to "Saját történetek",
    )

    /** Kategória-kulcs -> bejegyzések; egy bejegyzés a mezőnevek -> értékek térképe. */
    @Volatile
    var current: Map<String, List<Map<String, String>>> = emptyMap()
        private set

    @Volatile
    var version: String = "1.0"
        private set

    @Volatile
    var privateData: PrivateKnowledge.Data = PrivateKnowledge.Data()
        private set

    @Volatile
    var privateEnabled: Boolean = true

    @Volatile
    var privateOmitted: Int = 0
        private set

    /** Emberenkénti szerep-jegyzetek (csak telefonon); kulcs a normalizált beszélőnév. */
    @Volatile
    var roleNotes: Map<String, RoleNote> = emptyMap()
        private set

    @Volatile
    var roleNotesEnabled: Boolean = Settings.DEFAULT_ROLE_NOTES

    /** Igaz, ha a jegyzetfájl sérült volt (tartalom nélkül jelezve a felületen). */
    @Volatile
    var roleNotesError: Boolean = false
        private set

    /** Feltérképezés állapota: függő javaslatok, elvetett ujjlenyomatok, utolsó elemzés napja. */
    @Volatile
    var roleMappingStore: RoleMapping.Store = RoleMapping.Store()
        private set

    @Volatile
    var roleMappingEnabled: Boolean = false

    val speakers: List<Speaker>
        get() = if (privateEnabled && privateData.speakers.isNotEmpty()) privateData.speakers
            else listOf(Speaker.OWNER, Speaker.GUEST)

    fun init(context: Context) {
        val app = context.applicationContext
        try {
            val text = app.assets.open(FILE).bufferedReader().use { it.readText() }
            current = parse(text)
            version = JSONObject(text).optString("knowledge_version", version)
            DiagLog.add("tudásbázis betöltve (beépített), v$version, ${entryCount()} bejegyzés")
        } catch (e: Exception) {
            current = emptyMap()
            DiagLog.add("tudásbázis: üres (" + (e.message ?: e.javaClass.simpleName).take(80) + ")")
        }
        privateEnabled = Settings(app).privateKnowledge
        reloadPrivate(app)
        roleNotesEnabled = Settings(app).roleNotes
        reloadRoleNotes(app)
        roleMappingEnabled = Settings(app).roleMapping
        reloadRoleMapping(app)
    }

    fun reloadPrivate(context: Context) {
        val f = File(context.applicationContext.filesDir, PrivateKnowledge.FILE)
        privateData = if (f.exists()) {
            when (val r = PrivateKnowledge.validate(f.readText())) {
                is PrivateKnowledge.Result.Ok -> r.data
                is PrivateKnowledge.Result.Error -> PrivateKnowledge.Data()
            }
        } else PrivateKnowledge.Data()
        DiagLog.add("privát emlékek: ${privateData.entryCount} bejegyzés, ${privateData.speakers.size} beszélő")
    }

    /** Import ellenőrzéssel és atomi írással. Hibaüzenetet ad vissza, null = siker. */
    fun importPrivate(context: Context, text: String): String? {
        val data = when (val r = PrivateKnowledge.validate(text)) {
            is PrivateKnowledge.Result.Error -> return r.message
            is PrivateKnowledge.Result.Ok -> r.data
        }
        val dir = context.applicationContext.filesDir
        val tmp = File(dir, PrivateKnowledge.FILE + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(File(dir, PrivateKnowledge.FILE))) {
            tmp.delete()
            return "A privát fájl mentése nem sikerült."
        }
        privateData = data
        DiagLog.add("privát emlékek importálva: ${data.entryCount} bejegyzés")
        return null
    }

    fun deletePrivate(context: Context) {
        File(context.applicationContext.filesDir, PrivateKnowledge.FILE).delete()
        privateData = PrivateKnowledge.Data()
        DiagLog.add("privát emlékek törölve")
    }

    fun reloadRoleNotes(context: Context) {
        val f = File(context.applicationContext.filesDir, RoleNotes.FILE)
        if (f.exists()) {
            val (notes, error) = try {
                RoleNotes.parse(f.readText())
            } catch (_: Exception) {
                emptyMap<String, RoleNote>() to true
            }
            roleNotes = notes
            roleNotesError = error
        } else {
            roleNotes = emptyMap()
            roleNotesError = false
        }
        DiagLog.add("szerep-jegyzetek: ${roleNotes.size} beszélőhöz")
    }

    /**
     * Egy beszélő jegyzetének mentése atomi írással; üres jegyzet törli a
     * meglévőt. Hibaüzenetet ad vissza, null = siker. Naplóba csak darabszám.
     */
    fun saveRoleNote(context: Context, speakerName: String, note: RoleNote): String? {
        val updated = LinkedHashMap(roleNotes)
        val clean = RoleNotes.normalized(note)
        if (clean == null) updated.remove(RoleNotes.key(speakerName))
        else updated[RoleNotes.key(speakerName)] = clean
        val dir = context.applicationContext.filesDir
        val tmp = File(dir, RoleNotes.FILE + ".tmp")
        return try {
            tmp.writeText(RoleNotes.serialize(updated))
            if (!tmp.renameTo(File(dir, RoleNotes.FILE))) {
                tmp.delete()
                "A szerep-jegyzet mentése nem sikerült."
            } else {
                roleNotes = updated
                roleNotesError = false
                DiagLog.add("szerep-jegyzetek mentve: ${roleNotes.size} beszélőhöz")
                null
            }
        } catch (_: Exception) {
            tmp.delete()
            "A szerep-jegyzet mentése nem sikerült."
        }
    }

    fun reloadRoleMapping(context: Context) {
        val f = File(context.applicationContext.filesDir, RoleMapping.FILE)
        roleMappingStore = if (f.exists()) {
            try {
                RoleMapping.parseStore(f.readText()).first
            } catch (_: Exception) {
                RoleMapping.Store()
            }
        } else RoleMapping.Store()
        DiagLog.add("szerep-javaslatok: ${roleMappingStore.pending.size} beszélőhöz függőben")
    }

    /** Feltérképezés állapotának mentése atomi írással; naplóba csak darabszám. */
    private fun saveRoleMappingStore(context: Context, store: RoleMapping.Store): Boolean {
        val dir = context.applicationContext.filesDir
        val tmp = File(dir, RoleMapping.FILE + ".tmp")
        return try {
            tmp.writeText(RoleMapping.serializeStore(store))
            if (!tmp.renameTo(File(dir, RoleMapping.FILE))) {
                tmp.delete()
                false
            } else {
                roleMappingStore = store
                DiagLog.add("szerep-javaslatok mentve: ${store.pending.size} beszélőhöz függőben")
                true
            }
        } catch (_: Exception) {
            tmp.delete()
            false
        }
    }

    /**
     * Elemzés eredményének tárolása függő javaslatként, a napi korlát
     * jelölésével. Jóváhagyás nélkül semmi nem íródik a jegyzetbe.
     * Visszaadja a függő mezők számát (0 = nem volt erős jel).
     */
    fun storeRoleSuggestion(
        context: Context,
        speakerName: String,
        suggestion: RoleMapping.Suggestion?,
        today: String,
    ): Int {
        val key = RoleNotes.key(speakerName)
        val store = roleMappingStore
        val filtered = suggestion?.let {
            RoleMapping.filtered(it, roleNotes[key], store.rejected[key].orEmpty())
        }
        val pending = LinkedHashMap(store.pending)
        if (filtered != null) pending[key] = filtered
        val updated = store.copy(
            pending = pending,
            lastDay = store.lastDay + (key to today),
        )
        return if (saveRoleMappingStore(context, updated)) filtered?.fields?.size ?: 0 else 0
    }

    /**
     * Függő javaslat egy mezőjének elfogadása (szerkesztett értékkel is):
     * beírja a jegyzetbe, a mező kikerül a függő javaslatból.
     * Hibaüzenetet ad vissza, null = siker.
     */
    fun acceptRoleSuggestionField(
        context: Context,
        speakerName: String,
        field: RoleMapping.Field,
        value: String,
    ): String? {
        val key = RoleNotes.key(speakerName)
        val note = RoleMapping.applyField(roleNotes[key], field, value)
        val err = saveRoleNote(context, speakerName, note)
        if (err != null) return err
        val store = roleMappingStore
        val pending = LinkedHashMap(store.pending)
        val rest = pending[key]?.fields?.minus(field).orEmpty()
        if (rest.isEmpty()) pending.remove(key) else pending[key] = RoleMapping.Suggestion(rest)
        saveRoleMappingStore(context, store.copy(pending = pending))
        return null
    }

    /** Függő javaslat egy mezőjének elvetése: ujjlenyomata megmarad, nem tér vissza. */
    fun rejectRoleSuggestionField(
        context: Context,
        speakerName: String,
        field: RoleMapping.Field,
    ) {
        val key = RoleNotes.key(speakerName)
        val store = roleMappingStore
        val value = store.pending[key]?.fields?.get(field) ?: return
        val pending = LinkedHashMap(store.pending)
        val rest = pending[key]?.fields?.minus(field).orEmpty()
        if (rest.isEmpty()) pending.remove(key) else pending[key] = RoleMapping.Suggestion(rest)
        val rejected = LinkedHashMap(store.rejected)
        rejected[key] = rejected[key].orEmpty() + RoleMapping.fingerprint(field, value)
        saveRoleMappingStore(context, store.copy(pending = pending, rejected = rejected))
    }

    /** A szerep-jegyzet mondata az aktuális beszélőhöz (főkapcsolóval). */
    fun rolePrompt(speaker: Speaker): String =
        RoleNotes.promptText(speaker.name, roleNotes, roleNotesEnabled)

    /** A nem üres bejegyzések száma (naplózáshoz, személyes adat nélkül). */
    fun entryCount(): Int {
        return current.values.sumOf { it.size }
    }

    /**
     * Ha a válasz egy saját történetet mesél el, a történet "mod" mezője.
     * A történet címének előfordulását keressük a szövegben (a címek egyediek);
     * ha a modell a címet nem írja ki szó szerint, null-t adunk, és a hangkarakter
     * a válasz hangulatából dől el.
     */
    fun storyModFor(text: String): String? = storyModFor(current, text)

    /** Paraméteres változat (tesztelhető, globális állapot nélkül). */
    internal fun storyModFor(entries: Map<String, List<Map<String, String>>>, text: String): String? {
        val stories = entries[STORY_KEY] ?: return null
        val lower = text.lowercase(Locale.forLanguageTag("hu-HU"))
        for (entry in stories) {
            val title = entry["cim"].orEmpty()
            if (title.length < 4) continue
            if (lower.contains(title.lowercase(Locale.forLanguageTag("hu-HU")))) return entry["mod"]
        }
        return null
    }

    internal fun parse(text: String): Map<String, List<Map<String, String>>> {
        val o = JSONObject(text)
        val out = LinkedHashMap<String, List<Map<String, String>>>()
        for ((key, _) in CATEGORIES) {
            val arr = o.optJSONArray(key) ?: continue
            val entries = ArrayList<Map<String, String>>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val fields = LinkedHashMap<String, String>()
                val names = obj.keys()
                while (names.hasNext()) {
                    val name = names.next()
                    var value = obj.optString(name, "").trim()
                    if (value.isNotBlank() && value != "…") {
                        if (key == STORY_KEY && name == "mod" && value !in VALID_MODS) value = "jatekos"
                        fields[name] = value
                    }
                }
                if (fields.isNotEmpty()) entries.add(fields)
            }
            if (entries.isNotEmpty()) out[key] = entries
        }
        return out
    }

    /**
     * A tudásbázis a rendszerüzenetbe: egy külön mondat a memória mellé.
     * Üres bázisnál üres szöveget ad vissza, hogy ne zavarja a promptot.
     * A valós kategóriák egy mondatban szerepelnek; a társ saját történetei külön,
     * kitaláltként megjelölt mondatban, csak címmel és az első mondattal (a teljes
     * történet a knowledge.json-ben lakik, a társ a váz alapján, a saját szavaival mesél).
     */
    fun promptText(): String = promptText(current, if (privateEnabled) privateData.entries else emptyMap())

    /** Paraméteres változat (tesztelhető, globális állapot nélkül). */
    internal fun promptText(entries: Map<String, List<Map<String, String>>>, private: Map<String, List<Map<String, String>>> = emptyMap()): String {
        var storyPart: String? = null
        for ((key, title) in CATEGORIES) {
            val entries = entries[key] ?: continue
            if (entries.isEmpty()) continue
            if (key == STORY_KEY) {
                val rendered = entries.mapNotNull { entry ->
                    val cim = entry["cim"].orEmpty()
                    val first = firstSentence(entry["tortenet"].orEmpty())
                    when {
                        cim.isNotBlank() && first.isNotBlank() -> "$cim: $first"
                        first.isNotBlank() -> first
                        else -> null
                    }
                }
                if (rendered.isNotEmpty()) {
                    // A renderelt első mondatok ponttal végződnek, ezért a záró pont előtt
                    // a felesleges pontokat levágjuk, hogy ne legyen ".." a mondat végén.
                    val joined = ("A társ saját, kitalált történetei (ezek nem valós események): " +
                        rendered.joinToString("; ")).trimEnd('.') + "."
                    storyPart = joined.take(STORY_MAX_CHARS)
                }
                continue
            }
        }
        val (realText, omitted) = PrivateKnowledge.realPrompt(entries, private, REAL_MAX_CHARS)
        privateOmitted = omitted
        if (realText.isEmpty() && storyPart == null) return ""
        val text = listOf(realText, storyPart).filter { !it.isNullOrBlank() }.joinToString(" ")
        return (" " + text).take(MAX_CHARS + 1)
    }

    /** Egy szöveg első mondata (az első mondatvégi írásjelig). */
    private fun firstSentence(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ""
        val end = trimmed.indexOfFirst { it == '.' || it == '!' || it == '?' }
        return if (end < 0) trimmed else trimmed.substring(0, end + 1)
    }
}

