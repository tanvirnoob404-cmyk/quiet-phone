package app.quietphone

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/**
 * Makes Quiet Phone a device admin app. Android won't uninstall a device admin app
 * until it's switched off in Settings, and Quiet Phone guards that page while protection is on.
 */
class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Switching this off lets Quiet Phone be uninstalled, and the distractions come back."
}
