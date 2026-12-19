package com.joker.netgate.ui

import android.app.Application
import android.content.Intent
import android.net.Network
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.joker.netgate.autolaunch.AutoLaunchCoordinator
import com.joker.netgate.autolaunch.AutoLaunchScheduler
import com.joker.netgate.autolaunch.PortalNotificationHelper
import com.joker.netgate.core.model.AppLanguage
import com.joker.netgate.core.model.NetworkSnapshot
import com.joker.netgate.login.PortalUrlValidator
import com.joker.netgate.monitor.WifiNetworkMonitor
import com.joker.netgate.settings.AppSettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Owns app settings, Phase 2 Wi-Fi network monitor, Phase 3 portal browser navigation state,
 * and Phase 4 auto-launch notifications + WorkManager scheduler.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsStore = AppSettingsStore(application.applicationContext)
    private val networkMonitor = WifiNetworkMonitor(application.applicationContext)
    private val notificationHelper = PortalNotificationHelper(application.applicationContext, settingsStore)
    private val autoLaunchCoordinator = AutoLaunchCoordinator(notificationHelper)
    private val autoLaunchScheduler = AutoLaunchScheduler(application.applicationContext)

    val language: StateFlow<AppLanguage> = settingsStore.language
    val autoNotifyOnPortal: StateFlow<Boolean> = settingsStore.autoNotifyOnPortal
    val networkState: StateFlow<NetworkSnapshot> = networkMonitor.networkState

    private val _activePortalUrl = MutableStateFlow<String?>(null)
    val activePortalUrl: StateFlow<String?> = _activePortalUrl.asStateFlow()

    init {
        notificationHelper.ensureNotificationChannel(settingsStore.language.value)
        networkMonitor.startMonitoring()

        if (settingsStore.autoNotifyOnPortal.value) {
            autoLaunchScheduler.schedulePeriodicCheck()
        }

        // Automatically react to Wi-Fi connect/disconnect/portal transitions
        viewModelScope.launch {
            networkMonitor.networkState.collectLatest { snapshot ->
                // Suppress redundant alert while user is already inside the portal WebView
                val effectiveNotify = settingsStore.autoNotifyOnPortal.value && _activePortalUrl.value == null
                autoLaunchCoordinator.onNetworkSnapshot(
                    snapshot = snapshot,
                    autoNotifyEnabled = effectiveNotify,
                )
            }
        }
    }

    fun toggleLanguage() {
        val next = if (language.value == AppLanguage.ARABIC) {
            AppLanguage.ENGLISH
        } else {
            AppLanguage.ARABIC
        }
        settingsStore.setLanguage(next)
        notificationHelper.ensureNotificationChannel(next)
    }

    fun setAutoNotifyOnPortal(enabled: Boolean) {
        settingsStore.setAutoNotifyOnPortal(enabled)
        if (enabled) {
            autoLaunchScheduler.schedulePeriodicCheck()
            autoLaunchCoordinator.resetState()
            autoLaunchCoordinator.onNetworkSnapshot(
                snapshot = networkState.value,
                autoNotifyEnabled = true,
            )
        } else {
            autoLaunchScheduler.cancelPeriodicCheck()
            autoLaunchCoordinator.resetState()
            notificationHelper.dismissPortalNotification()
        }
    }

    fun scheduleImmediateBackgroundCheck(): Boolean {
        return autoLaunchScheduler.scheduleImmediateCheck()
    }

    fun refreshNetwork() {
        networkMonitor.refreshSnapshot()
    }

    fun openPortalBrowser(requestedUrl: String? = null) {
        val snapshot = networkState.value
        val candidate = PortalUrlValidator.normalizeAndValidate(
            rawUrl = requestedUrl ?: snapshot.portalUrl,
            fallbackGatewayIp = snapshot.gatewayIp,
        ) ?: DEFAULT_PORTAL_FALLBACK_URL
        notificationHelper.dismissPortalNotification()
        _activePortalUrl.value = candidate
    }

    fun closePortalBrowser() {
        _activePortalUrl.value = null
        // Refresh connectivity immediately after closing login browser to detect authentication success
        networkMonitor.refreshSnapshot()
    }

    /**
     * Handles deep-launch intents sent by the smart captive portal notification action button.
     */
    fun handleLaunchIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(PortalNotificationHelper.EXTRA_OPEN_PORTAL, false) == true) {
            val url = intent.getStringExtra(PortalNotificationHelper.EXTRA_PORTAL_URL)
            openPortalBrowser(url)
            intent.removeExtra(PortalNotificationHelper.EXTRA_OPEN_PORTAL)
        }
    }

    fun getActiveWifiNetwork(): Network? = networkMonitor.getCurrentWifiNetwork()

    override fun onCleared() {
        super.onCleared()
        networkMonitor.release()
    }

    companion object {
        const val DEFAULT_PORTAL_FALLBACK_URL = "http://connectivitycheck.gstatic.com/generate_204"
    }
}
