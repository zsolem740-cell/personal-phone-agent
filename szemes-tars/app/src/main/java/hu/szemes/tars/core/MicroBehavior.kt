package hu.szemes.tars

import kotlin.random.Random

/**
 * Living Life Engine – Micro Life első kör (2026-12-13).
 *
 * Apró életszerű tétlen mozgások súlyozott véletlennel, kizárólag a már
 * meglévő rajzokra és animációkra építve. Új grafika, új érzelem és
 * szimulált belső állapot nincs. A dobogó szív és a rázás-reakció nem
 * része a véletlen készletnek: azok eseményvezéreltek maradnak.
 *
 * A döntés tiszta Kotlin, Androidtól független, a LifeEngine és a
 * DecisionEngine mintájára; a MainActivity csak végrehajtja. A
 * véletlenforrás injektálható, hogy a tesztek determinisztikusak
 * legyenek.
 */
class MicroBehavior(private val random: Random = Random.Default) {

    /** Tétlen mozgások – csak meglévő arcokból és pislogásból. */
    enum class Movement {
        /** Pihenés: semmi, csak a szokásos pislogás. A leggyakoribb. */
        REST,

        /** Nyugodt körbenézés oldalra. */
        LOOK_AROUND,

        /** Kíváncsi tekintet: nagyobb ívű körbenézés gondolkodó arccal. */
        CURIOUS,

        /** Kacsintás (Mood.WINK). */
        WINK,

        /** Vidám villanás (Mood.HAPPY). */
        HAPPY,

        /** Gondolkodó szem (Mood.THINKING). */
        THINKING,

        /** Meglepett villanás (Mood.SURPRISED). */
        SURPRISED,

        /** Dupla pislogás a meglévő pislogás-animációval. */
        DOUBLE_BLINK,

        /** Lassú, nyugodt pislogás a meglévő pislogás-animációval. */
        SLOW_BLINK,
    }

    /** Pislogás-mód a két archoz (robot szem és maci ugyanúgy). */
    enum class BlinkMode { NORMAL, DOUBLE, SLOW }

    /**
     * Egy döntés: melyik mozgás, mennyi várakozás előtte, mennyi ideig
     * tart, és mi a végrehajtás paramétere (tekintet iránya, villanás
     * hangulata, pislogás-mód). Egyszerre csak egy mozgás futhat: a
     * hívó a döntéseket sorban hajtja végre, új döntés csak az előző
     * lejárta után születik.
     */
    data class Decision(
        val movement: Movement,
        val waitMs: Long,
        val durationMs: Long,
        val gazeX: Float? = null,
        val gazeY: Float? = null,
        val flashMood: Mood? = null,
        val blinkMode: BlinkMode = BlinkMode.NORMAL,
    )

    private var previous: Movement? = null

    /**
     * Következő mozgás, vagy null, ha most nem indulhat tétlen mozgás:
     * alive KI, PAUSE alatt, vagy beszélgetési/reakciós állapotban
     * (LISTENING/THINKING/SPEAKING/REACTING/EXPRESSING) soha. Álmos
     * állapotban csak lassú pislogás jöhet.
     */
    fun next(
        state: LifeEngine.State,
        alive: Boolean,
        paused: Boolean,
        sleepy: Boolean,
        hour: Int,
    ): Decision? {
        if (!alive || paused) return null
        if (state != LifeEngine.State.IDLE && state != LifeEngine.State.SLEEPY) return null
        val wait = waitMs(hour)
        if (sleepy || state == LifeEngine.State.SLEEPY) {
            previous = Movement.SLOW_BLINK
            return Decision(
                movement = Movement.SLOW_BLINK,
                waitMs = wait * SLEEPY_WAIT_MULTIPLIER,
                durationMs = SLOW_BLINK_MS,
                blinkMode = BlinkMode.SLOW,
            )
        }
        val movement = pick(hour)
        previous = movement
        return when (movement) {
            Movement.REST -> Decision(movement, wait, random.nextLong(REST_MIN_MS, REST_MAX_MS + 1))
            Movement.LOOK_AROUND -> Decision(
                movement, wait, random.nextLong(LOOK_MIN_MS, LOOK_MAX_MS + 1),
                gazeX = random.nextFloat() * 2f - 1f,
                gazeY = random.nextFloat() - 0.5f,
            )
            Movement.CURIOUS -> Decision(
                movement, wait, FLASH_MS,
                gazeX = if (random.nextBoolean()) {
                    -(0.6f + random.nextFloat() * 0.4f)
                } else {
                    0.6f + random.nextFloat() * 0.4f
                },
                gazeY = -random.nextFloat() * 0.5f,
                flashMood = Mood.THINKING,
            )
            Movement.WINK -> Decision(movement, wait, FLASH_MS, flashMood = Mood.WINK)
            Movement.HAPPY -> Decision(movement, wait, FLASH_MS, flashMood = Mood.HAPPY)
            Movement.THINKING -> Decision(movement, wait, FLASH_MS, flashMood = Mood.THINKING)
            Movement.SURPRISED -> Decision(movement, wait, FLASH_MS, flashMood = Mood.SURPRISED)
            Movement.DOUBLE_BLINK -> Decision(
                movement, wait, DOUBLE_BLINK_MS, blinkMode = BlinkMode.DOUBLE,
            )
            Movement.SLOW_BLINK -> Decision(
                movement, wait, SLOW_BLINK_MS, blinkMode = BlinkMode.SLOW,
            )
        }
    }

