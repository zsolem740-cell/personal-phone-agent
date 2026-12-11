package hu.szemes.tars

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Reggeli beköszönés-ébresztő: az AlarmManager hívja 07:30-kor.
 * Egy értesítést tesz ki a 3.5 szerinti, szabályalapú szöveggel (modellhívás
 * és hálózat nélkül); a napi kvóta ilyenkor még nem fogy, csak a hangos
 * kimondáskor. Az értesítésre koppintva az app nyílik meg, és a
 * ViewModel.speakMorningGreeting() mondja ki a köszönést. A holnapi
 * értesítést itt ütemezi újra (az AlarmManager beállítása egyszeri).
 */
class GreetingReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent?) {
        try {
            if (intent?.action != GreetingScheduler.ACTION_GREETING) return
            val settings = Settings(ctx)
            if (!settings.proactiveHello || !settings.proactiveMorning) return
            if (!settings.alive) return
            val tools = Tools(ctx)
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            val text = ProactiveText.notificationText(tools, settings, hour)
            GreetingScheduler.ensureChannel(ctx)
            val open = Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(GreetingScheduler.EXTRA_MORNING_TEXT, text)
            }
            val pi = PendingIntent.getActivity(
                ctx, 9001, open,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val builder = Notification.Builder(ctx, GreetingScheduler.CHANNEL_ID)
                .setContentTitle("Szemes társ")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentIntent(pi)
                .setAutoCancel(true)
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            nm.notify(9001, builder.build())
            DiagLog.add("reggeli beköszönés kiküldve")
            GreetingScheduler.scheduleIfEnabled(ctx)
        } catch (_: Exception) {
            // A receiver hibája sosem omolhatja össze a rendszert.
        }
    }
}
