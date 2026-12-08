package com.example.cosmiciso.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.cosmiciso.data.CosmicUserSettings
import com.example.cosmiciso.theme.BootThemeVariant
import com.example.cosmiciso.ui.components.CosmicPrimaryButton
import com.example.cosmiciso.ui.components.CosmicSecondaryButton
import com.example.cosmiciso.ui.components.NeumorphicInsetBox
import com.example.cosmiciso.usb.ActiveOperationState
import com.example.cosmiciso.usb.ConnectedUsbDrive
import com.example.cosmiciso.usb.OperationFeedback
import com.example.cosmiciso.usb.UsbDriveInspection
import com.example.cosmiciso.usb.UsbInstallRequest
import com.example.cosmiciso.usb.formatBytes
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalCosmicColors
import io.github.xntso.vendroid.ventoy.VentoyClearMode
import io.github.xntso.vendroid.ventoy.VentoyPartitionStyle

@Composable
fun InstallVentoyDialog(
    drive: ConnectedUsbDrive,
    inspection: UsbDriveInspection,
    settings: CosmicUserSettings,
    forceInstall: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (UsbInstallRequest) -> Unit,
) {
    val cosmic = LocalCosmicColors.current
    var partitionStyle by remember { mutableStateOf(settings.defaultPartitionStyle) }
    var volumeLabel by remember { mutableStateOf(settings.defaultVolumeLabel) }
    var secureBoot by remember { mutableStateOf(true) }
    var installTheme by remember { mutableStateOf(settings.autoInstallBootTheme) }
    var themeVariant by remember { mutableStateOf(settings.bootThemeVariant) }
    var acknowledgedDataLoss by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cosmic.surfaceRaised,
        icon = {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = "Destructive operation warning",
                tint = cosmic.warning,
            )
        },
        title = {
            Text(
                text = if (forceInstall) "Erase & Install Ventoy" else "Install Ventoy ${inspection.bundledVentoyVersion}",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                NeumorphicInsetBox {
                    Text(
                        text = "ALL DATA ON THIS USB DRIVE WILL BE ERASED",
                        style = MaterialTheme.typography.labelMedium,
                        color = cosmic.danger,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Target: ${drive.displayName} (${formatBytes(inspection.diskSizeBytes)}, LUN ${inspection.selectedLun}). Internal phone storage is never targeted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Text(
                    text = "Partition Table",
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VentoyPartitionStyle.entries.forEach { style ->
                        FilterChip(
                            selected = partitionStyle == style,
                            onClick = { partitionStyle = style },
                            label = {
                                Text(
                                    text = if (style == VentoyPartitionStyle.Mbr) "MBR (Widest BIOS/UEFI)" else "GPT (>2 TB & UEFI)",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                            modifier = Modifier.testTag("install_partition_${style.name.lowercase()}"),
                        )
                    }
                }

                OutlinedTextField(
                    value = volumeLabel,
                    onValueChange = { volumeLabel = it.take(11) },
                    label = { Text("exFAT Volume Label (max 11 chars)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("install_volume_label_input"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Secure Boot Support", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Enables Ventoy's MOK enrollment shim for UEFI Secure Boot",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = secureBoot,
                        onCheckedChange = { secureBoot = it },
                        modifier = Modifier.testTag("install_secure_boot_switch"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Install CosmicISO Boot Theme", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Writes /ventoy/themes/cosmiciso/ & /ventoy/ventoy.json",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = installTheme,
                        onCheckedChange = { installTheme = it },
                        modifier = Modifier.testTag("install_boot_theme_switch"),
                    )
                }

                if (installTheme) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BootThemeVariant.entries.forEach { variant ->
                            FilterChip(
                                selected = themeVariant == variant,
                                onClick = { themeVariant = variant },
                                label = { Text(variant.label) },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = acknowledgedDataLoss,
                        onCheckedChange = { acknowledgedDataLoss = it },
                        modifier = Modifier.testTag("install_confirm_checkbox"),
                    )
                    Text(
                        text = "I understand all existing files on ${drive.displayName} will be permanently erased.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        },
        confirmButton = {
            CosmicPrimaryButton(
                text = "Erase & Install",
                enabled = acknowledgedDataLoss,
                onClick = {
                    onConfirm(
                        UsbInstallRequest(
                            partitionStyle = partitionStyle,
                            volumeLabel = volumeLabel.trim().ifEmpty { "CosmicISO" },
                            secureBoot = secureBoot,
                            forceInstall = forceInstall,
                            smallUsbTransfers = settings.smallUsbTransfers,
                            installCosmicBootTheme = installTheme,
                            themeVariant = themeVariant,
                        ),
                    )
                },
                modifier = Modifier.testTag("confirm_install_ventoy_button"),
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
fun ClearVentoyDialog(
    drive: ConnectedUsbDrive,
    inspection: UsbDriveInspection,
    onDismiss: () -> Unit,
    onConfirm: (VentoyClearMode, String) -> Unit,
) {
    val cosmic = LocalCosmicColors.current
    var mode by remember { mutableStateOf(VentoyClearMode.FullDriveExFat) }
    var label by remember { mutableStateOf("USB") }
    var acknowledged by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cosmic.surfaceRaised,
        icon = {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = "Clear Ventoy warning",
                tint = cosmic.danger,
            )
        },
        title = {
            Text("Clear Ventoy from USB", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Removing Ventoy from ${drive.displayName} (${formatBytes(inspection.diskSizeBytes)}) will erase all partitions and ISO files on this drive.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == VentoyClearMode.FullDriveExFat,
                        onClick = { mode = VentoyClearMode.FullDriveExFat },
                        label = { Text("Single exFAT") },
                    )
                    FilterChip(
                        selected = mode == VentoyClearMode.Unallocated,
                        onClick = { mode = VentoyClearMode.Unallocated },
                        label = { Text("Unallocated Wipe") },
                    )
                }
                if (mode == VentoyClearMode.FullDriveExFat) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it.take(11) },
                        label = { Text("Volume Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = acknowledged,
                        onCheckedChange = { acknowledged = it },
                        modifier = Modifier.testTag("clear_confirm_checkbox"),
                    )
                    Text(
                        text = "I confirm erasing ${drive.displayName}.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            CosmicSecondaryButton(
                text = "Clear Drive",
                destructive = true,
                enabled = acknowledged,
                onClick = { onConfirm(mode, label) },
                modifier = Modifier.testTag("confirm_clear_ventoy_button"),
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
fun ActiveOperationDialog(
    operation: ActiveOperationState,
    onCancel: () -> Unit,
) {
    val cosmic = LocalCosmicColors.current
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
        containerColor = cosmic.surfaceRaised,
        title = {
            Text(
                text = operation.title,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = operation.stageDetail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (operation.progressFraction != null) {
                    LinearProgressIndicator(
                        progress = { operation.progressFraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = cosmic.accentViolet,
                        trackColor = cosmic.surfaceInset,
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = cosmic.accentViolet,
                        trackColor = cosmic.surfaceInset,
                    )
                }
                if (operation.totalBytes > 0L) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${formatBytes(operation.processedBytes)} / ${formatBytes(operation.totalBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (operation.speedBytesPerSecond > 0L) {
                            Text(
                                text = "${formatBytes(operation.speedBytesPerSecond)}/s",
                                style = MaterialTheme.typography.labelSmall,
                                color = cosmic.accentTeal,
                            )
                        }
                    }
                }
                Text(
                    text = "Do not unplug the USB drive while writes are active.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cosmic.warning,
                )
            }
        },
        confirmButton = {
            if (operation.cancellable) {
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("cancel_operation_button"),
                ) {
                    Text("Cancel Transfer", color = cosmic.danger)
                }
            }
        },
    )
}

@Composable
fun OperationFeedbackDialog(
    feedback: OperationFeedback,
    onDismiss: () -> Unit,
) {
    val cosmic = LocalCosmicColors.current
    val isSuccess = feedback is OperationFeedback.Success
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cosmic.surfaceRaised,
        icon = {
            Icon(
                imageVector = if (isSuccess) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = if (isSuccess) "Success" else "Error",
                tint = if (isSuccess) cosmic.accentTeal else cosmic.danger,
            )
        },
        title = {
            Text(
                text = when (feedback) {
                    is OperationFeedback.Success -> feedback.title
                    is OperationFeedback.Error -> feedback.title
                },
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Text(
                text = when (feedback) {
                    is OperationFeedback.Success -> feedback.detail
                    is OperationFeedback.Error -> feedback.detail
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_feedback_button"),
            ) {
                Text("OK")
            }
        },
    )
}

@Composable
fun LicenseViewerDialog(
    title: String,
    content: String,
    onDismiss: () -> Unit,
) {
    val cosmic = LocalCosmicColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cosmic.surfaceRaised,
        title = {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
        },
        text = {
            NeumorphicInsetBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
            ) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = content,
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_license_dialog_button"),
            ) {
                Text("Close")
            }
        },
    )
}
