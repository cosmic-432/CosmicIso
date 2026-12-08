package com.example.cosmiciso.usb

import com.example.cosmiciso.filesystem.ExFatVolumeInfo
import com.example.cosmiciso.theme.BootThemeVariant
import com.example.cosmiciso.theme.CosmicThemeStatus
import io.github.xntso.vendroid.massstorage.UsbMassStorageDeviceDescriptor
import io.github.xntso.vendroid.ventoy.VentoyClusterSize
import io.github.xntso.vendroid.ventoy.VentoyDiskInfo
import io.github.xntso.vendroid.ventoy.VentoyLogicalUnit
import io.github.xntso.vendroid.ventoy.VentoyMediaIdentity
import io.github.xntso.vendroid.ventoy.VentoyPartitionStyle
import java.util.Locale

data class ConnectedUsbDrive(
    val descriptor: UsbMassStorageDeviceDescriptor,
    val deviceId: Int,
    val displayName: String,
    val vidPid: String,
    val hasPermission: Boolean,
)

data class DriveIsoEntry(
    val name: String,
    val sizeBytes: Long,
)

enum class DriveVentoyState {
    ReadyForFreshInstall,
    ExistingPartitionsNeedForce,
    VentoyUpdateAvailable,
    VentoyUpToDateRepairable,
    VentoyNewerVersion,
    VentoyUnknownVersion,
    UnsupportedBlockSize,
}

data class UsbDriveInspection(
    val diskSizeBytes: Long,
    val blockSize: Int,
    val selectedLun: Int,
    val availableLuns: List<VentoyLogicalUnit>,
    val mediaIdentity: VentoyMediaIdentity?,
    val ventoyDiskInfo: VentoyDiskInfo?,
    val hasAnyPartition: Boolean,
    val volumeInfo: ExFatVolumeInfo?,
    val isosOnDrive: List<DriveIsoEntry>,
    val themeStatus: CosmicThemeStatus,
    val driveState: DriveVentoyState,
    val bundledVentoyVersion: String,
    val filesystemReadNote: String? = null,
) {
    val isVentoyPrepared: Boolean get() = ventoyDiskInfo != null
    val canCopyIsosOrTheme: Boolean get() = ventoyDiskInfo != null && volumeInfo != null
}

data class SelectedIsoFile(
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
    val hasPersistedPermission: Boolean,
    val providerHint: String,
)

enum class UsbOperationType {
    Inspect,
    InstallVentoy,
    UpdateVentoy,
    RepairVentoy,
    ClearVentoy,
    TransferIsos,
    InstallBootTheme,
}

data class UsbInstallRequest(
    val partitionStyle: VentoyPartitionStyle = VentoyPartitionStyle.Mbr,
    val volumeLabel: String = "CosmicISO",
    val clusterSize: VentoyClusterSize = VentoyClusterSize.Automatic,
    val reservedSpaceBytes: Long = 0L,
    val secureBoot: Boolean = true,
    val forceInstall: Boolean = false,
    val smallUsbTransfers: Boolean = false,
    val installCosmicBootTheme: Boolean = true,
    val themeVariant: BootThemeVariant = BootThemeVariant.Standard,
)

data class ActiveOperationState(
    val type: UsbOperationType,
    val title: String,
    val stageDetail: String,
    val progressFraction: Float?, // null = indeterminate
    val processedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSecond: Long = 0L,
    val currentFileIndex: Int = 0,
    val totalFileCount: Int = 0,
    val currentFileName: String? = null,
    val cancellable: Boolean = false,
)

sealed interface OperationFeedback {
    data class Success(val title: String, val detail: String) : OperationFeedback
    data class Error(val title: String, val detail: String) : OperationFeedback
}

fun formatBytes(bytes: Long): String {
    if (bytes < 0L) return "Unknown size"
    val kib = 1024.0
    val mib = kib * 1024.0
    val gib = mib * 1024.0
    val tib = gib * 1024.0
    return when {
        bytes >= tib -> String.format(Locale.US, "%.2f TiB", bytes / tib)
        bytes >= gib -> String.format(Locale.US, "%.2f GiB", bytes / gib)
        bytes >= mib -> String.format(Locale.US, "%.1f MiB", bytes / mib)
        bytes >= kib -> String.format(Locale.US, "%.1f KiB", bytes / kib)
        else -> "$bytes B"
    }
}
