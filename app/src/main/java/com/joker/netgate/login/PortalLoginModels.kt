package com.joker.netgate.login

import com.joker.netgate.core.model.PortalVendor
import java.net.URI

/**
 * Supported HTML form submission methods for captive portal login pages.
 */
enum class PortalFormMethod {
    GET,
    POST,
}

/**
 * Describes a single input field discovered inside a captive portal HTML form.
 * Values of password fields are never persisted or written to logs.
 */
data class PortalFormField(
    val name: String,
    val type: String,
    val defaultValue: String,
    val isPassword: Boolean,
    val isHidden: Boolean,
)

/**
 * Parsed representation of a login/authentication form on a captive portal page.
 */
data class DetectedLoginForm(
    val actionUrl: String,
    val method: PortalFormMethod,
    val fields: List<PortalFormField>,
    val buttonLabels: List<String>,
    val isLikelyLoginForm: Boolean,
)

/**
 * Complete read-only structural analysis of a loaded captive portal page.
 */
data class PortalPageAnalysis(
    val pageUrl: String,
    val vendor: PortalVendor,
    val forms: List<DetectedLoginForm>,
    val primaryForm: DetectedLoginForm?,
    val isBlankPage: Boolean,
    val hasMultipleForms: Boolean,
)

/**
 * Validates and normalizes user-supplied or redirected portal URLs.
 * Only HTTP and HTTPS schemes are permitted in the internal WebView.
 */
object PortalUrlValidator {

    private val ALLOWED_SCHEMES = setOf("http", "https")

    fun normalizeAndValidate(rawUrl: String?, fallbackGatewayIp: String? = null): String? {
        val candidate = rawUrl?.trim().orEmpty()
        val withScheme = when {
            candidate.isBlank() -> {
                val gw = fallbackGatewayIp?.trim()?.takeIf(String::isNotBlank) ?: return null
                if (gw.startsWith("http://", ignoreCase = true) || gw.startsWith("https://", ignoreCase = true)) {
                    gw
                } else {
                    "http://$gw/"
                }
            }
            candidate.startsWith("//") -> "http:$candidate"
            "://" in candidate -> candidate
            else -> "http://$candidate"
        }

        return try {
            val uri = URI(withScheme)
            val scheme = uri.scheme?.lowercase() ?: return null
            if (scheme !in ALLOWED_SCHEMES) return null
            if (uri.host.isNullOrBlank()) return null
            uri.toString()
        } catch (_: Exception) {
            null
        }
    }

    fun isSafeWebUrl(url: String?): Boolean {
        return normalizeAndValidate(url) != null
    }

    fun resolveActionUrl(pageUrl: String, rawAction: String?): String {
        val action = rawAction?.trim().orEmpty()
        if (action.isEmpty() || action == "#") return pageUrl
        return try {
            val base = URI(pageUrl)
            val resolved = if (action.startsWith("//")) {
                URI("${base.scheme ?: "http"}:$action")
            } else {
                base.resolve(action)
            }
            val scheme = resolved.scheme?.lowercase()
            if (scheme in ALLOWED_SCHEMES && !resolved.host.isNullOrBlank()) {
                resolved.toString()
            } else {
                pageUrl
            }
        } catch (_: Exception) {
            pageUrl
        }
    }

    fun extractHost(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return try {
            URI(url).host?.takeIf(String::isNotBlank)
        } catch (_: Exception) {
            null
        }
    }
}
