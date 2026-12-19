package com.joker.netgate.autolaunch

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.joker.netgate.core.model.AppLanguage
import com.joker.netgate.core.model.NetworkSnapshot
import com.joker.netgate.core.model.PortalState
import com.joker.netgate.core.model.PortalVendor
import com.joker.netgate.settings.AppSettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PortalNotificationRobolectricTest {

    @Test
    fun `posts captive portal notification with open login and dismiss actions then dismisses via receiver`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val settings = AppSettingsStore(app)
        settings.setLanguage(AppLanguage.ENGLISH)
        settings.setAutoNotifyOnPortal(true)

        val helper = PortalNotificationHelper(app, settings)
        val notificationManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = shadowOf(notificationManager)

        val snapshot = NetworkSnapshot(
            isWifiConnected = true,
            isValidated = false,
            hasCaptivePortalCapability = true,
            ssid = "AirportFreeWiFi",
            gatewayIp = "10.5.50.1",
            localIp = "10.5.50.12",
            dnsServers = listOf("10.5.50.1"),
            portalUrl = "http://10.5.50.1/hotspot/login",
            vendor = PortalVendor.MIKROTIK_HOTSPOT,
            portalState = PortalState.PORTAL_DETECTED,
            networkHandleId = 55L,
        )

        helper.notifyPortalDetected(snapshot)

        val channel = notificationManager.getNotificationChannel(PortalNotificationHelper.CHANNEL_ID)
        assertNotNull(channel)

        val active = shadowNm.activeNotifications
        assertEquals(1, active.size)
        val posted = active.first().notification
        assertNotNull(posted.contentIntent)
        assertEquals(2, posted.actions.size)
        assertEquals("Open Login Page", posted.actions[0].title.toString())
        assertEquals("Dismiss", posted.actions[1].title.toString())

        // Verify non-exported receiver dismisses alert cleanly
        PortalNotificationReceiver().onReceive(
            app,
            Intent(PortalNotificationReceiver.ACTION_DISMISS_PORTAL_ALERT),
        )
        assertTrue(shadowNm.activeNotifications.isEmpty())
    }

    @Test
    fun `suppresses notification when autoNotifyOnPortal is disabled`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val settings = AppSettingsStore(app)
        settings.setAutoNotifyOnPortal(false)

        val helper = PortalNotificationHelper(app, settings)
        val notificationManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = shadowOf(notificationManager)
        notificationManager.cancelAll()

        helper.notifyPortalDetected(
            NetworkSnapshot(
                isWifiConnected = true,
                isValidated = false,
                hasCaptivePortalCapability = true,
                ssid = "CafeNet",
                gatewayIp = "192.168.1.1",
                localIp = "192.168.1.10",
                dnsServers = emptyList(),
                portalUrl = "http://192.168.1.1/login",
                portalState = PortalState.PORTAL_DETECTED,
            ),
        )

        assertTrue(shadowNm.activeNotifications.isEmpty())
    }
}
