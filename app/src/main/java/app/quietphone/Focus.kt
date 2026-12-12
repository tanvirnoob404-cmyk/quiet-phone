package app.quietphone

import android.content.Context
import android.content.Intent
import android.provider.Settings as AndroidSettings
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager
import java.util.Calendar

/**
 * Focus hours: between the start and end time you set, every app except the ones
 * you allow sends you back to the home screen. Quiet Phone's settings are locked until it ends.
 */
object Focus {

    /** Minutes since midnight, now. */
    private fun nowMinutes(): Int {
        val c = Calendar.getInstance()
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }

    fun isActive(s: Settings): Boolean = isActive(s.focusOn, s.focusStart, s.focusEnd)

    fun isActive(on: Boolean, start: Int, end: Int): Boolean {
        if (!on) return false
        val now = nowMinutes()
        return when {
            start == end -> true                     // same time = all day
            start < end -> now in start until end    // e.g. 09:00 to 17:00
            else -> now >= start || now < end        // e.g. 22:00 to 07:00
        }
    }

    /** 12-hour time with AM or PM, e.g. 9:00 PM. */
    fun clock(minutes: Int): String {
        val h = minutes / 60
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "%d:%02d %s".format(h12, minutes % 60, if (h < 12) "AM" else "PM")
    }

    /** How long the window lasts, in minutes (same start and end = all day). */
    fun lengthMinutes(start: Int, end: Int): Int {
        val d = ((end - start) % 1440 + 1440) % 1440
        return if (d == 0) 1440 else d
    }

    fun lengthText(start: Int, end: Int): String {
        val d = lengthMinutes(start, end)
        val h = d / 60
        val m = d % 60
        val hours = if (h == 1) "1 hour" else "$h hours"
        return when {
            h == 0 -> "$m minutes"
            m == 0 -> hours
            else -> "$hours $m minutes"
        }
    }

    /** Apps that always stay open during focus hours, so the phone still works. */
    fun essentials(context: Context): Set<String> {
        val out = mutableSetOf(
            context.packageName,
            "android",
            "com.android.systemui",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.server.telecom",
            "com.android.phone",
            "com.android.emergency",
            "com.google.android.dialer",
            "com.android.dialer",
            "com.samsung.android.dialer",
            "com.android.incallui",
        )
        val pm = context.packageManager
        // Home screen apps.
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .forEach { out += it.activityInfo.packageName }
        // Phone app.
        runCatching {
            (context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager).defaultDialerPackage
        }.getOrNull()?.let { out += it }
        // Keyboards, so you can type in Quiet Phone.
        runCatching {
            (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                .enabledInputMethodList.forEach { out += it.packageName }
        }
        AndroidSettings.Secure.getString(context.contentResolver, AndroidSettings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore('/')?.let { out += it }
        return out
    }
}
