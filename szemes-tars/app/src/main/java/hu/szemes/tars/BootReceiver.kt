package hu.szemes.tars

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Újraindítás után az esedékes emlékeztetők újraütemezése
 * (az AlarmManager beállításai újraindításkor elvesznek).
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent?) {
        try {
            if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
            ReminderScheduler.rescheduleAll(ctx)
            GreetingScheduler.reschedule(ctx)
        } catch (_: Exception) {
            // A receiver hibája sosem omolhatja össze a rendszert.
        }
    }
}
