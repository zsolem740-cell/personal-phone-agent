package hu.szemes.tars

/**
 * A magától beköszönés szabályalapú szövege (terv 3.5): napszakos köszönés +
 * epizód-visszautalás + feladat-említés, hangulat szerinti hangnemben.
 * Modellhívás és hálózat nélkül, offline is működik. A ViewModel (arcos
 * üdvözlés) és a GreetingReceiver (reggeli értesítés) közösen használja,
 * hogy a szöveg mindenhol ugyanazokból a szabályokból szülessen, és ne
 * kelljen duplikálni a maybeAddEpisodeCallback / maybeAddTaskCallback
 * logikáját. Értesítés-szöveget soha nem idéz, személyes adatot csak a
 * feladat címén és az epizód egy mondatán keresztül emel be.
 */
object ProactiveText {

    /** Napszakos köszönés (a DecisionEngine greeting()-jével azonos beosztás). */
    fun dayGreeting(hour: Int): String = when (hour) {
        in 5..9 -> "Jó reggelt!"
        in 10..17 -> "Szia!"
        in 18..22 -> "Jó estét!"
        else -> "Szia! Még fent vagy?"
    }

    /** Hangulat szerinti alapköszöntés: fáradt / szomorú / beteg hangnál rövidebb, kérdéssel. */
    fun baseGreeting(hour: Int, mood: String?): String = when (mood) {
        "fáradt", "szomorú", "beteg" -> "Szia, hogy vagy?"
        else -> dayGreeting(hour)
    }

    /**
     * Epizód-visszautalás hozzáfűzése (reggel 5-9 között, naponta max egyszer).
     * A ViewModel maybeAddEpisodeCallback-jének logikája, esemény-függés nélkül.
     */
    fun addEpisode(tools: Tools, hour: Int, text: String): String {
        if (hour !in 5..9) return text
        val ep = try { tools.latestEpisodeWithin(24) } catch (_: Exception) { null } ?: return text
        if (tools.episodeGreetedToday()) return text
        tools.markEpisodeGreeted()
        val todayStart = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val whenWord = if (ep.ts < todayStart) "Tegnap azt mondtad" else "Ma már mondtad"
        return "$text $whenWord: „${ep.text}”"
    }

    /**
     * Feladat-említés hozzáfűzése (reggel 5-9 között, naponta max egyszer).
     * A ViewModel maybeAddTaskCallback-jének logikája, esemény-függés nélkül.
     * Fáradt / szomorú hangulatnál rövidebben, feladatnevek nélkül.
     */
    fun addTasks(tools: Tools, settings: Settings, hour: Int, text: String): String {
        if (hour !in 5..9) return text
        if (!settings.remindTasks) return text
        if (tools.tasksGreetedToday()) return text
        val today = try { tools.todayTasks() } catch (_: Exception) { return text }
        val overdue = try { tools.overdueTasks() } catch (_: Exception) { emptyList() }
        if (today.isEmpty() && overdue.isEmpty()) return text
        tools.markTasksGreeted()
        val tired = tools.currentMoodLabel() in listOf("fáradt", "szomorú")
        return if (tired) {
            "$text Ma ${today.size} feladatod van" + if (overdue.isNotEmpty()) ", ebből ${overdue.size} lejárt." else "."
        } else {
            val names = (today - overdue.toSet()).take(3).joinToString(", ") { it.title }
            "$text Ma ${today.size} feladatod van: $names." +
                if (overdue.isNotEmpty()) " Tegnapról maradt: " + overdue.take(2).joinToString(", ") { it.title } + "." else ""
        }
    }

    /**
     * Az értesítésbe kerülő rövid szöveg (1 mondatnyi tartalom, max ~120 karakter):
     * napszakos köszönés + a mai feladatok száma. Epizódot nem említ (az csak a
     * hangos köszönésben, naponta max egyszer szerepel), és a nap-jelzőket sem
     * fogyasztja el: ha az értesítést lesöprik, a későbbi arcos üdvözlés még
     * említheti a feladatokat és az epizódot.
     */
    fun notificationText(tools: Tools, settings: Settings, hour: Int): String {
        var text = baseGreeting(hour, tools.currentMoodLabel())
        if (settings.proactiveTaskMention && settings.remindTasks) {
            val today = try { tools.todayTasks() } catch (_: Exception) { emptyList() }
            val overdue = try { tools.overdueTasks() } catch (_: Exception) { emptyList() }
            if (today.isNotEmpty() || overdue.isNotEmpty()) {
                text += " Ma ${today.size} feladatod van" + if (overdue.isNotEmpty()) ", ebből ${overdue.size} lejárt." else "."
            }
        }
        return text.take(120)
    }
}
