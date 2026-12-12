package hu.szemes.tars

import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

/**
 * Emberenkénti szerep-jegyzet (szerepek 2. ciklus): a társ minden beszélőhöz
 * a saját szerepét játssza, mint egy színész a színházban. A jegyzeteket
 * kézzel töltik ki a telefonon; csak az app privát tárhelyén tárolódnak,
 * nyilvános kódba, naplóba és diagnosztikába nem kerülnek (naplóba legfeljebb
 * darabszám). Használatkor az aktuális beszélő jegyzete promptként a felhős
 * agyakhoz is eljut, ezért főkapcsolóval kikapcsolható.
 *
 * A jegyzet hangnemet és témát ad, tényt nem. Az 1. ciklus szabályai
 * (ellenpont, helyzethez illő hangnem) erősebbek a jegyzetnél: a jegyzet
 * nem teheti bólogatóvá a társat, és komoly helyzetben nem kényszeríthet
 * vicces módot. A mód csak előnyben részesítés, nem kemény rögzítés.
 */
data class RoleNote(
    val mod: String = RoleNotes.MOD_AUTO,
    val hangnem: String = "",
    val erdeklodes: String = "",
    val kerulendo: String = "",
) {
    val isEmpty: Boolean
        get() = mod == RoleNotes.MOD_AUTO && hangnem.isBlank() &&
            erdeklodes.isBlank() && kerulendo.isBlank()
}

object RoleNotes {
    const val FILE = "szerep-jegyzetek.json"
    const val MOD_AUTO = "automatikus"
    const val MAX_HANGNEM = 160
    const val MAX_ERDEKLODES = 120
    const val MAX_KERULENDO = 80

    /** A jegyzet prompt-kerete karakterben, a meglévő kereteken felül. */
    const val PROMPT_MAX_CHARS = 320

    /** A mód mező érvényes értékei: a 3 mód vagy automatikus. */
    val VALID_MODS = listOf(MOD_AUTO, "jatekos", "bolcs", "vagany")

    /** Mód-kulcs -> a promptban és a felületen használt magyar név. */
    val MOD_LABELS = mapOf(
        MOD_AUTO to "automatikus",
        "jatekos" to "játékos-kíváncsi",
        "bolcs" to "bölcs-nyugodt",
        "vagany" to "vagány-humoros",
    )

    /** Kulcs a beszélő nevéből: kis-/nagybetűre és ékezetre érzéketlenül. */
    fun key(name: String): String {
        val lower = name.trim().lowercase(Locale.forLanguageTag("hu-HU"))
        return Normalizer.normalize(lower, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
    }

    /** Érvényesítés: mód csak megengedett érték, mezők a korláton belül, üres jegyzet null. */
    fun normalized(note: RoleNote): RoleNote? {
        val clean = RoleNote(
            mod = if (note.mod in VALID_MODS) note.mod else MOD_AUTO,
            hangnem = note.hangnem.trim().take(MAX_HANGNEM),
            erdeklodes = note.erdeklodes.trim().take(MAX_ERDEKLODES),
            kerulendo = note.kerulendo.trim().take(MAX_KERULENDO),
        )
        return if (clean.isEmpty) null else clean
    }

    /**
     * Jegyzetek beolvasása JSON-szövegből. Sérült fájlnál üres térkép és
     * hiba-jelzés (tartalom nélkül): a társ jegyzet nélkül működik tovább.
     */
    fun parse(text: String): Pair<Map<String, RoleNote>, Boolean> {
        val root = try { JSONObject(text) } catch (_: Exception) { return emptyMap<String, RoleNote>() to true }
        val out = LinkedHashMap<String, RoleNote>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val obj = root.optJSONObject(k) ?: continue
            val note = normalized(
                RoleNote(
                    mod = obj.optString("mod", MOD_AUTO),
                    hangnem = obj.optString("hangnem", ""),
                    erdeklodes = obj.optString("erdeklodes", ""),
                    kerulendo = obj.optString("kerulendo", ""),
                )
            ) ?: continue
            out[key(k)] = note
        }
        return out to false
    }

    /** Jegyzetek JSON-szöveggé; üres jegyzet nem tárolódik. */
    fun serialize(notes: Map<String, RoleNote>): String {
        val root = JSONObject()
        for ((k, note) in notes) {
            val clean = normalized(note) ?: continue
            root.put(k, JSONObject().apply {
                put("mod", clean.mod)
                if (clean.hangnem.isNotBlank()) put("hangnem", clean.hangnem)
                if (clean.erdeklodes.isNotBlank()) put("erdeklodes", clean.erdeklodes)
                if (clean.kerulendo.isNotBlank()) put("kerulendo", clean.kerulendo)
            })
        }
        return root.toString()
    }

    /** Az adott beszélő jegyzete, vagy null (ismeretlen beszélőnél is null). */
    fun noteFor(speakerName: String, notes: Map<String, RoleNote>): RoleNote? =
        notes[key(speakerName)]

    /**
     * A jegyzet mondata a rendszerüzenetbe: csak az aktuális beszélőé,
     * legfeljebb [PROMPT_MAX_CHARS] karakter, egész mezőkkel (szó közepén
     * nincs csonkítás). Kikapcsolt főkapcsolónál vagy jegyzet nélkül üres.
     */
    fun promptText(speakerName: String, notes: Map<String, RoleNote>, enabled: Boolean): String {
        if (!enabled) return ""
        val note = noteFor(speakerName, notes) ?: return ""
        val intro = " Szereped ennél a beszélőnél (hangnem, nem tény; az ellenpont és a " +
            "helyzethez illő hangnem szabálya erősebb ennél): "
        val fields = ArrayList<String>()
        if (note.mod != MOD_AUTO) {
            fields.add("előnyben részesített hangnem: ${MOD_LABELS[note.mod]} (nem kötelező, komoly témánál eltérhetsz)")
        }
        if (note.hangnem.isNotBlank()) fields.add("hangnem: ${note.hangnem}")
        if (note.erdeklodes.isNotBlank()) fields.add("szívesen beszél erről: ${note.erdeklodes}")
        if (note.kerulendo.isNotBlank()) fields.add("kerüld nála: ${note.kerulendo}")
        val kept = ArrayList<String>()
        for (field in fields) {
            val candidate = intro + (kept + field).joinToString("; ") + "."
            if (candidate.length <= PROMPT_MAX_CHARS) kept.add(field)
        }
        if (kept.isEmpty()) return ""
        return intro + kept.joinToString("; ") + "."
    }
}
