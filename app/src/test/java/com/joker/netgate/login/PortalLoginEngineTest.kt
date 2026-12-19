package com.joker.netgate.login

import com.joker.netgate.core.model.PortalVendor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PortalLoginEngineTest {

    private val engine = PortalLoginEngine()

    @Test
    fun `mikrotik classic hotspot post form with chap fields is parsed safely`() {
        val html = """
            <html><body>
              <form name="login" action="/login" method="post">
                <input type="hidden" name="dst" value="http://example.com" />
                <input type="hidden" name="chap-id" value="123" />
                <input type="text" name="username" />
                <input type="password" name="password" value="secret123" />
                <button type="submit">Login</button>
              </form>
            </body></html>
        """.trimIndent()

        val analysis = engine.analyzePage(html, "http://192.168.88.1/hotspot/login?dst=http://example.com&mac=AA:BB")

        assertEquals(PortalVendor.MIKROTIK_HOTSPOT, analysis.vendor)
        assertFalse(analysis.isBlankPage)
        assertFalse(analysis.hasMultipleForms)
        assertEquals(1, analysis.forms.size)

        val form = analysis.primaryForm
        assertNotNull(form)
        assertEquals(PortalFormMethod.POST, form!!.method)
        assertEquals("http://192.168.88.1/login", form.actionUrl)
        assertTrue(form.isLikelyLoginForm)
        assertEquals(listOf("Login"), form.buttonLabels)
        // Password default value must never be stored
        val passField = form.fields.first { it.isPassword }
        assertEquals("", passField.defaultValue)
    }

    @Test
    fun `multi-form custom arabic portal selects login form over search form`() {
        val html = """
            <html><body>
              <form action="/search" method="GET">
                <input type="text" name="q" />
                <input type="submit" value="بحث" />
              </form>
              <form action="https://wifi.local/auth" method="POST">
                <input type="text" name="voucher" />
                <input type="password" name="pass" />
                <button type="submit">تسجيل الدخول</button>
              </form>
            </body></html>
        """.trimIndent()

        val analysis = engine.analyzePage(html, "https://wifi.local/welcome")

        assertTrue(analysis.hasMultipleForms)
        assertEquals(2, analysis.forms.size)
        assertEquals("https://wifi.local/auth", analysis.primaryForm?.actionUrl)
        assertEquals(PortalFormMethod.POST, analysis.primaryForm?.method)
        assertEquals(listOf("تسجيل الدخول"), analysis.primaryForm?.buttonLabels)
    }

    @Test
    fun `vendors tp-link omada and ubiquiti unifi are identified`() {
        assertEquals(
            PortalVendor.TP_LINK,
            engine.identifyVendor("<div>Omada Controller</div>", "http://192.168.0.1/portal/auth"),
        )
        assertEquals(
            PortalVendor.UBIQUITI_UNIFI,
            engine.identifyVendor("<title>Guest Wi-Fi</title>", "https://unifi.local/guest/s/default/"),
        )
        assertEquals(
            PortalVendor.GENERIC_HTML_FORM,
            engine.identifyVendor("<form><input type='password' name='pwd'></form>", "http://10.0.0.1/signin"),
        )
    }

    @Test
    fun `blank page detection ignores empty html and script-only markup`() {
        val emptyHtml = "<html><head><script>console.log('x');</script></head><body>   </body></html>"
        val analysis = engine.analyzePage(emptyHtml, "http://10.5.50.1/login", visibleText = "")
        assertTrue(analysis.isBlankPage)
        assertNull(analysis.primaryForm)
    }

    @Test
    fun `url validator normalizes http gateway and rejects dangerous schemes`() {
        assertEquals("http://192.168.88.1/", PortalUrlValidator.normalizeAndValidate(null, "192.168.88.1"))
        assertEquals("http://10.0.0.1/login", PortalUrlValidator.normalizeAndValidate("10.0.0.1/login"))
        assertEquals("http://portal.local/start", PortalUrlValidator.normalizeAndValidate("//portal.local/start"))
        assertEquals("https://portal.example.com/auth", PortalUrlValidator.normalizeAndValidate("https://portal.example.com/auth"))
        assertNull(PortalUrlValidator.normalizeAndValidate("javascript:alert(1)"))
        assertNull(PortalUrlValidator.normalizeAndValidate("file:///etc/passwd"))
        assertNull(PortalUrlValidator.normalizeAndValidate("content://com.example/secret"))
    }

    @Test
    fun `sanitizeLogValue redacts passwords vouchers and chap tokens`() {
        val raw = "http://10.5.50.1/login?username=ali&password=MySecret123&chap-response=abcdef&voucher=998877&token=xyz"
        val sanitized = engine.sanitizeLogValue(raw)

        assertFalse(sanitized.contains("MySecret123"))
        assertFalse(sanitized.contains("abcdef"))
        assertFalse(sanitized.contains("998877"))
        assertFalse(sanitized.contains("xyz"))
        assertTrue(sanitized.contains("username=ali"))
        assertTrue(sanitized.contains("password=[REDACTED]"))
        assertTrue(sanitized.contains("voucher=[REDACTED]"))
    }
}
