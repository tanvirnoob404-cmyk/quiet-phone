package app.quietphone

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

/**
 * Sends you back to the home screen whenever a blocked app opens,
 * and leaves Chrome when its address bar shows a blocked site.
 * Works only while you keep it turned on in Android's Accessibility settings.
 */
class BlockerService : AccessibilityService() {

    private var lastToast = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val settings = Settings(this)
        if (!settings.blockApps) return
        val pkg = event.packageName?.toString() ?: return

        if (pkg in Settings.BLOCKED_APPS) {
            kick(Settings.BLOCKED_APPS.getValue(pkg))
            return
        }

        if (pkg in BROWSERS) {
            val root = rootInActiveWindow ?: return
            val bars = root.findAccessibilityNodeInfosByViewId("$pkg:id/url_bar")
            val url = bars.firstOrNull()?.text?.toString()?.lowercase().orEmpty()
            if (Settings.BLOCKED_SITES.any { url.contains(it) }) {
                performGlobalAction(GLOBAL_ACTION_BACK)
                kick("That site")
            }
        }
    }

    private fun kick(what: String) {
        performGlobalAction(GLOBAL_ACTION_HOME)
        val now = System.currentTimeMillis()
        if (now - lastToast > 4000) {
            lastToast = now
            Toast.makeText(this, "$what is blocked. Your messages are in Quiet Phone.", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onInterrupt() {}

    companion object {
        val BROWSERS = setOf("com.android.chrome", "com.chrome.beta")
    }
}
