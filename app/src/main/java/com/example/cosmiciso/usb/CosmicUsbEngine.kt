package com.example.cosmiciso.usb

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.PowerManager
import android.os.SystemClock
import com.example.BuildConfig
import com.example.cosmiciso.filesystem.ExFatFileSystem
import com.example.cosmiciso.filesystem.ExFatVolumeInfo
import com.example.cosmiciso.filesystem.InsufficientExFatSpaceException
import com.example.cosmiciso.theme.AndroidThemeAssetSource
import com.example.cosmiciso.theme.BootThemeVariant
import com.example.cosmiciso.theme.CosmicThemeInstaller
import com.example.cosmiciso.theme.CosmicThemeStatus
import com.example.cosmiciso.theme.ThemeInstallResult
import io.github.xntso.vendroid.massstorage.UsbMassStorageDeviceDescriptor
import io.github.xntso.vendroid.massstorage.VendroidUsbMassStorageDevice
import io.github.xntso.vendroid.massstorage.VendroidUsbMassStorageDevice.Companion.massStorageDevices
import io.github.xntso.vendroid.massstorage.setUpLibUSB
import io.github.xntso.vendroid.utils.exception.NoMediaInsertedException
import io.github.xntso.vendroid.ventoy.BlockDeviceRawBlockDevice
import io.github.xntso.vendroid.ventoy.SMALL_USB_TRANSFER_BYTES
import io.github.xntso.vendroid.ventoy.VentoyCleaner
import io.github.xntso.vendroid.ventoy.VentoyClearMode
import io.github.xntso.vendroid.ventoy.VentoyClearOptions
import io.github.xntso.vendroid.ventoy.VentoyDiskLayout
import io.github.xntso.vendroid.ventoy.VentoyDiskScanner
import io.github.xntso.vendroid.ventoy.VentoyInstallOptions
import io.github.xntso.vendroid.ventoy.VentoyInstallStage
import io.github.xntso.vendroid.ventoy.VentoyInstaller
import io.github.xntso.vendroid.ventoy.VentoyLogicalUnit
import io.github.xntso.vendroid.ventoy.VentoyMediaIdentity
import io.github.xntso.vendroid.ventoy.VentoyPartitionStyle
import io.github.xntso.vendroid.ventoy.VentoyPayload
import io.github.xntso.vendroid.ventoy.VentoyVersion
import io.github.xntso.vendroid.ventoy.VentoyVersionRelation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Orchestrates all real USB mass-storage operations for CosmicISO using Vendroid's tested
 * SCSI/libaums/Ventoy engine plus CosmicISO's exFAT filesystem and GRUB theme installer.
 *
 * Strictly validates that every target is an external USB Mass Storage device and never touches
 * internal phone storage.
 */
