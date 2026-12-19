package com.joker.netgate.webview

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network

/**
 * Safely binds app process traffic (including WebView requests) to the active captive Wi-Fi [Network]
 * using official Android [ConnectivityManager.bindProcessToNetwork] (API 23+).
 *
 * This prevents mobile data from silently bypassing the local router login page while the browser is open.
 * Always call [unbind] when leaving the portal WebView screen or when Wi-Fi disconnects.
 */
class WifiNetworkBinder(context: Context) {

    private val connectivityManager: ConnectivityManager? =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    @Volatile
    var isBound: Boolean = false
        private set

    fun bindToNetwork(network: Network?): Boolean {
        val cm = connectivityManager ?: return false
        if (network == null) return unbind()
        return try {
            val bound = cm.bindProcessToNetwork(network)
            isBound = bound
            bound
        } catch (_: SecurityException) {
            isBound = false
            false
        } catch (_: IllegalStateException) {
            isBound = false
            false
        } catch (_: RuntimeException) {
            isBound = false
            false
        }
    }

    fun unbind(): Boolean {
        val cm = connectivityManager ?: run {
            isBound = false
            return false
        }
        return try {
            val result = cm.bindProcessToNetwork(null)
            isBound = false
            result
        } catch (_: RuntimeException) {
            isBound = false
            false
        }
    }
}
