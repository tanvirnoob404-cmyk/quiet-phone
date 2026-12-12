package app.quietphone

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

/**
 * Sends you back to the home screen whenever a blocked app opens,
 * and leaves Chrome when its address bar shows a blocked site.
 * During focus hours, every app except the allowed ones is sent home too.
 * Works only while you keep it turned on in Android's Accessibility settings.
 */
class BlockerService : AccessibilityService() {

    private var lastToast = 0L
    private var essentials: Set<String> = emptySet()
    private var essentialsAt = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val settings = Settings(this)
        val eventPkg = event.packageName?.toString() ?: return

        if (settings.blockApps && eventPkg in Settings.BLOCKED_APPS) {
            kick("${Settings.BLOCKED_APPS.getValue(eventPkg)} is blocked")
            return
        }

        if (Focus.isActive(settings)) {
            // For a new window use the event's app; otherwise ask which app is on screen,
            // so a change in a background window never throws you out of an allowed app.
            val onScreen = if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) eventPkg
                else rootInActiveWindow?.packageName?.toString() ?: return
            if (onScreen !in allowed(settings)) {
                kick("Focus hours until ${Focus.clock(settings.focusEnd)}")
                return
            }
        }

        if (settings.blockApps && eventPkg in BROWSERS) {
            val root = rootInActiveWindow ?: return
            val bars = root.findAccessibilityNodeInfosByViewId("$eventPkg:id/url_bar")
            val url = bars.firstOrNull()?.text?.toString()?.lowercase().orEmpty()
            if (Settings.BLOCKED_SITES.any { url.contains(it) }) {
                performGlobalAction(GLOBAL_ACTION_BACK)
                kick("That site is blocked")
            }
        }
    }

    private fun allowed(settings: Settings): Set<String> {
        val now = System.currentTimeMillis()
        if (now - essentialsAt > 60_000) {
            essentials = Focus.essentials(this)
            essentialsAt = now
        }
        // Instagram and Facebook can't be allowed, even during focus hours.
        return essentials + (settings.allowedApps - Settings.BLOCKED_APPS.keys)
    }

    private fun kick(why: String) {
        performGlobalAction(GLOBAL_ACTION_HOME)
        val now = System.currentTimeMillis()
        if (now - lastToast > 4000) {
            lastToast = now
            Toast.makeText(this, "$why. Your messages are in Quiet Phone.", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onInterrupt() {}

    companion object {
        val BROWSERS = setOf("com.android.chrome", "com.chrome.beta")
    }
}
