package com.example.cosmiciso.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.cosmiciso.data.AppThemeMode
import com.example.cosmiciso.theme.BootThemeVariant
import com.example.cosmiciso.ui.CosmicUiState
import com.example.cosmiciso.ui.LicenseDocument
import com.example.cosmiciso.ui.components.NeumorphicCard
import com.example.cosmiciso.ui.components.NeumorphicInsetBox
import com.example.cosmiciso.ui.components.SectionHeader
import com.example.cosmiciso.ui.components.TechnicalSpecRow
import com.example.ui.theme.LocalCosmicColors
import io.github.xntso.vendroid.ventoy.VentoyPartitionStyle

@Composable
fun SettingsScreen(
    state: CosmicUiState,
    licenseDocuments: List<LicenseDocument>,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectPartitionStyle: (VentoyPartitionStyle) -> Unit,
    onVolumeLabelChanged: (String) -> Unit,
    onToggleSmallUsbTransfers: (Boolean) -> Unit,
    onToggleAutoInstallTheme: (Boolean) -> Unit,
    onSelectBootThemeVariant: (BootThemeVariant) -> Unit,
    onOpenLicense: (LicenseDocument) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cosmic = LocalCosmicColors.current
    val settings = state.settings
    var labelDraft by remember(settings.defaultVolumeLabel) {
        mutableStateOf(settings.defaultVolumeLabel)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "settings_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(R.string.settings_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Appearance
        item(key = "appearance_card") {
            NeumorphicCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_appearance_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.settings_appearance_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onSelectThemeMode(mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}"),
                        )
                    }
                }
            }
        }

        // USB & Ventoy Defaults
        item(key = "usb_defaults_card") {
            NeumorphicCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_usb_engine_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Default Partition Scheme",
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VentoyPartitionStyle.entries.forEach { style ->
                        FilterChip(
                            selected = settings.defaultPartitionStyle == style,
                            onClick = { onSelectPartitionStyle(style) },
                            label = { Text(style.name.uppercase()) },
                            modifier = Modifier.testTag("default_partition_${style.name.lowercase()}"),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = labelDraft,
                    onValueChange = { next ->
                        labelDraft = next.take(11)
                        onVolumeLabelChanged(labelDraft)
                    },
                    label = { Text("Default Volume Label") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("default_volume_label_field"),
                )

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Small USB Transfer Chunks (32 KiB)",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "Improves stability on older OTG adapters or finicky USB flash controllers",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = settings.smallUsbTransfers,
                        onCheckedChange = onToggleSmallUsbTransfers,
                        modifier = Modifier.testTag("small_usb_transfers_switch"),
                    )
                }
            }
        }

        // PC Boot Experience Defaults
        item(key = "boot_theme_settings_card") {
            NeumorphicCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_boot_theme_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-install CosmicISO Boot Theme",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "Automatically apply /ventoy/themes/cosmiciso/ after fresh Ventoy installs",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = settings.autoInstallBootTheme,
                        onCheckedChange = onToggleAutoInstallTheme,
                        modifier = Modifier.testTag("auto_install_boot_theme_switch"),
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Boot Menu Layout Variant",
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BootThemeVariant.entries.forEach { variant ->
                        FilterChip(
                            selected = settings.bootThemeVariant == variant,
                            onClick = { onSelectBootThemeVariant(variant) },
                            label = { Text(variant.label) },
                            modifier = Modifier.testTag("boot_theme_variant_${variant.name.lowercase()}"),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                NeumorphicInsetBox {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        TechnicalSpecRow("BIOS & UEFI", "Supported (ventoy.json theme plugin)")
                        TechnicalSpecRow("Text Fallback", "Press F7 in Ventoy for CLI mode")
                        TechnicalSpecRow("Secure Boot", "Unmodified VTOYEFI MOK chain")
                    }
                }
            }
        }

        // Open-Source Licenses & Non-Affiliation Notice
        item(key = "licenses_header") {
            SectionHeader(
                title = stringResource(R.string.settings_licenses_title),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
            )
        }

        item(key = "non_affiliation_card") {
            NeumorphicCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
            ) {
                Text(
                    text = stringResource(R.string.non_affiliation_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(10.dp))
                NeumorphicInsetBox {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        TechnicalSpecRow("App License", "GNU GPL-3.0", monospaceValue = true)
                        TechnicalSpecRow("Upstream Engine", "Vendroid + libaums + libusb", monospaceValue = true)
                        TechnicalSpecRow("Bundled Ventoy", state.bundledVentoyVersion, monospaceValue = true)
                    }
                }
            }
        }

        licenseDocuments.forEach { doc ->
            item(key = doc.assetPath) {
                NeumorphicCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .testTag("license_doc_${doc.assetPath.substringAfterLast('/').replace('.', '_')}"),
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    onClick = { onOpenLicense(doc) },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = null,
                            tint = cosmic.accentViolet,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = doc.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = doc.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Open ${doc.title}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item(key = "settings_bottom_spacer") {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
