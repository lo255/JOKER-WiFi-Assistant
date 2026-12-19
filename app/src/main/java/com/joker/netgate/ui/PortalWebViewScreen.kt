package com.joker.netgate.ui

import android.net.Network
import android.webkit.SslErrorHandler
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.joker.netgate.R
import com.joker.netgate.core.model.NetworkSnapshot
import com.joker.netgate.core.model.PortalState
import com.joker.netgate.core.model.PortalVendor
import com.joker.netgate.login.PortalUrlValidator
import com.joker.netgate.ui.localization.tr
import com.joker.netgate.webview.PortalWebErrorType
import com.joker.netgate.webview.PortalWebViewController
import com.joker.netgate.webview.PortalWebViewUiState
import com.joker.netgate.webview.WifiNetworkBinder

/**
 * Full-screen internal captive portal login browser (Phase 3).
 *
 * Features:
 * - Binds process traffic to active captive Wi-Fi [Network] while visible and safely unbinds on exit.
 * - Enables JavaScript, Cookies (including third-party portal cookies), and HTTP/HTTPS redirects.
 * - Detects blank pages, multiple forms, vendor hints, DNS/timeout/HTTP/SSL errors.
 * - Never silently ignores SSL errors; prompts the user explicitly.
 * - Provides Back, Reload, Re-open login URL, manual URL edit, Clear session cookies, and Check Status controls.
 */