    /** Súlyozott választás; az előző mozgás ismétlése kizárt (pihenés kivétel). */
    private fun pick(hour: Int): Movement {
        val weights = weights(hour).filterKeys { it == Movement.REST || it != previous }
        val total = weights.values.sum()
        var roll = random.nextInt(total)
        for ((movement, weight) in weights) {
            if (roll < weight) return movement
            roll -= weight
        }
        return Movement.REST
    }

    private fun waitMs(hour: Int): Long {
        val base = random.nextLong(WAIT_MIN_MS, WAIT_MAX_MS + 1)
        return (base * waitMultiplier(hour)).toLong()
    }

    companion object {
        // Súlyok (összesen 100) – telefonos próba után egy helyen hangolhatók.
        // A pihenés 40%: a visszafogottság a társ-jelleg, nem a túlmozgás.
        val BASE_WEIGHTS: Map<Movement, Int> = linkedMapOf(
            Movement.REST to 40,
            Movement.LOOK_AROUND to 25,
            Movement.CURIOUS to 10,
            Movement.WINK to 6,
            Movement.HAPPY to 6,
            Movement.THINKING to 5,
            Movement.SURPRISED to 3,
            Movement.DOUBLE_BLINK to 3,
            Movement.SLOW_BLINK to 2,
        )

        /** Játékos mozgások: este és éjszaka ezek súlya csökken. */
        val PLAYFUL: Set<Movement> = setOf(Movement.WINK, Movement.HAPPY, Movement.SURPRISED)

        const val WAIT_MIN_MS = 2500L
        const val WAIT_MAX_MS = 6500L
        const val REST_MIN_MS = 4000L
        const val REST_MAX_MS = 10000L
        const val LOOK_MIN_MS = 1200L
        const val LOOK_MAX_MS = 2500L
        const val FLASH_MS = 1600L
        const val DOUBLE_BLINK_MS = 500L
        const val SLOW_BLINK_MS = 600L
        const val SLEEPY_WAIT_MULTIPLIER = 2L

        /** Esti lassulás 21:00-tól; éjszaka (23:00–05:00) a leglassabb ütem. */
        fun isEvening(hour: Int): Boolean = hour in 21..22

        fun isNight(hour: Int): Boolean = hour >= 23 || hour < 5

        fun waitMultiplier(hour: Int): Double = when {
            isNight(hour) -> 2.0
            isEvening(hour) -> 1.5
            else -> 1.0
        }

        /**
         * Súlyok napszak szerint. Este a játékos mozgások súlya feleződik,
         * éjszaka negyedelődik; a felszabaduló súly a pihenéshez kerül,
         * így az összeg 100 marad, a pihenés aránya este és éjszaka nő.
         */
        fun weights(hour: Int): Map<Movement, Int> {
            val divisor = when {
                isNight(hour) -> 4
                isEvening(hour) -> 2
                else -> return BASE_WEIGHTS
            }
            val result = LinkedHashMap<Movement, Int>()
            var freed = 0
            for ((movement, weight) in BASE_WEIGHTS) {
                if (movement in PLAYFUL) {
                    val reduced = weight / divisor
                    freed += weight - reduced
                    result[movement] = reduced
                } else {
                    result[movement] = weight
                }
            }
            result[Movement.REST] = (result[Movement.REST] ?: 0) + freed
            return result
        }
    }
}
