package app.quietphone

import android.content.Context

/** Your choices, kept on the phone. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Plain-words rules, e.g. "Important: Mom, my boss, anything about exams. Can wait: groups, offers." */
    var rules: String
        get() = prefs.getString("rules", DEFAULT_RULES)!!
        set(v) = prefs.edit().putString("rules", v).apply()

    /** Names that always count as important, one per line. Checked on the phone, nothing is sent. */
    var vipNames: String
        get() = prefs.getString("vip", "")!!
        set(v) = prefs.edit().putString("vip", v).apply()

    /** When off, only the VIP list is used and no notification text leaves the phone. */
    var useClaude: Boolean
        get() = prefs.getBoolean("useClaude", false)
        set(v) = prefs.edit().putBoolean("useClaude", v).apply()

    var apiKey: String
        get() = prefs.getString("apiKey", "")!!
        set(v) = prefs.edit().putString("apiKey", v.trim()).apply()

    var model: String
        get() = prefs.getString("model", "claude-opus-5-5")!!
        set(v) = prefs.edit().putString("model", v.trim()).apply()

    /** Closes Instagram and Facebook when they open (needs the Accessibility switch on). */
    var blockApps: Boolean
        get() = prefs.getBoolean("blockApps", true)
        set(v) = prefs.edit().putBoolean("blockApps", v).apply()

    /** Focus hours: block every app except the allowed ones between these times. */
    var focusOn: Boolean
        get() = prefs.getBoolean("focusOn", false)
        set(v) = prefs.edit().putBoolean("focusOn", v).apply()

    /** Minutes since midnight. */
    var focusStart: Int
        get() = prefs.getInt("focusStart", 9 * 60)
        set(v) = prefs.edit().putInt("focusStart", v).apply()

    var focusEnd: Int
        get() = prefs.getInt("focusEnd", 17 * 60)
        set(v) = prefs.edit().putInt("focusEnd", v).apply()

    /** Extra apps you allow during focus hours (package names). */
    var allowedApps: Set<String>
        get() = prefs.getStringSet("allowedApps", emptySet())!!.toSet()
        set(v) = prefs.edit().putStringSet("allowedApps", v).apply()

    /** Which apps Quiet Phone sorts, by group name (see INCLUDE_GROUPS). Others are left alone. */
    var includedGroups: Set<String>
        get() = prefs.getStringSet("includedGroups", INCLUDE_GROUPS.keys)!!.toSet()
        set(v) = prefs.edit().putStringSet("includedGroups", v).apply()

    /** "Focus now": a one-off focus session that ends at this time (millis). 0 = none. */
    var focusUntil: Long
        get() = prefs.getLong("focusUntil", 0L)
        set(v) = prefs.edit().putLong("focusUntil", v).apply()

    var focusSessionStart: Long
        get() = prefs.getLong("focusSessionStart", 0L)
        set(v) = prefs.edit().putLong("focusSessionStart", v).apply()

    /** Extra names or words to keep out of Quiet Phone, one per line (bank names, apps). */
    var extraBlockedWords: String
        get() = prefs.getString("extraBlockedWords", "")!!
        set(v) = prefs.edit().putString("extraBlockedWords", v).apply()

    /** Short Instagram and Facebook breaks: a few a day, each a few minutes, only after a set time. */
    var breaksOn: Boolean
        get() = prefs.getBoolean("breaksOn", true)
        set(v) = prefs.edit().putBoolean("breaksOn", v).apply()

    var breakMinutes: Int
        get() = prefs.getInt("breakMinutes", 10)
        set(v) = prefs.edit().putInt("breakMinutes", v).apply()

    var breaksPerDay: Int
        get() = prefs.getInt("breaksPerDay", 3)
        set(v) = prefs.edit().putInt("breaksPerDay", v).apply()

    /** Minutes since midnight; breaks can't start before this. */
    var breakAfter: Int
        get() = prefs.getInt("breakAfter", 18 * 60)
        set(v) = prefs.edit().putInt("breakAfter", v).apply()

    /** A looser break change made while protection was on. It starts at pendingBreaksAt. 0 = none. */
    var pendingBreakMinutes: Int
        get() = prefs.getInt("pendingBreakMinutes", 0)
        set(v) = prefs.edit().putInt("pendingBreakMinutes", v).apply()

    var pendingBreaksPerDay: Int
        get() = prefs.getInt("pendingBreaksPerDay", 0)
        set(v) = prefs.edit().putInt("pendingBreaksPerDay", v).apply()

    var pendingBreaksOn: Boolean
        get() = prefs.getBoolean("pendingBreaksOn", false)
        set(v) = prefs.edit().putBoolean("pendingBreaksOn", v).apply()

    var pendingBreaksAt: Long
        get() = prefs.getLong("pendingBreaksAt", 0L)
        set(v) = prefs.edit().putLong("pendingBreaksAt", v).apply()

    var breakUntil: Long
        get() = prefs.getLong("breakUntil", 0L)
        set(v) = prefs.edit().putLong("breakUntil", v).apply()

    var breaksDay: String
        get() = prefs.getString("breaksDay", "")!!
        set(v) = prefs.edit().putString("breaksDay", v).apply()

    var breaksUsedRaw: Int
        get() = prefs.getInt("breaksUsed", 0)
        set(v) = prefs.edit().putInt("breaksUsed", v).apply()

    /** Uninstall protection: guards Quiet Phone's own settings pages and its uninstall screen. */
    var protectOn: Boolean
        get() = prefs.getBoolean("protectOn", false)
        set(v) = prefs.edit().putBoolean("protectOn", v).apply()

    /** When protection was asked to end (it ends 15 minutes later). 0 = not ending. */
    var protectOffAt: Long
        get() = prefs.getLong("protectOffAt", 0L)
        set(v) = prefs.edit().putLong("protectOffAt", v).apply()

    /** True while protection is on and its 15-minute wait to switch off hasn't passed. */
    fun protectionActive(): Boolean {
        if (!protectOn) return false
        val off = protectOffAt
        if (off > 0 && System.currentTimeMillis() >= off) {
            protectOn = false
            protectOffAt = 0L
            return false
        }
        return true
    }

    companion object {
        const val PROTECT_WAIT_MS = 15 * 60 * 1000L

        /** Apps that send you straight back to the home screen. */
        val BLOCKED_APPS = mapOf(
            "com.instagram.android" to "Instagram",
            "com.instagram.lite" to "Instagram Lite",
            "com.facebook.katana" to "Facebook",
            "com.facebook.lite" to "Facebook Lite",
        )

        /** Messenger stays usable outside focus hours, even though it's made by Facebook. */
        val MESSENGER_APPS = setOf("com.facebook.orca", "com.facebook.mlite")

        /** Sites that make Chrome go back. Messenger's site stays open. */
        val BLOCKED_SITES = listOf("instagram.com", "facebook.com", "fb.com")

        /** The "Apps to include" switches, and which watched apps each one covers. */
        val INCLUDE_GROUPS = linkedMapOf(
            "WhatsApp" to setOf("com.whatsapp", "com.whatsapp.w4b"),
            "Messenger" to setOf("com.facebook.orca"),
            "Instagram" to setOf("com.instagram.android", "com.instagram.lite"),
            "Facebook" to setOf("com.facebook.katana", "com.facebook.lite"),
            "Email (Gmail)" to setOf("com.google.android.gm"),
        )

        /** Apps the filter watches. Everything else is left alone. */
        val WATCHED = mapOf(
            "com.whatsapp" to "WhatsApp",
            "com.whatsapp.w4b" to "WhatsApp Business",
            "com.instagram.android" to "Instagram",
            "com.facebook.katana" to "Facebook",
            "com.facebook.orca" to "Messenger",
            "com.instagram.lite" to "Instagram Lite",
            "com.facebook.lite" to "Facebook Lite",
            "com.google.android.gm" to "Gmail",
        )

        const val DEFAULT_RULES = """Important: direct messages from family and close friends, anything about my job, money, exams or deadlines, and anything that needs an answer today.
Can wait: group chats, likes, comments, follows, suggested posts, newsletters, promotions and receipts.
Ignore: Instagram and Facebook activity that isn't a direct message from someone I know."""
    }
}
