package com.joker.netgate.monitor

import com.joker.netgate.core.model.DetectionSource
import com.joker.netgate.core.model.PortalState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NetworkMetadataExtractorTest {

    @Test
    fun `intToIpv4 converts little endian gateway address correctly`() {
        val littleEndian = 192 or (168 shl 8) or (1 shl 16) or (1 shl 24)
        assertEquals("192.168.1.1", NetworkMetadataExtractor.intToIpv4(littleEndian))
        assertNull(NetworkMetadataExtractor.intToIpv4(0))
        val reversed = 1 or (1 shl 8) or (168 shl 16) or (192 shl 24)
        assertEquals("1.1.168.192", NetworkMetadataExtractor.intToIpv4(reversed))
    }

    @Test
    fun `sanitizeSsid removes quotes and ignores unknown placeholders`() {
        assertEquals("CafeWiFi", NetworkMetadataExtractor.sanitizeSsid("\"CafeWiFi\""))
        assertEquals("MikroTik-Net", NetworkMetadataExtractor.sanitizeSsid("MikroTik-Net"))
        assertNull(NetworkMetadataExtractor.sanitizeSsid("<unknown ssid>"))
        assertNull(NetworkMetadataExtractor.sanitizeSsid("\"<unknown ssid>\""))
        assertNull(NetworkMetadataExtractor.sanitizeSsid("0x"))
        assertNull(NetworkMetadataExtractor.sanitizeSsid("   "))
        assertNull(NetworkMetadataExtractor.sanitizeSsid(null))
    }

    @Test
    fun `classifyInitialState distinguishes disconnected, internet, no internet, and portal`() {
        assertEquals(
            PortalState.DISCONNECTED to DetectionSource.NONE,
            NetworkMetadataExtractor.classifyInitialState(
                isWifiConnected = false,
                hasCaptivePortalCapability = false,
                isValidated = false,
                hasInternetCapability = false,
            ),
        )

        assertEquals(
            PortalState.PORTAL_DETECTED to DetectionSource.SYSTEM_CAPABILITY,
            NetworkMetadataExtractor.classifyInitialState(
                isWifiConnected = true,
                hasCaptivePortalCapability = true,
                isValidated = false,
                hasInternetCapability = true,
            ),
        )

        assertEquals(
            PortalState.CONNECTED_NO_PORTAL to DetectionSource.SYSTEM_CAPABILITY,
            NetworkMetadataExtractor.classifyInitialState(
                isWifiConnected = true,
                hasCaptivePortalCapability = false,
                isValidated = true,
                hasInternetCapability = true,
            ),
        )

        assertEquals(
            PortalState.CHECKING to DetectionSource.NONE,
            NetworkMetadataExtractor.classifyInitialState(
                isWifiConnected = true,
                hasCaptivePortalCapability = false,
                isValidated = false,
                hasInternetCapability = true,
            ),
        )

        assertEquals(
            PortalState.CONNECTED_NO_INTERNET to DetectionSource.SYSTEM_CAPABILITY,
            NetworkMetadataExtractor.classifyInitialState(
                isWifiConnected = true,
                hasCaptivePortalCapability = false,
                isValidated = false,
                hasInternetCapability = false,
            ),
        )
    }

    @Test
    fun `extractRedirectUrlFromHtml extracts meta refresh and js redirects`() {
        val metaHtml = """
            <html><head>
            <meta http-equiv="refresh" content="0; url=http://10.5.50.1/login?dst=http://example.com">
            </head></html>
        """.trimIndent()
        assertEquals(
            "http://10.5.50.1/login?dst=http://example.com",
            NetworkMetadataExtractor.extractRedirectUrlFromHtml(metaHtml),
        )

        val jsHtml = """<script>window.location.href = 'http://hotspot.local/login';</script>"""
        assertEquals(
            "http://hotspot.local/login",
            NetworkMetadataExtractor.extractRedirectUrlFromHtml(jsHtml),
        )

        val formHtml = """<form method="post" action="http://192.168.88.1/login"></form>"""
        assertEquals(
            "http://192.168.88.1/login",
            NetworkMetadataExtractor.extractRedirectUrlFromHtml(formHtml),
        )

        assertNull(NetworkMetadataExtractor.extractRedirectUrlFromHtml("<html><body>Welcome</body></html>"))
    }
}
