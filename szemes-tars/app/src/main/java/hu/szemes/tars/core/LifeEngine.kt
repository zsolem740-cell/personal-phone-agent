package hu.szemes.tars

/**
 * Living Life Engine – Life Core fázis (2026-12-12).
 *
 * Egyetlen központi viselkedési állapotgép, amely a korábban három külön
 * mechanizmusként élő arcvezérlést hangolja össze:
 *  1. beszélgetés-mód (TalkMode + a válasz/hallgatás hangulata),
 *  2. hangulat (Mood: válaszcímke, mosoly, reakciók),
 *  3. tétlen logika (körbenézés, arckifejezés-villanás, álmosodás).
 *
 * Ez belső architekturális refaktor: a vizuális megjelenés és az időzítés
 * nem változik, új érzelem, animáció vagy virtuális belső változó nem
 * kerül be. A döntési szabályok a régi kód sorrendjét követik pontosan
 * (lásd [resolveFaceMood] és [idleAllowed]), a tesztek a régi és az új
 * működést hasonlítják össze.
 *
 * Tiszta Kotlin, Androidtól független, a DecisionEngine mintájára.
 */
class LifeEngine {

    /** Viselkedési állapotok – csak a már meglévő viselkedésekből. */
    enum class State(val priority: Int) {
        /** Nyugodt jelenlét, tétlen mozgások engedélyezettek. */
        IDLE(0),

        /** Álmosodás hosszú tétlenség után. */
        SLEEPY(10),

        /** Rövid arckifejezés-villanás tétlenül. */
        EXPRESSING(20),

        /** Mosolyra adott vidám arc. */
        REACTING(30),

        /** Gondolkodás: a válasz készül, a hang még nem indult el. */
        THINKING(40),

        /** Hallgatás: a felhasználó beszél. */
        LISTENING(50),

        /** Beszéd: csak a tényleges hangindulástól (száj-szinkron). */
        SPEAKING(60),
    }

    /** Melyik mechanizmus kér állapotot; ütközésnél a prioritás dönt. */
    enum class Source {
        IDLE_LOGIC,
        FACE,
        REACTION,
        CONVERSATION,
    }

    var state: State = State.IDLE
        private set

    /** PAUSE LIFE: az önálló (tétlen/reakciós) viselkedés szünetel,
     *  a beszélgetés nem. Alapból nincs szüneteltetve. */
    var paused: Boolean = false
        private set

    fun pause() {
        paused = true
        if (state.priority < State.THINKING.priority) state = State.IDLE
    }

    fun resume() {
        paused = false
    }

    /**
     * Állapotkérés prioritáskezeléssel: alacsonyabb prioritású kérés nem
     * írja felül a magasabbat, így két mechanizmus nem vezérelheti
     * egyszerre konfliktusosan az arcot. Szüneteltetés alatt csak a
     * beszélgetés állapotai (THINKING/LISTENING/SPEAKING) engedélyezettek.
     * Visszaadja, hogy a kérés érvényesült-e.
     */
    fun request(next: State, source: Source): Boolean {
        if (paused && source != Source.CONVERSATION) return false
        if (next == State.IDLE) {
            // Visszatérés nyugalomba mindig megengedett (életciklus).
            state = State.IDLE
            return true
        }
        if (next.priority < state.priority && state != State.IDLE) return false
        state = next
        return true
    }

    /** Életciklus: háttérbe kerüléskor szünet, előtérben folytatás. */
    fun onBackground() = pause()

    fun onForeground() = resume()

    companion object {
        /** A beszélgetés/hangulat hangulatából a megfelelő viselkedési állapot. */
        fun stateFor(mood: Mood): State = when (mood) {
            Mood.SPEAKING -> State.SPEAKING
            Mood.LISTENING -> State.LISTENING
            Mood.THINKING -> State.THINKING
            Mood.SLEEPY -> State.SLEEPY
            Mood.NEUTRAL -> State.IDLE
            else -> State.REACTING
        }

        /**
         * A ténylegesen kirajzolt arckifejezés – a régi sorrend pontosan:
         * beszélgetési hangulat > mosoly > tétlen villanás > álmosodás >
         * semleges. Ez a három mechanizmus központi összehangolása.
         */
        fun resolveFaceMood(uiMood: Mood, smiling: Boolean, flash: Mood?, sleepy: Boolean): Mood = when {
            uiMood != Mood.NEUTRAL -> uiMood
            smiling -> Mood.HAPPY
            flash != null -> flash
            sleepy -> Mood.SLEEPY
            else -> Mood.NEUTRAL
        }

        /**
         * Futhat-e a tétlen logika (körbenézés, villanás)? A régi feltétel
         * pontosan: csak élő módban, semleges hangulatnál, arc nélkül,
         * nem álmosan. Beszélgetés közben soha.
         */
        fun idleAllowed(alive: Boolean, uiMood: Mood, faceVisible: Boolean, sleepy: Boolean): Boolean =
            alive && uiMood == Mood.NEUTRAL && !faceVisible && !sleepy

        /** Álmosodhat-e (90 mp tétlenség után)? A régi feltétel pontosan. */
        fun sleepyAllowed(uiMood: Mood, faceVisible: Boolean): Boolean =
            uiMood == Mood.NEUTRAL && !faceVisible
    }
}
