package hu.szemes.tars

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Feltérképezés beszélgetésből (szerepek 3. ciklus): a társ a beszélő
 * saját köreiből javaslatot tesz a szerep-jegyzetre, de rögzíteni csak
 * jóváhagyással rögzít, mezőnként. Csak erős jel kerül javaslatba;
 * kerülendő mezőt az elemzés nem javasolhat, az csak kézzel adható meg.
 *
 * A javaslat nem tény, csak hangnem- és témajavaslat. Függő javaslat,
 * elvetett javaslat ujjlenyomata és az utolsó elemzés napja csak az app
 * privát tárhelyén tárolódik; naplóba legfeljebb darabszám kerül.
 * Az elemzéshez a beszélő körei promptként felhős agyhoz jutnak, ezért
 * külön főkapcsoló védi, alapból KI, és csak kérésre indul.
 */
object RoleMapping {
    const val FILE = "szerep-javaslatok.json"

    /** Ennyi saját kör kell legalább az elemzéshez. */
    const val MIN_TURNS = 4

    /** A javasolható mezők; a kerülendő szándékosan nincs köztük. */
    enum class Field(val key: String, val label: String, val maxChars: Int) {
        MOD("mod", "Előnyben részesített hangnem", 0),
        HANGNEM("hangnem", "Hangnem", RoleNotes.MAX_HANGNEM),
        ERDEKLODES("erdeklodes", "Érdeklődés", RoleNotes.MAX_ERDEKLODES),
    }

    /** Egy beszélő függő javaslata: mező -> javasolt érték. */
    data class Suggestion(val fields: Map<Field, String>)

    /** A tárolt állapot: függő javaslatok, elvetett ujjlenyomatok, utolsó elemzés napja. */
    data class Store(
        val pending: Map<String, Suggestion> = emptyMap(),
        val rejected: Map<String, Set<String>> = emptyMap(),
        val lastDay: Map<String, String> = emptyMap(),
    )

    /** Hangos kérés-e a feltérképezésre? Csak kérésre indul elemzés.
     *  A „Mit jegyeztél meg rólam?” nem ez: arra az agy a jegyzetekből válaszol. */
    fun isRequest(text: String): Boolean {
        val t = RoleNotes.key(text)
        return t.contains("terkepezz fel") ||
            t.contains("feltérképezés") ||
            t.contains("felterkepezes")
    }

    /** Napi korlát: beszélőnként legfeljebb egy elemzés naponta. */
    fun canAnalyze(enabled: Boolean, today: String, lastDay: String?): Boolean =
        enabled && lastDay != today

