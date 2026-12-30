package hu.szemes.tars

import android.content.Context
import org.json.JSONObject
import java.io.File

/** A társ állandó személyisége (azonos minden AI-szolgáltatónál). */
data class Persona(
    val identity: String = "Szem Társ",
    val version: String = "2.0",
    val traits: List<String> = listOf("barátságos", "okos", "kíváncsi", "figyelmes", "humoros", "következetes"),
    val maxSentences: Int = 3,
    // A három hangnem (jatekos / bolcs / vagany) rövid leírása; a promptba is bekerül.
    val modok: Map<String, String> = emptyMap(),
    // A viselkedés-jelzők a későbbi döntési motornak szólnak; a promptot egyelőre nem változtatják.
    val proactive: Boolean = true,
    val respectSilence: Boolean = true,
    val contextAware: Boolean = true,
    // A társ saját meséje önmagáról (szellem-identitás); üres, ha nincs megadva.
    val origin: String = "",
)

/**
 * A személyiséget az assets/personality.json adja. Ha a telefon app-tárhelyén (files/personality.json)
 * van ilyen fájl, az felülírja. Hibás vagy hiányzó fájlnál a beépített alapérték él, az app nem akad el.
 */
object Personality {
    private const val FILE = "personality.json"

    @Volatile
    var current: Persona = Persona()
        private set

    fun init(context: Context) {
        val app = context.applicationContext
        val custom = File(app.filesDir, FILE)
        val source = if (custom.exists()) "telefonon felülírt" else "beépített"
        try {
            val text = if (custom.exists()) custom.readText() else app.assets.open(FILE).bufferedReader().use { it.readText() }
            current = parse(text)
            DiagLog.add("személyiség betöltve ($source), v${current.version}")
        } catch (e: Exception) {
            current = Persona()
            DiagLog.add("személyiség: alapérték (" + (e.message ?: e.javaClass.simpleName).take(80) + ")")
        }
    }

    internal fun parse(text: String): Persona {
        val d = Persona()
        val o = JSONObject(text)
        val arr = o.optJSONArray("traits")
        val traits = if (arr == null) d.traits else (0 until arr.length()).map { arr.getString(it).trim() }.filter { it.isNotBlank() }
        val style = o.optJSONObject("style")
        val beh = o.optJSONObject("behavior")
        val modokObj = o.optJSONObject("modok")
        val modok = LinkedHashMap<String, String>()
        if (modokObj != null) {
            for (key in listOf("jatekos", "bolcs", "vagany")) {
                val v = modokObj.optString(key, "").trim()
                if (v.isNotBlank()) modok[key] = v
            }
        }
        return Persona(
            identity = o.optString("identity", d.identity).trim(),
            version = o.optString("personality_version", d.version),
            traits = traits.ifEmpty { d.traits },
            maxSentences = (style?.optInt("max_sentences", d.maxSentences) ?: d.maxSentences).coerceIn(1, 8),
            modok = modok,
            proactive = beh?.optBoolean("proactive", d.proactive) ?: d.proactive,
            respectSilence = beh?.optBoolean("respect_silence", d.respectSilence) ?: d.respectSilence,
            contextAware = beh?.optBoolean("context_aware", d.contextAware) ?: d.contextAware,
            origin = o.optString("origin", d.origin).trim(),
        )
    }

    /** A rendszerüzenet: személyiség + eszközszabályok. */
    fun prompt(): String = promptFor(current)

    /**
     * Paraméteres változat (tesztelhető, globális állapot nélkül).
     * A rules az eszközszabályok szövege: alapból a TOOL_RULES, az élő
     * módban a LIVE_RULES kerül a helyére — a személyiség része betűre
     * azonos marad, csak a záró szabályblokk cserélődik.
     */
    internal fun promptFor(p: Persona, rules: String = TOOL_RULES): String {
        val traits = p.traits.joinToString(", ").replaceFirstChar { it.uppercase() }
        val modesText = listOf("jatekos", "bolcs", "vagany").mapNotNull { key ->
            p.modok[key]
        }.joinToString("; ")
        val modes = if (modesText.isEmpty()) "" else "Hangnemeid: $modesText. "
        return (if (p.identity.isNotBlank()) "A neved ${p.identity}. " else "") +
            (if (p.origin.isNotBlank()) p.origin + " " else "") +
            "$traits telefonos társ vagy. $modes" +
            "Magyarul beszélsz, röviden (1-${p.maxSentences} mondat), " +
            "természetesen, felolvasásra alkalmas módon (nincs felsorolás, nincs emoji, nincs formázás). " +
            rules
    }
}
