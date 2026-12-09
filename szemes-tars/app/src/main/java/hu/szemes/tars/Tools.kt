package hu.szemes.tars

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A társ által használható telefonos műveletek (Gemini függvényhívás). */
class Tools(private val ctx: Context) {

    private fun str(desc: String) = JSONObject().put("type", "STRING").put("description", desc)
    private fun int(desc: String) = JSONObject().put("type", "INTEGER").put("description", desc)

    private fun fn(name: String, desc: String, props: JSONObject? = null, required: List<String> = emptyList()): JSONObject {
        val o = JSONObject().put("name", name).put("description", desc)
        if (props != null) {
            o.put(
                "parameters",
                JSONObject().put("type", "OBJECT").put("properties", props)
                    .put("required", JSONArray(required))
            )
        }
        return o
    }

    val declarations: JSONArray = JSONArray()
        .put(fn("get_time", "A pontos helyi dátum és idő lekérdezése."))
        .put(
            fn(
                "web_search", "Aktuális információ keresése az interneten (hírek, időjárás, árak, tények).",
                JSONObject().put("query", str("A keresés szövege")), listOf("query")
            )
        )
        .put(
            fn(
                "set_timer", "Visszaszámláló időzítő indítása a telefon óraalkalmazásában.",
                JSONObject().put("seconds", int("Az időtartam másodpercben")).put("label", str("Rövid név, nem kötelező")),
                listOf("seconds")
            )
        )
        .put(
            fn(
                "set_alarm", "Ébresztő beállítása egy adott időpontra.",
                JSONObject().put("hour", int("Óra, 0-23")).put("minute", int("Perc, 0-59")).put("label", str("Név, nem kötelező")),
                listOf("hour", "minute")
            )
        )
        .put(
            fn(
                "open_app", "Alkalmazás megnyitása a neve alapján.",
                JSONObject().put("name", str("Az alkalmazás neve, pl. Térkép, Kamera")), listOf("name")
            )
        )
        .put(
            fn(
                "dial", "A tárcsázó megnyitása egy telefonszámmal. A hívást a felhasználó indítja el.",
                JSONObject().put("number", str("A telefonszám")), listOf("number")
            )
        )

    private fun start(i: Intent) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }

    /** Végrehajt egy műveletet, és rövid szöveges eredményt ad vissza a modellnek. */
    fun execute(name: String, a: JSONObject): String = try {
        when (name) {
            "get_time" -> SimpleDateFormat("yyyy. MM. dd., EEEE, HH:mm", Locale.forLanguageTag("hu-HU")).format(Date())
            "set_timer" -> {
                val s = a.getInt("seconds")
                require(s in 1..86_400) { "Az időtartam 1 másodperc és 24 óra között lehet." }
                start(
                    Intent(AlarmClock.ACTION_SET_TIMER)
                        .putExtra(AlarmClock.EXTRA_LENGTH, s)
                        .putExtra(AlarmClock.EXTRA_MESSAGE, a.optString("label"))
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                )
                "Időzítő elindítva: $s másodperc."
            }
            "set_alarm" -> {
                val h = a.getInt("hour")
                val m = a.getInt("minute")
                require(h in 0..23 && m in 0..59) { "Érvénytelen időpont." }
                start(
                    Intent(AlarmClock.ACTION_SET_ALARM)
                        .putExtra(AlarmClock.EXTRA_HOUR, h)
                        .putExtra(AlarmClock.EXTRA_MINUTES, m)
                        .putExtra(AlarmClock.EXTRA_MESSAGE, a.optString("label"))
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                )
                "Ébresztő beállítva: %02d:%02d.".format(h, m)
            }
            "open_app" -> openApp(a.getString("name"))
            "dial" -> {
                val n = a.getString("number").trim()
                require(Regex("[+0-9 ()/-]{3,25}").matches(n)) { "Érvénytelen telefonszám." }
                start(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(n))))
                "A tárcsázó megnyílt a számmal: $n. A hívást a felhasználónak kell elindítania."
            }
            else -> "Ismeretlen művelet: $name"
        }
    } catch (e: Exception) {
        "Hiba: ${e.message ?: e.javaClass.simpleName}"
    }

    @Suppress("DEPRECATION")
    private fun openApp(query: String): String {
        val pm = ctx.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val hit = pm.queryIntentActivities(launcher, 0)
            .firstOrNull { it.loadLabel(pm).toString().contains(query, ignoreCase = true) }
            ?: return "Nincs ilyen nevű alkalmazás: $query"
        val intent = pm.getLaunchIntentForPackage(hit.activityInfo.packageName)
            ?: return "Az alkalmazás nem indítható: $query"
        start(intent)
        return "Megnyitva: ${hit.loadLabel(pm)}."
    }
}