@Composable
fun PortalWebViewScreen(
    initialUrl: String,
    networkState: NetworkSnapshot,
    wifiNetwork: Network?,
    onClose: () -> Unit,
    onVerifyConnection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val controller = remember { PortalWebViewController() }
    val networkBinder = remember(context) { WifiNetworkBinder(context) }

    var uiState by remember {
        mutableStateOf(
            PortalWebViewUiState(
                initialUrl = initialUrl,
                currentUrl = initialUrl,
                vendor = networkState.vendor,
            ),
        )
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pendingSslHandler by remember { mutableStateOf<SslErrorHandler?>(null) }
    var pendingSslHost by remember { mutableStateOf<String?>(null) }
    var showEditUrlDialog by remember { mutableStateOf(false) }
    var manualUrlInput by remember { mutableStateOf(initialUrl) }
    var statusBannerMessage by remember { mutableStateOf<String?>(null) }

    val cookiesClearedText = tr(R.string.portal_cookies_cleared)
    val verifyInternetOk = tr(R.string.portal_verify_internet_ok)
    val verifyStillPortal = tr(R.string.portal_verify_still_portal)
    val verifyNoInternet = tr(R.string.portal_verify_no_internet)
    val verifyChecking = tr(R.string.portal_verify_checking)
    var userRequestedVerify by remember { mutableStateOf(false) }

    // Bind traffic to the captive Wi-Fi handle while browser is open, and unbind cleanly on exit
    DisposableEffect(wifiNetwork) {
        val bound = networkBinder.bindToNetwork(wifiNetwork)
        uiState = uiState.copy(isBoundToWifi = bound)
        onDispose {
            networkBinder.unbind()
        }
    }

    // Properly tear down WebView when leaving screen
    DisposableEffect(Unit) {
        onDispose {
            pendingSslHandler?.cancel()
            pendingSslHandler = null
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    // Surface connection check outcome after user taps "Check Status"
    LaunchedEffect(networkState.portalState, userRequestedVerify) {
        if (!userRequestedVerify) return@LaunchedEffect
        statusBannerMessage = when (networkState.portalState) {
            PortalState.CHECKING -> verifyChecking
            PortalState.CONNECTED_NO_PORTAL, PortalState.AUTHENTICATED -> verifyInternetOk
            PortalState.PORTAL_DETECTED -> verifyStillPortal
            PortalState.CONNECTED_NO_INTERNET -> verifyNoInternet
            PortalState.DISCONNECTED, PortalState.ERROR -> verifyNoInternet
        }
    }

    // Handle system back: step back inside WebView history first, then return to dashboard
    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onClose()
        }
    }

    val reopenPortal: () -> Unit = {
        val wv = webViewRef
        statusBannerMessage = null
        if (wv != null) {
            uiState = uiState.copy(errorType = PortalWebErrorType.NONE, errorDetail = null)
            controller.loadPortalUrl(wv, uiState.initialUrl) {
                uiState = uiState.copy(
                    errorType = PortalWebErrorType.INVALID_URL,
                    errorDetail = uiState.initialUrl,
                )
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top Browser Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("portal_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = tr(R.string.portal_back_cd),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = uiState.pageTitle.ifBlank { tr(R.string.portal_browser_title) },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = if (uiState.currentUrl.startsWith("https://", ignoreCase = true)) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = PortalUrlValidator.extractHost(uiState.currentUrl)
                                    ?: uiState.currentUrl,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            manualUrlInput = uiState.currentUrl.ifBlank { uiState.initialUrl }
                            showEditUrlDialog = true
                        },
                        modifier = Modifier.testTag("portal_edit_url_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = tr(R.string.portal_edit_url_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    IconButton(
                        onClick = {
                            controller.clearSessionCookies()
                            statusBannerMessage = cookiesClearedText
                        },
                        modifier = Modifier.testTag("portal_clear_cookies_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteSweep,
                            contentDescription = tr(R.string.portal_clear_cookies_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Compact Info Badges (Vendor / Wi-Fi Bound / Multi-form hint)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (uiState.vendor != PortalVendor.UNKNOWN) {
                        BrowserInfoChip(
                            text = tr(portalVendorLabelRes(uiState.vendor)),
                            icon = Icons.Rounded.Security,
                            accent = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    if (uiState.isBoundToWifi) {
                        BrowserInfoChip(
                            text = tr(R.string.portal_bound_wifi_badge),
                            icon = Icons.Outlined.Wifi,
                            accent = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                AnimatedVisibility(visible = uiState.isLoading) {
                    LinearProgressIndicator(
                        progress = { (uiState.progress / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        // Optional status banner (cookie clear / verify outcome / multi-form notice)
        AnimatedVisibility(visible = statusBannerMessage != null) {
            statusBannerMessage?.let { message ->
                val isSuccess = networkState.portalState == PortalState.CONNECTED_NO_PORTAL ||
                    networkState.portalState == PortalState.AUTHENTICATED
                val bannerColor = if (isSuccess && userRequestedVerify) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                }
                val contentColor = if (isSuccess && userRequestedVerify) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
                }
                Surface(
                    color = bannerColor,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (isSuccess && userRequestedVerify) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.Info
                            },
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = contentColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = uiState.hasMultipleForms && uiState.errorType == PortalWebErrorType.NONE) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = tr(R.string.portal_multi_form_hint).format(uiState.detectedFormsCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
        }

        // WebView + Error/Blank Overlay Container
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("portal_webview"),
                factory = { ctx ->
                    WebView(ctx).also { webView ->
                        webViewRef = webView
                        controller.configureWebView(
                            webView = webView,
                            onStateUpdate = { nextState -> uiState = nextState },
                            getCurrentState = { uiState },
                            onSslErrorReceived = { handler, host ->
                                pendingSslHandler = handler
                                pendingSslHost = host
                            },
                        )
                        controller.loadPortalUrl(webView, initialUrl) {
                            uiState = uiState.copy(
                                errorType = PortalWebErrorType.INVALID_URL,
                                errorDetail = initialUrl,
                            )
                        }
                    }
                },
            )

            if (uiState.errorType != PortalWebErrorType.NONE) {
                PortalErrorOverlay(
                    errorType = uiState.errorType,
                    errorDetail = uiState.errorDetail,
                    onRetry = {
                        uiState = uiState.copy(errorType = PortalWebErrorType.NONE, errorDetail = null)
                        webViewRef?.reload() ?: reopenPortal()
                    },
                    onReopen = reopenPortal,
                )
            }
        }

        // Bottom Action Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BrowserBottomAction(
                        label = tr(R.string.portal_action_back),
                        icon = Icons.AutoMirrored.Outlined.ArrowBack,
                        enabled = uiState.canGoBack,
                        onClick = { webViewRef?.goBack() },
                        testTag = "portal_bottom_back",
                    )
                    BrowserBottomAction(
                        label = tr(R.string.portal_action_reload),
                        icon = Icons.Outlined.Refresh,
                        enabled = true,
                        onClick = {
                            uiState = uiState.copy(errorType = PortalWebErrorType.NONE, errorDetail = null)
                            webViewRef?.reload()
                        },
                        testTag = "portal_bottom_reload",
                    )
                    BrowserBottomAction(
                        label = tr(R.string.portal_action_reopen),
                        icon = Icons.AutoMirrored.Outlined.OpenInNew,
                        enabled = true,
                        onClick = reopenPortal,
                        testTag = "portal_bottom_reopen",
                    )
                    BrowserBottomAction(
                        label = tr(R.string.portal_action_verify),
                        icon = Icons.Rounded.VerifiedUser,
                        enabled = true,
                        accent = true,
                        onClick = {
                            userRequestedVerify = true
                            statusBannerMessage = verifyChecking
                            onVerifyConnection()
                        },
                        testTag = "portal_bottom_verify",
                    )
                }
            }
        }
    }

    // SSL Warning Dialog — never silently bypasses certificate errors
    if (pendingSslHandler != null) {
        AlertDialog(
            onDismissRequest = {
                pendingSslHandler?.cancel()
                pendingSslHandler = null
                pendingSslHost = null
            },
            title = {
                Text(
                    text = tr(R.string.portal_ssl_warning_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(
                    text = tr(R.string.portal_ssl_warning_body).format(pendingSslHost.orEmpty()),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingSslHandler?.proceed()
                        pendingSslHandler = null
                        pendingSslHost = null
                        uiState = uiState.copy(errorType = PortalWebErrorType.NONE, errorDetail = null)
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = tr(R.string.portal_ssl_proceed),
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            },
            dismissButton = {
                Button(
                    onClick = {
                        pendingSslHandler?.cancel()
                        pendingSslHandler = null
                        pendingSslHost = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(tr(R.string.portal_ssl_cancel))
                }
            },
        )
    }

    // Manual Portal URL Dialog
    if (showEditUrlDialog) {
        AlertDialog(
            onDismissRequest = { showEditUrlDialog = false },
            title = {
                Text(
                    text = tr(R.string.portal_edit_url_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                OutlinedTextField(
                    value = manualUrlInput,
                    onValueChange = { manualUrlInput = it },
                    label = { Text(tr(R.string.portal_url_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("portal_manual_url_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val normalized = PortalUrlValidator.normalizeAndValidate(
                            rawUrl = manualUrlInput,
                            fallbackGatewayIp = networkState.gatewayIp,
                        )
                        showEditUrlDialog = false
                        if (normalized != null) {
                            uiState = uiState.copy(
                                initialUrl = normalized,
                                currentUrl = normalized,
                                errorType = PortalWebErrorType.NONE,
                                errorDetail = null,
                            )
                            webViewRef?.let { wv ->
                                controller.loadPortalUrl(wv, normalized) {}
                            }
                        } else {
                            uiState = uiState.copy(
                                errorType = PortalWebErrorType.INVALID_URL,
                                errorDetail = manualUrlInput,
                            )
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(tr(R.string.portal_url_open))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEditUrlDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(tr(R.string.portal_url_cancel))
                }
            },
        )
    }
}

@Composable
private fun BrowserInfoChip(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: androidx.compose.ui.graphics.Color,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BrowserBottomAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
    accent: Boolean = false,
) {
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        accent -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = androidx.compose.ui.graphics.Color.Transparent,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PortalErrorOverlay(
    errorType: PortalWebErrorType,
    errorDetail: String?,
    onRetry: () -> Unit,
    onReopen: () -> Unit,
) {
    val message = when (errorType) {
        PortalWebErrorType.DNS_FAILED -> tr(R.string.portal_error_dns)
        PortalWebErrorType.TIMEOUT -> tr(R.string.portal_error_timeout)
        PortalWebErrorType.NETWORK_UNREACHABLE -> tr(R.string.portal_error_unreachable)
        PortalWebErrorType.SSL_ERROR -> tr(R.string.portal_error_ssl)
        PortalWebErrorType.HTTP_ERROR -> tr(R.string.portal_error_http).format(errorDetail.orEmpty())
        PortalWebErrorType.BLANK_PAGE -> tr(R.string.portal_error_blank)
        PortalWebErrorType.INVALID_URL -> tr(R.string.portal_error_invalid_url)
        PortalWebErrorType.UNKNOWN, PortalWebErrorType.NONE -> tr(R.string.portal_error_unknown)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
            .padding(24.dp)
            .testTag("portal_error_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(48.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            if (!errorDetail.isNullOrBlank() && errorType != PortalWebErrorType.HTTP_ERROR) {
                Text(
                    text = errorDetail,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onRetry,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("portal_retry_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr(R.string.portal_retry))
                }
                OutlinedButton(
                    onClick = onReopen,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr(R.string.portal_action_reopen))
                }
            }
        }
    }
}

private fun portalVendorLabelRes(vendor: PortalVendor): Int = when (vendor) {
    PortalVendor.UNKNOWN -> R.string.vendor_unknown
    PortalVendor.MIKROTIK_HOTSPOT -> R.string.vendor_mikrotik
    PortalVendor.TP_LINK -> R.string.vendor_tplink
    PortalVendor.UBIQUITI_UNIFI -> R.string.vendor_unifi
    PortalVendor.GENERIC_HTML_FORM -> R.string.vendor_generic
}
