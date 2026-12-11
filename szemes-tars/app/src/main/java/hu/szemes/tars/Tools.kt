package hu.szemes.tars

import android.content.Context
import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import android.provider.ContactsContract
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
    private val settings = Settings(ctx)

    /** A nagy agy hívása (a ViewModel köti be); null, ha nincs beállítva. */
    @Volatile
    var think: ((String) -> String)? = null
    fun memoryText(): String = memory.promptText()

    /** Beszélgetés-emlék mentése (az ülés-végi összefoglalóból). */
    fun addEpisode(text: String) = memory.addEpisode(text)

    /** A legfrissebb beszélgetés-emlék az elmúlt `hours` órából, ha van. */
    fun latestEpisodeWithin(hours: Int): Memory.Episode? = memory.latestEpisodeWithin(hours)

    /** Ma már köszönt-e a társ egy epizódra visszautalva. */
    fun episodeGreetedToday(): Boolean = memory.episodeGreetedToday()
    fun markEpisodeGreeted() = memory.markEpisodeGreeted()

    /** A felhasználó hangulatának mentése (24 óráig érvényes). */
    fun noteMood(label: String, note: String) = memory.setMood(label, note)

    /** Az aktuális (érvényes) hangulat címkéje, ha van. */
    fun currentMoodLabel(): String? = memory.currentMood()?.label

    /** Az értesítés-olvasás be van-e kapcsolva, és megvan-e a rendszerengedély. */
    fun notificationsEnabled(): Boolean =
        settings.readNotifications && NotificationService.isListenerEnabled(ctx)

    /** Az eltárolt értesítések listája a Beállítások képernyőhöz. */
    fun notificationList(): List<Memory.NotificationItem> = memory.notificationList()
    fun removeNotificationById(id: Long) = memory.removeNotificationById(id)
    fun clearNotifications(): Int { val n = memory.notificationCount(); memory.clearNotifications(); return n }

    /** Értesítések szöveges listája a modellnek (app + feladó + rövid szöveg, max ~120 karakter). */
    fun notificationsText(count: Int, unreadOnly: Boolean, app: String): String {
        if (!settings.readNotifications) return "Nincs bekapcsolva az értesítések olvasása. Kapcsold be a Beállításokban."
        if (!NotificationService.isListenerEnabled(ctx)) return "Nincs megadva az értesítés-hozzáférés. A Beállításokban koppints az állapot-sorra, és kapcsold be."
        val all = if (unreadOnly) memory.unreadNotifications(50) else memory.recentNotifications(50)
        val filtered = if (app.isBlank()) all else all.filter {
            it.app.contains(app, ignoreCase = true) || it.pkg.contains(app, ignoreCase = true)
        }
        if (filtered.isEmpty()) return "Nincs új értesítésed."
        val fmt = SimpleDateFormat("HH:mm", Locale.forLanguageTag("hu-HU"))
        val lines = filtered.take(count.coerceIn(1, 5)).map { n ->
            val short = n.text.replace('\n', ' ').trim().take(120)
            val sender = if (n.sender.isNotBlank()) n.sender + ": " else ""
            fmt.format(Date(n.ts)) + " · " + n.app + " · " + sender + short
        }
        val extra = filtered.size - lines.size
        DiagLog.add("értesítések lekérve: ${lines.size} db")
        if (unreadOnly) memory.markNotificationsRead()
        return lines.joinToString("\n") + if (extra > 0) "\n…és még $extra értesítésed van." else ""
    }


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
                "think_hard", "Nehéz, elemzős, tervezős vagy hosszabb gondolkodást igénylő kérdés átadása egy nagyobb modellnek. Egyszerű kérdéshez ne használd.",
                JSONObject().put("question", str("A teljes kérdés, önállóan érthetően")), listOf("question")
            )
        )
        .put(
            fn(
                "get_calendar", "A felhasználó naptári eseményei a következő napokra.",
                JSONObject().put("days", int("Hány napra előre, 1-14, alapból 2")), emptyList()
            )
        )
        .put(
            fn(
                "add_event", "Naptáresemény létrehozása; a telefon megnyitja a szerkesztőt, a felhasználó menti.",
                JSONObject().put("title", str("Az esemény neve"))
                    .put("year", int("Év")).put("month", int("Hónap 1-12")).put("day", int("Nap"))
                    .put("hour", int("Óra 0-23")).put("minute", int("Perc 0-59"))
                    .put("duration_min", int("Hossz percben, alapból 60")),
                listOf("title", "year", "month", "day", "hour", "minute")
            )
        )
        .put(
            fn(
                "find_contact", "Névjegy keresése név alapján, telefonszámokkal.",
                JSONObject().put("name", str("A név vagy egy része")), listOf("name")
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
        .put(
            fn(
                "get_notifications", "Az utolsó értesítések listája (app, feladó, rövid szöveg, idő). Csak akkor használd, ha a felhasználó az értesítéseiről kérdez (ki írt, van-e új üzenetem, olvastad-e az értesítéseimet).",
                JSONObject().put("count", int("Hány értesítés, 1-5, alapból 5"))
                    .put("unread_only", int("Csak az olvasatlanok: 1, különben 0, alapból 1"))
                    .put("app", str("Szűrés app-névre, pl. Messenger; üres = minden app")),
                emptyList()
            )
        )
        .put(
            fn("clear_notifications", "Az eltárolt értesítések listájának törlése (a telefon értesítési sávját nem érinti).")
        )

    private fun has(perm: String) = ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED

    private fun calendar(days: Int): String {
        if (!has(Manifest.permission.READ_CALENDAR)) return "Nincs naptár-engedély. Add meg az app engedélyei között (Naptár)."
        val from = System.currentTimeMillis()
        val to = from + days * 86_400_000L
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            android.content.ContentUris.appendId(it, from)
            android.content.ContentUris.appendId(it, to)
        }.build()
        val out = mutableListOf<String>()
        ctx.contentResolver.query(
            uri,
            arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY),
            null, null, CalendarContract.Instances.BEGIN + " ASC",
        )?.use { c ->
            val fmt = SimpleDateFormat("MM. dd. EEE HH:mm", Locale.forLanguageTag("hu-HU"))
            val fmtDay = SimpleDateFormat("MM. dd. EEE", Locale.forLanguageTag("hu-HU"))
            while (c.moveToNext() && out.size < 12) {
                val allDay = c.getInt(2) == 1
                val t = Date(c.getLong(1))
                out += (if (allDay) fmtDay.format(t) + " egész nap" else fmt.format(t)) + ": " + c.getString(0).orEmpty()
            }
        }
        return if (out.isEmpty()) "Nincs esemény a következő $days napban." else out.joinToString("\n")
    }

    private fun addEvent(a: JSONObject): String {
        val cal = java.util.Calendar.getInstance().apply {
            set(a.getInt("year"), a.getInt("month") - 1, a.getInt("day"), a.getInt("hour"), a.getInt("minute"), 0)
        }
        val dur = a.optInt("duration_min", 60).coerceIn(5, 1440)
        start(
            Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.Events.TITLE, a.getString("title"))
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, cal.timeInMillis)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, cal.timeInMillis + dur * 60_000L)
        )
        return "A naptáresemény szerkesztője megnyílt; a felhasználónak kell elmentenie."
    }

    private fun findContact(name: String): String {
        if (!has(Manifest.permission.READ_CONTACTS)) return "Nincs névjegy-engedély. Add meg az app engedélyei között (Névjegyek)."
        val out = mutableListOf<String>()
        ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?", arrayOf("%" + name.trim() + "%"), null,
        )?.use { c ->
            while (c.moveToNext() && out.size < 6) out += c.getString(0).orEmpty() + ": " + c.getString(1).orEmpty()
        }
        return if (out.isEmpty()) "Nem találtam ilyen névjegyet: $name." else out.joinToString("\n")
    }

    private fun start(i: Intent) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }

    /** Végrehajt egy műveletet, és rövid szöveges eredményt ad vissza a modellnek. */
    fun execute(name: String, a: JSONObject): String {
        val r = doExecute(name, a)
        try { logEvent(name, a, r) } catch (_: Exception) {}
        return r
    }

    /** A sikeres műveleteket feljegyzi az eseménymemóriába (telefonszámot nem ment). */
    private fun logEvent(name: String, a: JSONObject, r: String) {
        if (r.startsWith("Hiba") || r.startsWith("Ismeretlen")) return
        when (name) {
            "set_timer" -> memory.addEvent("időzítő", "${a.optInt("seconds")} másodperc")
            "set_alarm" -> memory.addEvent("ébresztő", "%02d:%02d".format(a.optInt("hour"), a.optInt("minute")))
            "add_event" -> memory.addEvent("naptár", "szerkesztő megnyitva: " + a.optString("title"))
            "open_app" -> memory.addEvent("alkalmazás", "megnyitva: " + a.optString("name"))
            "dial" -> memory.addEvent("tárcsázó", "megnyitva")
        }
    }

    private fun doExecute(name: String, a: JSONObject): String = try {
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
            "think_hard" -> (think ?: error("A nagy agy nincs beállítva.")).invoke(a.getString("question"))
            "get_calendar" -> calendar(a.optInt("days", 2).coerceIn(1, 14))
            "add_event" -> addEvent(a)
            "find_contact" -> findContact(a.getString("name"))
            "remember_fact" -> memory.add(a.getString("fact"))
            "forget_fact" -> {
                val about = a.getString("about")
                val f = memory.remove(about)
                val n = memory.removeEpisodesAbout(about)
                when {
                    n > 0 && f.startsWith("Elfelejtve") -> "$f Emellett $n beszélgetés-emlék is törölve."
                    n > 0 -> "Elfelejtve ($n beszélgetés-emlék)."
                    else -> f
                }
            }
            "get_notifications" -> notificationsText(a.optInt("count", 5), a.optInt("unread_only", 1) != 0, a.optString("app", ""))
            "clear_notifications" -> {
                val n = clearNotifications()
                "Törölve ($n értesítés)."
            }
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