class CosmicUsbEngine(
    private val context: Context,
) {
    private val usbManager: UsbManager by lazy {
        context.getSystemService(Context.USB_SERVICE) as UsbManager
    }

    init {
        setUpLibUSB()
    }

    fun listConnectedDrives(): List<ConnectedUsbDrive> {
        val deviceMap: Map<String, UsbDevice> = try {
            usbManager.deviceList
        } catch (_: Exception) {
            emptyMap()
        }
        return deviceMap.values
            .filter { device ->
                (0 until device.interfaceCount).any { idx ->
                    device.getInterface(idx).interfaceClass == UsbConstants.USB_CLASS_MASS_STORAGE
                }
            }
            .flatMap { device ->
                val granted = usbManager.hasPermission(device)
                device.massStorageDevices.map { descriptor ->
                    ConnectedUsbDrive(
                        descriptor = descriptor,
                        deviceId = device.deviceId,
                        displayName = descriptor.name,
                        vidPid = descriptor.vidpid,
                        hasPermission = granted,
                    )
                }
            }
            .sortedBy { it.displayName.lowercase() }
    }

    fun hasPermission(descriptor: UsbMassStorageDeviceDescriptor): Boolean =
        runCatching { usbManager.hasPermission(descriptor.usbDevice) }.getOrDefault(false)

    suspend fun inspectDrive(
        descriptor: UsbMassStorageDeviceDescriptor,
        requestedLun: Int? = null,
        smallUsbTransfers: Boolean = false,
    ): UsbDriveInspection = withContext(Dispatchers.IO) {
        withOpenedLun(descriptor, requestedLun, smallUsbTransfers) { opened ->
            val rawDevice = opened.rawDevice
            val scanner = VentoyDiskScanner()
            val bundledVersion = BuildConfig.VENTOY_VERSION

            if (rawDevice.blockSize != VentoyDiskLayout.SECTOR_SIZE) {
                return@withOpenedLun UsbDriveInspection(
                    diskSizeBytes = rawDevice.sizeBytes,
                    blockSize = rawDevice.blockSize,
                    selectedLun = opened.lun,
                    availableLuns = opened.availableLuns,
                    mediaIdentity = null,
                    ventoyDiskInfo = null,
                    hasAnyPartition = false,
                    volumeInfo = null,
                    isosOnDrive = emptyList(),
                    themeStatus = CosmicThemeStatus.NotInstalled,
                    driveState = DriveVentoyState.UnsupportedBlockSize,
                    bundledVentoyVersion = bundledVersion,
                    filesystemReadNote = "Only 512-byte logical sector USB drives are supported (found ${rawDevice.blockSize} bytes).",
                )
            }

            val mediaIdentity = runCatching {
                VentoyMediaIdentity.capture(rawDevice, opened.lun)
            }.getOrNull()

            val diskInfo = scanner.scan(rawDevice)
            val hasAnyPartition = if (diskInfo != null) true else scanner.hasAnyPartition(rawDevice)

            var volumeInfo: ExFatVolumeInfo? = null
            var isosOnDrive: List<DriveIsoEntry> = emptyList()
            var themeStatus = CosmicThemeStatus.NotInstalled
            var fsNote: String? = null

            if (diskInfo != null) {
                runCatching {
                    val exFat = ExFatFileSystem(
                        device = rawDevice,
                        partitionStartSector = diskInfo.partition1StartSector,
                        partitionSectorCount = diskInfo.partition1EndSector - diskInfo.partition1StartSector + 1,
                    )
                    volumeInfo = exFat.readVolumeInfo()
                    isosOnDrive = exFat.listDirectory("/")
                        .filter { entry -> !entry.isDirectory && isBootableImageName(entry.name) }
                        .map { DriveIsoEntry(it.name, it.sizeBytes) }
                        .sortedBy { it.name.lowercase() }
                    val themeInstaller = CosmicThemeInstaller(AndroidThemeAssetSource(context.assets))
                    themeStatus = themeInstaller.inspect(exFat)
                }.onFailure { error ->
                    fsNote = error.message ?: "Partition 1 is not exFAT; ISO copy and theme install require an exFAT data partition."
                }
            }

            val driveState = when {
                diskInfo == null && !hasAnyPartition -> DriveVentoyState.ReadyForFreshInstall
                diskInfo == null && hasAnyPartition -> DriveVentoyState.ExistingPartitionsNeedForce
                else -> {
                    val info = diskInfo!!
                    val relation = VentoyVersion.compare(info.installedVersion, bundledVersion)
                    val canRepairGpt = info.partitionStyle == VentoyPartitionStyle.Gpt && info.needsRepair
                    when (relation) {
                        VentoyVersionRelation.Older -> DriveVentoyState.VentoyUpdateAvailable
                        VentoyVersionRelation.Same -> DriveVentoyState.VentoyUpToDateRepairable
                        VentoyVersionRelation.Newer -> if (canRepairGpt) {
                            DriveVentoyState.VentoyUpToDateRepairable
                        } else {
                            DriveVentoyState.VentoyNewerVersion
                        }
                        VentoyVersionRelation.Unknown -> if (canRepairGpt) {
                            DriveVentoyState.VentoyUpToDateRepairable
                        } else {
                            DriveVentoyState.VentoyUnknownVersion
                        }
                    }
                }
            }

            UsbDriveInspection(
                diskSizeBytes = rawDevice.sizeBytes,
                blockSize = rawDevice.blockSize,
                selectedLun = opened.lun,
                availableLuns = opened.availableLuns,
                mediaIdentity = mediaIdentity,
                ventoyDiskInfo = diskInfo,
                hasAnyPartition = hasAnyPartition,
                volumeInfo = volumeInfo,
                isosOnDrive = isosOnDrive,
                themeStatus = themeStatus,
                driveState = driveState,
                bundledVentoyVersion = bundledVersion,
                filesystemReadNote = fsNote,
            )
        }
    }

    suspend fun installVentoy(
        descriptor: UsbMassStorageDeviceDescriptor,
        lun: Int,
        expectedIdentity: VentoyMediaIdentity?,
        request: UsbInstallRequest,
        onProgress: (ActiveOperationState) -> Unit,
    ): ThemeInstallResult? = withContext(Dispatchers.IO) {
        withWakeLock("CosmicISO::VentoyInstall") {
            withOpenedLun(descriptor, lun, request.smallUsbTransfers) { opened ->
                expectedIdentity?.verifyMatches(opened.rawDevice, opened.lun)

                val payload = VentoyPayload.fromAssets(context.assets)
                val installer = VentoyInstaller(
                    payload = payload,
                    scratchDir = context.cacheDir,
                )
                val options = VentoyInstallOptions(
                    forceInstall = request.forceInstall,
                    label = request.volumeLabel.trim().ifEmpty { "CosmicISO" }.take(11),
                    partitionStyle = request.partitionStyle,
                    secureBoot = request.secureBoot,
                    reservedSpaceBytes = request.reservedSpaceBytes,
                    clusterSize = request.clusterSize,
                )
                val plan = installer.install(opened.rawDevice, options) { progress ->
                    val fraction = stageFraction(progress.stage, progress.processedBytes, progress.totalBytes)
                    onProgress(
                        ActiveOperationState(
                            type = UsbOperationType.InstallVentoy,
                            title = "Installing Ventoy ${payload.version}",
                            stageDetail = stageLabel(progress.stage),
                            progressFraction = fraction,
                            processedBytes = progress.processedBytes,
                            totalBytes = progress.totalBytes,
                            cancellable = false,
                        ),
                    )
                }

                if (request.installCosmicBootTheme) {
                    val exFat = ExFatFileSystem(
                        device = opened.rawDevice,
                        partitionStartSector = plan.partition1StartSector,
                        partitionSectorCount = plan.partition1SectorCount,
                    )
                    val themeInstaller = CosmicThemeInstaller(AndroidThemeAssetSource(context.assets))
                    themeInstaller.install(exFat, request.themeVariant) { done, total, current ->
                        onProgress(
                            ActiveOperationState(
                                type = UsbOperationType.InstallVentoy,
                                title = "Installing CosmicISO Boot Theme",
                                stageDetail = "Writing $current ($done/$total)",
                                progressFraction = if (total > 0) done.toFloat() / total else null,
                                cancellable = false,
                            ),
                        )
                    }
                } else {
                    null
                }
            }
        }
    }

    suspend fun updateOrRepairVentoy(
        descriptor: UsbMassStorageDeviceDescriptor,
        lun: Int,
        expectedIdentity: VentoyMediaIdentity?,
        isRepair: Boolean,
        smallUsbTransfers: Boolean,
        onProgress: (ActiveOperationState) -> Unit,
    ) = withContext(Dispatchers.IO) {
        withWakeLock("CosmicISO::VentoyUpdate") {
            withOpenedLun(descriptor, lun, smallUsbTransfers) { opened ->
                expectedIdentity?.verifyMatches(opened.rawDevice, opened.lun)

                val payload = VentoyPayload.fromAssets(context.assets)
                val installer = VentoyInstaller(
                    payload = payload,
                    scratchDir = context.cacheDir,
                )
                val opType = if (isRepair) UsbOperationType.RepairVentoy else UsbOperationType.UpdateVentoy
                val title = if (isRepair) "Repairing Ventoy ${payload.version}" else "Updating to Ventoy ${payload.version}"
                installer.upgrade(opened.rawDevice) { progress ->
                    onProgress(
                        ActiveOperationState(
                            type = opType,
                            title = title,
                            stageDetail = stageLabel(progress.stage),
                            progressFraction = stageFraction(progress.stage, progress.processedBytes, progress.totalBytes),
                            processedBytes = progress.processedBytes,
                            totalBytes = progress.totalBytes,
                            cancellable = false,
                        ),
                    )
                }
            }
        }
    }

    suspend fun clearVentoy(
        descriptor: UsbMassStorageDeviceDescriptor,
        lun: Int,
        expectedIdentity: VentoyMediaIdentity?,
        mode: VentoyClearMode,
        volumeLabel: String,
        smallUsbTransfers: Boolean,
        onProgress: (ActiveOperationState) -> Unit,
    ) = withContext(Dispatchers.IO) {
        withWakeLock("CosmicISO::VentoyClear") {
            withOpenedLun(descriptor, lun, smallUsbTransfers) { opened ->
                expectedIdentity?.verifyMatches(opened.rawDevice, opened.lun)

                val cleaner = VentoyCleaner()
                val options = VentoyClearOptions(
                    mode = mode,
                    label = volumeLabel.trim().ifEmpty { "USB" }.take(11),
                    allowLargeDrives = true,
                )
                cleaner.clear(opened.rawDevice, options) { progress ->
                    onProgress(
                        ActiveOperationState(
                            type = UsbOperationType.ClearVentoy,
                            title = "Clearing Ventoy",
                            stageDetail = stageLabel(progress.stage),
                            progressFraction = stageFraction(progress.stage, progress.processedBytes, progress.totalBytes),
                            processedBytes = progress.processedBytes,
                            totalBytes = progress.totalBytes,
                            cancellable = false,
                        ),
                    )
                }
            }
        }
    }

    suspend fun installCosmicBootTheme(
        descriptor: UsbMassStorageDeviceDescriptor,
        lun: Int,
        variant: BootThemeVariant,
        smallUsbTransfers: Boolean,
        onProgress: (ActiveOperationState) -> Unit,
    ): ThemeInstallResult = withContext(Dispatchers.IO) {
        withWakeLock("CosmicISO::ThemeInstall") {
            withOpenedLun(descriptor, lun, smallUsbTransfers) { opened ->
                val diskInfo = VentoyDiskScanner().scan(opened.rawDevice)
                    ?: throw IllegalStateException("This USB drive does not have a recognized Ventoy installation.")
                val exFat = ExFatFileSystem(
                    device = opened.rawDevice,
                    partitionStartSector = diskInfo.partition1StartSector,
                    partitionSectorCount = diskInfo.partition1EndSector - diskInfo.partition1StartSector + 1,
                )
                val themeInstaller = CosmicThemeInstaller(AndroidThemeAssetSource(context.assets))
                themeInstaller.install(exFat, variant) { done, total, current ->
                    onProgress(
                        ActiveOperationState(
                            type = UsbOperationType.InstallBootTheme,
                            title = "Installing CosmicISO Boot Theme",
                            stageDetail = "Writing $current ($done/$total)",
                            progressFraction = if (total > 0) done.toFloat() / total else null,
                            cancellable = false,
                        ),
                    )
                }
            }
        }
    }

    /**
     * Copies multiple SAF-selected ISO images onto the prepared Ventoy USB drive's exFAT data
     * partition with real streaming byte progress, free-space checking, speed calculation,
     * cancellation rollback, and read-back metadata verification.
     */
    suspend fun transferIsoFiles(
        descriptor: UsbMassStorageDeviceDescriptor,
        lun: Int,
        isoFiles: List<SelectedIsoFile>,
        smallUsbTransfers: Boolean,
        isCancelled: () -> Boolean,
        onProgress: (ActiveOperationState) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        require(isoFiles.isNotEmpty()) { "Select at least one ISO file to transfer." }
        withWakeLock("CosmicISO::IsoTransfer") {
            withOpenedLun(descriptor, lun, smallUsbTransfers) { opened ->
                val diskInfo = VentoyDiskScanner().scan(opened.rawDevice)
                    ?: throw IllegalStateException("Target USB drive is not prepared with Ventoy. Install Ventoy first.")

                val exFat = ExFatFileSystem(
                    device = opened.rawDevice,
                    partitionStartSector = diskInfo.partition1StartSector,
                    partitionSectorCount = diskInfo.partition1EndSector - diskInfo.partition1StartSector + 1,
                )

                val totalBytesAll = isoFiles.sumOf { it.sizeBytes.coerceAtLeast(0L) }
                val volumeInfo = exFat.readVolumeInfo()
                if (totalBytesAll > volumeInfo.freeBytes) {
                    throw InsufficientExFatSpaceException(
                        requiredBytes = totalBytesAll,
                        availableBytes = volumeInfo.freeBytes,
                    )
                }

                var completedBytesBeforeCurrent = 0L
                val transferStartMs = SystemClock.elapsedRealtime()
                var transferredCount = 0

                isoFiles.forEachIndexed { index, iso ->
                    if (isCancelled()) throw CancellationException("ISO transfer cancelled.")

                    val uri = Uri.parse(iso.uriString)
                    val safeName = sanitizeTargetFileName(iso.displayName)
                    val resolvedSize = resolveActualSize(uri, iso.sizeBytes)
                    if (resolvedSize <= 0L) {
                        throw IOException("Cannot transfer '${iso.displayName}': file size is unknown or empty.")
                    }

                    val input = context.contentResolver.openInputStream(uri)
                        ?: throw IOException("Unable to open '${iso.displayName}'. Re-select the file from your device.")

                    input.use { stream ->
                        var lastEmitMs = 0L
                        exFat.writeFile(
                            path = "/$safeName",
                            sizeBytes = resolvedSize,
                            input = stream,
                            onProgress = { writtenThisFile, _ ->
                                val now = SystemClock.elapsedRealtime()
                                val totalProcessed = completedBytesBeforeCurrent + writtenThisFile
                                if (now - lastEmitMs >= 200L || writtenThisFile == resolvedSize) {
                                    lastEmitMs = now
                                    val elapsedSec = ((now - transferStartMs).coerceAtLeast(1L)) / 1000.0
                                    val speed = (totalProcessed / elapsedSec).toLong()
                                    val fraction = if (totalBytesAll > 0L) {
                                        (totalProcessed.toFloat() / totalBytesAll.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        null
                                    }
                                    onProgress(
                                        ActiveOperationState(
                                            type = UsbOperationType.TransferIsos,
                                            title = "Copying ISO Files (${index + 1}/${isoFiles.size})",
                                            stageDetail = safeName,
                                            progressFraction = fraction,
                                            processedBytes = totalProcessed,
                                            totalBytes = totalBytesAll,
                                            speedBytesPerSecond = speed,
                                            currentFileIndex = index + 1,
                                            totalFileCount = isoFiles.size,
                                            currentFileName = safeName,
                                            cancellable = true,
                                        ),
                                    )
                                }
                            },
                            isCancelled = isCancelled,
                        )
                    }

                    // Verify directory entry persisted with exact byte size
                    val verifiedEntry = exFat.findEntry("/$safeName")
                    if (verifiedEntry == null || verifiedEntry.sizeBytes != resolvedSize) {
                        throw IOException(
                            "Verification failed for '$safeName': file entry did not match expected size ($resolvedSize bytes).",
                        )
                    }

                    completedBytesBeforeCurrent += resolvedSize
                    transferredCount++
                }
                transferredCount
            }
        }
    }

    private fun resolveActualSize(uri: Uri, fallbackSize: Long): Long {
        if (fallbackSize > 0L) return fallbackSize
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        }.getOrDefault(-1L)
    }

    private fun sanitizeTargetFileName(rawName: String): String {
        val cleaned = rawName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("""["*:<>?|]"""), "_")
            .trim()
        return cleaned.ifEmpty { "image_${System.currentTimeMillis()}.iso" }.take(240)
    }

    private data class OpenedLun(
        val lun: Int,
        val availableLuns: List<VentoyLogicalUnit>,
        val rawDevice: BlockDeviceRawBlockDevice,
    )

    private inline fun <T> withOpenedLun(
        descriptor: UsbMassStorageDeviceDescriptor,
        requestedLun: Int?,
        smallUsbTransfers: Boolean,
        block: (OpenedLun) -> T,
    ): T {
        val massStorageDevice: VendroidUsbMassStorageDevice = descriptor.buildDevice(usbManager)
        massStorageDevice.init()
        try {
            val drivers = massStorageDevice.blockDevices
            if (drivers.isEmpty()) {
                throw NoMediaInsertedException()
            }
            val availableLuns = drivers.entries
                .sortedBy { it.key }
                .map { (lunIndex, driver) ->
                    VentoyLogicalUnit(
                        lun = lunIndex,
                        sizeBytes = driver.blocks * driver.blockSize.toLong(),
                        blockSize = driver.blockSize,
                    )
                }
            val selectedLun = when {
                requestedLun != null && drivers.containsKey(requestedLun) -> requestedLun
                else -> availableLuns.first().lun
            }
            val driver = drivers[selectedLun] ?: throw NoMediaInsertedException()
            val rawDevice = BlockDeviceRawBlockDevice(
                driver = driver,
                maxTransferBytes = if (smallUsbTransfers) SMALL_USB_TRANSFER_BYTES else null,
            )
            return block(OpenedLun(selectedLun, availableLuns, rawDevice))
        } finally {
            runCatching { massStorageDevice.close() }
        }
    }

    private inline fun <T> withWakeLock(tag: String, block: () -> T): T {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = runCatching {
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, tag)?.apply {
                acquire(30 * 60 * 1000L)
            }
        }.getOrNull()
        return try {
            block()
        } finally {
            runCatching {
                if (wakeLock != null && wakeLock.isHeld) {
                    wakeLock.release()
                }
            }
        }
    }

    private fun stageLabel(stage: VentoyInstallStage): String = when (stage) {
        VentoyInstallStage.ValidatingPayload -> "Validating SHA-256 Ventoy payload..."
        VentoyInstallStage.Partitioning -> "Writing partition table..."
        VentoyInstallStage.WritingBootloader -> "Writing GRUB bootloader..."
        VentoyInstallStage.WritingVentoyPayload -> "Writing VTOYEFI system partition..."
        VentoyInstallStage.FormattingExFat -> "Formatting exFAT data partition..."
        VentoyInstallStage.Verifying -> "Flushing cache & verifying readback..."
        VentoyInstallStage.Complete -> "Verified and complete"
    }

    private fun stageFraction(stage: VentoyInstallStage, processed: Long, total: Long): Float {
        val intra = if (total > 0L) (processed.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
        return when (stage) {
            VentoyInstallStage.ValidatingPayload -> 0.05f
            VentoyInstallStage.Partitioning -> 0.12f + intra * 0.08f
            VentoyInstallStage.WritingBootloader -> 0.20f + intra * 0.12f
            VentoyInstallStage.WritingVentoyPayload -> 0.32f + intra * 0.30f
            VentoyInstallStage.FormattingExFat -> 0.62f + intra * 0.18f
            VentoyInstallStage.Verifying -> 0.80f + intra * 0.19f
            VentoyInstallStage.Complete -> 1.0f
        }
    }

    private fun isBootableImageName(name: String): Boolean {
        val lower = name.lowercase()
        return BOOTABLE_EXTENSIONS.any { lower.endsWith(it) }
    }

    companion object {
        private val BOOTABLE_EXTENSIONS = listOf(".iso", ".img", ".wim", ".vhd", ".vhdx", ".efi")
    }
}