    /** Elvetett javaslat ujjlenyomata: ugyanaz a mező+érték nem tér vissza. */
    fun fingerprint(field: Field, value: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest((field.key + ":" + value.trim().lowercase()).toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(16)
    }

    /**
     * Az elemző agy válasza -> javaslat. Csak erős ("eros") bizonyosságú
     * mező marad meg; érvénytelen mód, üres érték és a kerülendő mező
     * kimarad. Sérült válasz esetén null, összeomlás nélkül.
     */
    fun parseBrainReply(text: String): Suggestion? {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val root = try {
            JSONObject(text.substring(start, end + 1))
        } catch (_: Exception) {
            return null
        }
        val fields = LinkedHashMap<Field, String>()
        for (field in Field.entries) {
            val obj = root.optJSONObject(field.key) ?: continue
            if (obj.optString("bizonyossag") != "eros") continue
            val value = obj.optString("ertek").trim()
            if (value.isBlank()) continue
            if (field == Field.MOD) {
                if (value in RoleNotes.VALID_MODS && value != RoleNotes.MOD_AUTO) {
                    fields[field] = value
                }
            } else {
                fields[field] = value.take(field.maxChars)
            }
        }
        return if (fields.isEmpty()) null else Suggestion(fields)
    }

    /**
     * Javaslat szűrése tárolás előtt: ami már a jegyzetben van, vagy amit
     * korábban elvetettek, nem kerül függőbe. Üres eredmény esetén null.
     */
    fun filtered(
        suggestion: Suggestion,
        existing: RoleNote?,
        rejected: Set<String>,
    ): Suggestion? {
        val kept = LinkedHashMap<Field, String>()
        for ((field, value) in suggestion.fields) {
            val current = when (field) {
                Field.MOD -> existing?.mod ?: RoleNotes.MOD_AUTO
                Field.HANGNEM -> existing?.hangnem.orEmpty()
                Field.ERDEKLODES -> existing?.erdeklodes.orEmpty()
            }
            if (value.trim() == current.trim()) continue
            if (fingerprint(field, value) in rejected) continue
            kept[field] = value
        }
        return if (kept.isEmpty()) null else Suggestion(kept)
    }

    /** Jóváhagyott mező beírása a jegyzetbe; a többi mező változatlan. */
    fun applyField(note: RoleNote?, field: Field, value: String): RoleNote {
        val base = note ?: RoleNote()
        val updated = when (field) {
            Field.MOD -> base.copy(mod = value.trim())
            Field.HANGNEM -> base.copy(hangnem = value.trim().take(Field.HANGNEM.maxChars))
            Field.ERDEKLODES -> base.copy(erdeklodes = value.trim().take(Field.ERDEKLODES.maxChars))
        }
        return RoleNotes.normalized(updated) ?: RoleNote()
    }

    /** Az elemzés kérése a felhős agyhoz: csak hangnem és érdeklődés, tény nélkül. */
    fun analysisPrompt(turns: List<String>): String {
        val body = turns.takeLast(20).joinToString("\n") { "- " + it.take(300) }
        return "Az alábbi mondatokat egy beszélő mondta egy beszélgetésben. " +
            "Csak azt elemezd, milyen hangnem illik hozzá, és mi érdekli; " +
            "családi vagy személyes tényt ne találj ki, ne rögzíts. " +
            "Válaszolj kizárólag JSON-ben, pontosan ebben a formában: " +
            "{\"mod\":{\"ertek\":\"jatekos|bolcs|vagany\",\"bizonyossag\":\"eros|kozepes|gyenge\"}," +
            "\"hangnem\":{\"ertek\":\"rövid hangnem-javaslat\",\"bizonyossag\":\"eros|kozepes|gyenge\"}," +
            "\"erdeklodes\":{\"ertek\":\"rövid témajavaslat\",\"bizonyossag\":\"eros|kozepes|gyenge\"}} " +
            "A hangnem legfeljebb ${RoleNotes.MAX_HANGNEM}, az érdeklődés legfeljebb " +
            "${RoleNotes.MAX_ERDEKLODES} karakter legyen. Csak erős jelnél írj \"eros\" " +
            "bizonyosságot; ha bizonytalan vagy, írj \"gyenge\" bizonyosságot. " +
            "Kerülendő témát ne javasolj.\n\n$body"
    }

    /** Állapot beolvasása; sérült fájlnál üres állapot és hiba-jelzés. */
    fun parseStore(text: String): Pair<Store, Boolean> {
        val root = try {
            JSONObject(text)
        } catch (_: Exception) {
            return Store() to true
        }
        val pending = LinkedHashMap<String, Suggestion>()
        val pendingObj = root.optJSONObject("pending")
        if (pendingObj != null) {
            val keys = pendingObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val obj = pendingObj.optJSONObject(k) ?: continue
                val fields = LinkedHashMap<Field, String>()
                for (field in Field.entries) {
                    val value = obj.optString(field.key).trim()
                    if (value.isBlank()) continue
                    if (field == Field.MOD) {
                        if (value in RoleNotes.VALID_MODS && value != RoleNotes.MOD_AUTO) {
                            fields[field] = value
                        }
                    } else {
                        fields[field] = value.take(field.maxChars)
                    }
                }
                if (fields.isNotEmpty()) pending[RoleNotes.key(k)] = Suggestion(fields)
            }
        }
        val rejected = LinkedHashMap<String, Set<String>>()
        val rejectedObj = root.optJSONObject("rejected")
        if (rejectedObj != null) {
            val keys = rejectedObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val arr = rejectedObj.optJSONArray(k) ?: continue
                val prints = LinkedHashSet<String>()
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotBlank()) prints.add(v)
                }
                if (prints.isNotEmpty()) rejected[RoleNotes.key(k)] = prints
            }
        }
        val lastDay = LinkedHashMap<String, String>()
        val lastObj = root.optJSONObject("lastDay")
        if (lastObj != null) {
            val keys = lastObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = lastObj.optString(k).trim()
                if (v.isNotBlank()) lastDay[RoleNotes.key(k)] = v
            }
        }
        return Store(pending, rejected, lastDay) to false
    }

    /** Állapot JSON-szöveggé. */
    fun serializeStore(store: Store): String {
        val root = JSONObject()
        val pendingObj = JSONObject()
        for ((k, suggestion) in store.pending) {
            if (suggestion.fields.isEmpty()) continue
            pendingObj.put(k, JSONObject().apply {
                for ((field, value) in suggestion.fields) put(field.key, value)
            })
        }
        root.put("pending", pendingObj)
        val rejectedObj = JSONObject()
        for ((k, prints) in store.rejected) {
            if (prints.isEmpty()) continue
            rejectedObj.put(k, JSONArray(prints.toList()))
        }
        root.put("rejected", rejectedObj)
        val lastObj = JSONObject()
        for ((k, day) in store.lastDay) lastObj.put(k, day)
        root.put("lastDay", lastObj)
        return root.toString()
    }
}
