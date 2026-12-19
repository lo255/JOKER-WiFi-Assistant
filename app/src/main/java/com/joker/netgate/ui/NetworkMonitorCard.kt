package com.joker.netgate.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PublicOff
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joker.netgate.R
import com.joker.netgate.core.model.DetectionSource
import com.joker.netgate.core.model.NetworkSnapshot
import com.joker.netgate.core.model.PortalState
import com.joker.netgate.core.model.PortalVendor
import com.joker.netgate.ui.localization.tr

/**
 * Live network status card powered by [com.joker.netgate.monitor.WifiNetworkMonitor].
 * Displays real Wi-Fi state, SSID, Gateway, IP, DNS, detected captive portal metadata,
 * and launches the Phase 3 internal login WebView.
 */
@Composable
fun NetworkMonitorCard(
    snapshot: NetworkSnapshot,
    onRefreshNetwork: () -> Unit,
    onOpenLoginPage: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) onRefreshNetwork()
    }

    val (statusIcon, statusLabelRes, statusColor) = resolveStateVisuals(snapshot.portalState)
    val unavailable = tr(R.string.value_unavailable)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("network_monitor_card"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.42f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Router,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = tr(R.string.section_live_monitor),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = statusColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = tr(statusLabelRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            MonitorMetricRow(
                label = tr(R.string.label_ssid),
                value = when {
                    !snapshot.isWifiConnected -> unavailable
                    snapshot.ssid != null -> snapshot.ssid
                    snapshot.ssidPermissionMissing -> tr(R.string.value_ssid_permission_needed)
                    else -> unavailable
                },
                mono = snapshot.ssid != null,
            )

            MonitorMetricRow(
                label = tr(R.string.label_gateway),
                value = snapshot.gatewayIp ?: unavailable,
                mono = snapshot.gatewayIp != null,
            )

            MonitorMetricRow(
                label = tr(R.string.label_local_ip),
                value = snapshot.localIp ?: unavailable,
                mono = snapshot.localIp != null,
            )

            MonitorMetricRow(
                label = tr(R.string.label_dns),
                value = if (snapshot.dnsServers.isNotEmpty()) {
                    snapshot.dnsServers.joinToString(", ")
                } else {
                    unavailable
                },
                mono = snapshot.dnsServers.isNotEmpty(),
            )

            MonitorMetricRow(
                label = tr(R.string.label_detection_source),
                value = tr(sourceLabelRes(snapshot.detectionSource)),
                mono = false,
            )

            if (snapshot.portalState == PortalState.PORTAL_DETECTED) {
                MonitorMetricRow(
                    label = tr(R.string.label_vendor_hint),
                    value = tr(vendorLabelRes(snapshot.vendor)),
                    mono = false,
                    valueColor = MaterialTheme.colorScheme.tertiary,
                )
                if (!snapshot.portalUrl.isNullOrBlank()) {
                    MonitorMetricRow(
                        label = tr(R.string.label_portal_url),
                        value = snapshot.portalUrl,
                        mono = true,
                        valueColor = MaterialTheme.colorScheme.secondary,
                    )
                }
            }

            if (snapshot.isWifiConnected && snapshot.ssidPermissionMissing) {
                TextButton(
                    onClick = {
                        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            Manifest.permission.ACCESS_FINE_LOCATION
                        } else {
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        }
                        permissionLauncher.launch(permission)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("grant_location_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = tr(R.string.btn_grant_location),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Button(
                onClick = onOpenLoginPage,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("open_login_page_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Login,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = tr(R.string.btn_open_login_page),
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            OutlinedButton(
                onClick = onRefreshNetwork,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("refresh_network_button"),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.primary,
                ),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = tr(R.string.btn_refresh_network),
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            Text(
                text = tr(R.string.phase_two_readonly_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MonitorMetricRow(
    label: String,
    value: String,
    mono: Boolean,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp),
        )
        Text(
            text = value,
            style = if (mono) {
                MaterialTheme.typography.labelMedium
            } else {
                MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            },
            color = valueColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun resolveStateVisuals(state: PortalState): Triple<ImageVector, Int, Color> {
    return when (state) {
        PortalState.DISCONNECTED -> Triple(
            Icons.Rounded.WifiOff,
            R.string.state_disconnected,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PortalState.CHECKING -> Triple(
            Icons.Rounded.Sync,
            R.string.state_checking,
            MaterialTheme.colorScheme.secondary,
        )
        PortalState.CONNECTED_NO_PORTAL -> Triple(
            Icons.Rounded.CheckCircle,
            R.string.state_internet_ok,
            MaterialTheme.colorScheme.primary,
        )
        PortalState.AUTHENTICATED -> Triple(
            Icons.Rounded.CheckCircle,
            R.string.state_authenticated,
            MaterialTheme.colorScheme.primary,
        )
        PortalState.CONNECTED_NO_INTERNET -> Triple(
            Icons.Rounded.PublicOff,
            R.string.state_no_internet,
            MaterialTheme.colorScheme.tertiary,
        )
        PortalState.PORTAL_DETECTED -> Triple(
            Icons.Rounded.VpnKey,
            R.string.state_portal_detected,
            MaterialTheme.colorScheme.tertiary,
        )
        PortalState.ERROR -> Triple(
            Icons.Rounded.ErrorOutline,
            R.string.state_error,
            MaterialTheme.colorScheme.error,
        )
    }
}

private fun sourceLabelRes(source: DetectionSource): Int = when (source) {
    DetectionSource.NONE -> R.string.source_none
    DetectionSource.SYSTEM_CAPABILITY -> R.string.source_system
    DetectionSource.HTTP_PROBE -> R.string.source_probe
    DetectionSource.COMBINED -> R.string.source_combined
}

private fun vendorLabelRes(vendor: PortalVendor): Int = when (vendor) {
    PortalVendor.UNKNOWN -> R.string.vendor_unknown
    PortalVendor.MIKROTIK_HOTSPOT -> R.string.vendor_mikrotik
    PortalVendor.TP_LINK -> R.string.vendor_tplink
    PortalVendor.UBIQUITI_UNIFI -> R.string.vendor_unifi
    PortalVendor.GENERIC_HTML_FORM -> R.string.vendor_generic
}
