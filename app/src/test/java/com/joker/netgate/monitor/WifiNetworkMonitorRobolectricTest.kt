package com.joker.netgate.monitor

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.joker.netgate.core.model.PortalState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WifiNetworkMonitorRobolectricTest {

    @Test
    fun `start refresh and stop monitoring are safe without crashing`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val monitor = WifiNetworkMonitor(context)

        monitor.startMonitoring()
        monitor.refreshSnapshot()
        val snapshot = monitor.networkState.value

        // In default Robolectric sandbox without active Wi-Fi transport, state may be disconnected or checking
        if (!snapshot.isWifiConnected) {
            assertEquals(PortalState.DISCONNECTED, snapshot.portalState)
            assertFalse(snapshot.hasCaptivePortalCapability)
        }

        // Calling stopMonitoring / release repeatedly must remain idempotent
        monitor.stopMonitoring()
        monitor.stopMonitoring()
        monitor.release()
    }
}
