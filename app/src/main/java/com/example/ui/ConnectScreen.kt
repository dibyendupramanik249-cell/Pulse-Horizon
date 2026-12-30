package com.example.ui

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ConnectionDiagnostics
import com.example.model.HotspotStatus
import com.example.model.SessionSettings
import com.example.ui.theme.MonoFontFamily

@Composable
fun ConnectScreen(
    hotspotStatus: HotspotStatus,
    diagnostics: ConnectionDiagnostics,
    settings: SessionSettings,
    onRefreshDiagnostics: () -> Unit,
    onRequestHotspotPermission: () -> Unit,
    onRequestLocalNetworkPermission: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenSystemHotspotSettings: () -> Unit,
    onStartHotspot: () -> Unit,
    onStopHotspot: () -> Unit,
    onPreferredPortSelected: (Int) -> Unit,
    onSaveDeviceLabel: (String) -> Unit,
    onShowQr: () -> Unit,
    onScanQr: () -> Unit,
    onCopyValue: (label: String, value: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val defaultDeviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
    var labelDraft by rememberSaveable(settings.deviceLabel) {
        mutableStateOf(settings.deviceLabel)
    }
    LaunchedEffect(settings.deviceLabel) {
        if (labelDraft != settings.deviceLabel) {
            labelDraft = settings.deviceLabel
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "connect_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Hotspot & Windows Setup",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Configure your direct IPv4 link and pair Windows in 4 steps",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onRefreshDiagnostics,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("refresh_diagnostics_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Scan network diagnostics"
                    )
                }
            }
        }

        item(key = "readiness_card") {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lan,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Device Readiness",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    ReadinessRow(
                        title = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            "Nearby Wi-Fi Devices Permission"
                        } else {
                            "Wi-Fi Hotspot Permission"
                        },
                        subtitle = if (diagnostics.hasWifiPermission) {
                            "Granted"
                        } else {
                            "Required to host a local-only hotspot"
                        },
                        isReady = diagnostics.hasWifiPermission,
                        actionLabel = if (!diagnostics.hasWifiPermission) "Grant" else null,
                        actionTestTag = "grant_wifi_permission_button",
                        onAction = onRequestHotspotPermission
                    )

                    if (diagnostics.requiresLocalNetworkPermission) {
                        ReadinessRow(
                            title = "Local Network Access (Android 17+)",
                            subtitle = if (diagnostics.hasLocalNetworkPermission) {
                                "Granted for local Wi-Fi portal & remote control"
                            } else {
                                "Required on Android 17+ to accept Windows LAN connections"
                            },
                            isReady = diagnostics.hasLocalNetworkPermission,
                            actionLabel = if (!diagnostics.hasLocalNetworkPermission) "Grant" else null,
                            actionTestTag = "grant_local_network_permission_button",
                            onAction = onRequestLocalNetworkPermission
                        )
                    }

                    if (diagnostics.requiresLocationForHotspot) {
                        ReadinessRow(
                            title = "Location Services (Android 8–12)",
                            subtitle = if (diagnostics.isLocationServiceReady) {
                                "Enabled for Wi-Fi hotspot API"
                            } else {
                                "Turn ON Location so Android allows Local-Only Hotspot"
                            },
                            isReady = diagnostics.isLocationServiceReady,
                            actionLabel = if (!diagnostics.isLocationServiceReady) "Enable" else null,
                            actionTestTag = "enable_location_button",
                            onAction = onOpenLocationSettings
                        )
                    } else {
                        ReadinessRow(
                            title = "Location Independence (Android 13+)",
                            subtitle = "neverForLocation enabled — Location toggle not required",
                            isReady = true,
                            actionLabel = null,
                            actionTestTag = "",
                            onAction = {}
                        )
                    }

                    ReadinessRow(
                        title = "Local IPv4 Interface",
                        subtitle = diagnostics.detectedHotspotIpv4?.let {
                            "Detected IPv4: $it (IPv6 disabled)"
                        } ?: "Will assign automatically when hotspot starts",
                        isReady = diagnostics.detectedHotspotIpv4 != null,
                        isWarningWhenNotReady = false,
                        actionLabel = null,
                        actionTestTag = "",
                        onAction = {}
                    )
                }
            }
        }

        item(key = "config_card") {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Hotspot & Portal Configuration",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = labelDraft,
                            onValueChange = { labelDraft = it.take(32) },
                            label = { Text("Device Name in Windows Portal") },
                            placeholder = { Text(defaultDeviceName) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("device_label_input")
                        )
                        FilledTonalButton(
                            onClick = { onSaveDeviceLabel(labelDraft) },
                            enabled = labelDraft.trim() != settings.deviceLabel,
                            modifier = Modifier
                                .height(56.dp)
                                .testTag("save_device_label_button")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = "Save Device Name")
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Portal TCP Port (IPv4)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                8765 to "8765",
                                8080 to "8080",
                                9090 to "9090",
                                0 to "Auto"
                            ).forEach { (portValue, portLabel) ->
                                FilterChip(
                                    selected = settings.preferredPort == portValue,
                                    onClick = { onPreferredPortSelected(portValue) },
                                    label = {
                                        Text(
                                            text = portLabel,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("port_chip_$portValue")
                                )
                            }
                        }
                        if (hotspotStatus is HotspotStatus.Active) {
                            Text(
                                text = "Currently bound to port ${hotspotStatus.port}. Restart hotspot to apply a new port.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (hotspotStatus is HotspotStatus.Active) {
                            OutlinedButton(
                                onClick = onStopHotspot,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("connect_toggle_hotspot_button")
                            ) {
                                Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Stop Hotspot")
                            }
                        } else {
                            Button(
                                onClick = onStartHotspot,
                                enabled = hotspotStatus !is HotspotStatus.Starting,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("connect_toggle_hotspot_button")
                            ) {
                                Icon(Icons.Rounded.Bolt, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (hotspotStatus is HotspotStatus.Starting) "Starting…" else "Start Hotspot"
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onOpenSystemHotspotSettings,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("open_system_hotspot_button")
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("System Wi-Fi")
                        }
                    }
                }
            }
        }

        item(key = "walkthrough_title") {
            Text(
                text = "Windows Connection Guide",
                style = MaterialTheme.typography.titleLarge
            )
        }

        item(key = "step_1") {
            GuideStepCard(
                stepNumber = 1,
                icon = Icons.Rounded.WifiTethering,
                title = "Start Local-Only Hotspot on Android",
                description = "Tap Start Hotspot above. Android creates an isolated peer-to-peer Wi-Fi access point with no internet routing and zero external servers."
            ) {
                if (hotspotStatus is HotspotStatus.Active) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniCopyChip(
                            label = "SSID",
                            value = hotspotStatus.ssid,
                            testTag = "guide_copy_ssid",
                            onCopy = { onCopyValue("Wi-Fi Name", hotspotStatus.ssid) }
                        )
                        if (hotspotStatus.passphrase.isNotBlank() && !hotspotStatus.usingExistingHotspot) {
                            MiniCopyChip(
                                label = "Password",
                                value = hotspotStatus.passphrase,
                                testTag = "guide_copy_password",
                                onCopy = { onCopyValue("Wi-Fi Password", hotspotStatus.passphrase) }
                            )
                        }
                        FilledTonalButton(
                            onClick = onShowQr,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("guide_show_wifi_qr_button")
                        ) {
                            Icon(Icons.Rounded.QrCode2, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Show Wi-Fi & Portal QR Code")
                        }
                    }
                }
            }
        }

        item(key = "step_2") {
            val ssidLabel = (hotspotStatus as? HotspotStatus.Active)?.ssid ?: "the hotspot SSID shown above"
            GuideStepCard(
                stepNumber = 2,
                icon = Icons.Rounded.Computer,
                title = "Connect Windows PC to the Hotspot",
                description = "On Windows 10/11, click the Wi-Fi icon in the bottom-right taskbar, select $ssidLabel, and enter the password. Windows will display \"No Internet, Secured\" — that is expected and guarantees your data never leaves your local link."
            )
        }

        item(key = "step_3") {
            val previewPort = if (settings.preferredPort == 0) 8765 else settings.preferredPort
            val activeUrl = (hotspotStatus as? HotspotStatus.Active)?.portalUrl ?: "http://192.168.43.1:$previewPort"
            GuideStepCard(
                stepNumber = 3,
                icon = Icons.Rounded.Router,
                title = "Open Portal & Choose 1 Unlock Process",
                description = "Open Edge, Chrome, or Firefox on Windows and visit $activeUrl. Choose QR Scan (recommended) using your phone camera, or switch to the optional Emergency PIN tab if needed."
            ) {
                if (hotspotStatus is HotspotStatus.Active) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onScanQr,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("guide_scan_browser_qr_button")
                        ) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Scan Browser Login QR (Instant E2EE)")
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { onCopyValue("Portal URL", hotspotStatus.portalUrl) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("guide_copy_url")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Copy URL")
                            }
                            if (settings.requirePin) {
                                OutlinedButton(
                                    onClick = { onCopyValue("Emergency PIN Link", hotspotStatus.quickLinkUrl) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("guide_copy_quick_link")
                                ) {
                                    Icon(Icons.Rounded.Link, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Emergency Link")
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "step_4") {
            GuideStepCard(
                stepNumber = 4,
                icon = Icons.Rounded.VerifiedUser,
                title = "Send & Receive with SHA-256 Guard",
                description = "Drag & drop Windows files into the browser to save directly to Downloads/PulseBeam, or stage files on the Transfer tab to download on Windows. Stop the hotspot anytime to return to zero battery draw."
            )
        }
    }
}

@Composable
private fun ReadinessRow(
    title: String,
    subtitle: String,
    isReady: Boolean,
    isWarningWhenNotReady: Boolean = true,
    actionLabel: String?,
    actionTestTag: String,
    onAction: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = when {
                    isReady -> Icons.Rounded.CheckCircle
                    isWarningWhenNotReady -> Icons.Rounded.WarningAmber
                    else -> Icons.Rounded.ErrorOutline
                },
                contentDescription = null,
                tint = when {
                    isReady -> MaterialTheme.colorScheme.secondary
                    isWarningWhenNotReady -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (actionLabel != null) {
                TextButton(
                    onClick = onAction,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag(actionTestTag)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
private fun GuideStepCard(
    stepNumber: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    extraContent: (@Composable () -> Unit)? = null
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stepNumber.toString(),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            extraContent?.invoke()
        }
    }
}

@Composable
private fun MiniCopyChip(
    label: String,
    value: String,
    testTag: String,
    onCopy: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onCopy,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag(testTag)
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy $label")
            }
        }
    }
}
