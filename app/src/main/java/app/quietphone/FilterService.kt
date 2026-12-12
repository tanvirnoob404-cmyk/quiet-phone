package app.quietphone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Sees each notification from the watched apps, sorts it, removes the original,
 * and keeps it in Quiet Phone's inbox. Important ones also get one alert from Quiet Phone.
 *
 * Tip: set WhatsApp, Instagram, Facebook and Gmail notifications to Silent in Android settings,
 * so only Quiet Phone's own alerts make a sound.
 */
class FilterService : NotificationListenerService() {

    private val worker = Executors.newSingleThreadExecutor()
    private val seen = LinkedHashSet<Int>()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // Money apps are never read, whatever happens.
        if (Safety.isMoneyApp(this, sbn.packageName)) return
        val appName = Settings.WATCHED[sbn.packageName] ?: return
        // Switched off under "Apps to include": leave it alone.
        val included = Settings(this).includedGroups
        if (Settings.INCLUDE_GROUPS.none { (group, pkgs) -> group in included && sbn.packageName in pkgs }) return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return

        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        // Codes, PINs and money alerts are left alone: not kept, not sorted, not sent to Claude, not removed.
        if (Safety.isSensitive(this, title, text)) return

        // Apps often re-post the same notification; sort each message once.
        val fingerprint = (sbn.packageName + title + text).hashCode()
        synchronized(seen) {
            if (!seen.add(fingerprint)) return
            if (seen.size > 300) seen.remove(seen.first())
        }

        val id = UUID.randomUUID().toString()
        ReplyRegistry.findReplyAction(n)?.let { ReplyRegistry.put(id, it) }
        val key = sbn.key

        worker.execute {
            val verdict = Classifier(Settings(this)).classify(appName, title, text)
            HeldStore(this).add(Held(id, System.currentTimeMillis(), appName, title, text, verdict.name))
            // The original goes away; Quiet Phone holds the message (and its reply button) instead.
            runCatching { cancelNotification(key) }
            if (verdict == Verdict.IMPORTANT) alert(appName, title, text)
        }
    }

    private fun alert(app: String, title: String, text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_IMPORTANT, "Needs you", NotificationManager.IMPORTANCE_HIGH)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_IMPORTANT)
            .setSmallIcon(R.drawable.ic_stat_quiet)
            .setContentTitle("$app: $title")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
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
