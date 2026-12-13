package app.quietphone

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Short, limited breaks when Instagram and Facebook are allowed to open. */
object Breaks {
    private fun today() = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())

    /** Applies a waiting break change once its time has come. */
    fun applyPending(s: Settings) {
        val at = s.pendingBreaksAt
        if (at == 0L || System.currentTimeMillis() < at) return
        if (s.pendingBreakMinutes > 0) s.breakMinutes = s.pendingBreakMinutes
        if (s.pendingBreaksPerDay > 0) s.breaksPerDay = s.pendingBreaksPerDay
        if (s.pendingBreaksOn) s.breaksOn = true
        clearPending(s)
    }

    fun clearPending(s: Settings) {
        s.pendingBreakMinutes = 0; s.pendingBreaksPerDay = 0; s.pendingBreaksOn = false; s.pendingBreaksAt = 0L
    }

    /** "15 minutes, 4 a day at 9:10 AM", or null when nothing is waiting. */
    fun pendingText(s: Settings): String? {
        applyPending(s)
        if (s.pendingBreaksAt == 0L) return null
        val mins = if (s.pendingBreakMinutes > 0) s.pendingBreakMinutes else s.breakMinutes
        val count = if (s.pendingBreaksPerDay > 0) s.pendingBreaksPerDay else s.breaksPerDay
        val at = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(s.pendingBreaksAt))
        return "$mins minutes, $count a day, from $at"
    }

    fun used(s: Settings): Int = if (s.breaksDay == today()) s.breaksUsedRaw else 0

    fun left(s: Settings): Int { applyPending(s); return (s.breaksPerDay - used(s)).coerceAtLeast(0) }

    /** True while a break is running (and focus isn't on). */
    fun active(s: Settings): Boolean = System.currentTimeMillis() < s.breakUntil && !Focus.isActive(s)

    /** Why a break can't start now, or null if it can. */
    fun whyNot(s: Settings): String? = applyPending(s).let { when {
        !s.breaksOn -> "Breaks are switched off in Settings."
        Focus.isActive(s) -> "No breaks during focus."
        active(s) -> "A break is already running."
        left(s) == 0 -> "You've used today's breaks. They come back tomorrow."
        else -> null
    } }

    fun start(s: Settings) {
        applyPending(s)
        val day = today()
        val usedNow = if (s.breaksDay == day) s.breaksUsedRaw else 0
        s.breaksDay = day
        s.breaksUsedRaw = usedNow + 1
        s.breakUntil = System.currentTimeMillis() + s.breakMinutes * 60_000L
    }

    fun endText(s: Settings): String =
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(s.breakUntil))
}
