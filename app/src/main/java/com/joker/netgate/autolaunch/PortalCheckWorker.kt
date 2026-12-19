package com.joker.netgate.autolaunch

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.joker.netgate.core.model.NetworkSnapshot
import com.joker.netgate.core.model.PortalState
import com.joker.netgate.monitor.NetworkMetadataExtractor
import com.joker.netgate.portal.CaptivePortalDetector
import com.joker.netgate.settings.AppSettingsStore

/**
 * Battery-friendly WorkManager worker that performs a single read-only Wi-Fi captive portal check
 * without maintaining a continuous foreground service.
 *
 * Designed for Doze and OEM background resilience on Android 7–17.
 */
class PortalCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val settingsStore = AppSettingsStore(applicationContext)
        val notifier = PortalNotificationHelper(applicationContext, settingsStore)

        if (!settingsStore.autoNotifyOnPortal.value) {
            notifier.dismissPortalNotification()
            return Result.success()
        }

        val cm = applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return Result.success()

        val activeNetwork = cm.activeNetwork
        val capabilities = activeNetwork?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }
        val isWifi = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

        if (activeNetwork == null || !isWifi) {
            notifier.dismissPortalNotification()
            return Result.success()
        }

        val linkProperties = runCatching { cm.getLinkProperties(activeNetwork) }.getOrNull()
        val hasCaptive = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
        val isValidated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val (ssid, ssidMissing) = NetworkMetadataExtractor.extractSsid(applicationContext, capabilities)

        val snapshot = NetworkSnapshot(
            isWifiConnected = true,
            isValidated = isValidated,
            hasCaptivePortalCapability = hasCaptive,
            ssid = ssid,
            gatewayIp = NetworkMetadataExtractor.extractGatewayIp(applicationContext, linkProperties),
            localIp = NetworkMetadataExtractor.extractLocalIp(linkProperties),
            dnsServers = NetworkMetadataExtractor.extractDnsServers(linkProperties),
            portalUrl = null,
            portalState = PortalState.CHECKING,
            networkHandleId = activeNetwork.networkHandle,
            hasInternetCapability = hasInternet,
            ssidPermissionMissing = ssidMissing,
        )

        val detector = CaptivePortalDetector()
        val probed = detector.detectPortal(snapshot, targetNetwork = activeNetwork)

        when (probed.portalState) {
            PortalState.PORTAL_DETECTED -> notifier.notifyPortalDetected(probed)
            PortalState.CONNECTED_NO_PORTAL,
            PortalState.AUTHENTICATED,
            PortalState.DISCONNECTED,
            -> notifier.dismissPortalNotification()
            else -> Unit
        }

        return Result.success()
    }
}
