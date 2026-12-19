package com.joker.netgate.webview

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.joker.netgate.login.PortalLoginEngine
import com.joker.netgate.login.PortalUrlValidator
import org.json.JSONObject

/**
 * Configures and drives an Android [WebView] safely for captive portal authentication pages.
 *
 * Security guarantees:
 * - JavaScript & Cookies enabled (required by MikroTik/TP-Link/UniFi login portals).
 * - File/Content URI access explicitly disabled.
 * - Password/Form auto-saving explicitly disabled.
 * - SSL errors are NEVER silently ignored; they pause and surface a clear warning to the user.
 * - Logs never capture passwords or sensitive query parameters.
 */
class PortalWebViewController(
    private val loginEngine: PortalLoginEngine = PortalLoginEngine(),
) {

    @SuppressLint("SetJavaScriptEnabled")
    fun configureWebView(
        webView: WebView,
        onStateUpdate: (PortalWebViewUiState) -> Unit,
        getCurrentState: () -> PortalWebViewUiState,
        onSslErrorReceived: (SslErrorHandler, String) -> Unit,
    ) {
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            @Suppress("DEPRECATION")
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            cacheMode = WebSettings.LOAD_NO_CACHE
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            savePassword = false
            @Suppress("DEPRECATION")
            saveFormData = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                val current = getCurrentState()
                onStateUpdate(
                    current.copy(
                        progress = newProgress.coerceIn(0, 100),
                        isLoading = newProgress < 100,
                        canGoBack = view?.canGoBack() == true,
                    ),
                )
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                val cleaned = title?.trim().orEmpty()
                if (cleaned.isNotEmpty() && cleaned != "about:blank") {
                    onStateUpdate(getCurrentState().copy(pageTitle = cleaned))
                }
            }
        }

        webView.webViewClient = object : WebViewClient() {

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                val target = request?.url?.toString().orEmpty()
                if (target.equals("about:blank", ignoreCase = true)) return false
                // Allow only http/https navigation inside the portal WebView
                if (!PortalUrlValidator.isSafeWebUrl(target)) {
                    onStateUpdate(
                        getCurrentState().copy(
                            errorType = PortalWebErrorType.INVALID_URL,
                            errorDetail = loginEngine.sanitizeLogValue(target),
                            isLoading = false,
                        ),
                    )
                    return true
                }
                return false
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                val safeUrl = url.orEmpty()
                val vendorHint = loginEngine.identifyVendor(htmlContent = "", url = safeUrl)
                val current = getCurrentState()
                onStateUpdate(
                    current.copy(
                        currentUrl = safeUrl,
                        isLoading = true,
                        progress = 10,
                        canGoBack = view?.canGoBack() == true,
                        errorType = PortalWebErrorType.NONE,
                        errorDetail = null,
                        sslHost = null,
                        vendor = if (vendorHint != com.joker.netgate.core.model.PortalVendor.UNKNOWN) {
                            vendorHint
                        } else {
                            current.vendor
                        },
                    ),
                )
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val safeUrl = url.orEmpty()
                val current = getCurrentState()
                onStateUpdate(
                    current.copy(
                        currentUrl = safeUrl.ifBlank { current.currentUrl },
                        isLoading = false,
                        progress = 100,
                        canGoBack = view?.canGoBack() == true,
                    ),
                )

                // Flush cookies so portal session stays alive after login redirect
                try {
                    CookieManager.getInstance().flush()
                } catch (_: RuntimeException) {
                    // Ignore rare OEM WebView cookie flush exceptions
                }

                // Run read-only DOM structure check for blank pages & multi-form portals
                if (view != null && PortalUrlValidator.isSafeWebUrl(safeUrl)) {
                    inspectRenderedPage(view, safeUrl, getCurrentState, onStateUpdate)
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                // Ignore subresource errors (missing favicon/analytics blocked by hotspot firewall)
                if (request?.isForMainFrame != true) return
                val errorType = error?.errorCode?.let(PortalWebErrorMapper::mapWebViewErrorCode)
                    ?: PortalWebErrorType.UNKNOWN
                val detail = error?.description?.toString()?.let(loginEngine::sanitizeLogValue)
                onStateUpdate(
                    getCurrentState().copy(
                        isLoading = false,
                        progress = 0,
                        errorType = errorType,
                        errorDetail = detail,
                        canGoBack = view?.canGoBack() == true,
                    ),
                )
            }

            override fun onReceivedHttpError(
                view: WebView?,
                request: WebResourceRequest?,
                errorResponse: WebResourceResponse?,
            ) {
                if (request?.isForMainFrame != true) return
                val statusCode = errorResponse?.statusCode ?: return
                if (!PortalWebErrorMapper.isErrorHttpStatus(statusCode)) return
                onStateUpdate(
                    getCurrentState().copy(
                        isLoading = false,
                        errorType = PortalWebErrorType.HTTP_ERROR,
                        errorDetail = "HTTP $statusCode",
                        canGoBack = view?.canGoBack() == true,
                    ),
                )
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?,
            ) {
                if (handler == null) return
                val host = PortalUrlValidator.extractHost(error?.url) ?: error?.url.orEmpty()
                onStateUpdate(
                    getCurrentState().copy(
                        isLoading = false,
                        errorType = PortalWebErrorType.SSL_ERROR,
                        sslHost = host,
                        errorDetail = host,
                    ),
                )
                onSslErrorReceived(handler, host)
            }
        }
    }

    /**
     * Loads a validated HTTP/HTTPS portal URL safely inside [webView].
     */
    fun loadPortalUrl(
        webView: WebView,
        rawUrl: String,
        onInvalidUrl: () -> Unit,
    ): Boolean {
        val safeUrl = PortalUrlValidator.normalizeAndValidate(rawUrl)
        if (safeUrl == null) {
            onInvalidUrl()
            return false
        }
        webView.loadUrl(safeUrl)
        return true
    }

    /**
     * Clears session cookies on explicit user request or when resetting a stuck portal.
     */
    fun clearSessionCookies() {
        try {
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeSessionCookies(null)
            cookieManager.flush()
        } catch (_: RuntimeException) {
            // Safe guard if WebView provider is temporarily unavailable
        }
    }

    /**
     * Read-only inspection of rendered DOM text/forms (NEVER reads input values or passwords).
     */
    private fun inspectRenderedPage(
        webView: WebView,
        pageUrl: String,
        getCurrentState: () -> PortalWebViewUiState,
        onStateUpdate: (PortalWebViewUiState) -> Unit,
    ) {
        val script = """
            (function() {
              try {
                var body = document.body;
                var textLen = body ? (body.innerText || '').trim().length : 0;
                var formCount = document.forms ? document.forms.length : 0;
                var inputs = document.querySelectorAll('input').length;
                var htmlLen = document.documentElement ? document.documentElement.outerHTML.length : 0;
                var sample = body ? (body.innerHTML || '').slice(0, 6000) : '';
                return JSON.stringify({
                  textLen: textLen,
                  formCount: formCount,
                  inputs: inputs,
                  htmlLen: htmlLen,
                  sample: sample
                });
              } catch (e) {
                return '';
              }
            })();
        """.trimIndent()

        try {
            webView.evaluateJavascript(script) { rawJson ->
                if (rawJson.isNullOrBlank() || rawJson == "null" || rawJson == "\"\"") return@evaluateJavascript
                val decoded = decodeEvaluateJsString(rawJson) ?: return@evaluateJavascript
                try {
                    val json = JSONObject(decoded)
                    val textLen = json.optInt("textLen", 0)
                    val formCount = json.optInt("formCount", 0)
                    val inputs = json.optInt("inputs", 0)
                    val sampleHtml = json.optString("sample", "")
                    val current = getCurrentState()

                    // Skip blank override if a real main-frame network/SSL error is already shown
                    val hasHardError = current.errorType != PortalWebErrorType.NONE &&
                        current.errorType != PortalWebErrorType.BLANK_PAGE
                    if (hasHardError) return@evaluateJavascript

                    val isBlank = textLen == 0 && formCount == 0 && inputs == 0
                    val vendor = loginEngine.identifyVendor(sampleHtml, pageUrl)

                    onStateUpdate(
                        current.copy(
                            vendor = if (vendor != com.joker.netgate.core.model.PortalVendor.UNKNOWN) {
                                vendor
                            } else {
                                current.vendor
                            },
                            detectedFormsCount = formCount,
                            hasMultipleForms = formCount > 1,
                            errorType = if (isBlank) PortalWebErrorType.BLANK_PAGE else PortalWebErrorType.NONE,
                            errorDetail = if (isBlank) pageUrl else null,
                        ),
                    )
                } catch (_: Exception) {
                    // Ignore malformed DOM inspection payloads
                }
            }
        } catch (_: RuntimeException) {
            // Safe guard if WebView was destroyed before JS evaluation
        }
    }

    private fun decodeEvaluateJsString(raw: String): String? {
        return try {
            // evaluateJavascript wraps string results in JSON quotes; JSONObject/String unescape via org.json
            org.json.JSONTokener(raw).nextValue() as? String
        } catch (_: Exception) {
            null
        }
    }
}
