package hu.szemes.tars

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Emlékeztetők ütemezése AlarmManagerrel (pontos, Doze alatt is felébred).
 * Előtér-szolgáltatás nincs: az értesítést a ReminderReceiver teszi ki,
 * a hang az app megnyitásakor szólal meg (lásd Tools.dueTasksToSpeak).
 */
object ReminderScheduler {
    const val CHANNEL_ID = "szemes_tars_reminders"
    const val QUIET_CHANNEL_ID = "szemes_tars_reminders_quiet"
    const val ACTION_REMINDER = "hu.szemes.tars.ACTION_REMINDER"
    const val EXTRA_TASK_ID = "task_id"

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val ch = NotificationChannel(CHANNEL_ID, "Emlékeztetők", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "A Szemes társ feladat-emlékeztetői"
        }
        nm.createNotificationChannel(ch)
        if (nm.getNotificationChannel(QUIET_CHANNEL_ID) == null) {
            val quiet = NotificationChannel(QUIET_CHANNEL_ID, "Emlékeztetők (éjszaka)", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Éjszakai, csendes feladat-emlékeztetők"
            }
            nm.createNotificationChannel(quiet)
        }
    }

    /** Megadható-e pontos ébresztő (Android 12+ rendszerbeállítás). */
    fun canScheduleExactAlarms(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return false
        return am.canScheduleExactAlarms()
    }

    private fun pendingIntent(ctx: Context, taskId: Long): PendingIntent {
        val intent = Intent(ctx, ReminderReceiver::class.java).apply {
            action = ACTION_REMINDER
            putExtra(EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getBroadcast(
            ctx, taskId.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * Emlékeztető ütemezése. Visszaadja, hogy pontos ütemezés sikerült-e;
     * ha nem (nincs pontos-é Bresztő engedély), nem pontos tartalékkal ütemez.
     */
    fun schedule(ctx: Context, taskId: Long, at: Long, title: String): Boolean {
        ensureChannel(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return false
        val pi = pendingIntent(ctx, taskId)
        return if (canScheduleExactAlarms(ctx)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            true
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            false
        }
    }

    fun cancel(ctx: Context, taskId: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        try { am.cancel(pendingIntent(ctx, taskId)) } catch (_: Exception) {}
    }

    /** Újraindítás után az összes még esedékes, meg nem jelent emlékeztető újraütemezése. */
    fun rescheduleAll(ctx: Context) {
        val now = System.currentTimeMillis()
        val memory = Memory(ctx)
        val tasks = memory.openTasks().filter { it.remindAt != null && it.remindAt > now && !it.notified }
        tasks.forEach { schedule(ctx, it.id, it.remindAt!!, it.title) }
        if (tasks.isNotEmpty()) DiagLog.add("emlékeztetők újraütemezve: ${tasks.size} db")
    }
}
