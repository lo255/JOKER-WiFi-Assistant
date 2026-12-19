package com.joker.netgate.monitor

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import com.joker.netgate.core.contracts.NetworkMonitorContract
import com.joker.netgate.core.model.NetworkSnapshot
import com.joker.netgate.core.model.PortalState
import com.joker.netgate.portal.CaptivePortalDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Monitors Wi-Fi connectivity using official [ConnectivityManager] and [ConnectivityManager.NetworkCallback].
 *
 * Compatible with Android 7.0 (API 24) through Android 17 (API 37):
 * - Uses [ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO] on API 31+ to receive SSID metadata when permitted.
 * - Tracks multiple Wi-Fi [Network] handles safely so switching between networks replaces stale state cleanly.
 * - Cancels in-flight portal probes immediately on disconnect or network handoff.
 * - Uses zero root or Shizuku privileges.
 */
class WifiNetworkMonitor(
    context: Context,
    private val portalDetector: CaptivePortalDetector = CaptivePortalDetector(),
    private val externalScope: CoroutineScope? = null,
) : NetworkMonitorContract {

    private val appContext: Context = context.applicationContext
    private val connectivityManager: ConnectivityManager? =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val ownsScope = externalScope == null
    private val scope: CoroutineScope = externalScope ?: CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _networkState = MutableStateFlow(NetworkSnapshot.disconnected())
    override val networkState: StateFlow<NetworkSnapshot> = _networkState.asStateFlow()

    private val isMonitoring = AtomicBoolean(false)
    private val trackedWifiNetworks = ConcurrentHashMap<Long, TrackedWifi>()

    @Volatile
    private var activeNetworkId: Long? = null

    @Volatile
    private var activeProbeJob: Job? = null

    private var registeredCallback: ConnectivityManager.NetworkCallback? = null

    private data class TrackedWifi(
        val network: Network,
        val capabilities: NetworkCapabilities?,
        val linkProperties: LinkProperties?,
    )

    override fun startMonitoring() {
        val cm = connectivityManager ?: return
        if (!isMonitoring.compareAndSet(false, true)) {
            refreshSnapshot()
            return
        }

        val callback = createNetworkCallback()
        registeredCallback = callback

        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()

        try {
            cm.registerNetworkCallback(request, callback)
        } catch (_: SecurityException) {
            isMonitoring.set(false)
            registeredCallback = null
            _networkState.value = NetworkSnapshot.disconnected().copy(
                portalState = PortalState.ERROR,
                statusDetail = "SECURITY_EXCEPTION",
            )
            return
        } catch (_: RuntimeException) {
            isMonitoring.set(false)
            registeredCallback = null
            _networkState.value = NetworkSnapshot.disconnected().copy(
                portalState = PortalState.ERROR,
                statusDetail = "CALLBACK_REGISTER_FAILED",
            )
            return
        }

        refreshSnapshot()
    }

    override fun stopMonitoring() {
        isMonitoring.set(false)
        cancelActiveProbe()
        val cm = connectivityManager
        val callback = registeredCallback
        registeredCallback = null
        trackedWifiNetworks.clear()
        activeNetworkId = null

        if (cm != null && callback != null) {
            try {
                cm.unregisterNetworkCallback(callback)
            } catch (_: IllegalArgumentException) {
                // Already unregistered by the system
            } catch (_: RuntimeException) {
                // Safe guard on older OEM builds
            }
        }
    }

    fun release() {
        stopMonitoring()
        if (ownsScope) {
            scope.cancel()
        }
    }

    /**
     * Returns the currently tracked Wi-Fi [Network] handle, if connected, so the internal
     * WebView can bind portal requests directly to Wi-Fi without mobile data interference.
     */
    fun getCurrentWifiNetwork(): Network? {
        val currentId = activeNetworkId
        if (currentId != null) {
            trackedWifiNetworks[currentId]?.network?.let { return it }
        }
        return connectivityManager?.let { findCurrentWifiNetwork(it) }
    }

    override fun refreshSnapshot() {
        val cm = connectivityManager ?: run {
            _networkState.value = NetworkSnapshot.disconnected()
            return
        }

        val activeWifi = findCurrentWifiNetwork(cm)
        if (activeWifi == null) {
            activeNetworkId = null
            cancelActiveProbe()
            _networkState.value = NetworkSnapshot.disconnected()
            return
        }

        val handleId = activeWifi.networkHandle
        val caps = safeGetCapabilities(cm, activeWifi)
        val links = safeGetLinkProperties(cm, activeWifi)
        trackedWifiNetworks[handleId] = TrackedWifi(activeWifi, caps, links)
        activeNetworkId = handleId
        publishSnapshotAndProbe(activeWifi, caps, links, forceProbe = true)
    }

    private fun createNetworkCallback(): ConnectivityManager.NetworkCallback {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
                override fun onAvailable(network: Network) = handleNetworkAvailable(network)
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) =
                    handleCapabilitiesChanged(network, caps)
                override fun onLinkPropertiesChanged(network: Network, links: LinkProperties) =
                    handleLinkPropertiesChanged(network, links)
                override fun onLost(network: Network) = handleNetworkLost(network)
                override fun onUnavailable() = handleUnavailable()
            }
        } else {
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = handleNetworkAvailable(network)
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) =
                    handleCapabilitiesChanged(network, caps)
                override fun onLinkPropertiesChanged(network: Network, links: LinkProperties) =
                    handleLinkPropertiesChanged(network, links)
                override fun onLost(network: Network) = handleNetworkLost(network)
                override fun onUnavailable() = handleUnavailable()
            }
        }
    }

    private fun handleNetworkAvailable(network: Network) {
        val cm = connectivityManager ?: return
        val handleId = network.networkHandle
        val caps = safeGetCapabilities(cm, network)
        val links = safeGetLinkProperties(cm, network)
        trackedWifiNetworks[handleId] = TrackedWifi(network, caps, links)

        val switchedNetwork = activeNetworkId != handleId
        activeNetworkId = handleId
        publishSnapshotAndProbe(network, caps, links, forceProbe = switchedNetwork)
    }

    private fun handleCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
        val handleId = network.networkHandle
        val previous = trackedWifiNetworks[handleId]
        val links = previous?.linkProperties ?: connectivityManager?.let { safeGetLinkProperties(it, network) }
        trackedWifiNetworks[handleId] = TrackedWifi(network, capabilities, links)

        if (activeNetworkId == null || activeNetworkId == handleId) {
            activeNetworkId = handleId
            val prevCaps = previous?.capabilities
            val captiveChanged = prevCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) !=
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
            val validatedChanged = prevCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) !=
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            publishSnapshotAndProbe(
                network = network,
                capabilities = capabilities,
                linkProperties = links,
                forceProbe = captiveChanged || validatedChanged,
            )
        }
    }

    private fun handleLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
        val handleId = network.networkHandle
        val previous = trackedWifiNetworks[handleId]
        val caps = previous?.capabilities ?: connectivityManager?.let { safeGetCapabilities(it, network) }
        trackedWifiNetworks[handleId] = TrackedWifi(network, caps, linkProperties)

        if (activeNetworkId == handleId) {
            publishSnapshotAndProbe(
                network = network,
                capabilities = caps,
                linkProperties = linkProperties,
                forceProbe = false,
            )
        }
    }

    private fun handleNetworkLost(network: Network) {
        val lostId = network.networkHandle
        trackedWifiNetworks.remove(lostId)

        if (activeNetworkId == lostId) {
            cancelActiveProbe()
            // Switch smoothly if another Wi-Fi network handle is still available
            val fallback = trackedWifiNetworks.values.firstOrNull()
            if (fallback != null) {
                activeNetworkId = fallback.network.networkHandle
                publishSnapshotAndProbe(
                    network = fallback.network,
                    capabilities = fallback.capabilities,
                    linkProperties = fallback.linkProperties,
                    forceProbe = true,
                )
            } else {
                activeNetworkId = null
                _networkState.value = NetworkSnapshot.disconnected()
            }
        }
    }

    private fun handleUnavailable() {
        if (trackedWifiNetworks.isEmpty()) {
            cancelActiveProbe()
            activeNetworkId = null
            _networkState.value = NetworkSnapshot.disconnected()
        }
    }

    private fun publishSnapshotAndProbe(
        network: Network,
        capabilities: NetworkCapabilities?,
        linkProperties: LinkProperties?,
        forceProbe: Boolean,
    ) {
        val handleId = network.networkHandle
        val hasCaptive = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true
        val isValidated = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val hasInternet = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        val (ssid, ssidMissing) = NetworkMetadataExtractor.extractSsid(appContext, capabilities)
        val gatewayIp = NetworkMetadataExtractor.extractGatewayIp(appContext, linkProperties)
        val localIp = NetworkMetadataExtractor.extractLocalIp(linkProperties)
        val dnsServers = NetworkMetadataExtractor.extractDnsServers(linkProperties)

        val (initialState, initialSource) = NetworkMetadataExtractor.classifyInitialState(
            isWifiConnected = true,
            hasCaptivePortalCapability = hasCaptive,
            isValidated = isValidated,
            hasInternetCapability = hasInternet,
        )

        val previousSnapshot = _networkState.value
        val sameNetwork = previousSnapshot.networkHandleId == handleId && previousSnapshot.isWifiConnected

        val baseSnapshot = NetworkSnapshot(
            isWifiConnected = true,
            isValidated = isValidated,
            hasCaptivePortalCapability = hasCaptive,
            ssid = ssid,
            gatewayIp = gatewayIp,
            localIp = localIp,
            dnsServers = dnsServers,
            portalUrl = if (sameNetwork) previousSnapshot.portalUrl else null,
            vendor = if (sameNetwork) previousSnapshot.vendor else com.joker.netgate.core.model.PortalVendor.UNKNOWN,
            portalState = if (forceProbe) PortalState.CHECKING else initialState,
            networkHandleId = handleId,
            hasInternetCapability = hasInternet,
            probeHttpCode = if (sameNetwork && !forceProbe) previousSnapshot.probeHttpCode else null,
            detectionSource = if (forceProbe) initialSource else previousSnapshot.detectionSource.takeIf { sameNetwork } ?: initialSource,
            statusDetail = if (sameNetwork && !forceProbe) previousSnapshot.statusDetail else null,
            ssidPermissionMissing = ssidMissing,
            timestampMillis = System.currentTimeMillis(),
        )

        _networkState.value = baseSnapshot

        if (!forceProbe && sameNetwork) {
            return
        }

        cancelActiveProbe()
        activeProbeJob = scope.launch {
            val probed = portalDetector.detectPortal(baseSnapshot, targetNetwork = network)
            // Ignore stale result if network changed or disconnected while probing
            if (activeNetworkId == handleId) {
                // Preserve freshest metadata (IP/DNS/SSID) captured while probe was in flight
                val latest = _networkState.value
                _networkState.value = probed.copy(
                    ssid = latest.ssid ?: probed.ssid,
                    gatewayIp = latest.gatewayIp ?: probed.gatewayIp,
                    localIp = latest.localIp ?: probed.localIp,
                    dnsServers = latest.dnsServers.ifEmpty { probed.dnsServers },
                    ssidPermissionMissing = latest.ssidPermissionMissing,
                )
            }
        }
    }

    private fun cancelActiveProbe() {
        activeProbeJob?.cancel()
        activeProbeJob = null
    }

    private fun findCurrentWifiNetwork(cm: ConnectivityManager): Network? {
        val active = cm.activeNetwork
        if (active != null) {
            val caps = safeGetCapabilities(cm, active)
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
                return active
            }
        }
        return trackedWifiNetworks.values.firstOrNull()?.network
    }

    private fun safeGetCapabilities(cm: ConnectivityManager, network: Network): NetworkCapabilities? {
        return try {
            cm.getNetworkCapabilities(network)
        } catch (_: SecurityException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }

    private fun safeGetLinkProperties(cm: ConnectivityManager, network: Network): LinkProperties? {
        return try {
            cm.getLinkProperties(network)
        } catch (_: SecurityException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }
}
