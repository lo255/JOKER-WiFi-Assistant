package com.joker.netgate.portal

import android.net.Network
import com.joker.netgate.core.contracts.CaptivePortalDetectorContract
import com.joker.netgate.core.model.DetectionSource
import com.joker.netgate.core.model.NetworkSnapshot
import com.joker.netgate.core.model.PortalState
import com.joker.netgate.core.model.PortalVendor
import kotlinx.coroutines.delay

/**
 * Read-only captive portal detection engine.
 *
 * Combines official Android [android.net.NetworkCapabilities] signals with
 * bounded network-bound HTTP probe checks (204 endpoints) to accurately distinguish:
 * - Open Internet ([PortalState.CONNECTED_NO_PORTAL])
 * - Connected Wi-Fi without Internet ([PortalState.CONNECTED_NO_INTERNET])
 * - Captive Portal login wall ([PortalState.PORTAL_DETECTED])
 *
 * Phase 2 strictly does NOT submit login requests or open WebViews.
 */
class CaptivePortalDetector(
    private val probeClient: PortalProbeClient = OkHttpPortalProbeClient(),
    private val probeEndpoints: List<String> = DEFAULT_PROBE_ENDPOINTS,
    private val maxAttemptsPerEndpoint: Int = DEFAULT_MAX_ATTEMPTS,
    private val retryDelayMs: Long = DEFAULT_RETRY_DELAY_MS,
) : CaptivePortalDetectorContract {

    override suspend fun detectPortal(snapshot: NetworkSnapshot): NetworkSnapshot {
        return detectPortal(snapshot = snapshot, targetNetwork = null)
    }

    /**
     * Runs detection optionally bound directly to the target Wi-Fi [Network] handle
     * so mobile data cannot bypass a Wi-Fi captive portal wall.
     */
    suspend fun detectPortal(
        snapshot: NetworkSnapshot,
        targetNetwork: Network?,
    ): NetworkSnapshot {
        if (!snapshot.isWifiConnected) {
            return NetworkSnapshot.disconnected(timestampMillis = System.currentTimeMillis())
        }

        // Probe HTTP endpoints to obtain redirect URL or confirm open internet / no-internet
        var lastFailure: PortalProbeResult.ProbeFailure? = null

        for (endpoint in probeEndpoints) {
            repeat(maxAttemptsPerEndpoint) { attempt ->
                when (val result = probeClient.probe(endpoint, targetNetwork)) {
                    is PortalProbeResult.PortalIntercepted -> {
                        val source = if (snapshot.hasCaptivePortalCapability) {
                            DetectionSource.COMBINED
                        } else {
                            DetectionSource.HTTP_PROBE
                        }
                        val vendor = guessVendorHint(result.portalUrl, result.bodySnippet)
                        val resolvedUrl = result.portalUrl ?: fallbackGatewayUrl(snapshot.gatewayIp)
                        return snapshot.copy(
                            portalState = PortalState.PORTAL_DETECTED,
                            portalUrl = resolvedUrl,
                            vendor = vendor,
                            probeHttpCode = result.httpCode,
                            detectionSource = source,
                            statusDetail = "HTTP ${result.httpCode}",
                            timestampMillis = System.currentTimeMillis(),
                        )
                    }

                    is PortalProbeResult.OpenInternet -> {
                        return if (snapshot.hasCaptivePortalCapability) {
                            // System flagged captive portal even though probe got 204; trust system signal
                            snapshot.copy(
                                portalState = PortalState.PORTAL_DETECTED,
                                portalUrl = snapshot.portalUrl ?: fallbackGatewayUrl(snapshot.gatewayIp),
                                probeHttpCode = result.httpCode,
                                detectionSource = DetectionSource.SYSTEM_CAPABILITY,
                                statusDetail = "SYSTEM_CAPTIVE_PORTAL",
                                timestampMillis = System.currentTimeMillis(),
                            )
                        } else {
                            snapshot.copy(
                                portalState = PortalState.CONNECTED_NO_PORTAL,
                                portalUrl = null,
                                vendor = PortalVendor.UNKNOWN,
                                probeHttpCode = result.httpCode,
                                detectionSource = if (snapshot.isValidated) {
                                    DetectionSource.COMBINED
                                } else {
                                    DetectionSource.HTTP_PROBE
                                },
                                statusDetail = "HTTP ${result.httpCode}",
                                timestampMillis = System.currentTimeMillis(),
                            )
                        }
                    }

                    is PortalProbeResult.ProbeFailure -> {
                        lastFailure = result
                        if (attempt < maxAttemptsPerEndpoint - 1 && retryDelayMs > 0L) {
                            delay(retryDelayMs)
                        }
                    }
                }
            }
        }

        // All HTTP probes failed — decide cleanly based on official Android capabilities
        return when {
            snapshot.hasCaptivePortalCapability -> snapshot.copy(
                portalState = PortalState.PORTAL_DETECTED,
                portalUrl = snapshot.portalUrl ?: fallbackGatewayUrl(snapshot.gatewayIp),
                probeHttpCode = null,
                detectionSource = DetectionSource.SYSTEM_CAPABILITY,
                statusDetail = lastFailure?.reason?.name,
                timestampMillis = System.currentTimeMillis(),
            )

            snapshot.isValidated -> snapshot.copy(
                portalState = PortalState.CONNECTED_NO_PORTAL,
                portalUrl = null,
                probeHttpCode = null,
                detectionSource = DetectionSource.SYSTEM_CAPABILITY,
                statusDetail = lastFailure?.reason?.name,
                timestampMillis = System.currentTimeMillis(),
            )

            lastFailure != null -> snapshot.copy(
                portalState = PortalState.CONNECTED_NO_INTERNET,
                portalUrl = null,
                probeHttpCode = null,
                detectionSource = DetectionSource.HTTP_PROBE,
                statusDetail = lastFailure.reason.name,
                timestampMillis = System.currentTimeMillis(),
            )

            else -> snapshot.copy(
                portalState = PortalState.ERROR,
                portalUrl = null,
                probeHttpCode = null,
                detectionSource = DetectionSource.NONE,
                statusDetail = "PROBE_EMPTY",
                timestampMillis = System.currentTimeMillis(),
            )
        }
    }

    /**
     * Lightweight read-only vendor hint detection from intercepted URL or HTML snippet.
     * Full login form parsing belongs to Phase 3.
     */
    fun guessVendorHint(url: String?, bodySnippet: String?): PortalVendor {
        val haystack = "${url.orEmpty()} ${bodySnippet.orEmpty()}".lowercase()
        return when {
            "mikrotik" in haystack ||
                "hotspot/login" in haystack ||
                "chap-id" in haystack ||
                "dst=" in haystack && "mac=" in haystack -> PortalVendor.MIKROTIK_HOTSPOT

            "unifi" in haystack || "ubnt" in haystack || "/guest/s/" in haystack -> PortalVendor.UBIQUITI_UNIFI

            "tp-link" in haystack || "tplink" in haystack || "omada" in haystack -> PortalVendor.TP_LINK

            "<form" in haystack && "password" in haystack -> PortalVendor.GENERIC_HTML_FORM

            else -> PortalVendor.UNKNOWN
        }
    }

    private fun fallbackGatewayUrl(gatewayIp: String?): String? {
        return gatewayIp?.takeIf(String::isNotBlank)?.let { "http://$it/" }
    }

    companion object {
        val DEFAULT_PROBE_ENDPOINTS = listOf(
            "http://connectivitycheck.gstatic.com/generate_204",
            "http://clients3.google.com/generate_204",
        )
        const val DEFAULT_MAX_ATTEMPTS = 2
        const val DEFAULT_RETRY_DELAY_MS = 450L
    }
}
