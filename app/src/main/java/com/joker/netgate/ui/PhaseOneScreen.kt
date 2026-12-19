package com.joker.netgate.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BuildCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Web
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joker.netgate.R
import com.joker.netgate.core.model.AppLanguage
import com.joker.netgate.core.model.NetworkSnapshot
import com.joker.netgate.core.platform.AndroidCompatibility
import com.joker.netgate.ui.localization.tr
import com.joker.netgate.ui.theme.JetBrainsMonoFontFamily

private data class ModuleInfo(
    val icon: ImageVector,
    val titleRes: Int,
    val descRes: Int,
    val accent: Color,
)

private data class RoadmapPhase(
    val titleRes: Int,
    val completed: Boolean,
)

private data class ConstraintItem(
    val icon: ImageVector,
    val titleRes: Int,
    val descRes: Int,
)

@Composable
fun PhaseOneScreen(
    language: AppLanguage,
    onToggleLanguage: () -> Unit,
    networkState: NetworkSnapshot = NetworkSnapshot.disconnected(),
    onRefreshNetwork: () -> Unit = {},
    onOpenLoginPage: () -> Unit = {},
    autoNotifyEnabled: Boolean = true,
    onToggleAutoNotify: (Boolean) -> Unit = {},
    onRunBackgroundCheck: () -> Boolean = { false },
    modifier: Modifier = Modifier,
) {
    val deviceInfo = remember { AndroidCompatibility.inspectCurrentDevice() }
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val bgColor = MaterialTheme.colorScheme.background

    var architectureExpanded by rememberSaveable { mutableStateOf(true) }
    var constraintsExpanded by rememberSaveable { mutableStateOf(true) }

    val modules = listOf(
        ModuleInfo(Icons.Outlined.NetworkCheck, R.string.arch_monitor, R.string.arch_monitor_desc, primaryColor),
        ModuleInfo(Icons.Outlined.Router, R.string.arch_portal, R.string.arch_portal_desc, secondaryColor),
        ModuleInfo(Icons.Outlined.Web, R.string.arch_login, R.string.arch_login_desc, primaryColor),
        ModuleInfo(Icons.Outlined.NotificationsActive, R.string.arch_autolaunch, R.string.arch_autolaunch_desc, secondaryColor),
        ModuleInfo(Icons.Outlined.BuildCircle, R.string.arch_diagnostics, R.string.arch_diagnostics_desc, MaterialTheme.colorScheme.tertiary),
        ModuleInfo(Icons.Outlined.Storage, R.string.arch_data, R.string.arch_data_desc, primaryColor),
    )

    val roadmap = listOf(
        RoadmapPhase(R.string.phase_1_name, completed = true),
        RoadmapPhase(R.string.phase_2_name, completed = true),
        RoadmapPhase(R.string.phase_3_name, completed = true),
        RoadmapPhase(R.string.phase_4_name, completed = true),
        RoadmapPhase(R.string.phase_5_name, completed = false),
        RoadmapPhase(R.string.phase_6_name, completed = false),
        RoadmapPhase(R.string.phase_7_name, completed = false),
    )

    val constraints = listOf(
        ConstraintItem(Icons.Outlined.Security, R.string.constraint_portal_handler_title, R.string.constraint_portal_handler_desc),
        ConstraintItem(Icons.Outlined.Layers, R.string.constraint_api23_title, R.string.constraint_api23_desc),
        ConstraintItem(Icons.Outlined.Lock, R.string.constraint_ssid_title, R.string.constraint_ssid_desc),
        ConstraintItem(Icons.Outlined.NotificationsActive, R.string.constraint_oem_title, R.string.constraint_oem_desc),
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primaryColor.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.15f, size.height * 0.06f),
                        radius = size.width * 0.85f,
                    ),
                    radius = size.width * 0.85f,
                    center = Offset(size.width * 0.15f, size.height * 0.06f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(secondaryColor.copy(alpha = 0.10f), Color.Transparent),
                        center = Offset(size.width * 0.92f, size.height * 0.25f),
                        radius = size.width * 0.7f,
                    ),
                    radius = size.width * 0.7f,
                    center = Offset(size.width * 0.92f, size.height * 0.25f),
                )
            }
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                TopBrandHeader(
                    language = language,
                    onToggleLanguage = onToggleLanguage,
                )
            }

            item {
                PhaseHeroCard()
            }

            item {
                NetworkMonitorCard(
                    snapshot = networkState,
                    onRefreshNetwork = onRefreshNetwork,
                    onOpenLoginPage = onOpenLoginPage,
                )
            }

            item {
                AutoLaunchSettingsCard(
                    autoNotifyEnabled = autoNotifyEnabled,
                    onToggleAutoNotify = onToggleAutoNotify,
                    onRunBackgroundCheck = onRunBackgroundCheck,
                )
            }

            item {
                EnvironmentIdentityCard(
                    androidRelease = deviceInfo.androidRelease,
                    sdkInt = deviceInfo.sdkInt,
                    manufacturer = deviceInfo.manufacturer,
                    model = deviceInfo.model,
                )
            }

            item {
                ExpandableSectionCard(
                    title = tr(R.string.section_architecture),
                    icon = Icons.Outlined.Layers,
                    expanded = architectureExpanded,
                    onToggle = { architectureExpanded = !architectureExpanded },
                    testTag = "architecture_section_toggle",
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        modules.forEachIndexed { index, module ->
                            ModuleRow(module = module)
                            if (index < modules.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }

            item {
                ExpandableSectionCard(
                    title = tr(R.string.section_constraints),
                    icon = Icons.Rounded.Shield,
                    iconTint = MaterialTheme.colorScheme.tertiary,
                    expanded = constraintsExpanded,
                    onToggle = { constraintsExpanded = !constraintsExpanded },
                    testTag = "constraints_section_toggle",
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        constraints.forEachIndexed { index, item ->
                            ConstraintRow(item = item)
                            if (index < constraints.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }

            item {
                RoadmapCard(phases = roadmap)
            }

            item {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun TopBrandHeader(
    language: AppLanguage,
    onToggleLanguage: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            Image(
                painter = painterResource(id = R.drawable.joker_launcher_icon_1797629190110),
                contentDescription = tr(R.string.app_logo_cd),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = tr(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = tr(R.string.app_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Surface(
            onClick = onToggleLanguage,
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .testTag("language_toggle_button"),
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Translate,
                    contentDescription = tr(R.string.lang_switch_cd),
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = tr(R.string.lang_switch_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun PhaseHeroCard() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("phase_one_hero_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiFind,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = tr(R.string.phase_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            Text(
                text = tr(R.string.phase_one_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Text(
                text = tr(R.string.phase_one_summary),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MonoChip(text = AndroidCompatibility.APPLICATION_ID, accent = MaterialTheme.colorScheme.primary)
                MonoChip(
                    text = "API ${AndroidCompatibility.MIN_SUPPORTED_SDK}–${AndroidCompatibility.TARGET_SDK}",
                    accent = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}

@Composable
private fun MonoChip(
    text: String,
    accent: Color,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EnvironmentIdentityCard(
    androidRelease: String,
    sdkInt: Int,
    manufacturer: String,
    model: String,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = tr(R.string.section_project_identity),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            InfoRow(
                label = tr(R.string.label_project_name),
                value = "JOKER-Android",
                mono = true,
            )
            InfoRow(
                label = tr(R.string.label_package_id),
                value = AndroidCompatibility.APPLICATION_ID,
                mono = true,
            )
            InfoRow(
                label = tr(R.string.label_device_sdk),
                value = "$manufacturer $model · Android $androidRelease (API $sdkInt)",
                mono = false,
            )
            InfoRow(
                label = tr(R.string.label_supported_sdk),
                value = tr(R.string.value_supported_sdk),
                mono = false,
            )
            InfoRow(
                label = tr(R.string.label_privacy),
                value = tr(R.string.value_privacy),
                mono = false,
                valueColor = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun InfoRow(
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
private fun ExpandableSectionCard(
    title: String,
    icon: ImageVector,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .testTag(testTag)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = tr(R.string.expand_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                ) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                    content()
                }
            }
        }
    }
}

@Composable
private fun ModuleRow(module: ModuleInfo) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(module.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = module.icon,
                contentDescription = null,
                tint = module.accent,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = tr(module.titleRes),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = tr(module.descRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ConstraintRow(item: ConstraintItem) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.tertiaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = tr(item.titleRes),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = tr(item.descRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RoadmapCard(phases: List<RoadmapPhase>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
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
                    imageVector = Icons.Outlined.Language,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = tr(R.string.section_roadmap),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            phases.forEachIndexed { index, phase ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = if (phase.completed) {
                                Icons.Outlined.CheckCircle
                            } else {
                                Icons.Outlined.RadioButtonUnchecked
                            },
                            contentDescription = null,
                            tint = if (phase.completed) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            },
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = tr(phase.titleRes),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (phase.completed) FontWeight.Bold else FontWeight.Normal,
                            ),
                            color = if (phase.completed) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (phase.completed) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    ) {
                        Text(
                            text = tr(if (phase.completed) R.string.status_done else R.string.status_upcoming),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = if (phase.completed) JetBrainsMonoFontFamily else MaterialTheme.typography.labelSmall.fontFamily,
                            ),
                            color = if (phase.completed) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                if (index < phases.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }
            }
        }
    }
}
