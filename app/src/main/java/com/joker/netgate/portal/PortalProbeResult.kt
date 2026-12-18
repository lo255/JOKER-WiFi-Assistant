package com.joker.netgate.portal

import android.net.Network

/**
 * Outcome of a single read-only captive portal probe HTTP request.
 * No credentials or login forms are ever submitted by Phase 2 probes.
 */
sealed class PortalProbeResult {
    /** Probe returned HTTP 204 (or expected empty 200) indicating open internet access. */
    data class OpenInternet(
        val httpCode: Int,
        val endpointUrl: String,
        val latencyMs: Long,
    ) : PortalProbeResult()

    /** Probe was intercepted by an HTTP redirect (301/302/303/307/308) or HTML redirect body. */
    data class PortalIntercepted(
        val httpCode: Int,
        val portalUrl: String?,
        val endpointUrl: String,
        val bodySnippet: String? = null,
        val latencyMs: Long,
    ) : PortalProbeResult()

    /** Probe failed due to DNS, timeout, unreachable gateway, or I/O error. */
    data class ProbeFailure(
        val reason: ProbeFailureReason,
        val message: String?,
        val endpointUrl: String,
    ) : PortalProbeResult()
}

enum class ProbeFailureReason {
    TIMEOUT,
    DNS_ERROR,
    UNREACHABLE,
    SSL_ERROR,
    IO_ERROR,
}

/**
 * Abstraction for network-bound HTTP captive portal probes to allow deterministic unit testing.
 */
interface PortalProbeClient {
    suspend fun probe(endpointUrl: String, network: Network?): PortalProbeResult
}
