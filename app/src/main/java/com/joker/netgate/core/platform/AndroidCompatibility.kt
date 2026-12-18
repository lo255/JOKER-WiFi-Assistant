package com.joker.netgate.core.platform

import android.os.Build

/**
 * Real runtime information about the host Android version and API capabilities
 * relevant to Captive Portal detection, Wi-Fi SSID reading, and background limits.
 */
data class DeviceCapabilityReport(
    val sdkInt: Int,
    val androidRelease: String,
    val manufacturer: String,
    val model: String,
    val requiresLocationForSsid: Boolean,
    val requiresPostNotificationsPermission: Boolean,
    val supportsSystemCaptivePortalReplacement: Boolean,
    val supportsNetworkCallbackDefaultTracking: Boolean,
)

object AndroidCompatibility {

    const val APPLICATION_ID = "com.joker.netgate"
    const val MIN_SUPPORTED_SDK = 24
    const val TARGET_SDK = 37

    fun inspectCurrentDevice(): DeviceCapabilityReport {
        val sdk = Build.VERSION.SDK_INT
        return DeviceCapabilityReport(
            sdkInt = sdk,
            androidRelease = Build.VERSION.RELEASE ?: sdk.toString(),
            manufacturer = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() },
            model = Build.MODEL.orEmpty(),
            // Android 8.1 (API 27) and above require fine location permission to read Wi-Fi SSID
            requiresLocationForSsid = sdk >= Build.VERSION_CODES.O_MR1,
            // Android 13 (API 33) and above require runtime POST_NOTIFICATIONS permission
            requiresPostNotificationsPermission = sdk >= Build.VERSION_CODES.TIRAMISU,
            // Regular third-party APKs cannot hold NETWORK_SETTINGS / CAPTIVE_PORTAL system privileges
            supportsSystemCaptivePortalReplacement = false,
            // Android 7.0 (API 24) introduced registerDefaultNetworkCallback
            supportsNetworkCallbackDefaultTracking = sdk >= Build.VERSION_CODES.N,
        )
    }

    /**
     * Checks if the manufacturer commonly applies aggressive background restrictions
     * that can delay NetworkCallback listeners or captive portal alerts.
     */
    fun isAggressiveOem(): Boolean {
        val vendor = Build.MANUFACTURER.orEmpty().lowercase()
        return vendor in setOf(
            "xiaomi", "redmi", "poco",
            "oppo", "realme", "oneplus",
            "vivo", "iqoo",
            "huawei", "honor",
            "samsung",
        )
    }
}
