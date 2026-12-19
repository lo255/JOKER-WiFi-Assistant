package com.joker.netgate.core.platform

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/**
 * Recognized Android OEM families with distinct background/battery management behaviors.
 */
enum class OemFamily {
    XIAOMI,
    SAMSUNG,
    OPPO,
    VIVO,
    HUAWEI,
    MOTOROLA,
    GENERIC,
}

/**
 * Play-policy-compliant helper for Android Doze, battery optimization status,
 * and manufacturer-specific background restriction guidance.
 *
 * Uses zero root, zero Shizuku, and zero restricted REQUEST_IGNORE_BATTERY_OPTIMIZATIONS permissions.
 */
object OemCompatibilityHelper {

    fun detectOemFamily(manufacturer: String = Build.MANUFACTURER.orEmpty()): OemFamily {
        val m = manufacturer.lowercase()
        return when {
            "xiaomi" in m || "redmi" in m || "poco" in m -> OemFamily.XIAOMI
            "samsung" in m -> OemFamily.SAMSUNG
            "oppo" in m || "realme" in m || "oneplus" in m -> OemFamily.OPPO
            "vivo" in m || "iqoo" in m -> OemFamily.VIVO
            "huawei" in m || "honor" in m -> OemFamily.HUAWEI
            "motorola" in m || "moto" in m -> OemFamily.MOTOROLA
            else -> OemFamily.GENERIC
        }
    }

    /**
     * Checks whether the system currently exempts JOKER from Doze / battery optimization.
     */
    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        return try {
            val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
                ?: return false
            pm.isIgnoringBatteryOptimizations(context.packageName)
        } catch (_: RuntimeException) {
            false
        }
    }

    /**
     * Builds a safe Intent opening the system battery optimization settings list
     * (falls back to App Details if the device hides the battery list).
     */
    fun buildBatterySettingsIntent(context: Context): Intent {
        val batteryIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (batteryIntent.resolveActivity(context.packageManager) != null) {
            batteryIntent
        } else {
            buildAppDetailsIntent(context)
        }
    }

    /**
     * Builds a safe Intent opening this app's system details page (for OEM Autostart/Battery toggles).
     */
    fun buildAppDetailsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Builds a safe Intent opening this app's system notification settings page.
     */
    fun buildNotificationSettingsIntent(context: Context): Intent {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            buildAppDetailsIntent(context)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (intent.resolveActivity(context.packageManager) != null) {
            intent
        } else {
            buildAppDetailsIntent(context)
        }
    }
}
