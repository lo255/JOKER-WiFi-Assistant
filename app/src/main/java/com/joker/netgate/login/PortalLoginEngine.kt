package com.joker.netgate.login

import com.joker.netgate.core.contracts.PortalLoginEngineContract
import com.joker.netgate.core.model.PortalVendor

/**
 * Portal HTML analyzer and log sanitizer for MikroTik Hotspot, TP-Link/Omada,
 * Ubiquiti UniFi, and arbitrary captive portal login pages.
 *
 * Design rules:
 * - Never assumes all MikroTik portals share the same HTML template.
 * - Supports multiple forms, GET/POST methods, hidden CHAP/CSRF fields, and varied button markup.
 * - Never submits credentials automatically or logs sensitive query/form values.
 */
class PortalLoginEngine : PortalLoginEngineContract {

    override fun identifyVendor(htmlContent: String, url: String): PortalVendor {
        val normalizedUrl = url.lowercase()
        val normalizedHtml = htmlContent.lowercase()
        val combined = "$normalizedUrl\n$normalizedHtml"

        return when {
            isMikroTik(combined, normalizedUrl) -> PortalVendor.MIKROTIK_HOTSPOT
            isUniFi(combined, normalizedUrl) -> PortalVendor.UBIQUITI_UNIFI
            isTpLink(combined, normalizedUrl) -> PortalVendor.TP_LINK
            hasLoginFormSignals(normalizedHtml) -> PortalVendor.GENERIC_HTML_FORM
            else -> PortalVendor.UNKNOWN
        }
    }

    /**
     * Analyzes loaded portal HTML for vendor type, blank-page condition, and all forms.
     */
    fun analyzePage(htmlContent: String, pageUrl: String, visibleText: String = ""): PortalPageAnalysis {
        val forms = parseLoginForms(htmlContent = htmlContent, pageUrl = pageUrl)
        val vendor = identifyVendor(htmlContent = htmlContent, url = pageUrl)
        val isBlank = isBlankPortalPage(htmlContent = htmlContent, visibleText = visibleText, forms = forms)
        val primaryForm = selectPrimaryLoginForm(forms)

        return PortalPageAnalysis(
            pageUrl = pageUrl,
            vendor = vendor,
            forms = forms,
            primaryForm = primaryForm,
            isBlankPage = isBlank,
            hasMultipleForms = forms.size > 1,
        )
    }

    /**
     * Parses all HTML `<form>` blocks without assuming a specific vendor template.
     */
    fun parseLoginForms(htmlContent: String, pageUrl: String): List<DetectedLoginForm> {
        if (htmlContent.isBlank()) return emptyList()

        return FORM_BLOCK_REGEX.findAll(htmlContent).map { match ->
            val attrs = match.groupValues[1]
            val body = match.groupValues[2]

            val rawAction = extractAttribute(attrs, "action")
            val rawMethod = extractAttribute(attrs, "method")?.uppercase()
            val method = if (rawMethod == "POST") PortalFormMethod.POST else PortalFormMethod.GET
            val actionUrl = PortalUrlValidator.resolveActionUrl(pageUrl, rawAction)

            val fields = parseInputs(body)
            val buttons = parseButtonLabels(body)
            val likelyLogin = evaluateLikelyLoginForm(fields, buttons, actionUrl)

            DetectedLoginForm(
                actionUrl = actionUrl,
                method = method,
                fields = fields,
                buttonLabels = buttons,
                isLikelyLoginForm = likelyLogin,
            )
        }.toList()
    }

    /**
     * Redacts passwords, vouchers, codes, and session/CHAP secrets before any diagnostic logging.
     */
    override fun sanitizeLogValue(raw: String): String {
        if (raw.isBlank()) return ""
        return SENSITIVE_PARAM_REGEX.replace(raw) { match ->
            "${match.groupValues[1]}=[REDACTED]"
        }
    }

    private fun isMikroTik(combined: String, normalizedUrl: String): Boolean {
        return "mikrotik" in combined ||
            "routeros" in combined ||
            "hotspot/login" in normalizedUrl ||
            "chap-id" in combined ||
            "chap-challenge" in combined ||
            "link-login" in combined ||
            "$(link-login" in combined ||
            ("dst=" in normalizedUrl && "mac=" in normalizedUrl) ||
            ("sendin" in combined && "hexmd5" in combined)
    }

    private fun isUniFi(combined: String, normalizedUrl: String): Boolean {
        return "unifi" in combined ||
            "ubnt" in combined ||
            "/guest/s/" in normalizedUrl ||
            "ubiquiti" in combined
    }

    private fun isTpLink(combined: String, normalizedUrl: String): Boolean {
        return "tp-link" in combined ||
            "tplink" in combined ||
            "omada" in combined ||
            "/portal/auth" in normalizedUrl ||
            "/portal/entry" in normalizedUrl
    }

