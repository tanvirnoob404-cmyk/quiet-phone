package app.quietphone

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.pm.PackageManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

/**
 * Sends you back to the home screen whenever a blocked app opens,
 * and leaves a browser when its address bar shows a blocked site.
 * During focus hours, every app except the allowed ones is sent home too.
 * Works only while you keep it turned on in Android's Accessibility settings.
 */
class BlockerService : AccessibilityService() {

    private var lastToast = 0L
    private var essentials: Set<String> = emptySet()
    private var essentialsAt = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        running = true
        connectedAt = System.currentTimeMillis()
    }

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        running = true
        val settings = Settings(this)
        val eventPkg = event.packageName?.toString() ?: return
        // Money apps are never read or touched, not even during focus.
        if (Safety.isMoneyApp(this, eventPkg)) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) remember(eventPkg)

        val onBreak = Breaks.active(settings)

        if (settings.blockApps && !onBreak && isBlockedApp(this, eventPkg)) {
            kick("${labelOf(this, eventPkg)} is blocked")
            return
        }

        // Protection: close the Settings pages and the uninstall screen for Quiet Phone itself.
        if (settings.protectionActive() && looksLikeSystemScreen(eventPkg) && guardHit()) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            kick("Quiet Phone is protected")
            return
        }

        if (Focus.isActive(settings)) {
            // For a new window use the event's app; otherwise ask which app is on screen,
            // so a change in a background window never throws you out of an allowed app.
            val onScreen = if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) eventPkg
                else rootInActiveWindow?.packageName?.toString() ?: return
            if (Safety.isMoneyApp(this, onScreen)) return
            if (onScreen !in allowed(settings)) {
                kick("Focus until ${Focus.endText(settings)}")
                return
            }
        }

        val barId = BROWSERS[eventPkg]
        if (settings.blockApps && !onBreak && barId != null) {
            val root = rootInActiveWindow ?: return
            val url = root.findAccessibilityNodeInfosByViewId("$eventPkg:id/$barId")
                .firstOrNull()?.text?.toString()?.lowercase().orEmpty()
            if (Settings.BLOCKED_SITES.any { url.contains(it) }) {
                performGlobalAction(GLOBAL_ACTION_BACK)
                kick("That site is blocked")
            }
        }
    }

    private fun looksLikeSystemScreen(pkg: String): Boolean {
        val p = pkg.lowercase()
        return "settings" in p || "packageinstaller" in p || "securitycenter" in p || "permissioncontroller" in p
    }

    /** True when the screen is about Quiet Phone and offers a way to stop or remove it. */
    private fun guardHit(): Boolean {
        val root = rootInActiveWindow ?: return false
        fun has(t: String) = root.findAccessibilityNodeInfosByText(t).isNotEmpty()
        if (!has("Quiet Phone")) return false
        // Let you switch the uninstall guard on ("Activating this admin app...").
        if (has("Activating")) return false
        return GUARD_WORDS.any { has(it) }
    }

    private fun allowed(settings: Settings): Set<String> {
        val now = System.currentTimeMillis()
        if (now - essentialsAt > 60_000) {
            essentials = Focus.essentials(this)
            essentialsAt = now
        }
        // Instagram and Facebook can't be allowed, even during focus hours.
        return essentials + settings.allowedApps.filterNot { isBlockedApp(this, it) }
    }

    private fun kick(why: String) {
        performGlobalAction(GLOBAL_ACTION_HOME)
        val now = System.currentTimeMillis()
        if (now - lastToast > 4000) {
            lastToast = now
            Stats.record(this)
            Toast.makeText(this, "$why. Your messages are in Quiet Phone.", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onInterrupt() {}

    companion object {
        /** Words on the screens that would uninstall, stop or switch off Quiet Phone. */
        val GUARD_WORDS = listOf(
            "Uninstall", "Force stop", "Clear storage", "Use Quiet Phone", "Deactivate",
            "notification access", "restricted settings",
        )

        /** Browser package to the id of its address bar. */
        val BROWSERS = mapOf(
            "com.android.chrome" to "url_bar",
            "com.chrome.beta" to "url_bar",
            "com.brave.browser" to "url_bar",
            "com.microsoft.emmx" to "url_bar",
            "com.sec.android.app.sbrowser" to "location_bar_edit_text",
            "com.opera.browser" to "url_field",
            "com.opera.mini.native" to "url_field",
            "org.mozilla.firefox" to "mozac_browser_toolbar_url_view",
            "com.mi.globalbrowser" to "url",
            "com.heytap.browser" to "url",
        )

        /** Set while the blocker is running (same process as the app's screen). */
        @Volatile var running = false
        @Volatile var connectedAt = 0L

        /** The last few apps the blocker saw opening, newest first. */
        val recent = ArrayDeque<String>()

        @Synchronized fun remember(pkg: String) {
            recent.remove(pkg)
            recent.addFirst(pkg)
            while (recent.size > 6) recent.removeLast()
        }

        private val labels = HashMap<String, String>()

        fun labelOf(context: Context, pkg: String): String = labels.getOrPut(pkg) {
            Settings.BLOCKED_APPS[pkg] ?: runCatching {
                val pm = context.packageManager
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            }.getOrDefault(pkg)
        }

        /**
         * Instagram and Facebook in any form: the known apps, any app whose package name
         * contains instagram or facebook, and any app whose name says Instagram or Facebook.
         */
        fun isBlockedApp(context: Context, pkg: String): Boolean {
            if (pkg == context.packageName) return false
            if (pkg in Settings.MESSENGER_APPS) return false
            if (pkg in Settings.BLOCKED_APPS) return true
            val p = pkg.lowercase()
            if ("instagram" in p || "facebook" in p) return true
            val label = labelOf(context, pkg).lowercase()
            return "instagram" in label || "facebook" in label
        }
    }
}
