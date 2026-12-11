package app.quietphone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import java.util.concurrent.Executors

/**
 * Sees each notification from the watched apps, sorts it, and then:
 *  - IMPORTANT: shows one clear alert from Quiet Phone that opens the original app.
 *  - LATER / IGNORE: removes it from the notification shade and keeps it for the digest.
 *
 * Tip: set WhatsApp, Instagram, Facebook and Gmail notifications to Silent in Android settings,
 * so only Quiet Phone's own alerts make a sound.
 */
class FilterService : NotificationListenerService() {

    private val worker = Executors.newSingleThreadExecutor()
    private val seen = LinkedHashSet<Int>()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val appName = Settings.WATCHED[sbn.packageName] ?: return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return

        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        // Apps often re-post the same notification; sort each message once.
        val fingerprint = (sbn.packageName + title + text).hashCode()
        synchronized(seen) {
            if (!seen.add(fingerprint)) return
            if (seen.size > 300) seen.remove(seen.first())
        }

        val key = sbn.key
        val openApp = n.contentIntent
        worker.execute {
            val settings = Settings(this)
            when (val verdict = Classifier(settings).classify(appName, title, text)) {
                Verdict.IMPORTANT -> alert(appName, title, text, openApp)
                Verdict.LATER, Verdict.IGNORE -> {
                    HeldStore(this).add(Held(System.currentTimeMillis(), appName, title, text, verdict.name))
                    runCatching { cancelNotification(key) }
                }
            }
        }
    }

    private fun alert(app: String, title: String, text: String, openApp: PendingIntent?) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_IMPORTANT, "Needs you", NotificationManager.IMPORTANCE_HIGH)
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_IMPORTANT)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("$app: $title")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify((app + title + text).hashCode(), notification) }
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_IMPORTANT = "important"
        const val CHANNEL_DIGEST = "digest"
    }
}
