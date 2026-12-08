package com.example.cosmiciso.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.cosmiciso.data.AppThemeMode
import com.example.cosmiciso.data.CosmicPreferencesRepository
import com.example.cosmiciso.data.CosmicUserSettings
import com.example.cosmiciso.data.SafIsoPickerHelper
import com.example.cosmiciso.theme.BootThemeVariant
import com.example.cosmiciso.usb.ActiveOperationState
import com.example.cosmiciso.usb.ConnectedUsbDrive
import com.example.cosmiciso.usb.CosmicUsbEngine
import com.example.cosmiciso.usb.OperationFeedback
import com.example.cosmiciso.usb.SelectedIsoFile
import com.example.cosmiciso.usb.UsbDriveInspection
import com.example.cosmiciso.usb.UsbInstallRequest
import com.example.cosmiciso.usb.UsbOperationType
import com.example.cosmiciso.usb.formatBytes
import io.github.xntso.vendroid.utils.ktexts.rootCause
import io.github.xntso.vendroid.ventoy.VentoyClearMode
import io.github.xntso.vendroid.ventoy.VentoyPartitionStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

data class LicenseDocument(
    val title: String,
    val assetPath: String,
    val summary: String,
)

data class CosmicUiState(
    val connectedDrives: List<ConnectedUsbDrive> = emptyList(),
    val selectedDriveId: Int? = null,
    val inspection: UsbDriveInspection? = null,
    val isInspecting: Boolean = false,
    val inspectionError: String? = null,
    val activeOperation: ActiveOperationState? = null,
    val feedback: OperationFeedback? = null,
    val settings: CosmicUserSettings = CosmicUserSettings(),
    val pendingUsbPermissionDeviceId: Int? = null,
    val activeLicenseTitle: String? = null,
    val activeLicenseText: String? = null,
    val bundledVentoyVersion: String = BuildConfig.VENTOY_VERSION,
) {
    val selectedDrive: ConnectedUsbDrive?
        get() = connectedDrives.firstOrNull { it.deviceId == selectedDriveId }
            ?: connectedDrives.firstOrNull()

    val selectedIsoFiles: List<SelectedIsoFile>
        get() = settings.recentIsoFiles

    val totalSelectedIsoBytes: Long
        get() = selectedIsoFiles.sumOf { it.sizeBytes.coerceAtLeast(0L) }
}

class CosmicIsoViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val preferences = CosmicPreferencesRepository(appContext)
    private val usbEngine = CosmicUsbEngine(appContext)

    private val _uiState = MutableStateFlow(CosmicUiState())
    val uiState: StateFlow<CosmicUiState> = _uiState.asStateFlow()

    private val transferCancelFlag = AtomicBoolean(false)

    val licenseDocuments: List<LicenseDocument> = listOf(
        LicenseDocument(
            title = "CosmicISO Notice & Attributions",
            assetPath = "licenses/NOTICE.txt",
            summary = "Vendroid, EtchDroid, Ventoy, libusb, libaums, exfatprogs, XZ, and non-affiliation notice",
        ),
        LicenseDocument(
            title = "GNU General Public License v3.0",
            assetPath = "licenses/GPL-3.0.txt",
            summary = "Primary copyleft license governing CosmicISO and Vendroid",
        ),
        LicenseDocument(
            title = "Ventoy Upstream GPL-3.0",
            assetPath = "ventoy_licenses/COPYING",
            summary = "Ventoy bootloader and disk image payload license",
        ),
        LicenseDocument(
            title = "Ventoy Payload Manifest",
            assetPath = "ventoy_payload/payload.manifest",
            summary = "Bundled Ventoy ${BuildConfig.VENTOY_VERSION} SHA-256 verification digest",
        ),
    )

    init {
        viewModelScope.launch {
            preferences.settingsFlow.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
        refreshConnectedDrives(autoInspect = true)
    }

    fun refreshConnectedDrives(autoInspect: Boolean = false) {
        val drives = usbEngine.listConnectedDrives()
        val previousSelectedId = _uiState.value.selectedDriveId
        val nextSelected = drives.firstOrNull { it.deviceId == previousSelectedId } ?: drives.firstOrNull()
        val selectionChanged = nextSelected?.deviceId != previousSelectedId

        _uiState.update { state ->
            state.copy(
                connectedDrives = drives,
                selectedDriveId = nextSelected?.deviceId,
                inspection = if (nextSelected == null || selectionChanged) null else state.inspection,
                inspectionError = if (nextSelected == null) null else state.inspectionError,
            )
        }

        if (autoInspect && nextSelected != null && nextSelected.hasPermission) {
            inspectSelectedDrive()
        }
    }

    fun selectDrive(deviceId: Int) {
        val target = _uiState.value.connectedDrives.firstOrNull { it.deviceId == deviceId } ?: return
        _uiState.update {
            it.copy(
                selectedDriveId = target.deviceId,
                inspection = null,
                inspectionError = null,
            )
        }
        if (target.hasPermission) {
            inspectSelectedDrive()
        }
    }

    fun onUsbDeviceDetached(deviceId: Int) {
        val wasActive = _uiState.value.selectedDriveId == deviceId
        if (wasActive && _uiState.value.activeOperation != null) {
            transferCancelFlag.set(true)
        }
        refreshConnectedDrives(autoInspect = false)
        if (wasActive && _uiState.value.activeOperation != null) {
            _uiState.update {
                it.copy(
                    feedback = OperationFeedback.Error(
                        title = "USB Drive Disconnected",
                        detail = "The USB drive was removed during an operation. Reconnect and inspect the drive before retrying.",
                    ),
                )
            }
        }
    }

    fun onUsbPermissionResult(deviceId: Int, granted: Boolean) {
        _uiState.update { it.copy(pendingUsbPermissionDeviceId = null) }
        refreshConnectedDrives(autoInspect = false)
        if (granted) {
            selectDrive(deviceId)
        } else {
            _uiState.update {
                it.copy(
                    inspectionError = "USB permission was denied. Grant USB access to inspect or manage this drive.",
                )
            }
        }
    }

    fun markUsbPermissionRequested(deviceId: Int) {
        _uiState.update { it.copy(pendingUsbPermissionDeviceId = deviceId) }
    }

    fun inspectSelectedDrive(requestedLun: Int? = null) {
        val drive = _uiState.value.selectedDrive ?: return
        if (!drive.hasPermission) {
            _uiState.update {
                it.copy(inspectionError = "USB permission is required before inspecting ${drive.displayName}.")
            }
            return
        }
        if (_uiState.value.activeOperation != null) return

        viewModelScope.launch {
            _uiState.update { it.copy(isInspecting = true, inspectionError = null) }
            try {
                val result = usbEngine.inspectDrive(
                    descriptor = drive.descriptor,
                    requestedLun = requestedLun,
                    smallUsbTransfers = _uiState.value.settings.smallUsbTransfers,
                )
                _uiState.update {
                    it.copy(
                        inspection = result,
                        isInspecting = false,
                        inspectionError = null,
                    )
                }
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                _uiState.update {
                    it.copy(
                        isInspecting = false,
                        inspectionError = describeError(error),
                    )
                }
            }
        }
    }

    fun addSelectedIsoUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                SafIsoPickerHelper.resolveSelectedUris(appContext, uris)
            }
            if (resolved.isEmpty()) return@launch

            val existing = _uiState.value.selectedIsoFiles
            val byUri = LinkedHashMap<String, SelectedIsoFile>()
            resolved.forEach { byUri[it.uriString] = it }
            existing.forEach { if (!byUri.containsKey(it.uriString)) byUri[it.uriString] = it }
            val merged = byUri.values.toList()
            preferences.saveRecentIsoFiles(merged)
        }
    }

    fun removeSelectedIso(uriString: String) {
        viewModelScope.launch {
            val updated = _uiState.value.selectedIsoFiles.filterNot { it.uriString == uriString }
            preferences.saveRecentIsoFiles(updated)
        }
    }

    fun clearSelectedIsos() {
        viewModelScope.launch {
            preferences.saveRecentIsoFiles(emptyList())
        }
    }

    fun cancelActiveOperation() {
        if (_uiState.value.activeOperation?.cancellable == true) {
            transferCancelFlag.set(true)
        }
    }

    fun transferSelectedIsos() {
        val state = _uiState.value
        val drive = state.selectedDrive ?: return
        val inspection = state.inspection ?: return
        val files = state.selectedIsoFiles
        if (files.isEmpty() || state.activeOperation != null) return

        transferCancelFlag.set(false)
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    feedback = null,
                    activeOperation = ActiveOperationState(
                        type = UsbOperationType.TransferIsos,
                        title = "Preparing ISO Transfer",
                        stageDetail = "Checking exFAT free space on ${drive.displayName}...",
                        progressFraction = null,
                        totalFileCount = files.size,
                        cancellable = true,
                    ),
                )
            }
            try {
                val count = usbEngine.transferIsoFiles(
                    descriptor = drive.descriptor,
                    lun = inspection.selectedLun,
                    isoFiles = files,
                    smallUsbTransfers = state.settings.smallUsbTransfers,
                    isCancelled = { transferCancelFlag.get() },
                    onProgress = { progress ->
                        _uiState.update { it.copy(activeOperation = progress) }
                    },
                )
                val totalBytes = files.sumOf { it.sizeBytes.coerceAtLeast(0L) }
                _uiState.update {
                    it.copy(
                        activeOperation = null,
                        feedback = OperationFeedback.Success(
                            title = "ISO Transfer Verified",
                            detail = "Copied and verified $count ISO file${if (count == 1) "" else "s"} (${formatBytes(totalBytes)}) to ${drive.displayName}.",
                        ),
                    )
                }
                inspectSelectedDrive(inspection.selectedLun)
            } catch (cancelled: CancellationException) {
                _uiState.update {
                    it.copy(
                        activeOperation = null,
                        feedback = OperationFeedback.Error(
                            title = "Transfer Cancelled",
                            detail = cancelled.message ?: "ISO copy was cancelled and incomplete clusters were rolled back.",
                        ),
                    )
                }
                inspectSelectedDrive(inspection.selectedLun)
            } catch (error: Throwable) {
                _uiState.update {
                    it.copy(
                        activeOperation = null,
                        feedback = OperationFeedback.Error(
                            title = "ISO Transfer Failed",
                            detail = describeError(error),
                        ),
                    )
                }
                inspectSelectedDrive(inspection.selectedLun)
            }
        }
    }

    fun installVentoy(request: UsbInstallRequest) {
        val state = _uiState.value
        val drive = state.selectedDrive ?: return
        val inspection = state.inspection ?: return
        if (state.activeOperation != null) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    feedback = null,
                    activeOperation = ActiveOperationState(
                        type = UsbOperationType.InstallVentoy,
                        title = "Installing Ventoy ${state.bundledVentoyVersion}",
                        stageDetail = "Verifying media identity and payload checksums...",
                        progressFraction = 0.02f,
                        cancellable = false,
                    ),
                )
            }
            try {
                val themeResult = usbEngine.installVentoy(
                    descriptor = drive.descriptor,
                    lun = inspection.selectedLun,
                    expectedIdentity = inspection.mediaIdentity,
                    request = request,
                    onProgress = { progress ->
                        _uiState.update { it.copy(activeOperation = progress) }
                    },
                )
                val themeSuffix = if (themeResult != null) {
                    " CosmicISO PC boot theme (${themeResult.filesWritten} assets) installed and verified."
                } else {
                    ""
                }
                _uiState.update {
                    it.copy(
                        activeOperation = null,
                        feedback = OperationFeedback.Success(
                            title = "Ventoy Ready",
                            detail = "Ventoy ${state.bundledVentoyVersion} (${request.partitionStyle.name.uppercase()}) installed on ${drive.displayName}.$themeSuffix",
                        ),
                    )
                }
                inspectSelectedDrive(inspection.selectedLun)
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                _uiState.update {
                    it.copy(
                        activeOperation = null,
                        feedback = OperationFeedback.Error(
                            title = "Installation Failed",
                            detail = describeError(error),
                        ),
                    )
                }
                inspectSelectedDrive(inspection.selectedLun)
            }
        }
    }

    fun updateOrRepairVentoy(isRepair: Boolean) {
        val state = _uiState.value
        val drive = state.selectedDrive ?: return
        val inspection = state.inspection ?: return
        if (state.activeOperation != null) return

        val opType = if (isRepair) UsbOperationType.RepairVentoy else UsbOperationType.UpdateVentoy
        val actionWord = if (isRepair) "Repairing" else "Updating"

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    feedback = null,
                    activeOperation = ActiveOperationState(
                        type = opType,
                        title = "$actionWord Ventoy ${state.bundledVentoyVersion}",
                        stageDetail = "Preserving existing data partition and ISO files...",
                        progressFraction = 0.05f,
                        cancellable = false,
                    ),
                )
            }
            try {
                usbEngine.updateOrRepairVentoy(
                    descriptor = drive.descriptor,
                    lun = inspection.selectedLun,
                    expectedIdentity = inspection.mediaIdentity,
                    isRepair = isRepair,
                    smallUsbTransfers = state.settings.smallUsbTransfers,
                    onProgress = { progress ->
                        _uiState.update { it.copy(activeOperation = progress) }
                    },
                )
                _uiState.update {
                    it.copy(
                        activeOperation = null,
                        feedback = OperationFeedback.Success(
                            title = if (isRepair) "Ventoy Repaired" else "Ventoy Updated",
                            detail = "${drive.displayName} now runs Ventoy ${state.bundledVentoyVersion}. Your ISO data partition was preserved.",
                        ),
                    )
                }
                inspectSelectedDrive(inspection.selectedLun)
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                _uiState.update {
                    it.copy(
                        activeOperation = null,
                        feedback = OperationFeedback.Error(
                            title = if (isRepair) "Repair Failed" else "Update Failed",
                            detail = describeError(error),
                        ),
                    )
                }
            }
        }
    }

    fun clearVentoy(mode: VentoyClearMode, volumeLabel: String) {
        val state = _uiState.value
        val drive = state.selectedDrive ?: return
        val inspection = state.inspection ?: return
        if (state.activeOperation != null) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    feedback = null,
                    activeOperation = ActiveOperationState(
                        type = UsbOperationType.ClearVentoy,
                        title = "Clearing Ventoy",
                        stageDetail = "Erasing Ventoy boot structures...",
                        progressFraction = 0.08f,
                        cancellable = false,
                    ),
                )
            }
            try {
                usbEngine.clearVentoy(
                    descriptor = drive.descriptor,
                    lun = inspection.selectedLun,
                    expectedIdentity = inspection.mediaIdentity,
                    mode = mode,
                    volumeLabel = volumeLabel,
                    smallUsbTransfers = state.settings.smallUsbTransfers,
                    onProgress = { progress ->
                        _uiState.update { it.copy(activeOperation = progress) }
                    },
                )
                _uiState.update {
                    it.copy(
                        activeOperation = null,
                        feedback = OperationFeedback.Success(
                            title = "Ventoy Removed",
                            detail = when (mode) {
                                VentoyClearMode.FullDriveExFat ->
                                    "${drive.displayName} was cleared and reformatted as a single exFAT volume."
                                VentoyClearMode.Unallocated ->
                                    "Partition tables and Ventoy boot data were wiped on ${drive.displayName}."
                            },
                        ),
                    )
                }
                inspectSelectedDrive(inspection.selectedLun)
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                _uiState.update {
                    it.copy(
                        activeOperation = null,
                        feedback = OperationFeedback.Error(
                            title = "Clear Failed",
                            detail = describeError(error),
                        ),
                    )
                }
            }
        }
    }

    fun installCosmicBootTheme(variant: BootThemeVariant = _uiState.value.settings.bootThemeVariant) {
        val state = _uiState.value
        val drive = state.selectedDrive ?: return
        val inspection = state.inspection ?: return
        if (state.activeOperation != null) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    feedback = null,
                    activeOperation = ActiveOperationState(
                        type = UsbOperationType.InstallBootTheme,
                        title = "Installing CosmicISO Boot Theme",
                        stageDetail = "Preparing /ventoy/themes/cosmiciso/...",
                        progressFraction = 0.05f,
                        cancellable = false,
                    ),
                )
            }
            try {
                val result = usbEngine.installCosmicBootTheme(
                    descriptor = drive.descriptor,
                    lun = inspection.selectedLun,
                    variant = variant,
                    smallUsbTransfers = state.settings.smallUsbTransfers,
                    onProgress = { progress ->
                        _uiState.update { it.copy(activeOperation = progress) }
                    },
                )
                val mergeNote = if (result.preservedConfigKeys.isNotEmpty()) {
                    " Preserved existing /ventoy/ventoy.json keys: ${result.preservedConfigKeys.joinToString(", ")}."
                } else {
                    " Configured /ventoy/ventoy.json for BIOS & UEFI."
                }
                _uiState.update {
                    it.copy(
                        activeOperation = null,
                        feedback = OperationFeedback.Success(
                            title = "CosmicISO Boot Theme Installed",
                            detail = "Installed ${result.filesWritten} assets (${formatBytes(result.totalBytesWritten)}) to ${result.variant.themeFilePath}.$mergeNote",
                        ),
                    )
                }
                inspectSelectedDrive(inspection.selectedLun)
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                _uiState.update {
                    it.copy(
                        activeOperation = null,
                        feedback = OperationFeedback.Error(
                            title = "Boot Theme Installation Failed",
                            detail = describeError(error),
                        ),
                    )
                }
            }
        }
    }

    fun dismissFeedback() {
        _uiState.update { it.copy(feedback = null) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setDefaultPartitionStyle(style: VentoyPartitionStyle) {
        viewModelScope.launch { preferences.setDefaultPartitionStyle(style) }
    }

    fun setDefaultVolumeLabel(label: String) {
        viewModelScope.launch { preferences.setDefaultVolumeLabel(label) }
    }

    fun setSmallUsbTransfers(enabled: Boolean) {
        viewModelScope.launch { preferences.setSmallUsbTransfers(enabled) }
    }

    fun setAutoInstallBootTheme(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoInstallBootTheme(enabled) }
    }

    fun setBootThemeVariant(variant: BootThemeVariant) {
        viewModelScope.launch { preferences.setBootThemeVariant(variant) }
    }

    fun openLicenseDocument(doc: LicenseDocument) {
        viewModelScope.launch {
            val content = withContext(Dispatchers.IO) {
                runCatching {
                    appContext.assets.open(doc.assetPath).bufferedReader().use { it.readText() }
                }.getOrElse { error ->
                    "Unable to load ${doc.assetPath}: ${error.message}"
                }
            }
            _uiState.update {
                it.copy(
                    activeLicenseTitle = doc.title,
                    activeLicenseText = content,
                )
            }
        }
    }

    fun closeLicenseDocument() {
        _uiState.update { it.copy(activeLicenseTitle = null, activeLicenseText = null) }
    }

    private fun describeError(error: Throwable): String {
        val root = error.rootCause
        return root.message?.takeIf { it.isNotBlank() }
            ?: error.message?.takeIf { it.isNotBlank() }
            ?: error::class.java.simpleName
    }
}
