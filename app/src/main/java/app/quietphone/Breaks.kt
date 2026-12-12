package app.quietphone

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Short, limited breaks when Instagram and Facebook are allowed to open. */
object Breaks {
    private fun today() = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())

    fun used(s: Settings): Int = if (s.breaksDay == today()) s.breaksUsedRaw else 0

    fun left(s: Settings): Int = (s.breaksPerDay - used(s)).coerceAtLeast(0)

    /** True while a break is running (and focus isn't on). */
    fun active(s: Settings): Boolean = System.currentTimeMillis() < s.breakUntil && !Focus.isActive(s)

    private fun nowMinutes(): Int {
        val c = Calendar.getInstance()
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }

    /** Why a break can't start now, or null if it can. */
    fun whyNot(s: Settings): String? = when {
        !s.breaksOn -> "Breaks are switched off in Settings."
        Focus.isActive(s) -> "No breaks during focus."
        active(s) -> "A break is already running."
        nowMinutes() < s.breakAfter -> "Breaks open at ${Focus.clock(s.breakAfter)}."
        left(s) == 0 -> "You've used today's breaks. They come back tomorrow."
        else -> null
    }

    fun start(s: Settings) {
        val day = today()
        val usedNow = if (s.breaksDay == day) s.breaksUsedRaw else 0
        s.breaksDay = day
        s.breaksUsedRaw = usedNow + 1
        s.breakUntil = System.currentTimeMillis() + s.breakMinutes * 60_000L
    }

    fun endText(s: Settings): String =
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(s.breakUntil))
}
