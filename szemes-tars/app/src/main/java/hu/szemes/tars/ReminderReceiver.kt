package hu.szemes.tars

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Emlékeztető-ébresztő: az AlarmManager hívja a beállított időpontban.
 * Értesítést tesz ki (éjszaka 23:00–05:00 között csendesen), a feladatot
 * „emlékeztetve” jelöli; a hang az app megnyitásakor szólal meg
 * (a ViewModel a dueTasksToSpeak() listát mondja ki).
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent?) {
        try {
            if (intent?.action != ReminderScheduler.ACTION_REMINDER) return
            val id = intent.getLongExtra(ReminderScheduler.EXTRA_TASK_ID, -1L)
            if (id < 0) return
            val memory = Memory(ctx)
            val settings = Settings(ctx)
            if (!settings.remindTasks) return
            val task = memory.taskList().firstOrNull { it.id == id } ?: return
            if (task.done) return
            memory.markTaskNotified(id)
            ReminderScheduler.ensureChannel(ctx)
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            val night = hour >= 23 || hour < 5
            val channelId = if (night) ReminderScheduler.QUIET_CHANNEL_ID else ReminderScheduler.CHANNEL_ID
            val open = Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pi = PendingIntent.getActivity(
                ctx, id.toInt(), open,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val builder = Notification.Builder(ctx, channelId)
                .setContentTitle("Emlékeztető")
                .setContentText(task.title.take(120))
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentIntent(pi)
                .setAutoCancel(true)
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            nm.notify(id.toInt(), builder.build())
            DiagLog.add("emlékeztető megjelent")
        } catch (_: Exception) {
            // A receiver hibája sosem omolhatja össze a rendszert.
        }
    }
}