    private fun hasLoginFormSignals(normalizedHtml: String): Boolean {
        return "<form" in normalizedHtml && (
            "type=\"password\"" in normalizedHtml ||
                "type='password'" in normalizedHtml ||
                "type=password" in normalizedHtml ||
                "username" in normalizedHtml ||
                "voucher" in normalizedHtml ||
                "password" in normalizedHtml ||
                "login" in normalizedHtml
            )
    }

    private fun parseInputs(formBody: String): List<PortalFormField> {
        return INPUT_TAG_REGEX.findAll(formBody).mapNotNull { match ->
            val attrs = match.groupValues[1]
            val name = extractAttribute(attrs, "name")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val type = extractAttribute(attrs, "type")?.lowercase() ?: "text"
            val defaultValue = extractAttribute(attrs, "value").orEmpty()
            val isPassword = type == "password" || name.lowercase() in PASSWORD_FIELD_NAMES
            val isHidden = type == "hidden"

            PortalFormField(
                name = name,
                type = type,
                defaultValue = if (isPassword) "" else defaultValue,
                isPassword = isPassword,
                isHidden = isHidden,
            )
        }.toList()
    }

    private fun parseButtonLabels(formBody: String): List<String> {
        val labels = mutableListOf<String>()

        BUTTON_TAG_REGEX.findAll(formBody).forEach { match ->
            val text = STRIP_HTML_REGEX.replace(match.groupValues[1], " ").trim()
            if (text.isNotBlank()) labels.add(text)
        }

        INPUT_TAG_REGEX.findAll(formBody).forEach { match ->
            val attrs = match.groupValues[1]
            val type = extractAttribute(attrs, "type")?.lowercase()
            if (type == "submit" || type == "button") {
                val value = extractAttribute(attrs, "value")?.trim()
                if (!value.isNullOrBlank()) labels.add(value)
            }
        }

        return labels.distinct()
    }

    private fun evaluateLikelyLoginForm(
        fields: List<PortalFormField>,
        buttons: List<String>,
        actionUrl: String,
    ): Boolean {
        if (fields.any { it.isPassword }) return true
        val names = fields.map { it.name.lowercase() }
        if (names.any { it in LOGIN_FIELD_KEYWORDS }) return true
        val actionLower = actionUrl.lowercase()
        if ("login" in actionLower || "auth" in actionLower || "hotspot" in actionLower) return true
        return buttons.any { btn ->
            val lower = btn.lowercase()
            LOGIN_BUTTON_KEYWORDS.any { it in lower }
        }
    }

    private fun selectPrimaryLoginForm(forms: List<DetectedLoginForm>): DetectedLoginForm? {
        if (forms.isEmpty()) return null
        return forms.firstOrNull { form -> form.fields.any { it.isPassword } }
            ?: forms.firstOrNull { it.isLikelyLoginForm }
            ?: forms.firstOrNull()
    }

    private fun isBlankPortalPage(
        htmlContent: String,
        visibleText: String,
        forms: List<DetectedLoginForm>,
    ): Boolean {
        if (forms.isNotEmpty()) return false
        if (visibleText.isNotBlank()) return false
        val stripped = htmlContent
            .replace(SCRIPT_OR_STYLE_REGEX, " ")
            .replace(STRIP_HTML_REGEX, " ")
            .trim()
        return stripped.isBlank()
    }

    private fun extractAttribute(attributes: String, name: String): String? {
        val pattern = Regex(
            pattern = """\b${Regex.escape(name)}\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""",
            option = RegexOption.IGNORE_CASE,
        )
        val match = pattern.find(attributes) ?: return null
        return match.groupValues[1].ifEmpty {
            match.groupValues[2].ifEmpty { match.groupValues[3] }
        }
    }

    companion object {
        private val FORM_BLOCK_REGEX = Regex(
            pattern = """<form\b([^>]*)>(.*?)</form>""",
            options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        private val INPUT_TAG_REGEX = Regex(
            pattern = """<input\b([^>]*)/?>""",
            options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        private val BUTTON_TAG_REGEX = Regex(
            pattern = """<button\b[^>]*>(.*?)</button>""",
            options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        private val SCRIPT_OR_STYLE_REGEX = Regex(
            pattern = """<(script|style)\b[^>]*>.*?</\1>""",
            options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        private val STRIP_HTML_REGEX = Regex("""<[^>]+>""")

        private val SENSITIVE_PARAM_REGEX = Regex(
            pattern = """(?i)\b(password|passwd|pass|pwd|secret|token|chap-response|voucher|pin|auth_key|card_code)\s*=\s*([^&\s"']+)""",
        )

        private val PASSWORD_FIELD_NAMES = setOf("password", "passwd", "pass", "pwd", "secret")
        private val LOGIN_FIELD_KEYWORDS = setOf(
            "username", "user", "login", "email", "voucher", "code", "card", "pin", "phone", "chap-id",
        )
        private val LOGIN_BUTTON_KEYWORDS = setOf(
            "login", "log in", "sign in", "connect", "submit", "ok", "دخول", "تسجيل", "اتصال", "موافق",
        )
    }
}
