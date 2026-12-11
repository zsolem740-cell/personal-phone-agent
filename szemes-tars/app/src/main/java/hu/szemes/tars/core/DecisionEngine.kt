package hu.szemes.tars

import kotlin.random.Random

/**
 * Szabályalapú döntési motor: egy eseményből (arc megjelent, telefon megrázva) dönt arról, hogy a társ
 * megszólaljon, csak az arcával reagáljon, vagy maradjon csendben. Nem használ modellt és internetet.
 * Tiszta Kotlin, Androidtól független, ezért külön tesztelhető.
 */
class DecisionEngine {

    sealed class Event {
        /** Az előlapi kamera arcot lát egy hosszabb szünet után. */
        object FaceAppeared : Event()

        /** A telefont erősen megrázták. */
        object Shake : Event()
    }

    sealed class Decision {
        object Silent : Decision()

        /** Csak arckifejezés, hang nélkül. */
        data class Express(val mood: Mood) : Decision()

        /** Rövid mondat hanggal és arckifejezéssel. */
        data class Say(val text: String, val mood: Mood, val minGapMs: Long = 4000) : Decision()
    }

    /** A pillanatnyi helyzet, amit a döntés figyelembe vesz. */
    data class Situation(
        val nowMs: Long,
        val hour: Int,
        val alive: Boolean,
        /** Beszélgetés vagy másik reakció folyik: ilyenkor nem szólunk közbe. */
        val busy: Boolean,
        /** Személyiségfájl: kezdeményezhet-e magától. */
        val proactive: Boolean,
        /** Személyiségfájl: éjszaka hangtalan marad. */
        val respectSilence: Boolean,
        /** A felhasználó aktuális hangulata (fáradt, szomorú, boldog...), ha ismert; null, ha nem. */
        val userMood: String? = null,
        /** A Beállítások főkapcsolója (és az arcos üdvözlés rész-kapcsolója): ha KI, a társ nem kezdeményez.
         *  A személyiségfájl `proactive` mezőjénél erősebb. */
        val proactiveEnabled: Boolean = true,
        /** Ma hány hangos kezdeményezés volt már (arcos üdvözlés + reggeli beköszönés együtt). */
        val initiativesToday: Int = 0,
        /** Hány perce volt az utolsó hangos kezdeményezés; Int.MAX_VALUE, ha ma még nem volt. */
        val minutesSinceLastInitiative: Int = Int.MAX_VALUE,
    )

    companion object {
        /** Naponta legfeljebb ennyi hangos kezdeményezés lehet. */
        const val MAX_INITIATIVES_PER_DAY = 3

        /** Két hangos kezdeményezés között legalább ennyi percnek kell eltelnie. */
        const val MIN_INITIATIVE_GAP_MIN = 60
    }

    private val shakes = ArrayDeque<Long>()
    private var shakeQuietUntil = 0L

    fun decide(e: Event, s: Situation): Decision {
        if (!s.alive || s.busy) return Decision.Silent
        val quietNight = s.respectSilence && (s.hour >= 23 || s.hour < 5)
        return when (e) {
            Event.FaceAppeared -> greeting(s, quietNight)
            Event.Shake -> shake(s, quietNight)
        }
    }

    private fun greeting(s: Situation, quietNight: Boolean): Decision {
        if (!s.proactive || !s.proactiveEnabled) return Decision.Silent
        if (quietNight) return Decision.Express(Mood.HAPPY)
        // Gyakorisági korlát: naponta max 3 hangos kezdeményezés, legalább 60 perc szünet.
        // Ha a kvóta vagy a szünet nem engedi, csak arckifejezés, hang nélkül.
        if (s.initiativesToday >= MAX_INITIATIVES_PER_DAY || s.minutesSinceLastInitiative < MIN_INITIATIVE_GAP_MIN) {
            return Decision.Express(Mood.HAPPY)
        }
        // Ha a felhasználó fáradt, szomorú vagy beteg, a köszönés is halkabb, nem vidám.
        when (s.userMood) {
            "fáradt" -> return Decision.Say("Szia, hogy vagy?", Mood.NEUTRAL, minGapMs = 0)
            "szomorú", "beteg" -> return Decision.Say("Szia, hogy vagy?", Mood.SAD, minGapMs = 0)
        }
        val text = when (s.hour) {
            in 5..9 -> "Jó reggelt!"
            in 10..17 -> "Szia!"
            in 18..22 -> "Jó estét!"
            else -> "Szia! Még fent vagy?"
        }
        return Decision.Say(text, Mood.HAPPY, minGapMs = 0)
    }

    private fun shake(s: Situation, quietNight: Boolean): Decision {
        val now = s.nowMs
        if (now < shakeQuietUntil) return Decision.Silent
        while (shakes.isNotEmpty() && now - shakes.first() > 60_000L) shakes.removeFirst()
        shakes.addLast(now)
        val n = shakes.size
        if (n >= 4) {
            // sokat rázták: megsértődik, és két percig nem reagál a rázásra
            shakeQuietUntil = now + 120_000L
            shakes.clear()
            return if (quietNight) Decision.Express(Mood.ANGRY) else Decision.Say("Elég volt, megsértődtem!", Mood.ANGRY)
        }
        if (quietNight) return Decision.Express(Mood.SURPRISED)
        if (n >= 2) return Decision.Say("Hé, ne rázz!", Mood.ANGRY)
        return when (Random.nextInt(3)) {
            0 -> Decision.Say("Hé, ne rázz!", Mood.ANGRY)
            1 -> Decision.Say("Hoppá!", Mood.SURPRISED)
            else -> Decision.Say("Szédülök!", Mood.SURPRISED)
        }
    }
}
