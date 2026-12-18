package com.joker.netgate.core.model

/**
 * Supported UI languages with explicit layout direction handling.
 * Default language is Arabic (RTL) per JOKER specification.
 */
enum class AppLanguage(val tag: String, val isRtl: Boolean) {
    ARABIC(tag = "ar", isRtl = true),
    ENGLISH(tag = "en", isRtl = false),
}

/**
 * High-level status of the current Wi-Fi captive portal state.
 */
enum class PortalState {
    DISCONNECTED,
    CONNECTED_NO_PORTAL,
    CONNECTED_NO_INTERNET,
    CHECKING,
    PORTAL_DETECTED,
    AUTHENTICATED,
    ERROR,
}

/**
 * How the current captive portal state was determined.
 */
enum class DetectionSource {
    NONE,
    SYSTEM_CAPABILITY,
    HTTP_PROBE,
    COMBINED,
}

/**
 * Known hotspot / captive portal vendors supported by JOKER engines.
 */
enum class PortalVendor {
    UNKNOWN,
    MIKROTIK_HOTSPOT,
    TP_LINK,
    UBIQUITI_UNIFI,
    GENERIC_HTML_FORM,
}

/**
 * Snapshot of the currently active Wi-Fi network metadata.
 * SSID/BSSID may be null when location permission is denied on Android 8.1+.
 */
data class NetworkSnapshot(
    val isWifiConnected: Boolean,
    val isValidated: Boolean,
    val hasCaptivePortalCapability: Boolean,
    val ssid: String?,
    val gatewayIp: String?,
    val localIp: String?,
    val dnsServers: List<String>,
    val portalUrl: String?,
    val vendor: PortalVendor = PortalVendor.UNKNOWN,
    val portalState: PortalState = PortalState.DISCONNECTED,
    val timestampMillis: Long = System.currentTimeMillis(),
    val networkHandleId: Long? = null,
    val hasInternetCapability: Boolean = false,
    val probeHttpCode: Int? = null,
    val detectionSource: DetectionSource = DetectionSource.NONE,
    val statusDetail: String? = null,
    val ssidPermissionMissing: Boolean = false,
) {
    companion object {
        fun disconnected(timestampMillis: Long = System.currentTimeMillis()): NetworkSnapshot {
            return NetworkSnapshot(
                isWifiConnected = false,
                isValidated = false,
                hasCaptivePortalCapability = false,
                ssid = null,
                gatewayIp = null,
                localIp = null,
                dnsServers = emptyList(),
                portalUrl = null,
                vendor = PortalVendor.UNKNOWN,
                portalState = PortalState.DISCONNECTED,
                timestampMillis = timestampMillis,
                networkHandleId = null,
                hasInternetCapability = false,
                probeHttpCode = null,
                detectionSource = DetectionSource.NONE,
                statusDetail = null,
                ssidPermissionMissing = false,
            )
        }
    }
}

/**
 * Result of a single network diagnostic probe.
 */
data class DiagnosticCheckResult(
    val id: String,
    val passed: Boolean,
    val summary: String,
    val detail: String?,
    val latencyMs: Long? = null,
)

/**
 * Aggregated result from the Phase 5 Network Diagnostics & Repair engine.
 */
data class DiagnosticReport(
    val checks: List<DiagnosticCheckResult>,
    val suspectedCauseKey: String?,
    val recommendedActionKey: String?,
    val timestampMillis: Long = System.currentTimeMillis(),
)

/**
 * Audit record of a connection/login attempt.
 * Security rule: passwords and session tokens are NEVER stored here.
 */
data class LoginAttemptRecord(
    val id: Long = 0L,
    val ssid: String?,
    val gatewayIp: String?,
    val portalUrl: String?,
    val vendor: PortalVendor,
    val outcome: LoginAttemptOutcome,
    val errorSummary: String?,
    val timestampMillis: Long = System.currentTimeMillis(),
)

enum class LoginAttemptOutcome {
    SUCCESS,
    FAILED_REDIRECT,
    FAILED_TIMEOUT,
    FAILED_DNS,
    FAILED_SSL,
    BLANK_PAGE,
    DISCONNECTED_DURING_LOGIN,
    CANCELLED,
}

/**
 * Represents a documented Android platform or OEM constraint affecting non-system APKs.
 */
data class PlatformConstraint(
    val id: String,
    val titleResKey: String,
    val descriptionResKey: String,
    val severity: ConstraintSeverity,
)

enum class ConstraintSeverity {
    SYSTEM_LIMIT,
    PERMISSION_REQUIRED,
    OEM_RESTRICTION,
}
