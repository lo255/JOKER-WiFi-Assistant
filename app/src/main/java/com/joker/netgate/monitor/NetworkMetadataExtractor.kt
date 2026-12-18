package com.joker.netgate.monitor

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.joker.netgate.core.model.DetectionSource
import com.joker.netgate.core.model.PortalState
import java.net.Inet4Address
import java.net.InetAddress

/**
 * Pure and Android-compatible helpers for extracting Wi-Fi IP, gateway, DNS, and SSID
 * across Android 7.0 (API 24) through Android 17 (API 37).
 */
object NetworkMetadataExtractor {

    private val UNKNOWN_SSID_TOKENS = setOf("<unknown ssid>", "0x", "")

    /**
     * Checks whether the app currently holds sufficient runtime permission to read Wi-Fi SSID.
     * - API 27+ (Android 8.1+): requires ACCESS_FINE_LOCATION.
     * - API 24–26 (Android 7.0–8.0): ACCESS_COARSE_LOCATION or ACCESS_FINE_LOCATION is sufficient.
     */
    fun hasSsidReadPermission(context: Context): Boolean {
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (fineGranted) return true

        return if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            false
        }
    }

    /**
     * Extracts the device's local IP address from LinkProperties (IPv4 preferred, excluding loopback).
     */
    fun extractLocalIp(linkProperties: LinkProperties?): String? {
        if (linkProperties == null) return null
        val addresses = linkProperties.linkAddresses.mapNotNull { it.address }
        val ipv4 = addresses.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
        val chosen = ipv4 ?: addresses.firstOrNull { !it.isLoopbackAddress }
        return chosen?.hostAddress
    }

    /**
     * Extracts the active DNS server IP addresses (distinct, non-blank).
     */
    fun extractDnsServers(linkProperties: LinkProperties?): List<String> {
        if (linkProperties == null) return emptyList()
        return linkProperties.dnsServers
            .mapNotNull { it.hostAddress?.takeIf(String::isNotBlank) }
            .distinct()
    }

    /**
     * Extracts the gateway IP using a multi-API fallback strategy:
     * 1. Default route gateway from LinkProperties.routes (IPv4 preferred).
     * 2. LinkProperties.dhcpServerAddress on Android 11+ (API 30+).
     * 3. Legacy WifiManager.dhcpInfo.gateway (little-endian int) fallback on older APIs.
     */
    fun extractGatewayIp(
        context: Context,
        linkProperties: LinkProperties?,
    ): String? {
        val fromRoutes = extractGatewayFromRoutes(linkProperties)
        if (!fromRoutes.isNullOrBlank()) return fromRoutes

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val dhcpAddress = linkProperties?.dhcpServerAddress
            if (dhcpAddress != null && !dhcpAddress.isAnyLocalAddress && !dhcpAddress.isLoopbackAddress) {
                return dhcpAddress.hostAddress
            }
        }

        return extractGatewayFromLegacyWifiManager(context)
    }

    private fun extractGatewayFromRoutes(linkProperties: LinkProperties?): String? {
        if (linkProperties == null) return null
        val defaultRoutes = linkProperties.routes.filter { route ->
            val gateway = route.gateway ?: return@filter false
            if (gateway.isAnyLocalAddress || gateway.isLoopbackAddress) return@filter false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                route.isDefaultRoute
            } else {
                route.destination.prefixLength == 0
            }
        }
        val ipv4Gateway = defaultRoutes.firstOrNull { it.gateway is Inet4Address }?.gateway
        return (ipv4Gateway ?: defaultRoutes.firstOrNull()?.gateway)?.hostAddress
    }

    @Suppress("DEPRECATION")
    private fun extractGatewayFromLegacyWifiManager(context: Context): String? {
        return try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                ?: return null
            val rawGateway = wifiManager.dhcpInfo?.gateway ?: 0
            intToIpv4(rawGateway)
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Converts Android DhcpInfo little-endian IPv4 integer into dotted-decimal notation.
     * Returns null for 0 (unset/unavailable).
     */
    fun intToIpv4(rawAddress: Int): String? {
        if (rawAddress == 0) return null
        val b1 = rawAddress and 0xFF
        val b2 = (rawAddress shr 8) and 0xFF
        val b3 = (rawAddress shr 16) and 0xFF
        val b4 = (rawAddress shr 24) and 0xFF
        val formatted = "$b1.$b2.$b3.$b4"
        return if (formatted == "0.0.0.0") null else formatted
    }

    /**
     * Safely reads the connected Wi-Fi SSID when permitted.
     * Returns Pair(sanitizedSsid, permissionMissing).
     */
    fun extractSsid(
        context: Context,
        capabilities: NetworkCapabilities?,
    ): Pair<String?, Boolean> {
        val permitted = hasSsidReadPermission(context)
        if (!permitted) return Pair(null, true)

        // Android 12+ (API 31+): prefer WifiInfo attached to NetworkCapabilities.transportInfo
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val transportWifi = capabilities?.transportInfo as? WifiInfo
            val cleaned = sanitizeSsid(transportWifi?.ssid)
            if (cleaned != null) return Pair(cleaned, false)
        }

        // Fallback for API 24–30 or when transportInfo lacks SSID
        @Suppress("DEPRECATION")
        val legacySsid = try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            sanitizeSsid(wifiManager?.connectionInfo?.ssid)
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
        return Pair(legacySsid, false)
    }

    /**
     * Strips surrounding quotes from Android WifiInfo SSID and rejects placeholder tokens.
     */
    fun sanitizeSsid(rawSsid: String?): String? {
        if (rawSsid.isNullOrBlank()) return null
        val trimmed = rawSsid.trim().removePrefix("\"").removeSuffix("\"").trim()
        return if (trimmed.lowercase() in UNKNOWN_SSID_TOKENS) null else trimmed
    }

    /**
     * Classifies initial Wi-Fi state from official NetworkCapabilities prior to active HTTP probing.
     */
    fun classifyInitialState(
        isWifiConnected: Boolean,
        hasCaptivePortalCapability: Boolean,
        isValidated: Boolean,
        hasInternetCapability: Boolean,
    ): Pair<PortalState, DetectionSource> {
        return when {
            !isWifiConnected -> PortalState.DISCONNECTED to DetectionSource.NONE
            hasCaptivePortalCapability -> PortalState.PORTAL_DETECTED to DetectionSource.SYSTEM_CAPABILITY
            isValidated -> PortalState.CONNECTED_NO_PORTAL to DetectionSource.SYSTEM_CAPABILITY
            hasInternetCapability -> PortalState.CHECKING to DetectionSource.NONE
            else -> PortalState.CONNECTED_NO_INTERNET to DetectionSource.SYSTEM_CAPABILITY
        }
    }

    /**
     * Extracts redirect target URL from HTML meta-refresh or simple JavaScript redirects
     * commonly used by MikroTik Hotspot and TP-Link captive portals returning HTTP 200.
     */
    fun extractRedirectUrlFromHtml(htmlBody: String?): String? {
        if (htmlBody.isNullOrBlank()) return null

        val metaRefreshRegex = Regex(
            pattern = """content\s*=\s*["'][^"']*url\s*=\s*([^"';>\s]+)""",
            option = RegexOption.IGNORE_CASE,
        )
        metaRefreshRegex.find(htmlBody)?.groupValues?.getOrNull(1)?.let { return it.trim() }

        val jsLocationRegex = Regex(
            pattern = """(?:window\.location(?:\.href)?|location\.href|location\.replace)\s*(?:=|\()\s*["'](https?://[^"']+)["']""",
            option = RegexOption.IGNORE_CASE,
        )
        jsLocationRegex.find(htmlBody)?.groupValues?.getOrNull(1)?.let { return it.trim() }

        val formActionRegex = Regex(
            pattern = """<form[^>]+action\s*=\s*["'](https?://[^"']+)["']""",
            option = RegexOption.IGNORE_CASE,
        )
        return formActionRegex.find(htmlBody)?.groupValues?.getOrNull(1)?.trim()
    }

    /**
     * Validates that an InetAddress is a usable non-loopback address.
     */
    fun isUsableAddress(address: InetAddress?): Boolean {
        return address != null && !address.isAnyLocalAddress && !address.isLoopbackAddress
    }
}
