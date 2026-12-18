package com.joker.netgate.core.contracts

import com.joker.netgate.core.model.AppLanguage
import com.joker.netgate.core.model.DiagnosticReport
import com.joker.netgate.core.model.LoginAttemptRecord
import com.joker.netgate.core.model.NetworkSnapshot
import com.joker.netgate.core.model.PortalVendor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Phase 2/4 contract: Observes Wi-Fi connectivity changes via ConnectivityManager / NetworkCallback.
 */
interface NetworkMonitorContract {
    val networkState: StateFlow<NetworkSnapshot>
    fun startMonitoring()
    fun stopMonitoring()
    fun refreshSnapshot()
}

/**
 * Phase 2 contract: Probes the active Wi-Fi network for captive portal redirects, gateway, and DNS.
 */
interface CaptivePortalDetectorContract {
    suspend fun detectPortal(snapshot: NetworkSnapshot): NetworkSnapshot
}

/**
 * Phase 3 contract: Parses and handles login pages (GET/POST, forms, redirects, MikroTik/TP-Link/UniFi).
 */
interface PortalLoginEngineContract {
    fun identifyVendor(htmlContent: String, url: String): PortalVendor
    fun sanitizeLogValue(raw: String): String
}

/**
 * Phase 4 contract: Coordinates automatic notifications and safe foreground launch fallbacks.
 */
interface AutoLaunchCoordinatorContract {
    fun notifyPortalDetected(snapshot: NetworkSnapshot)
    fun dismissPortalNotification()
}

/**
 * Phase 5 contract: Diagnoses white screens, redirects, DNS instability, gateway reachability, SSL, and timeouts.
 */
interface NetworkDiagnosticsContract {
    suspend fun runDiagnostics(snapshot: NetworkSnapshot): DiagnosticReport
}

/**
 * Local-only persistence contract (never stores passwords unless explicitly opted in and encrypted).
 */
interface PortalHistoryRepositoryContract {
    fun observeRecentAttempts(limit: Int = 25): Flow<List<LoginAttemptRecord>>
    suspend fun recordAttempt(record: LoginAttemptRecord)
    suspend fun clearHistory()
}

/**
 * User preferences contract (language, auto-open notifications, explicit password-save consent).
 */
interface AppSettingsContract {
    val language: StateFlow<AppLanguage>
    val autoNotifyOnPortal: StateFlow<Boolean>
    val saveCredentialsConsent: StateFlow<Boolean>

    fun setLanguage(language: AppLanguage)
    fun setAutoNotifyOnPortal(enabled: Boolean)
    fun setSaveCredentialsConsent(consented: Boolean)
}
