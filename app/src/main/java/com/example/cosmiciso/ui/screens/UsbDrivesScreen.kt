package com.example.cosmiciso.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.InstallDesktop
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.cosmiciso.theme.BootThemeVariant
import com.example.cosmiciso.theme.CosmicThemeStatus
import com.example.cosmiciso.ui.CosmicUiState
import com.example.cosmiciso.ui.components.BootThemePreviewCard
import com.example.cosmiciso.ui.components.CosmicPrimaryButton
import com.example.cosmiciso.ui.components.CosmicSecondaryButton
import com.example.cosmiciso.ui.components.CosmicStatusPill
import com.example.cosmiciso.ui.components.NeumorphicCard
import com.example.cosmiciso.ui.components.NeumorphicInsetBox
import com.example.cosmiciso.ui.components.SectionHeader
import com.example.cosmiciso.ui.components.StatusTone
import com.example.cosmiciso.ui.components.TechnicalSpecRow
import com.example.cosmiciso.usb.ConnectedUsbDrive
import com.example.cosmiciso.usb.DriveVentoyState
import com.example.cosmiciso.usb.UsbDriveInspection
import com.example.cosmiciso.usb.formatBytes
import com.example.ui.theme.LocalCosmicColors

@Composable
fun UsbDrivesScreen(
    state: CosmicUiState,
    onRefreshDrives: () -> Unit,
    onSelectDrive: (Int) -> Unit,
    onRequestUsbPermission: (ConnectedUsbDrive) -> Unit,
    onInspectDrive: (Int?) -> Unit,
    onOpenInstallDialog: (forceInstall: Boolean) -> Unit,
    onUpdateVentoy: () -> Unit,
    onRepairVentoy: () -> Unit,
    onOpenClearDialog: () -> Unit,
    onInstallBootTheme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cosmic = LocalCosmicColors.current
    val selectedDrive = state.selectedDrive
    val inspection = state.inspection

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "usb_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.usb_drives_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.usb_drives_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onRefreshDrives,
                    modifier = Modifier.testTag("usb_screen_refresh_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cd_refresh_usb),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (state.connectedDrives.isEmpty()) {
            item(key = "empty_usb") {
                NeumorphicCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .testTag("usb_empty_state_card"),
                ) {
                    Text(
                        text = stringResource(R.string.no_external_usb_detected),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.no_external_usb_instructions),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    CosmicSecondaryButton(
                        text = stringResource(R.string.action_rescan_usb),
                        icon = Icons.Rounded.Refresh,
                        onClick = onRefreshDrives,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rescan_usb_button"),
                    )
                }
            }
        } else {
            item(key = "detected_header") {
                SectionHeader(
                    title = "Detected External Drives (${state.connectedDrives.size})",
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp),
                )
            }

            items(
                items = state.connectedDrives,
                key = { it.deviceId },
            ) { drive ->
                val isSelected = selectedDrive?.deviceId == drive.deviceId
                NeumorphicCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .testTag("usb_drive_item_${drive.deviceId}"),
                    highlighted = isSelected,
                    onClick = { onSelectDrive(drive.deviceId) },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Usb,
                                contentDescription = null,
                                tint = if (isSelected) cosmic.accentViolet else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                            Column {
                                Text(
                                    text = drive.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "USB ID ${drive.vidPid}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        CosmicStatusPill(
                            label = if (drive.hasPermission) {
                                if (isSelected) "Selected" else "Authorized"
                            } else {
                                "Needs Access"
                            },
                            tone = when {
                                !drive.hasPermission -> StatusTone.Warning
                                isSelected -> StatusTone.Accent
                                else -> StatusTone.Neutral
                            },
                        )
                    }
                    if (!drive.hasPermission && isSelected) {
                        Spacer(modifier = Modifier.height(12.dp))
                        CosmicPrimaryButton(
                            text = stringResource(R.string.action_grant_usb_access),
                            icon = Icons.Rounded.Usb,
                            onClick = { onRequestUsbPermission(drive) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("usb_grant_permission_button"),
                        )
                    }
                }
            }
        }

        // Selected Drive Inspection & Supported Actions
        if (selectedDrive != null && selectedDrive.hasPermission) {
            item(key = "drive_details") {
                SelectedDriveDetailCard(
                    drive = selectedDrive,
                    inspection = inspection,
                    isInspecting = state.isInspecting,
                    inspectionError = state.inspectionError,
                    onInspect = onInspectDrive,
                    onOpenInstallDialog = onOpenInstallDialog,
                    onUpdateVentoy = onUpdateVentoy,
                    onRepairVentoy = onRepairVentoy,
                    onOpenClearDialog = onOpenClearDialog,
                    onInstallBootTheme = onInstallBootTheme,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp),
                )
            }
        }

        // CosmicISO PC Boot Theme Card + Live Preview
        item(key = "boot_theme_preview") {
            NeumorphicCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .testTag("pc_boot_theme_card"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.pc_boot_experience_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.pc_boot_experience_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val badge = when (inspection?.themeStatus) {
                        CosmicThemeStatus.Installed -> "Installed" to StatusTone.Success
                        CosmicThemeStatus.CustomThemeConfigured -> "Custom Theme" to StatusTone.Accent
                        CosmicThemeStatus.InvalidConfig -> "Invalid JSON" to StatusTone.Warning
                        else -> "Ready" to StatusTone.Accent
                    }
                    CosmicStatusPill(label = badge.first, tone = badge.second)
                }
                Spacer(modifier = Modifier.height(14.dp))
                BootThemePreviewCard(
                    sampleIsoNames = inspection?.isosOnDrive?.map { it.name }.orEmpty(),
                    isCompactVariant = state.settings.bootThemeVariant == BootThemeVariant.Compact,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.pc_boot_theme_tech_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (inspection?.canCopyIsosOrTheme == true) {
                    Spacer(modifier = Modifier.height(12.dp))
                    CosmicPrimaryButton(
                        text = if (inspection.themeStatus == CosmicThemeStatus.Installed) {
                            stringResource(R.string.action_reinstall_boot_theme)
                        } else {
                            stringResource(R.string.action_install_boot_theme)
                        },
                        icon = Icons.Rounded.Palette,
                        onClick = onInstallBootTheme,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("usb_install_boot_theme_button"),
                    )
                }
            }
        }

        item(key = "usb_bottom_spacer") {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SelectedDriveDetailCard(
    drive: ConnectedUsbDrive,
    inspection: UsbDriveInspection?,
    isInspecting: Boolean,
    inspectionError: String?,
    onInspect: (Int?) -> Unit,
    onOpenInstallDialog: (forceInstall: Boolean) -> Unit,
    onUpdateVentoy: () -> Unit,
    onRepairVentoy: () -> Unit,
    onOpenClearDialog: () -> Unit,
    onInstallBootTheme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cosmic = LocalCosmicColors.current
    NeumorphicCard(modifier = modifier.testTag("selected_drive_detail_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Drive Inspection",
                style = MaterialTheme.typography.titleMedium,
            )
            CosmicSecondaryButton(
                text = if (isInspecting) "Inspecting..." else "Inspect",
                icon = Icons.Rounded.Search,
                enabled = !isInspecting,
                onClick = { onInspect(inspection?.selectedLun) },
                modifier = Modifier.testTag("usb_inspect_button"),
            )
        }

        if (inspectionError != null) {
            Spacer(modifier = Modifier.height(12.dp))
            NeumorphicInsetBox {
                Text(
                    text = inspectionError,
                    style = MaterialTheme.typography.bodySmall,
                    color = cosmic.danger,
                )
            }
        }

        if (inspection == null) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Tap Inspect to read partition tables, exFAT filesystem status, and Ventoy boot structures on ${drive.displayName}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@NeumorphicCard
        }

        // Multi-LUN selector (for multi-slot USB card readers)
        if (inspection.availableLuns.size > 1) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                inspection.availableLuns.forEach { lun ->
                    FilterChip(
                        selected = lun.lun == inspection.selectedLun,
                        onClick = { onInspect(lun.lun) },
                        label = { Text("LUN ${lun.lun} (${formatBytes(lun.sizeBytes)})") },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        NeumorphicInsetBox {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TechnicalSpecRow("Total Capacity", formatBytes(inspection.diskSizeBytes), monospaceValue = true)
                TechnicalSpecRow("Logical Sector", "${inspection.blockSize} bytes", monospaceValue = true)
                TechnicalSpecRow(
                    "Partition Scheme",
                    inspection.ventoyDiskInfo?.partitionStyle?.name?.uppercase()
                        ?: if (inspection.hasAnyPartition) "Existing Partition(s)" else "Unpartitioned",
                    monospaceValue = true,
                )
                TechnicalSpecRow(
                    "Filesystem",
                    inspection.volumeInfo?.let { "exFAT (${it.volumeLabel})" }
                        ?: if (inspection.isVentoyPrepared) "Non-exFAT / Unreadable" else "Not formatted for Ventoy",
                    monospaceValue = true,
                )
                inspection.volumeInfo?.let { vol ->
                    TechnicalSpecRow(
                        "Free Space",
                        "${formatBytes(vol.freeBytes)} of ${formatBytes(vol.totalBytes)}",
                        monospaceValue = true,
                    )
                }
                TechnicalSpecRow(
                    "Ventoy Status",
                    when (inspection.driveState) {
                        DriveVentoyState.ReadyForFreshInstall -> "Empty — Ready to Install"
                        DriveVentoyState.ExistingPartitionsNeedForce -> "Non-Ventoy Data Present"
                        DriveVentoyState.VentoyUpdateAvailable -> "v${inspection.ventoyDiskInfo?.installedVersion} (Update to ${inspection.bundledVentoyVersion})"
                        DriveVentoyState.VentoyUpToDateRepairable -> "v${inspection.ventoyDiskInfo?.installedVersion} (Up to date)"
                        DriveVentoyState.VentoyNewerVersion -> "v${inspection.ventoyDiskInfo?.installedVersion} (Newer than bundled)"
                        DriveVentoyState.VentoyUnknownVersion -> "Ventoy detected (unknown version)"
                        DriveVentoyState.UnsupportedBlockSize -> "Unsupported sector size"
                    },
                )
                inspection.ventoyDiskInfo?.let { info ->
                    TechnicalSpecRow(
                        "UEFI Secure Boot",
                        when (info.secureBootEnabled) {
                            true -> "Enabled (MOK)"
                            false -> "Disabled"
                            null -> "Unknown"
                        },
                    )
                }
            }
        }

        inspection.filesystemReadNote?.let { note ->
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = cosmic.warning,
            )
        }

        if (inspection.isosOnDrive.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Bootable Images on USB (${inspection.isosOnDrive.size})",
                style = MaterialTheme.typography.labelLarge,
            )
            Spacer(modifier = Modifier.height(6.dp))
            NeumorphicInsetBox {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    inspection.isosOnDrive.take(6).forEach { entry ->
                        TechnicalSpecRow(
                            label = entry.name,
                            value = formatBytes(entry.sizeBytes),
                            monospaceValue = true,
                        )
                    }
                    if (inspection.isosOnDrive.size > 6) {
                        Text(
                            text = "+${inspection.isosOnDrive.size - 6} more image files",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (inspection.driveState) {
                DriveVentoyState.ReadyForFreshInstall -> {
                    CosmicPrimaryButton(
                        text = "Install Ventoy ${inspection.bundledVentoyVersion}",
                        icon = Icons.Rounded.InstallDesktop,
                        onClick = { onOpenInstallDialog(false) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("usb_install_ventoy_button"),
                    )
                }
                DriveVentoyState.ExistingPartitionsNeedForce -> {
                    CosmicPrimaryButton(
                        text = "Erase & Install Ventoy ${inspection.bundledVentoyVersion}",
                        icon = Icons.Rounded.InstallDesktop,
                        onClick = { onOpenInstallDialog(true) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("usb_force_install_ventoy_button"),
                    )
                }
                DriveVentoyState.VentoyUpdateAvailable -> {
                    CosmicPrimaryButton(
                        text = "Update Ventoy to ${inspection.bundledVentoyVersion} (Keep ISOs)",
                        icon = Icons.Rounded.SystemUpdateAlt,
                        onClick = onUpdateVentoy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("usb_update_ventoy_button"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CosmicSecondaryButton(
                            text = "Boot Theme",
                            icon = Icons.Rounded.Palette,
                            enabled = inspection.canCopyIsosOrTheme,
                            onClick = onInstallBootTheme,
                            modifier = Modifier.weight(1f),
                        )
                        CosmicSecondaryButton(
                            text = "Clear",
                            icon = Icons.Rounded.DeleteForever,
                            destructive = true,
                            onClick = onOpenClearDialog,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("usb_clear_ventoy_button"),
                        )
                    }
                }
                DriveVentoyState.VentoyUpToDateRepairable -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CosmicSecondaryButton(
                            text = "Repair",
                            icon = Icons.Rounded.Build,
                            onClick = onRepairVentoy,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("usb_repair_ventoy_button"),
                        )
                        CosmicSecondaryButton(
                            text = "Clear Ventoy",
                            icon = Icons.Rounded.DeleteForever,
                            destructive = true,
                            onClick = onOpenClearDialog,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("usb_clear_ventoy_button"),
                        )
                    }
                }
                DriveVentoyState.VentoyNewerVersion, DriveVentoyState.VentoyUnknownVersion -> {
                    CosmicSecondaryButton(
                        text = "Clear Ventoy",
                        icon = Icons.Rounded.DeleteForever,
                        destructive = true,
                        onClick = onOpenClearDialog,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("usb_clear_ventoy_button"),
                    )
                }
                DriveVentoyState.UnsupportedBlockSize -> {
                    Text(
                        text = "This drive uses ${inspection.blockSize}-byte sectors and cannot be partitioned by Ventoy.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cosmic.danger,
                    )
                }
            }
        }
    }
}
