package hu.szemes.tars

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Reggeli beköszönés ütemezése AlarmManagerrel (pontos, Doze alatt is felébred),
 * a ReminderScheduler mintájára. Naponta legfeljebb egy értesítés, csak akkor,
 * ha a főkapcsoló és a reggeli értesítés is be van kapcsolva. A hang nem a
 * háttérben szólal meg: az értesítésre koppintva az app nyílik meg, és a
 * ViewModel speakMorningGreeting() mondja ki a köszönést.
 */
object GreetingScheduler {
    const val CHANNEL_ID = "szemes_tars_greeting"
    const val ACTION_GREETING = "hu.szemes.tars.ACTION_GREETING"

    /** Az értesítésre koppintva megnyíló appnak átadott beköszönés-szöveg. */
    const val EXTRA_MORNING_TEXT = "morning_text"

    /** A reggeli beköszönés időpontja (v1-ben fix): 07:30 = 450 perc. */
    const val MORNING_MINUTES = 450

    private const val REQUEST_CODE = 9001

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val ch = NotificationChannel(CHANNEL_ID, "Reggeli beköszönés", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "A Szemes társ reggeli beköszönése (naponta legfeljebb egyszer)"
        }
        nm.createNotificationChannel(ch)
    }

    private fun pendingIntent(ctx: Context): PendingIntent {
        val intent = Intent(ctx, GreetingReceiver::class.java).apply {
            action = ACTION_GREETING
        }
        return PendingIntent.getBroadcast(
            ctx, REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** A következő reggeli időpont (ma 07:30, ha még nem múlt el, különben holnap). */
    fun nextMorningTime(now: Long = System.currentTimeMillis()): Long {
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = now
            set(java.util.Calendar.HOUR_OF_DAY, MORNING_MINUTES / 60)
            set(java.util.Calendar.MINUTE, MORNING_MINUTES % 60)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= now) cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    /**
     * Ütemezés, ha a főkapcsoló és a reggeli értesítés is be van kapcsolva.
     * Visszaadja, hogy ütemezett-e; ha a pontos ébresztő engedélye hiányzik,
     * nem pontos tartalékkal ütemez (mint az emlékeztetőknél). Csendes órákra
     * (05:00 előttre) nem ütemeződik: a fix 07:30 ezt eleve kizárja.
     */
    fun scheduleIfEnabled(ctx: Context): Boolean {
        val settings = Settings(ctx)
        if (!settings.proactiveHello || !settings.proactiveMorning) return false
        if (MORNING_MINUTES < 5 * 60) return false
        ensureChannel(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return false
        val at = nextMorningTime()
        val pi = pendingIntent(ctx)
        if (ReminderScheduler.canScheduleExactAlarms(ctx)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
        return true
    }

    fun cancel(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        try { am.cancel(pendingIntent(ctx)) } catch (_: Exception) {}
    }

    /** Újraindítás utáni újraütemezés (a BootReceiver hívja). */
    fun reschedule(ctx: Context) {
        scheduleIfEnabled(ctx)
    }
}
