package com.joker.netgate.autolaunch

import com.joker.netgate.core.contracts.AutoLaunchCoordinatorContract
import com.joker.netgate.core.model.NetworkSnapshot
import com.joker.netgate.core.model.PortalState
import com.joker.netgate.core.model.PortalVendor
import org.junit.Assert.assertEquals
import org.junit.Test

class AutoLaunchCoordinatorTest {

    private class RecordingNotifier : AutoLaunchCoordinatorContract {
        var notifiedCount = 0
        var dismissedCount = 0
        var lastSnapshot: NetworkSnapshot? = null

        override fun notifyPortalDetected(snapshot: NetworkSnapshot) {
            notifiedCount++
            lastSnapshot = snapshot
        }

        override fun dismissPortalNotification() {
            dismissedCount++
        }
    }

    private fun portalSnapshot(
        handleId: Long = 100L,
        ssid: String = "CafeHotspot",
        portalUrl: String = "http://192.168.88.1/login?dst=http://example.com",
    ) = NetworkSnapshot(
        isWifiConnected = true,
        isValidated = false,
        hasCaptivePortalCapability = true,
        ssid = ssid,
        gatewayIp = "192.168.88.1",
        localIp = "192.168.88.24",
        dnsServers = listOf("192.168.88.1"),
        portalUrl = portalUrl,
        vendor = PortalVendor.MIKROTIK_HOTSPOT,
        portalState = PortalState.PORTAL_DETECTED,
        networkHandleId = handleId,
    )

    @Test
    fun `notifies once for same portal within cooldown and notifies again after handoff`() {
        val notifier = RecordingNotifier()
        val coordinator = AutoLaunchCoordinator(notifier, cooldownMs = 60_000L)

        // First detection -> notify
        val a1 = coordinator.onNetworkSnapshot(portalSnapshot(handleId = 1L), autoNotifyEnabled = true, nowMillis = 1_000L)
        assertEquals(AutoLaunchAction.NOTIFY_PORTAL, a1)
        assertEquals(1, notifier.notifiedCount)

        // Duplicate event within cooldown -> suppress
        val a2 = coordinator.onNetworkSnapshot(portalSnapshot(handleId = 1L), autoNotifyEnabled = true, nowMillis = 10_000L)
        assertEquals(AutoLaunchAction.NO_ACTION, a2)
        assertEquals(1, notifier.notifiedCount)

        // Switch to another Wi-Fi network -> notify again immediately
        val a3 = coordinator.onNetworkSnapshot(
            portalSnapshot(handleId = 2L, ssid = "HotelWiFi", portalUrl = "http://10.0.0.1/guest/s/default/"),
            autoNotifyEnabled = true,
            nowMillis = 12_000L,
        )
        assertEquals(AutoLaunchAction.NOTIFY_PORTAL, a3)
        assertEquals(2, notifier.notifiedCount)
    }

    @Test
    fun `disconnect dismisses notification and reconnect triggers fresh alert`() {
        val notifier = RecordingNotifier()
        val coordinator = AutoLaunchCoordinator(notifier, cooldownMs = 60_000L)

        coordinator.onNetworkSnapshot(portalSnapshot(handleId = 1L), autoNotifyEnabled = true, nowMillis = 1_000L)
        assertEquals(1, notifier.notifiedCount)

        // Disconnect -> dismiss and reset state
        val disconnectAction = coordinator.onNetworkSnapshot(
            NetworkSnapshot.disconnected(),
            autoNotifyEnabled = true,
            nowMillis = 2_000L,
        )
        assertEquals(AutoLaunchAction.DISMISS_NOTIFICATION, disconnectAction)
        assertEquals(1, notifier.dismissedCount)

        // Reconnect to same network -> notify again
        val reconnectAction = coordinator.onNetworkSnapshot(
            portalSnapshot(handleId = 1L),
            autoNotifyEnabled = true,
            nowMillis = 3_000L,
        )
        assertEquals(AutoLaunchAction.NOTIFY_PORTAL, reconnectAction)
        assertEquals(2, notifier.notifiedCount)
    }

    @Test
    fun `open internet and disabled setting dismiss active portal alert`() {
        val notifier = RecordingNotifier()
        val coordinator = AutoLaunchCoordinator(notifier)

        val internetAction = coordinator.onNetworkSnapshot(
            portalSnapshot().copy(portalState = PortalState.CONNECTED_NO_PORTAL, isValidated = true),
            autoNotifyEnabled = true,
            nowMillis = 1_000L,
        )
        assertEquals(AutoLaunchAction.DISMISS_NOTIFICATION, internetAction)

        val disabledAction = coordinator.onNetworkSnapshot(
            portalSnapshot(),
            autoNotifyEnabled = false,
            nowMillis = 2_000L,
        )
        assertEquals(AutoLaunchAction.DISMISS_NOTIFICATION, disabledAction)
        assertEquals(0, notifier.notifiedCount)
        assertEquals(2, notifier.dismissedCount)
    }

    @Test
    fun `no internet and checking states do not spam or prematurely dismiss`() {
        val notifier = RecordingNotifier()
        val coordinator = AutoLaunchCoordinator(notifier)

        assertEquals(
            AutoLaunchAction.NO_ACTION,
            coordinator.onNetworkSnapshot(
                portalSnapshot().copy(portalState = PortalState.CHECKING),
                autoNotifyEnabled = true,
            ),
        )
        assertEquals(
            AutoLaunchAction.NO_ACTION,
            coordinator.onNetworkSnapshot(
                portalSnapshot().copy(portalState = PortalState.CONNECTED_NO_INTERNET),
                autoNotifyEnabled = true,
            ),
        )
        assertEquals(0, notifier.notifiedCount)
        assertEquals(0, notifier.dismissedCount)
    }
}
