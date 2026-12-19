package com.joker.netgate.autolaunch

import com.joker.netgate.core.contracts.AutoLaunchCoordinatorContract
import com.joker.netgate.core.model.NetworkSnapshot
import com.joker.netgate.core.model.PortalState

/**
 * Decision produced by [AutoLaunchCoordinator.evaluate] for a given [NetworkSnapshot].
 */
enum class AutoLaunchAction {
    NOTIFY_PORTAL,
    DISMISS_NOTIFICATION,
    NO_ACTION,
}

/**
 * Coordinates automatic captive portal alert notifications across network connect,
 * disconnect, reconnect, and handoff events while preventing duplicate notification spam.
 */
class AutoLaunchCoordinator(
    private val notifier: AutoLaunchCoordinatorContract,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
) {
    private var lastNotifiedKey: String? = null
    private var lastNotifiedAtMs: Long = 0L

    /**
     * Evaluates a new network snapshot and triggers notify or dismiss side effects cleanly.
     */
    fun onNetworkSnapshot(
        snapshot: NetworkSnapshot,
        autoNotifyEnabled: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
    ): AutoLaunchAction {
        val action = evaluate(snapshot = snapshot, autoNotifyEnabled = autoNotifyEnabled, nowMillis = nowMillis)
        when (action) {
            AutoLaunchAction.NOTIFY_PORTAL -> {
                lastNotifiedKey = buildPortalKey(snapshot)
                lastNotifiedAtMs = nowMillis
                notifier.notifyPortalDetected(snapshot)
            }
            AutoLaunchAction.DISMISS_NOTIFICATION -> {
                resetState()
                notifier.dismissPortalNotification()
            }
            AutoLaunchAction.NO_ACTION -> Unit
        }
        return action
    }

    /**
     * Pure evaluation helper for deterministic unit testing.
     */
    fun evaluate(
        snapshot: NetworkSnapshot,
        autoNotifyEnabled: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
    ): AutoLaunchAction {
        if (!autoNotifyEnabled) return AutoLaunchAction.DISMISS_NOTIFICATION

        return when (snapshot.portalState) {
            PortalState.PORTAL_DETECTED -> {
                val key = buildPortalKey(snapshot)
                val samePortal = key == lastNotifiedKey
                val withinCooldown = (nowMillis - lastNotifiedAtMs) in 0 until cooldownMs
                if (samePortal && withinCooldown) {
                    AutoLaunchAction.NO_ACTION
                } else {
                    AutoLaunchAction.NOTIFY_PORTAL
                }
            }
            PortalState.DISCONNECTED,
            PortalState.CONNECTED_NO_PORTAL,
            PortalState.AUTHENTICATED,
            -> AutoLaunchAction.DISMISS_NOTIFICATION
            PortalState.CHECKING,
            PortalState.CONNECTED_NO_INTERNET,
            PortalState.ERROR,
            -> AutoLaunchAction.NO_ACTION
        }
    }

    fun resetState() {
        lastNotifiedKey = null
        lastNotifiedAtMs = 0L
    }

    fun buildPortalKey(snapshot: NetworkSnapshot): String {
        val handlePart = snapshot.networkHandleId?.toString() ?: "no-handle"
        val idPart = snapshot.ssid?.takeIf(String::isNotBlank)
            ?: snapshot.gatewayIp?.takeIf(String::isNotBlank)
            ?: "unknown"
        val urlPart = snapshot.portalUrl?.substringBefore('?').orEmpty()
        return "$handlePart|$idPart|$urlPart"
    }

    companion object {
        const val DEFAULT_COOLDOWN_MS = 60_000L
    }
}
