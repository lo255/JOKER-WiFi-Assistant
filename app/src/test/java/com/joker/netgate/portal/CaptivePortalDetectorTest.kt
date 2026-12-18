package com.joker.netgate.portal

import android.net.Network
import com.joker.netgate.core.model.DetectionSource
import com.joker.netgate.core.model.NetworkSnapshot
import com.joker.netgate.core.model.PortalState
import com.joker.netgate.core.model.PortalVendor
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CaptivePortalDetectorTest {

    private class FakeProbeClient(
        private val responses: ArrayDeque<PortalProbeResult>,
    ) : PortalProbeClient {
        var callCount: Int = 0
            private set

        override suspend fun probe(endpointUrl: String, network: Network?): PortalProbeResult {
            callCount++
            return if (responses.isNotEmpty()) {
                responses.removeFirst()
            } else {
                PortalProbeResult.ProbeFailure(
                    reason = ProbeFailureReason.TIMEOUT,
                    message = "no more stubbed responses",
                    endpointUrl = endpointUrl,
                )
            }
        }
    }

    private fun baseConnectedSnapshot(
        isValidated: Boolean = false,
        hasCaptivePortalCapability: Boolean = false,
        gatewayIp: String? = "192.168.88.1",
    ) = NetworkSnapshot(
        isWifiConnected = true,
        isValidated = isValidated,
        hasCaptivePortalCapability = hasCaptivePortalCapability,
        ssid = "TestNet",
        gatewayIp = gatewayIp,
        localIp = "192.168.88.25",
        dnsServers = listOf("192.168.88.1"),
        portalUrl = null,
        hasInternetCapability = true,
        portalState = PortalState.CHECKING,
    )

    @Test
    fun `disconnected snapshot skips probing and remains disconnected`() = runTest {
        val fake = FakeProbeClient(ArrayDeque())
        val detector = CaptivePortalDetector(probeClient = fake, retryDelayMs = 0L)

        val result = detector.detectPortal(NetworkSnapshot.disconnected())

        assertEquals(PortalState.DISCONNECTED, result.portalState)
        assertEquals(0, fake.callCount)
    }

    @Test
    fun `http 204 on validated wifi classifies as connected with open internet`() = runTest {
        val fake = FakeProbeClient(
            ArrayDeque(
                listOf(PortalProbeResult.OpenInternet(204, "http://test/204", 25L)),
            ),
        )
        val detector = CaptivePortalDetector(probeClient = fake, retryDelayMs = 0L)

        val result = detector.detectPortal(baseConnectedSnapshot(isValidated = true))

        assertEquals(PortalState.CONNECTED_NO_PORTAL, result.portalState)
        assertEquals(DetectionSource.COMBINED, result.detectionSource)
        assertEquals(204, result.probeHttpCode)
        assertNull(result.portalUrl)
    }

    @Test
    fun `mikrotik http 302 redirect classifies as portal detected with vendor hint`() = runTest {
        val fake = FakeProbeClient(
            ArrayDeque(
                listOf(
                    PortalProbeResult.PortalIntercepted(
                        httpCode = 302,
                        portalUrl = "http://192.168.88.1/hotspot/login?dst=http://example.com&mac=AA:BB",
                        endpointUrl = "http://test/204",
                        latencyMs = 40L,
                    ),
                ),
            ),
        )
        val detector = CaptivePortalDetector(probeClient = fake, retryDelayMs = 0L)

        val result = detector.detectPortal(baseConnectedSnapshot(hasCaptivePortalCapability = true))

        assertEquals(PortalState.PORTAL_DETECTED, result.portalState)
        assertEquals(PortalVendor.MIKROTIK_HOTSPOT, result.vendor)
        assertEquals(DetectionSource.COMBINED, result.detectionSource)
        assertEquals(302, result.probeHttpCode)
        assertEquals(
            "http://192.168.88.1/hotspot/login?dst=http://example.com&mac=AA:BB",
            result.portalUrl,
        )
    }

    @Test
    fun `probe failure without system captive portal classifies as connected no internet`() = runTest {
        val fake = FakeProbeClient(
            ArrayDeque(
                listOf(
                    PortalProbeResult.ProbeFailure(ProbeFailureReason.DNS_ERROR, "unresolved", "http://e1"),
                    PortalProbeResult.ProbeFailure(ProbeFailureReason.TIMEOUT, "timeout", "http://e1"),
                    PortalProbeResult.ProbeFailure(ProbeFailureReason.UNREACHABLE, "no route", "http://e2"),
                    PortalProbeResult.ProbeFailure(ProbeFailureReason.TIMEOUT, "timeout", "http://e2"),
                ),
            ),
        )
        val detector = CaptivePortalDetector(
            probeClient = fake,
            probeEndpoints = listOf("http://e1", "http://e2"),
            maxAttemptsPerEndpoint = 2,
            retryDelayMs = 0L,
        )

        val result = detector.detectPortal(baseConnectedSnapshot(isValidated = false))

        assertEquals(PortalState.CONNECTED_NO_INTERNET, result.portalState)
        assertEquals(DetectionSource.HTTP_PROBE, result.detectionSource)
        assertEquals(4, fake.callCount)
    }

    @Test
    fun `transient error retries and succeeds detecting portal on second attempt`() = runTest {
        val fake = FakeProbeClient(
            ArrayDeque(
                listOf(
                    PortalProbeResult.ProbeFailure(ProbeFailureReason.TIMEOUT, "temp timeout", "http://e1"),
                    PortalProbeResult.PortalIntercepted(
                        httpCode = 200,
                        portalUrl = "http://10.0.0.1/guest/s/default/",
                        endpointUrl = "http://e1",
                        bodySnippet = "<title>UniFi Guest Portal</title>",
                        latencyMs = 55L,
                    ),
                ),
            ),
        )
        val detector = CaptivePortalDetector(
            probeClient = fake,
            probeEndpoints = listOf("http://e1"),
            maxAttemptsPerEndpoint = 2,
            retryDelayMs = 0L,
        )

        val result = detector.detectPortal(baseConnectedSnapshot())

        assertEquals(PortalState.PORTAL_DETECTED, result.portalState)
        assertEquals(PortalVendor.UBIQUITI_UNIFI, result.vendor)
        assertEquals(DetectionSource.HTTP_PROBE, result.detectionSource)
        assertEquals(2, fake.callCount)
    }

    @Test
    fun `system captive portal flag is respected even if probes time out`() = runTest {
        val fake = FakeProbeClient(
            ArrayDeque(
                listOf(
                    PortalProbeResult.ProbeFailure(ProbeFailureReason.TIMEOUT, "timeout", "http://e1"),
                ),
            ),
        )
        val detector = CaptivePortalDetector(
            probeClient = fake,
            probeEndpoints = listOf("http://e1"),
            maxAttemptsPerEndpoint = 1,
            retryDelayMs = 0L,
        )

        val result = detector.detectPortal(baseConnectedSnapshot(hasCaptivePortalCapability = true))

        assertEquals(PortalState.PORTAL_DETECTED, result.portalState)
        assertEquals(DetectionSource.SYSTEM_CAPABILITY, result.detectionSource)
        assertEquals("http://192.168.88.1/", result.portalUrl)
    }
}
