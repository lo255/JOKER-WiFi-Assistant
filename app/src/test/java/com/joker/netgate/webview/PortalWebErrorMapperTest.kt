package com.joker.netgate.webview

import android.webkit.WebViewClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PortalWebErrorMapperTest {

    @Test
    fun `maps webview client errors to semantic joker error types`() {
        assertEquals(
            PortalWebErrorType.DNS_FAILED,
            PortalWebErrorMapper.mapWebViewErrorCode(WebViewClient.ERROR_HOST_LOOKUP),
        )
        assertEquals(
            PortalWebErrorType.TIMEOUT,
            PortalWebErrorMapper.mapWebViewErrorCode(WebViewClient.ERROR_TIMEOUT),
        )
        assertEquals(
            PortalWebErrorType.NETWORK_UNREACHABLE,
            PortalWebErrorMapper.mapWebViewErrorCode(WebViewClient.ERROR_CONNECT),
        )
        assertEquals(
            PortalWebErrorType.SSL_ERROR,
            PortalWebErrorMapper.mapWebViewErrorCode(WebViewClient.ERROR_FAILED_SSL_HANDSHAKE),
        )
        assertEquals(
            PortalWebErrorType.INVALID_URL,
            PortalWebErrorMapper.mapWebViewErrorCode(WebViewClient.ERROR_BAD_URL),
        )
        assertEquals(
            PortalWebErrorType.UNKNOWN,
            PortalWebErrorMapper.mapWebViewErrorCode(-999),
        )
    }

    @Test
    fun `detects error http status codes correctly`() {
        assertFalse(PortalWebErrorMapper.isErrorHttpStatus(200))
        assertFalse(PortalWebErrorMapper.isErrorHttpStatus(302))
        assertTrue(PortalWebErrorMapper.isErrorHttpStatus(400))
        assertTrue(PortalWebErrorMapper.isErrorHttpStatus(404))
        assertTrue(PortalWebErrorMapper.isErrorHttpStatus(500))
    }
}
