package com.joker.netgate.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import android.content.pm.PackageManager
import com.joker.netgate.R
import com.joker.netgate.core.platform.OemCompatibilityHelper
import com.joker.netgate.core.platform.OemFamily
import com.joker.netgate.ui.localization.tr

/**
 * Phase 4 card for controlling automatic captive portal alerts, Android 13+ notification permission,
 * WorkManager background checks, and Doze/OEM battery optimization guidance.
 */
@Composable
fun AutoLaunchSettingsCard(
    autoNotifyEnabled: Boolean,
    onToggleAutoNotify: (Boolean) -> Unit,
    onRunBackgroundCheck: () -> Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val oemFamily = remember { OemCompatibilityHelper.detectOemFamily() }
    val manufacturerLabel = remember {
        Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }.ifBlank { "Android" }
    }

    var isNotifAllowed by remember {
        mutableStateOf(checkNotificationPermission(context))
    }
    var isBatteryExempt by remember {
        mutableStateOf(OemCompatibilityHelper.isIgnoringBatteryOptimizations(context))
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        isNotifAllowed = checkNotificationPermission(context)
        isBatteryExempt = OemCompatibilityHelper.isIgnoringBatteryOptimizations(context)
    }

    var bgCheckFeedback by remember { mutableStateOf<String?>(null) }
    val scheduledMsg = tr(R.string.bg_check_scheduled)
    val unavailableMsg = tr(R.string.bg_check_unavailable)

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        isNotifAllowed = granted && checkNotificationPermission(context)
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("autolaunch_settings_card"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = tr(R.string.section_autolaunch),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Auto-notify toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = tr(R.string.autolaunch_toggle_title),
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = tr(R.string.autolaunch_toggle_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = autoNotifyEnabled,
                    onCheckedChange = onToggleAutoNotify,
                    modifier = Modifier.testTag("autolaunch_toggle_switch"),
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            // Notification permission status
            StatusBadgeRow(
                label = tr(R.string.label_notif_permission),
                value = tr(if (isNotifAllowed) R.string.value_permission_granted else R.string.value_permission_missing),
                positive = isNotifAllowed,
            )

            if (!isNotifAllowed) {
                TextButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            context.startActivity(OemCompatibilityHelper.buildNotificationSettingsIntent(context))
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("enable_notifications_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr(R.string.btn_enable_notifications))
                }
            }

            // Battery optimization / Doze status
            StatusBadgeRow(
                label = tr(R.string.label_battery_status),
                value = tr(if (isBatteryExempt) R.string.value_battery_exempt else R.string.value_battery_restricted),
                positive = isBatteryExempt,
                leadingIcon = if (isBatteryExempt) Icons.Outlined.BatteryChargingFull else Icons.Outlined.BatteryAlert,
            )

            // OEM Guidance box
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Smartphone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = tr(R.string.label_oem_guidance).format(manufacturerLabel),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    Text(
                        text = tr(oemGuideRes(oemFamily)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Settings shortcuts (safe intents, zero restricted permissions)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(OemCompatibilityHelper.buildBatterySettingsIntent(context))
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("battery_settings_button"),
                ) {
                    Icon(Icons.Outlined.BatteryAlert, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = tr(R.string.btn_battery_settings),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(OemCompatibilityHelper.buildAppDetailsIntent(context))
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("app_details_button"),
                ) {
                    Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = tr(R.string.btn_app_details),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
            }

            // WorkManager immediate background check button
            OutlinedButton(
                onClick = {
                    val enqueued = onRunBackgroundCheck()
                    bgCheckFeedback = if (enqueued) scheduledMsg else unavailableMsg
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("schedule_bg_check_button"),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.secondary,
                ),
            ) {
                Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = tr(R.string.btn_schedule_bg_check),
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            bgCheckFeedback?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }

            Text(
                text = tr(R.string.autolaunch_limit_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatusBadgeRow(
    label: String,
    value: String,
    positive: Boolean,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    val color = if (positive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Surface(
            shape = RoundedCornerShape(50),
            color = color.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

private fun checkNotificationPermission(context: android.content.Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return false
    }
    return try {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    } catch (_: RuntimeException) {
        false
    }
}

private fun oemGuideRes(family: OemFamily): Int = when (family) {
    OemFamily.XIAOMI -> R.string.oem_guide_xiaomi
    OemFamily.SAMSUNG -> R.string.oem_guide_samsung
    OemFamily.OPPO -> R.string.oem_guide_oppo
    OemFamily.VIVO -> R.string.oem_guide_vivo
    OemFamily.HUAWEI -> R.string.oem_guide_huawei
    OemFamily.MOTOROLA -> R.string.oem_guide_motorola
    OemFamily.GENERIC -> R.string.oem_guide_generic
}
