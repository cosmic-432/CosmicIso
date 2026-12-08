package com.example.cosmiciso.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.UsbOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.cosmiciso.theme.CosmicThemeStatus
import com.example.cosmiciso.ui.CosmicUiState
import com.example.cosmiciso.ui.components.CosmicBrandHeader
import com.example.cosmiciso.ui.components.CosmicPrimaryButton
import com.example.cosmiciso.ui.components.CosmicSecondaryButton
import com.example.cosmiciso.ui.components.CosmicStatusPill
import com.example.cosmiciso.ui.components.NeumorphicCard
import com.example.cosmiciso.ui.components.NeumorphicInsetBox
import com.example.cosmiciso.ui.components.SectionHeader
import com.example.cosmiciso.ui.components.StatusTone
import com.example.cosmiciso.ui.components.TechnicalSpecRow
import com.example.cosmiciso.usb.ConnectedUsbDrive
import com.example.cosmiciso.usb.SelectedIsoFile
import com.example.cosmiciso.usb.formatBytes
import com.example.ui.theme.LocalCosmicColors

@Composable
fun HomeScreen(
    state: CosmicUiState,
    onSelectIsoFromDevice: () -> Unit,
    onRemoveIso: (String) -> Unit,
    onClearIsoSelection: () -> Unit,
    onCopySelectedIsos: () -> Unit,
    onRequestUsbPermission: (ConnectedUsbDrive) -> Unit,
    onRefreshDrives: () -> Unit,
    onInspectDrive: () -> Unit,
    onNavigateToUsbDrives: () -> Unit,
    onInstallBootTheme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cosmic = LocalCosmicColors.current
    val selectedDrive = state.selectedDrive
    val inspection = state.inspection

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Brand Header
        item(key = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CosmicBrandHeader(
                    subtitle = stringResource(R.string.brand_subtitle),
                )
                IconButton(
                    onClick = onRefreshDrives,
                    modifier = Modifier.testTag("home_refresh_usb_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cd_refresh_usb),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Connected USB Drive Status Card
        item(key = "usb_status") {
            NeumorphicCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .testTag("home_usb_status_card"),
                highlighted = inspection?.isVentoyPrepared == true,
            ) {
                val statusPill = when {
                    selectedDrive == null -> "No USB Drive" to StatusTone.Neutral
                    !selectedDrive.hasPermission -> "Permission Needed" to StatusTone.Warning
                    state.isInspecting -> "Inspecting..." to StatusTone.Accent
                    inspection == null -> "Connected" to StatusTone.Accent
                    inspection.isVentoyPrepared -> "Ventoy ${inspection.ventoyDiskInfo?.installedVersion ?: ""}" to StatusTone.Success
                    else -> "Not Prepared" to StatusTone.Warning
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = if (selectedDrive != null) Icons.Rounded.Usb else Icons.Rounded.UsbOff,
                            contentDescription = null,
                            tint = if (selectedDrive != null) cosmic.accentViolet else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = selectedDrive?.displayName ?: stringResource(R.string.no_usb_connected_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = selectedDrive?.let { "VID:PID ${it.vidPid}" }
                                    ?: stringResource(R.string.no_usb_connected_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    CosmicStatusPill(label = statusPill.first, tone = statusPill.second)
                }

                if (selectedDrive != null && inspection != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    NeumorphicInsetBox {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            TechnicalSpecRow(
                                label = "Capacity",
                                value = formatBytes(inspection.diskSizeBytes),
                                monospaceValue = true,
                            )
                            inspection.ventoyDiskInfo?.let { info ->
                                val sbText = when (info.secureBootEnabled) {
                                    true -> "On"
                                    false -> "Off"
                                    null -> "Unknown"
                                }
                                TechnicalSpecRow(
                                    label = "Layout",
                                    value = "${info.partitionStyle.name.uppercase()} · Secure Boot $sbText",
                                    monospaceValue = true,
                                )
                            }
                            inspection.volumeInfo?.let { vol ->
                                TechnicalSpecRow(
                                    label = "Free exFAT Space",
                                    value = "${formatBytes(vol.freeBytes)} / ${formatBytes(vol.totalBytes)}",
                                    monospaceValue = true,
                                )
                            }
                            TechnicalSpecRow(
                                label = "PC Boot Theme",
                                value = when (inspection.themeStatus) {
                                    CosmicThemeStatus.Installed -> "CosmicISO Installed"
                                    CosmicThemeStatus.CustomThemeConfigured -> "Custom Ventoy Theme"
                                    CosmicThemeStatus.InvalidConfig -> "Invalid ventoy.json"
                                    CosmicThemeStatus.NotInstalled -> "Default Ventoy"
                                },
                                monospaceValue = false,
                            )
                        }
                    }
                } else if (state.inspectionError != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    NeumorphicInsetBox {
                        Text(
                            text = state.inspectionError,
                            style = MaterialTheme.typography.bodySmall,
                            color = cosmic.danger,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when {
                        selectedDrive == null -> {
                            CosmicSecondaryButton(
                                text = stringResource(R.string.action_manage_usb),
                                icon = Icons.Rounded.Storage,
                                onClick = onNavigateToUsbDrives,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_manage_usb_button"),
                            )
                        }
                        !selectedDrive.hasPermission -> {
                            CosmicPrimaryButton(
                                text = stringResource(R.string.action_grant_usb_access),
                                icon = Icons.Rounded.Usb,
                                onClick = { onRequestUsbPermission(selectedDrive) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_grant_usb_permission_button"),
                            )
                        }
                        inspection == null -> {
                            CosmicSecondaryButton(
                                text = stringResource(R.string.action_inspect_drive),
                                icon = Icons.Rounded.Storage,
                                onClick = onInspectDrive,
                                enabled = !state.isInspecting,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_inspect_drive_button"),
                            )
                        }
                        else -> {
                            CosmicSecondaryButton(
                                text = stringResource(R.string.action_manage_usb),
                                icon = Icons.Rounded.Storage,
                                onClick = onNavigateToUsbDrives,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_manage_usb_button"),
                            )
                            if (inspection.canCopyIsosOrTheme && inspection.themeStatus != CosmicThemeStatus.Installed) {
                                CosmicSecondaryButton(
                                    text = stringResource(R.string.action_install_theme_short),
                                    icon = Icons.Rounded.Palette,
                                    onClick = onInstallBootTheme,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_install_theme_button"),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Primary Action: Select ISO from Device (Native SAF)
        item(key = "select_iso_action") {
            NeumorphicCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
            ) {
                Text(
                    text = stringResource(R.string.iso_workspace_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.iso_workspace_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(16.dp))
                CosmicPrimaryButton(
                    text = stringResource(R.string.action_select_iso_from_device),
                    icon = Icons.Rounded.FileOpen,
                    onClick = onSelectIsoFromDevice,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("select_iso_from_device_button"),
                )

                if (state.selectedIsoFiles.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    val canCopy = selectedDrive != null &&
                        selectedDrive.hasPermission &&
                        inspection?.canCopyIsosOrTheme == true &&
                        state.activeOperation == null
                    val totalFormatted = formatBytes(state.totalSelectedIsoBytes)
                    CosmicSecondaryButton(
                        text = if (canCopy) {
                            "Copy ${state.selectedIsoFiles.size} ISO${if (state.selectedIsoFiles.size == 1) "" else "s"} ($totalFormatted) to USB"
                        } else {
                            stringResource(R.string.action_prepare_usb_to_copy)
                        },
                        icon = Icons.Rounded.RocketLaunch,
                        enabled = canCopy,
                        onClick = onCopySelectedIsos,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("copy_selected_isos_button"),
                    )
                }
            }
        }

        // Recently Selected ISO Files
        item(key = "iso_section_header") {
            SectionHeader(
                title = stringResource(R.string.selected_isos_header),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                trailing = if (state.selectedIsoFiles.isNotEmpty()) {
                    {
                        TextButton(
                            onClick = onClearIsoSelection,
                            modifier = Modifier.testTag("clear_selected_isos_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.action_clear_all),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    null
                },
            )
        }

        if (state.selectedIsoFiles.isEmpty()) {
            item(key = "iso_empty") {
                NeumorphicInsetBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp),
                ) {
                    Text(
                        text = stringResource(R.string.no_isos_selected_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(
                items = state.selectedIsoFiles,
                key = { it.uriString },
            ) { iso ->
                SelectedIsoRow(
                    iso = iso,
                    onRemove = { onRemoveIso(iso.uriString) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp),
                )
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SelectedIsoRow(
    iso: SelectedIsoFile,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cosmic = LocalCosmicColors.current
    NeumorphicCard(
        modifier = modifier.testTag("selected_iso_card"),
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Album,
                contentDescription = null,
                tint = cosmic.accentViolet,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = iso.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatBytes(iso.sizeBytes)} · ${iso.providerHint}" +
                        if (iso.hasPersistedPermission) " · Persisted" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("remove_iso_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove ${iso.displayName}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
