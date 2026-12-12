package app.quietphone

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Counts how many times Quiet Phone closed a distraction today. Kept on the phone. */
object Stats {
    private fun today() = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())

    fun record(context: Context) {
        val p = context.getSharedPreferences("stats", Context.MODE_PRIVATE)
        val day = today()
        val count = if (p.getString("day", "") == day) p.getInt("count", 0) else 0
        p.edit().putString("day", day).putInt("count", count + 1).apply()
    }

    fun blockedToday(context: Context): Int {
        val p = context.getSharedPreferences("stats", Context.MODE_PRIVATE)
        return if (p.getString("day", "") == today()) p.getInt("count", 0) else 0
    }
}
