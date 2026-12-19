package com.joker.netgate.webview

import android.webkit.WebViewClient
import com.joker.netgate.core.model.PortalVendor

/**
 * Categorized loading errors surfaced clearly to the user in the internal portal browser.
 */
enum class PortalWebErrorType {
    NONE,
    DNS_FAILED,
    TIMEOUT,
    NETWORK_UNREACHABLE,
    SSL_ERROR,
    HTTP_ERROR,
    BLANK_PAGE,
    INVALID_URL,
    UNKNOWN,
}

/**
 * Immutable UI state for the Phase 3 internal captive portal WebView screen.
 */
data class PortalWebViewUiState(
    val initialUrl: String = "",
    val currentUrl: String = "",
    val pageTitle: String = "",
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val vendor: PortalVendor = PortalVendor.UNKNOWN,
    val detectedFormsCount: Int = 0,
    val hasMultipleForms: Boolean = false,
    val errorType: PortalWebErrorType = PortalWebErrorType.NONE,
    val errorDetail: String? = null,
    val sslHost: String? = null,
    val isBoundToWifi: Boolean = false,
    val cookiesEnabled: Boolean = true,
)

/**
 * Maps Android WebViewClient error codes and HTTP status codes into clear JOKER error categories.
 */
object PortalWebErrorMapper {

    fun mapWebViewErrorCode(errorCode: Int): PortalWebErrorType {
        return when (errorCode) {
            WebViewClient.ERROR_HOST_LOOKUP -> PortalWebErrorType.DNS_FAILED
            WebViewClient.ERROR_TIMEOUT -> PortalWebErrorType.TIMEOUT
            WebViewClient.ERROR_CONNECT,
            WebViewClient.ERROR_IO,
            WebViewClient.ERROR_PROXY_AUTHENTICATION,
            WebViewClient.ERROR_TOO_MANY_REQUESTS,
            -> PortalWebErrorType.NETWORK_UNREACHABLE
            WebViewClient.ERROR_FAILED_SSL_HANDSHAKE -> PortalWebErrorType.SSL_ERROR
            WebViewClient.ERROR_BAD_URL,
            WebViewClient.ERROR_UNSUPPORTED_SCHEME,
            -> PortalWebErrorType.INVALID_URL
            else -> PortalWebErrorType.UNKNOWN
        }
    }

    fun isErrorHttpStatus(statusCode: Int): Boolean {
        return statusCode >= 400
    }
}
