package app.quietphone

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.Worker
import androidx.work.WorkerParameters

/** A few times a day, one quiet notification says how much is waiting. */
class DigestWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        // Only count what arrived since the last summary.
        val prefs = applicationContext.getSharedPreferences("digest", Context.MODE_PRIVATE)
        val since = prefs.getLong("last", 0L)
        val waiting = HeldStore(applicationContext).all().filter { it.verdict == Verdict.LATER.name && it.time > since }
        prefs.edit().putLong("last", System.currentTimeMillis()).apply()
        if (waiting.isEmpty()) return Result.success()

        val byApp = waiting.groupingBy { it.app }.eachCount().entries.joinToString(", ") { "${it.value} ${it.key}" }
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(FilterService.CHANNEL_DIGEST, "Digest", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            applicationContext, 0, Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(applicationContext, FilterService.CHANNEL_DIGEST)
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentTitle("${waiting.size} can wait")
            .setContentText(byApp)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(1, n) }
        return Result.success()
    }
}
