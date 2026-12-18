package com.joker.netgate.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.joker.netgate.core.model.AppLanguage
import com.joker.netgate.core.model.NetworkSnapshot
import com.joker.netgate.monitor.WifiNetworkMonitor
import com.joker.netgate.settings.AppSettingsStore
import kotlinx.coroutines.flow.StateFlow

/**
 * Owns the app settings store and Phase 2 Wi-Fi network monitor across configuration changes.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsStore = AppSettingsStore(application.applicationContext)
    private val networkMonitor = WifiNetworkMonitor(application.applicationContext)

    val language: StateFlow<AppLanguage> = settingsStore.language
    val networkState: StateFlow<NetworkSnapshot> = networkMonitor.networkState

    init {
        networkMonitor.startMonitoring()
    }

    fun toggleLanguage() {
        val next = if (language.value == AppLanguage.ARABIC) {
            AppLanguage.ENGLISH
        } else {
            AppLanguage.ARABIC
        }
        settingsStore.setLanguage(next)
    }

    fun refreshNetwork() {
        networkMonitor.refreshSnapshot()
    }

    override fun onCleared() {
        super.onCleared()
        networkMonitor.release()
    }
}
