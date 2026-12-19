package com.joker.netgate.integration

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.joker.netgate.autolaunch.AutoLaunchAction
import com.joker.netgate.autolaunch.AutoLaunchCoordinator
import com.joker.netgate.autolaunch.PortalNotificationHelper
import com.joker.netgate.core.model.AppLanguage
import com.joker.netgate.core.model.NetworkSnapshot
import com.joker.netgate.core.model.PortalState
import com.joker.netgate.core.model.PortalVendor
import com.joker.netgate.login.PortalLoginEngine
import com.joker.netgate.portal.CaptivePortalDetector
import com.joker.netgate.portal.PortalProbeClient
import com.joker.netgate.portal.PortalProbeResult
import com.joker.netgate.settings.AppSettingsStore
import com.joker.netgate.ui.MainViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * End-to-end integration test covering Phases 1–4 together:
 * Portal Detection -> Vendor Analysis -> AutoLaunchCoordinator -> Notification Posting
 * -> Deep-Launch Intent into MainViewModel -> Deduplication -> Dismissal on Internet/Disconnect.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhaseFourIntegrationRobolectricTest {

    @Test
    fun `full portal flow detects portal, notifies once, opens login browser from intent, and dismisses cleanly`() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val settings = AppSettingsStore(app)
        settings.setLanguage(AppLanguage.ARABIC)
        settings.setAutoNotifyOnPortal(true)

        val notificationManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = shadowOf(notificationManager)
        notificationManager.cancelAll()

        // Step 1: Phase 2 detects MikroTik captive portal via redirect probe
        val fakeProbe = object : PortalProbeClient {
            override suspend fun probe(endpointUrl: String, network: android.net.Network?) =
                PortalProbeResult.PortalIntercepted(
                    httpCode = 302,
                    portalUrl = "http://192.168.88.1/hotspot/login?dst=http://example.com&mac=AA:BB",
                    endpointUrl = endpointUrl,
                    bodySnippet = "<form method='post' action='/login'><input name='password' type='password'></form>",
                    latencyMs = 20L,
                )
        }
        val detector = CaptivePortalDetector(probeClient = fakeProbe, retryDelayMs = 0L)
        val initialWifi = NetworkSnapshot(
            isWifiConnected = true,
            isValidated = false,
            hasCaptivePortalCapability = true,
            ssid = "JokerTestNet",
            gatewayIp = "192.168.88.1",
            localIp = "192.168.88.50",
            dnsServers = listOf("192.168.88.1"),
            portalUrl = null,
            portalState = PortalState.CHECKING,
            networkHandleId = 77L,
        )

        val detected = detector.detectPortal(initialWifi)
        assertEquals(PortalState.PORTAL_DETECTED, detected.portalState)
        assertEquals(PortalVendor.MIKROTIK_HOTSPOT, detected.vendor)

        // Step 2: Phase 3 sanitizes sensitive params safely
        val sanitized = PortalLoginEngine().sanitizeLogValue("${detected.portalUrl}&password=Secret123")
        assertTrue(sanitized.contains("password=[REDACTED]"))
        assertTrue(!sanitized.contains("Secret123"))

        // Step 3: Phase 4 posts localized Arabic notification once (no spam on duplicate)
        val notifier = PortalNotificationHelper(app, settings)
        val coordinator = AutoLaunchCoordinator(notifier, cooldownMs = 60_000L)

        val firstAction = coordinator.onNetworkSnapshot(detected, autoNotifyEnabled = true, nowMillis = 1_000L)
        assertEquals(AutoLaunchAction.NOTIFY_PORTAL, firstAction)
        assertEquals(1, shadowNm.activeNotifications.size)

        val secondAction = coordinator.onNetworkSnapshot(detected, autoNotifyEnabled = true, nowMillis = 5_000L)
        assertEquals(AutoLaunchAction.NO_ACTION, secondAction)
        assertEquals(1, shadowNm.activeNotifications.size)

        // Step 4: Clicking notification PendingIntent launches MainViewModel directly to PortalWebView URL
        val postedNotification = shadowNm.activeNotifications.first().notification
        val openAction = postedNotification.actions.first()
        assertNotNull(openAction.actionIntent)

        val savedIntent = shadowOf(openAction.actionIntent).savedIntent
        assertTrue(savedIntent.getBooleanExtra(PortalNotificationHelper.EXTRA_OPEN_PORTAL, false))
        assertEquals(
            "http://192.168.88.1/hotspot/login?dst=http://example.com&mac=AA:BB",
            savedIntent.getStringExtra(PortalNotificationHelper.EXTRA_PORTAL_URL),
        )

        val viewModel = MainViewModel(app)
        try {
            assertNull(viewModel.activePortalUrl.value)
            viewModel.handleLaunchIntent(Intent(savedIntent))
            assertEquals(
                "http://192.168.88.1/hotspot/login?dst=http://example.com&mac=AA:BB",
                viewModel.activePortalUrl.value,
            )
            // Opening portal browser automatically dismisses the notification
            assertTrue(shadowNm.activeNotifications.isEmpty())
        } finally {
            viewModel.closePortalBrowser()
        }

        // Step 5: Re-alert after network switch to a new portal, then dismiss when internet is validated
        val secondPortal = detected.copy(
            networkHandleId = 88L,
            ssid = "AirportWiFi",
            portalUrl = "http://10.5.50.1/login",
        )
        assertEquals(
            AutoLaunchAction.NOTIFY_PORTAL,
            coordinator.onNetworkSnapshot(secondPortal, autoNotifyEnabled = true, nowMillis = 10_000L),
        )
        assertEquals(1, shadowNm.activeNotifications.size)

        assertEquals(
            AutoLaunchAction.DISMISS_NOTIFICATION,
            coordinator.onNetworkSnapshot(
                secondPortal.copy(portalState = PortalState.CONNECTED_NO_PORTAL, isValidated = true),
                autoNotifyEnabled = true,
                nowMillis = 15_000L,
            ),
        )
        assertTrue(shadowNm.activeNotifications.isEmpty())

        // Step 6: Disconnect after new portal also dismisses cleanly
        assertEquals(
            AutoLaunchAction.NOTIFY_PORTAL,
            coordinator.onNetworkSnapshot(secondPortal, autoNotifyEnabled = true, nowMillis = 20_000L),
        )
        assertEquals(1, shadowNm.activeNotifications.size)
        assertEquals(
            AutoLaunchAction.DISMISS_NOTIFICATION,
            coordinator.onNetworkSnapshot(NetworkSnapshot.disconnected(), autoNotifyEnabled = true, nowMillis = 25_000L),
        )
        assertTrue(shadowNm.activeNotifications.isEmpty())
    }
}
