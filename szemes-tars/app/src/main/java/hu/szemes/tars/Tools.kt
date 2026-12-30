package hu.szemes.tars

import android.content.Context
import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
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

    /** Ebben a körben hány mentés történt az eszközökön át (a mentési biztosítékhoz). */
    private var savesThisTurn = 0

    /** A „mindet” válasz kapuja a felejtés visszakérdezése után. */
    private var forgetGate = ForgetAllGate()

    /** Beszélőváltáskor a „mindet” kapu bezárul: az előző beszélő visszakérdezése nem nyithat kaput az újénál. */
    fun resetForgetGate() {
        forgetGate = ForgetAllGate()
    }

    /**
     * A kör kezdetén rögzített beszélő: az agy remember_fact hívásának
     * előtagját ő dönti el, nem a hívás pillanatában épp aktuális beszélő
     * (0.3 terv, 4. lépés).
     */
    @Volatile
    private var turnSpeaker: Speaker = Speaker.OWNER

    /** Új beszélgetési kör: a mentésszámláló nullázódik, a felejtési kapu kört vált, a beszélő rögzül. */
    fun startTurn(speaker: Speaker = currentSpeaker) {
        turnSpeaker = speaker
        savesThisTurn = 0
        forgetGate.startTurn()
    }

    /** A nagy agy hívása (a ViewModel köti be); null, ha nincs beállítva. */
    @Volatile
    var think: ((String) -> String)? = null
    fun memoryText(): String = memory.promptText(currentSpeaker)

    /** Beszélgetés-emlék mentése (az ülés-végi összefoglalóból). */
    fun addEpisode(text: String) = memory.addEpisode(text)

    /** A legfrissebb beszélgetés-emlék az elmúlt `hours` órából, ha van. */
    fun latestEpisodeWithin(hours: Int): Memory.Episode? = memory.latestEpisodeWithin(hours)

    /** Ma már köszönt-e a társ egy epizódra visszautalva. */
    fun episodeGreetedToday(): Boolean = memory.episodeGreetedToday()
    fun markEpisodeGreeted() = memory.markEpisodeGreeted()

    /** A felhasználó hangulatának mentése (24 óráig érvényes). */
    fun noteMood(label: String, note: String) = memory.setMood(label, note)

    /** Az aktuális (érvényes) hangulat címkéje, ha van — a hangulat a gazdáé, ezért csak akkor él, ha ő beszél. */
    fun currentMoodLabel(): String? = if (currentSpeaker.owner) memory.currentMood()?.label else null

    /** Az értesítés-olvasás be van-e kapcsolva, és megvan-e a rendszerengedély. */
    fun notificationsEnabled(): Boolean =
        settings.readNotifications && NotificationService.isListenerEnabled(ctx)

    /** Az eltárolt értesítések listája a Beállítások képernyőhöz. */
    fun notificationList(): List<Memory.NotificationItem> = memory.notificationList()
    fun removeNotificationById(id: Long) = memory.removeNotificationById(id)
    fun clearNotifications(): Int { val n = memory.notificationCount(); memory.clearNotifications(); return n }

    /* ---------- feladatok ---------- */

    /** Minden feladat a Beállítások listájához. */
    fun taskList(): List<Memory.Task> = memory.taskList()
    fun completeTaskById(id: Long) { ReminderScheduler.cancel(ctx, id); memory.markTaskDone(id) }
    fun removeTaskById(id: Long) { ReminderScheduler.cancel(ctx, id); memory.removeTaskById(id) }
    fun clearDoneTasks(): Int = memory.clearDoneTasks()

    /** Már megjelent, de hanggal még ki nem mondott emlékeztetők (app-nyitáskor). */
    fun dueTasksToSpeak(): List<Memory.Task> = memory.pendingSpokenTasks()
    fun markTaskSpoken(id: Long) = memory.markTaskSpoken(id)

    /** Mai + lejárt feladatok a reggeli összefoglalóhoz. */
    fun todayTasks(): List<Memory.Task> = memory.todayTasks()
    fun overdueTasks(): List<Memory.Task> = memory.overdueTasks()
    fun tasksGreetedToday(): Boolean = memory.tasksGreetedToday()
    fun markTasksGreeted() = memory.markTasksGreeted()

    /* ---------- magától kezdeményezés ---------- */

    /** Ma hány hangos kezdeményezés volt már (arcos üdvözlés + reggeli beköszönés együtt). */
    fun initiativesToday(): Int = memory.initiativesToday()

    /** Hány perce volt az utolsó hangos kezdeményezés; Int.MAX_VALUE, ha ma még nem volt. */
    fun minutesSinceLastInitiative(): Int = memory.minutesSinceLastInitiative()

    /** Hangos kezdeményezés rögzítése (számláló + időpont + szöveg). */
    fun markInitiative(text: String) = memory.markInitiative(text)

    /** Az utoljára kimondott beköszönés szövege (aznapi ismétlés-szűréshez). */
    fun lastGreetingText(): String = memory.lastGreetingText()

    /** Ma már kimondta-e a társ a reggeli beköszönést az app megnyitásakor. */
    fun morningGreetedToday(): Boolean = memory.morningGreetedToday()
    fun markMorningGreeted() = memory.markMorningGreeted()

    /* ---------- ellentmondó jegyzetek ---------- */

    /** Függőben lévő (még fel nem oldott) ellentmondás, ha van. */
    fun pendingFact(): Memory.PendingFact? = memory.pendingFact()

    /** Függőben lévő ellentmondás elvetése (a régi jegyzet marad). */
    fun clearPendingFact(): String = memory.clearPending()

    /** ISO-időpont ("2026-12-12 08:00" vagy "2026-12-12T08:00") -> epoch ms; null, ha üres vagy értelmezhetetlen. */
    private fun parseDue(s: String): Long? {
        val t = s.trim()
        if (t.isBlank()) return null
        val formats = listOf("yyyy-MM-dd HH:mm", "yyyy-MM-dd'T'HH:mm", "yyyy-MM-dd")
        for (f in formats) {
            try {
                val d = SimpleDateFormat(f, Locale.forLanguageTag("hu-HU")).parse(t) ?: continue
                return d.time
            } catch (_: Exception) { }
        }
        return null
    }

    private fun fmtDue(ts: Long): String =
        SimpleDateFormat("MM. dd. HH:mm", Locale.forLanguageTag("hu-HU")).format(Date(ts))

    /** Feladat felvétele az add_task eszközből (+ emlékeztető ütemezése). */
    private fun addTask(a: JSONObject): String {
        if (!settings.remindTasks) return "A feladatkövetés ki van kapcsolva. Kapcsold be a Beállításokban."
        val title = a.optString("title", "").trim()
        if (title.isBlank()) return "Hiba: nincs megadva a feladat szövege."
        val dueStr = a.optString("due", "").trim()
        val due = if (dueStr.isBlank()) null else parseDue(dueStr)
        if (dueStr.isNotBlank() && due == null) return "Nem tudtam értelmezni a határidőt: $dueStr. Mondd el másképp, például: holnap 08:00."
        val before = a.optInt("remind_before_min", settings.remindBeforeMin).coerceIn(0, 120)
        val remindAt = due?.minus(before * 60_000L)
        val id = memory.addTask(title, due, remindAt)
        var note = ""
        if (remindAt != null) {
            val exact = ReminderScheduler.schedule(ctx, id, remindAt, title)
            if (!exact) {
                note = " A pontos emlékeztetőhöz engedély kell: megnyitom a rendszerbeállítást (Ébresztők és emlékeztetők)."
                try {
                    start(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:" + ctx.packageName)
                    })
                } catch (_: Exception) { }
            }
            if (Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS)) {
                note += " Értesítési engedély nélkül csak akkor tudok szólni, ha nyitva vagyok."
            }
        }
        return if (due != null) "Felvettem: $title (${fmtDue(due)}-kor szólok).$note"
        else "Felvettem a feladataid közé: $title.$note"
    }

    /**
     * Jegyzet és beszélgetés-emlék elfelejtése; visszakérdezéskor egyik sem
     * törlődik, és amit nem töröl, azt megmondja. A „több is illik” elutasítást
     * feljegyzi a kapuba (a későbbi „mindet” válaszhoz); [force] a kapun át,
     * „mindet” válasz után jön.
     */
    private fun forgetText(about: String, force: Boolean = false): String {
        val pick = memory.pickFacts(about)
        if (!force && pick is FactRules.Pick.TooMany) forgetGate.recordRefusal(about)
        val facts = memory.remove(about, force)
        if (!force && pick !is FactRules.Pick.Hits) return facts
        return when (val eps = memory.removeEpisodesAbout(about, force)) {
            is FactRules.Pick.Hits ->
                if (eps.items.isEmpty()) facts else "$facts Emellett ${eps.items.size} beszélgetés-emlék is törölve."
            is FactRules.Pick.TooMany ->
                if (force) "$facts Emellett ${eps.items.size} beszélgetés-emlék is törölve."
                else "$facts Beszélgetés-emlék is több illik erre (${eps.items.size}), azokból egyet sem töröltem. " +
                    "A beszélgetés-emlékeket a Beállításokban, a Korábbi beszélgetések listájában tudod egyenként törölni."
            is FactRules.Pick.TooGeneral -> facts
        }
    }

    /** Készre jelölés vagy törlés a kérésre illő feladatokon; bizonytalan kérésnél visszakérdeztet. */
    private fun onPickedTasks(about: String, notDone: String, done: String, action: (Long) -> Unit): String =
        when (val pick = memory.pickTasks(about)) {
            is FactRules.Pick.TooGeneral ->
                "Ez túl általános, egyet sem $notDone. Kérdezd meg a felhasználót, pontosan melyik feladatra gondol."
            is FactRules.Pick.TooMany ->
                "Több feladat is illik erre (${pick.items.size}), ezért egyet sem $notDone: " +
                    pick.items.take(5).joinToString("; ") { it.title } + ". Kérdezd meg a felhasználót, melyikre gondol."
            is FactRules.Pick.Hits ->
                if (pick.items.isEmpty()) "Nem találtam ilyen feladatot: $about."
                else {
                    pick.items.forEach { ReminderScheduler.cancel(ctx, it.id); action(it.id) }
                    "$done (${pick.items.size} db): " + pick.items.joinToString(", ") { it.title } + "."
                }
        }

    /** Feladatlista szövegesen a modellnek (max 10 sor). */
    private fun listTasksText(filter: String): String {
        val list = when (filter.lowercase()) {
            "ma" -> memory.todayTasks()
            "lejárt", "lejart" -> memory.overdueTasks()
            else -> memory.openTasks()
        }
        if (list.isEmpty()) return "Nincs ilyen feladatod."
        val now = System.currentTimeMillis()
        return list.take(10).joinToString("\n") { t ->
            "• " + t.title + (if (t.due != null) " (" + fmtDue(t.due) + (if (t.due < now) ", lejárt" else "") + ")" else " (határidő nélkül)")
        }
    }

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


    /** Új jegyzet mentése ellentmondás-ellenőrzéssel: a mentés eredménye (a biztosíték is ezt használja). */
    private fun rememberFactResult(fact: String): Memory.AddResult =
        if (!settings.checkContradictions) {
            memory.add(fact)
            Memory.AddResult.Saved()
        } else memory.addWithCheck(fact)

    /** Új jegyzet mentése ellentmondás-ellenőrzéssel (vagy csendben, ha a kapcsoló ki van kapcsolva). */
    private fun rememberFactChecked(fact: String): String {
        return when (val r = rememberFactResult(fact)) {
            is Memory.AddResult.Saved -> r.message
            is Memory.AddResult.ConflictHeld -> "ELLENTMONDÁS: ez a régi jegyzet mást állít: „" + r.oldText +
                "”. Kérdezd meg a felhasználót, melyik az igaz: a régi, vagy amit most mondott. " +
                "Ne dönts helyette, és ne törölj semmit, amíg nem válaszol."
        }
    }

    /**
     * Mentési biztosíték: ha a kimondott „jegyezd meg, hogy …” kérésre ebben a
     * körben semmilyen mentés nem történt (az agy kihagyta, nincs eszköze, vagy
     * nincs internet), a társ maga menti el a jegyzetet a meglévő úton, és csak
     * akkor mondja, hogy megjegyezte, ha tényleg megtörtént. A beszélőt a hívó
     * adja: a kör kezdetén rögzített beszélő számít, nem a hívás pillanatában
     * épp aktuális (0.3 terv, 4. lépés).
     */
    fun ensureNoted(heard: String, speaker: Speaker): NoteResult {
        val note = FactRules.explicitNote(heard) ?: return NoteResult.None
        if (savesThisTurn > 0) return NoteResult.None
        // Nem-gazda beszélőnél a jegyzet a beszélő nevével mentődik, ahogy az
        // agy is menti más szavait — különben a más jegyzete a gazdáé lenne.
        val fact = FactRules.factTextForSpeaker(note, speaker.name, speaker.owner)
        return try {
            when (val r = rememberFactResult(fact)) {
                is Memory.AddResult.Saved -> {
                    DiagLog.add("jegyzet mentése biztosítékból")
                    NoteResult.Saved
                }
                is Memory.AddResult.ConflictHeld -> {
                    DiagLog.add("jegyzet mentése biztosítékból")
                    NoteResult.Conflict(r.oldText)
                }
            }
        } catch (e: Exception) {
            NoteResult.Failed
        }
    }

    /** A meglévő jegyzetek közti első ellentmondás a modellnek (vagy a nincs találat üzenet). */
    private fun checkFactsText(): String {
        if (!settings.checkContradictions) return "Az ellentmondás-ellenőrzés ki van kapcsolva."
        val c = memory.checkAllFacts() ?: return "Nem találtam ellentmondást a jegyzeteidben."
        return "ELLENTMONDÁS a jegyzeteidben: „" + c.oldText + "” és „" + c.newText + "” ellentmond egymásnak. " +
            "Kérdezd meg a felhasználót, melyik az igaz; ha válaszolt, a rosszat a forget_fact eszközzel töröld."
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
                JSONObject().put("place", str("A település neve, pl. egy település")).put("days", int("Hány napra, 1-5, alapból 3")),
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
                "remember_fact", "Tartós jegyzet a felhasználóról (név, család, szokás, kedvenc, fontos tény). Akkor használd, ha kéri, hogy jegyezd meg, vagy ha magától mond ilyet. Ha az eredmény ELLENTMONDÁST jelez, kérdezd meg a felhasználót, melyik az igaz, és a válasza alapján hívd a resolve_fact eszközt.",
                JSONObject().put("fact", str("A megjegyzendő tény, rövid magyar mondat")), listOf("fact")
            )
        )
        .put(
            fn(
                "resolve_fact", "Függőben lévő ellentmondás feloldása a felhasználó döntése alapján. Csak akkor hívd, ha a felhasználó válaszolt arra a kérdésre, hogy egy új jegyzet vagy egy régi jegyzet az igaz, vagy mindkettő.",
                JSONObject().put("action", str("A felhasználó döntése: regi (a régi az igaz) / uj (az új az igaz) / mindketto (mindkettő igaz)")), listOf("action")
            )
        )
        .put(
            fn(
                "check_facts", "A meglévő jegyzetek ellenőrzése ellentmondásokra. Csak akkor használd, ha a felhasználó azt kérdezi, van-e ellentmondás a jegyzeteiben, vagy ellenőriztesd őket. Egyszerre csak az első találatot adja vissza."
            )
        )
        .put(
            fn(
                "forget_fact", "Jegyzet törlése, ha a felhasználó kéri, hogy felejts el valamit.",
                JSONObject().put("about", str("A törlendő jegyzet kulcsszava"))
                    .put("all", int("Csak akkor 1, ha a felhasználó a „több is illik” visszakérdezésre azt válaszolta, hogy mindet; különben 0")),
                listOf("about")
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
        .put(
            fn(
                "add_task", "Feladat felvétele és emlékeztető beállítása. A határidőt a mostani dátumból/időből számold ki, és ISO-formában add át (éééé-hh-nn óó:pp).",
                JSONObject().put("title", str("A feladat rövid szövege, pl. Hívd fel egy családtagot"))
                    .put("due", str("Határidő ISO-formában, pl. 2026-12-12 08:00; üres = határidő nélkül"))
                    .put("remind_before_min", int("Hány perccel előtte szóljon, alapból 0")),
                listOf("title")
            )
        )
        .put(
            fn(
                "list_tasks", "Az aktív feladatok listája.",
                JSONObject().put("filter", str("Szűrés: ma / összes / lejárt, alapból összes")),
                emptyList()
            )
        )
        .put(
            fn(
                "complete_task", "Feladat készre jelölése kulcsszó alapján.",
                JSONObject().put("about", str("A feladat kulcsszava, pl. tej")), listOf("about")
            )
        )
        .put(
            fn(
                "remove_task", "Feladat törlése kulcsszó alapján.",
                JSONObject().put("about", str("A törlendő feladat kulcsszava")), listOf("about")
            )
        )
        .put(
            fn(
                "snooze_task", "Emlékeztető elhalasztása (új időpontra ütemezi).",
                JSONObject().put("about", str("A feladat kulcsszava; üres = az utolsó emlékeztetett feladat"))
                    .put("minutes", int("Hány perccel halassza el, alapból 60")),
                emptyList()
            )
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
        if (FactRules.countsAsSave(name, r)) savesThisTurn++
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
            "add_task" -> memory.addEvent("feladat", "felvéve")
            "complete_task" -> if (r.startsWith("Készre jelöltem")) memory.addEvent("feladat", "kész")
            "remove_task" -> if (r.startsWith("Töröltem")) memory.addEvent("feladat", "törölve")
            "resolve_fact" -> memory.addEvent("jegyzet", "ellentmondás feloldva")
            "snooze_task" -> memory.addEvent("feladat", "halasztva")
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
            // Nem-gazda beszélő körében a jegyzet a beszélő előtagját kapja,
            // ahogy a biztosíték is menti (FactRules.factTextForSpeaker).
            "remember_fact" -> rememberFactChecked(
                FactRules.factTextForSpeaker(a.getString("fact"), turnSpeaker.name, turnSpeaker.owner)
            )
            "resolve_fact" -> memory.resolvePending(a.getString("action"))
            "check_facts" -> checkFactsText()
            "forget_fact" -> {
                val about = a.getString("about")
                if (a.optInt("all", 0) == 1) {
                    val keyword = forgetGate.acceptedKeyword(about)
                    if (keyword != null) {
                        forgetGate.consume()
                        forgetText(keyword, force = true)
                    } else {
                        // Zárt kapunál nincs zsákutca: a szokásos út fut —
                        // 3 találatig töröl, felette visszakérdez, és az
                        // elutasítást feljegyzi a kapuba (PR #57, 3. pont).
                        forgetText(about)
                    }
                } else forgetText(about)
            }
            "add_task" -> addTask(a)
            "list_tasks" -> listTasksText(a.optString("filter", "összes"))
            "complete_task" -> onPickedTasks(a.getString("about"), "jelöltem késznek", "Készre jelöltem") { memory.markTaskDone(it) }
            "remove_task" -> onPickedTasks(a.getString("about"), "töröltem", "Töröltem") { memory.removeTaskById(it) }
            "snooze_task" -> {
                val about = a.optString("about", "").trim()
                val minutes = a.optInt("minutes", 60).coerceIn(1, 1440)
                val target = if (about.isNotBlank()) {
                    memory.openTasks().filter { it.title.contains(about, ignoreCase = true) }
                } else {
                    listOfNotNull(memory.pendingSpokenTasks().lastOrNull())
                }
                if (target.isEmpty()) "Nem találtam ilyen feladatot" + if (about.isNotBlank()) ": $about." else "."
                else {
                    val at = System.currentTimeMillis() + minutes * 60_000L
                    target.forEach {
                        memory.rescheduleTask(it.id, at)
                        ReminderScheduler.schedule(ctx, it.id, at, it.title)
                    }
                    "Elhalasztva $minutes perccel: " + target.joinToString(", ") { it.title } + "."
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
