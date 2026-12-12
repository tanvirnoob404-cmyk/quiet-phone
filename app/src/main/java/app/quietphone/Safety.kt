package app.quietphone

import android.content.Context
import android.content.pm.PackageManager

/**
 * Hard safety rule: Quiet Phone never reads, keeps, shows, sorts or sends anywhere
 * anything from money apps, and never touches those apps on screen.
 * It also drops any message that looks like a one-time code, PIN or money alert,
 * whichever app it came from.
 */
object Safety {

    /** Money apps Quiet Phone never touches (Bangladesh and common global ones). */
    val MONEY_APPS = setOf(
        "com.bKash.customerapp", "com.bkash.businessapp", "com.bKash.merchantapp",
        "com.konasl.nagad", "com.konasl.nagad.merchant",
        "com.dbbl.mbs.apps.main", "com.dbbl.nexuspay",
        "com.upay.wallet", "com.ucb.upay", "bd.com.upay.customer",
        "com.tap.android", "com.mcash.ibbl", "com.ibbl.cellfin", "com.surecash.customer",
        "com.bracbank.astha", "com.citybank.citytouch", "com.ebl.skybanking", "com.dbbl.nexus",
        "com.google.android.apps.walletnfcrel", "com.google.android.apps.nbu.paisa.user",
        "com.paypal.android.p2pmobile", "com.wise.android", "com.payoneer.android",
        "com.binance.dev", "com.coinbase.android",
    )

    /** Built-in words: an app or sender whose name contains one of these is never touched. */
    val MONEY_WORDS = listOf(
        "bkash", "nagad", "rocket", "upay", "tap", "cellfin", "surecash", "mcash",
        "bank", "wallet", "pay", "finance", "card", "loan", "astha", "citytouch", "skybanking",
        "binance", "coinbase", "crypto",
    )

    /** Words that mark a code, PIN or money alert inside a message. */
    private val SECRET_WORDS = listOf(
        "otp", "one-time", "one time", "verification code", "security code", "login code", "sign-in code",
        "passcode", "password", "pin", "do not share", "don't share", "never share", "cash out", "cash in",
        "send money", "payment", "transaction", "trxid", "trx id", "balance", "withdraw", "deposit",
        "debited", "credited", "account no", "a/c", "taka", "tk.", "bdt", "৳", "ওটিপি", "পিন", "কোড",
    )

    private val CODE_PATTERN = Regex("(?<![0-9])[0-9]{4,8}(?![0-9])")
    private val CODE_WORDS = listOf("code", "কোড", "verify", "confirm", "g-")

    /**
     * Long words match anywhere. Short words like "pin" or "tap" must start a word, so "happy" doesn't count;
     * with whole = true they must also end the word, so "pinned" doesn't count either.
     */
    private fun hasWord(haystack: String, word: String, whole: Boolean = false): Boolean {
        if (word.length > 4 || word.any { !it.isLetter() }) return word in haystack
        val end = if (whole) "(?![\\p{L}])" else ""
        return Regex("(^|[^\\p{L}])" + Regex.escape(word) + end).containsMatchIn(haystack)
    }

    fun userWords(context: Context): List<String> =
        Settings(context).extraBlockedWords.lines().map { it.trim().lowercase() }.filter { it.length >= 2 }

    /** True for a money app, by package name or by the name shown under its icon. */
    private val cache = HashMap<String, Boolean>()
    private var cacheWords: List<String> = emptyList()

    fun isMoneyApp(context: Context, pkg: String): Boolean {
        if (pkg in MONEY_APPS) return true
        // Words you add can never unblock Instagram or Facebook, or switch off protection.
        val p = pkg.lowercase()
        if (pkg in Settings.BLOCKED_APPS || pkg == context.packageName || "instagram" in p || "facebook" in p ||
            "settings" in p || "packageinstaller" in p || "permissioncontroller" in p) return false
        val extra = userWords(context)
        synchronized(cache) {
            if (extra != cacheWords) { cache.clear(); cacheWords = extra }
            cache[pkg]?.let { return it }
        }
        val result = checkMoneyApp(context, pkg, MONEY_WORDS + extra)
        synchronized(cache) { cache[pkg] = result }
        return result
    }

    private fun checkMoneyApp(context: Context, pkg: String, words: List<String>): Boolean {
        val p = pkg.lowercase()
        if (words.any { it.length > 3 && it in p }) return true
        val label = runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, PackageManager.GET_META_DATA)).toString().lowercase()
        }.getOrDefault("")
        return label.isNotEmpty() && words.any { hasWord(label, it) }
    }

    /** True when a message must be dropped: it's from a money sender, or looks like a code, PIN or money alert. */
    fun isSensitive(context: Context, title: String, text: String): Boolean {
        val t = title.lowercase()
        val all = "$title\n$text".lowercase()
        val words = MONEY_WORDS + userWords(context)
        if (words.any { hasWord(t, it) }) return true
        if (userWords(context).any { hasWord(all, it) }) return true
        if (SECRET_WORDS.any { hasWord(all, it, whole = true) }) return true
        if (CODE_PATTERN.containsMatchIn(all) && CODE_WORDS.any { it in all }) return true
        return false
    }

    fun isSensitive(context: Context, h: Held) = isSensitive(context, h.title, h.text)

    /** Messages that are safe to show, sort or send to Claude. */
    fun safe(context: Context, list: List<Held>) = list.filterNot { isSensitive(context, it) }
}
