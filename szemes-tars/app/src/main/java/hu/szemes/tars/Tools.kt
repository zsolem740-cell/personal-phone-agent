package hu.szemes.tars

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A társ által használható telefonos műveletek (Gemini függvényhívás). */
class Tools(private val ctx: Context) {
    private val memory = Memory(ctx)
    fun memoryText(): String = memory.promptText()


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
                "get_weather", "Időjárás-előrejelzés egy településre (mai nap és a következő napok). Időjáráshoz ezt használd, ne a keresést.",
                JSONObject().put("place", str("A település neve, pl. Körmend")).put("days", int("Hány napra, 1-5, alapból 3")),
                listOf("place")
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
                "remember_fact", "Tartós jegyzet a felhasználóról (név, család, szokás, kedvenc, fontos tény). Akkor használd, ha kéri, hogy jegyezd meg, vagy ha magától mond ilyet.",
                JSONObject().put("fact", str("A megjegyzendő tény, rövid magyar mondat")), listOf("fact")
            )
        )
        .put(
            fn(
                "forget_fact", "Jegyzet törlése, ha a felhasználó kéri, hogy felejts el valamit.",
                JSONObject().put("about", str("A törlendő jegyzet kulcsszava")), listOf("about")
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
            "get_weather" -> weather(a.getString("place"), a.optInt("days", 3))
            "open_app" -> openApp(a.getString("name"))
            "remember_fact" -> memory.add(a.getString("fact"))
            "forget_fact" -> memory.remove(a.getString("about"))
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

    private fun httpGet(url: String): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 5000
        c.readTimeout = 8000
        try {
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            return JSONObject(c.inputStream.bufferedReader().readText())
        } finally {
            c.disconnect()
        }
    }

    private fun weatherText(code: Int): String = when (code) {
        0 -> "tiszta ég"
        1 -> "többnyire derült"
        2 -> "részben felhős"
        3 -> "borult"
        45, 48 -> "köd"
        in 51..57 -> "szitálás"
        in 61..67 -> "eső"
        in 71..77 -> "havazás"
        in 80..82 -> "záporok"
        85, 86 -> "hózáporok"
        95 -> "zivatar"
        96, 99 -> "zivatar jégesővel"
        97 -> "erős zivatar"
        else -> "ismeretlen"
    }

    /** Open-Meteo: ingyenes, kulcs nélküli időjárás-szolgáltatás. */
    private fun weather(place: String, days: Int): String {
        val geo = httpGet(
            "https://geocoding-api.open-meteo.com/v1/search?name=" + Uri.encode(place) +
                "&count=1&language=hu&format=json"
        )
        val hit = geo.optJSONArray("results")?.optJSONObject(0) ?: return "Nem találom ezt a települést: $place"
        val lat = hit.getDouble("latitude")
        val lon = hit.getDouble("longitude")
        val f = httpGet(
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,weather_code" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                "&timezone=auto&forecast_days=${days.coerceIn(1, 5)}"
        )
        val cur = f.getJSONObject("current")
        val d = f.getJSONObject("daily")
        val dates = d.getJSONArray("time")
        return buildString {
            append(hit.optString("name", place)).append(": most ")
                .append(Math.round(cur.getDouble("temperature_2m"))).append(" fok, ")
                .append(weatherText(cur.getInt("weather_code"))).append(". ")
            for (i in 0 until dates.length()) {
                append(dates.getString(i)).append(": ")
                    .append(weatherText(d.getJSONArray("weather_code").getInt(i))).append(", ")
                    .append(Math.round(d.getJSONArray("temperature_2m_min").getDouble(i))).append(" és ")
                    .append(Math.round(d.getJSONArray("temperature_2m_max").getDouble(i))).append(" fok között")
                val pp = d.getJSONArray("precipitation_probability_max")
                if (!pp.isNull(i)) append(", csapadék esélye ").append(pp.getInt(i)).append(" százalék")
                append(". ")
            }
        }.trim()
    }
}
