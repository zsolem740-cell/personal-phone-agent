package hu.szemes.tars

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Értesítés-olvasó: a rendszer értesítéseit csak tárolja a helyi adatbázisba,
 * magától nem szólal meg, és nem használ hálózatot. Az értesítés-szöveg csak
 * a telefonon marad, és csak kifejezett kérdésre jut el a modellhez
 * (get_notifications eszköz). Alapból KI (Settings.readNotifications).
 */
class NotificationService : NotificationListenerService() {

    private val settings by lazy { Settings(this) }
    private val memory by lazy { Memory(this) }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try {
            if (!settings.readNotifications) return
            val pkg = sbn.packageName
            if (pkg == packageName || pkg == "android" || pkg == "com.android.systemui") return
            if (!settings.notifApps.contains(pkg)) return
            val n = sbn.notification ?: return
            val flags = n.flags
            if (flags and Notification.FLAG_ONGOING_EVENT != 0) return
            if (flags and Notification.FLAG_GROUP_SUMMARY != 0 || n.isGroupSummary) return
            if (n.priority < Notification.PRIORITY_DEFAULT) return
            val category = n.category.orEmpty()
            if (category == Notification.CATEGORY_PROGRESS || category == Notification.CATEGORY_SERVICE) return
            val extras = n.extras ?: return
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
            val group = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString().orEmpty().trim()
            val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty().trim()
            if (text.isBlank()) return
            val sender = if (group.isNotBlank() && title.isNotBlank()) "$group, $title" else title
            val appName = appName(pkg)
            val dedup = pkg + "|" + sbn.id + "|" + sbn.postTime
            memory.addNotification(pkg, appName, sender, text, category, dedup)
            DiagLog.add("értesítés érkezett: $appName")
        } catch (_: Exception) {
            // A listener hibája sosem omolhatja össze a service-t.
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        try {
            memory.removeNotificationByDedup(sbn.packageName + "|" + sbn.id + "|" + sbn.postTime)
        } catch (_: Exception) {
        }
    }

    private fun appName(pkg: String): String {
        NOTIF_APPS[pkg]?.let { return it }
        return try {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            pkg
        }
    }

    companion object {
        /** Az alapértelmezett 6 app: csomagnév -> megjelenített név. */
        val NOTIF_APPS = mapOf(
            "com.facebook.orca" to "Messenger",
            "com.whatsapp" to "WhatsApp",
            "com.viber.voip" to "Viber",
            "com.google.android.apps.messaging" to "SMS",
            "com.google.android.gm" to "Gmail",
            "com.google.android.dialer" to "Telefon",
        )

        /** Meg van-e adva a rendszerben az értesítés-hozzáférés ehhez az apphoz. */
        fun isListenerEnabled(context: Context): Boolean {
            return try {
                val enabled = android.provider.Settings.Secure.getString(
                    context.contentResolver, "enabled_notification_listeners"
                ).orEmpty()
                enabled.contains(context.packageName)
            } catch (_: Exception) {
                false
            }
        }
    }
}
