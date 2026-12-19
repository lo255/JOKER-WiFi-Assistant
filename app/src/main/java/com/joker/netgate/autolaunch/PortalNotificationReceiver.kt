package com.joker.netgate.autolaunch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Non-exported receiver handling the captive portal notification Dismiss action
 * without launching an Activity or running a background service.
 */
class PortalNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == ACTION_DISMISS_PORTAL_ALERT) {
            PortalNotificationHelper(context.applicationContext).dismissPortalNotification()
        }
    }

    companion object {
        const val ACTION_DISMISS_PORTAL_ALERT = "com.joker.netgate.action.DISMISS_PORTAL_ALERT"
    }
}
