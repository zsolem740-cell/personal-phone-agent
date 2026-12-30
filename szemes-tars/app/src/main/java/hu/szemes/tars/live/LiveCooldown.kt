package hu.szemes.tars

import java.util.Calendar
import java.util.TimeZone

/**
 * Várakozási idő kerethiba után (tiszta, Android-függés nélkül,
 * JVM-teszttel ellenőrizhető). Első alkalommal 60 másodperc; ha 10 percen
 * belül újra előjön, a következő csendes-óceáni éjfélig tart a tiltás —
 * a Google napi kerete akkor nullázódik. Ez alatt az Élő gomb egyből a
 * láncot indítja (a döntést a LiveGate blocked jelzője kapja).
 */
class LiveCooldown {

    private var firstQuotaMs = 0L
    private var blockedUntilMs = 0L

    /** Kerethiba jelzése; a tiltás végéig tartó időbélyeget adja vissza. */
    fun onQuota(nowMs: Long): Long {
        blockedUntilMs = if (firstQuotaMs != 0L && nowMs - firstQuotaMs < TEN_MINUTES_MS) {
            nextPacificMidnight(nowMs)
        } else {
            firstQuotaMs = nowMs
            nowMs + FIRST_BLOCK_MS
        }
        return blockedUntilMs
    }

    /** Tiltás alatt van-e a Live az adott pillanatban. */
    fun blocked(nowMs: Long): Boolean = nowMs < blockedUntilMs

    companion object {
        const val FIRST_BLOCK_MS = 60_000L
        const val TEN_MINUTES_MS = 600_000L

        private val PACIFIC: TimeZone = TimeZone.getTimeZone("America/Los_Angeles")

        /** A következő csendes-óceáni (helyi) éjfél időbélyege, nyári és téli időszámításban is helyesen. */
        internal fun nextPacificMidnight(nowMs: Long): Long {
            val cal = Calendar.getInstance(PACIFIC)
            cal.timeInMillis = nowMs
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.add(Calendar.DAY_OF_YEAR, 1)
            return cal.timeInMillis
        }
    }
}
