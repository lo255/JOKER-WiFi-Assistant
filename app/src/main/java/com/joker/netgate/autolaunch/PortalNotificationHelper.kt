package com.joker.netgate.autolaunch

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.joker.netgate.MainActivity
import com.joker.netgate.R
import com.joker.netgate.core.contracts.AutoLaunchCoordinatorContract
import com.joker.netgate.core.model.AppLanguage
import com.joker.netgate.core.model.NetworkSnapshot
import com.joker.netgate.core.model.PortalVendor
import com.joker.netgate.login.PortalUrlValidator
import com.joker.netgate.settings.AppSettingsStore
import java.util.Locale

/**
 * Posts localized (Arabic RTL / English LTR) captive portal sign-in alerts
 * with an action button that opens the internal JOKER login WebView in one tap.
 *
 * Strictly complies with Android 7–17 notification channel and POST_NOTIFICATIONS rules.
 */
class PortalNotificationHelper(
    private val context: Context,
    private val settingsStore: AppSettingsStore = AppSettingsStore(context),
) : AutoLaunchCoordinatorContract {

    private val appContext = context.applicationContext

    fun ensureNotificationChannel(language: AppLanguage = settingsStore.language.value) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val localized = localizedContext(language)
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            localized.getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = localized.getString(R.string.notif_channel_desc)
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return try {
            NotificationManagerCompat.from(appContext).areNotificationsEnabled()
        } catch (_: RuntimeException) {
            false
        }
    }

    override fun notifyPortalDetected(snapshot: NetworkSnapshot) {
        if (!settingsStore.autoNotifyOnPortal.value) return
        if (!hasNotificationPermission()) return

        val language = settingsStore.language.value
        ensureNotificationChannel(language)
        val localized = localizedContext(language)

        val targetUrl = PortalUrlValidator.normalizeAndValidate(
            rawUrl = snapshot.portalUrl,
            fallbackGatewayIp = snapshot.gatewayIp,
        )

        val openIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_PORTAL, true)
            if (!targetUrl.isNullOrBlank()) {
                putExtra(EXTRA_PORTAL_URL, targetUrl)
            }
        }
        val openPendingIntent = PendingIntent.getActivity(
            appContext,
            REQUEST_CODE_OPEN_PORTAL,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val dismissIntent = Intent(appContext, PortalNotificationReceiver::class.java).apply {
            action = PortalNotificationReceiver.ACTION_DISMISS_PORTAL_ALERT
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE_DISMISS,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val networkLabel = snapshot.ssid?.takeIf(String::isNotBlank)
            ?: snapshot.gatewayIp?.takeIf(String::isNotBlank)
            ?: localized.getString(R.string.notif_unknown_network)

        val vendorHint = localized.getString(vendorLabelRes(snapshot.vendor))
        val bodyText = if (snapshot.vendor != PortalVendor.UNKNOWN) {
            localized.getString(R.string.notif_portal_body_with_vendor, networkLabel, vendorHint)
        } else {
            localized.getString(R.string.notif_portal_body, networkLabel)
        }

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_joker)
            .setContentTitle(localized.getString(R.string.notif_portal_title))
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPendingIntent)
            .addAction(
                R.drawable.ic_stat_joker,
                localized.getString(R.string.notif_action_open_login),
                openPendingIntent,
            )
            .addAction(
                0,
                localized.getString(R.string.notif_action_dismiss),
                dismissPendingIntent,
            )
            .build()

        try {
            NotificationManagerCompat.from(appContext).notify(PORTAL_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently
        }
    }

    override fun dismissPortalNotification() {
        try {
            NotificationManagerCompat.from(appContext).cancel(PORTAL_NOTIFICATION_ID)
        } catch (_: RuntimeException) {
            // Safe guard across OEM notification services
        }
    }

    private fun localizedContext(language: AppLanguage): Context {
        val locale = Locale.forLanguageTag(language.tag)
        val config = Configuration(appContext.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        return appContext.createConfigurationContext(config)
    }

    private fun vendorLabelRes(vendor: PortalVendor): Int = when (vendor) {
        PortalVendor.UNKNOWN -> R.string.vendor_unknown
        PortalVendor.MIKROTIK_HOTSPOT -> R.string.vendor_mikrotik
        PortalVendor.TP_LINK -> R.string.vendor_tplink
        PortalVendor.UBIQUITI_UNIFI -> R.string.vendor_unifi
        PortalVendor.GENERIC_HTML_FORM -> R.string.vendor_generic
    }

    companion object {
        const val CHANNEL_ID = "joker_portal_alerts"
        const val PORTAL_NOTIFICATION_ID = 4101
        const val EXTRA_OPEN_PORTAL = "com.joker.netgate.extra.OPEN_PORTAL"
        const val EXTRA_PORTAL_URL = "com.joker.netgate.extra.PORTAL_URL"

        private const val REQUEST_CODE_OPEN_PORTAL = 4102
        private const val REQUEST_CODE_DISMISS = 4103
    }
}
