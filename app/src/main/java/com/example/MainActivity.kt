package com.example

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.cosmiciso.data.AppThemeMode
import com.example.cosmiciso.ui.CosmicIsoViewModel
import com.example.cosmiciso.ui.screens.ActiveOperationDialog
import com.example.cosmiciso.ui.screens.ClearVentoyDialog
import com.example.cosmiciso.ui.screens.HomeScreen
import com.example.cosmiciso.ui.screens.InstallVentoyDialog
import com.example.cosmiciso.ui.screens.LicenseViewerDialog
import com.example.cosmiciso.ui.screens.OperationFeedbackDialog
import com.example.cosmiciso.ui.screens.SettingsScreen
import com.example.cosmiciso.ui.screens.UsbDrivesScreen
import com.example.cosmiciso.usb.ConnectedUsbDrive
import com.example.ui.theme.CosmicIsoTheme
import com.example.ui.theme.LocalCosmicColors

private const val ROUTE_HOME = "home"
private const val ROUTE_USB_DRIVES = "usb_drives"
private const val ROUTE_SETTINGS = "settings"

private data class CosmicNavDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val cosmicDestinations = listOf(
    CosmicNavDestination(
        route = ROUTE_HOME,
        labelRes = R.string.nav_home,
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_home_tab",
    ),
    CosmicNavDestination(
        route = ROUTE_USB_DRIVES,
        labelRes = R.string.nav_usb_drives,
        selectedIcon = Icons.Rounded.Usb,
        unselectedIcon = Icons.Outlined.Usb,
        testTag = "nav_usb_drives_tab",
    ),
    CosmicNavDestination(
        route = ROUTE_SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_settings_tab",
    ),
)

class MainActivity : ComponentActivity() {
    private val viewModel: CosmicIsoViewModel by viewModels()

    private val usbPermissionAction: String
        get() = "$packageName.USB_PERMISSION"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val effectiveDark = when (state.settings.themeMode) {
                AppThemeMode.Dark -> true
                AppThemeMode.Light -> false
                AppThemeMode.System -> systemDark
            }

            LaunchedEffect(effectiveDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (effectiveDark) {
                        SystemBarStyle.dark(Color.Transparent.toArgb())
                    } else {
                        SystemBarStyle.light(Color.Transparent.toArgb(), Color.Transparent.toArgb())
                    },
                    navigationBarStyle = if (effectiveDark) {
                        SystemBarStyle.dark(Color.Transparent.toArgb())
                    } else {
                        SystemBarStyle.light(Color.Transparent.toArgb(), Color.Transparent.toArgb())
                    },
                )
            }

            RegisterUsbReceivers(
                activity = this,
                permissionAction = usbPermissionAction,
                onDeviceAttached = { viewModel.refreshConnectedDrives(autoInspect = true) },
                onDeviceDetached = { deviceId -> viewModel.onUsbDeviceDetached(deviceId) },
                onPermissionResult = { deviceId, granted ->
                    viewModel.onUsbPermissionResult(deviceId, granted)
                },
            )

            CosmicIsoTheme(themeMode = state.settings.themeMode) {
                CosmicIsoRootApp(
                    viewModel = viewModel,
                    onRequestUsbPermission = { drive -> requestUsbPermission(drive) },
                )
            }
        }
    }

    private fun requestUsbPermission(drive: ConnectedUsbDrive) {
        val usbManager = getSystemService(Context.USB_SERVICE) as UsbManager
        if (usbManager.hasPermission(drive.descriptor.usbDevice)) {
            viewModel.onUsbPermissionResult(drive.deviceId, granted = true)
            return
        }
        viewModel.markUsbPermissionRequested(drive.deviceId)
        val intent = Intent(usbPermissionAction).setPackage(packageName)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pendingIntent = PendingIntent.getBroadcast(this, drive.deviceId, intent, flags)
        usbManager.requestPermission(drive.descriptor.usbDevice, pendingIntent)
    }
}

@Composable
private fun RegisterUsbReceivers(
    activity: ComponentActivity,
    permissionAction: String,
    onDeviceAttached: () -> Unit,
    onDeviceDetached: (Int) -> Unit,
    onPermissionResult: (Int, Boolean) -> Unit,
) {
    DisposableEffect(activity, permissionAction) {
        val systemReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    UsbManager.ACTION_USB_DEVICE_ATTACHED -> onDeviceAttached()
                    UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                        val device = extractUsbDevice(intent)
                        if (device != null) {
                            onDeviceDetached(device.deviceId)
                        } else {
                            onDeviceAttached()
                        }
                    }
                }
            }
        }
        val permissionReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == permissionAction) {
                    val device = extractUsbDevice(intent)
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    if (device != null) {
                        onPermissionResult(device.deviceId, granted)
                    } else {
                        onDeviceAttached()
                    }
                }
            }
        }

        val systemFilter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        val permissionFilter = IntentFilter(permissionAction)

        ContextCompat.registerReceiver(
            activity,
            systemReceiver,
            systemFilter,
            ContextCompat.RECEIVER_EXPORTED,
        )
        ContextCompat.registerReceiver(
            activity,
            permissionReceiver,
            permissionFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        onDispose {
            runCatching { activity.unregisterReceiver(systemReceiver) }
            runCatching { activity.unregisterReceiver(permissionReceiver) }
        }
    }
}

@Suppress("DEPRECATION")
private fun extractUsbDevice(intent: Intent): UsbDevice? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
    } else {
        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
    }
}

@Composable
fun CosmicIsoRootApp(
    viewModel: CosmicIsoViewModel,
    onRequestUsbPermission: (ConnectedUsbDrive) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val cosmic = LocalCosmicColors.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_HOME

    var installDialogForceMode by remember { mutableStateOf<Boolean?>(null) }
    var showClearDialog by remember { mutableStateOf(false) }

    val isoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addSelectedIsoUris(uris)
        }
    }

    val navigateToTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(cosmic.canvas),
    ) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = cosmic.canvas,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = cosmic.canvasSecondary,
                        tonalElevation = 0.dp,
                    ) {
                        cosmicDestinations.forEach { destination ->
                            val selected = currentRoute == destination.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(destination.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                                        contentDescription = stringResource(destination.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(destination.labelRes),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = cosmic.accentViolet,
                                    selectedTextColor = cosmic.accentViolet,
                                    indicatorColor = cosmic.selectionTint,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag(destination.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = cosmic.canvasSecondary,
                    ) {
                        cosmicDestinations.forEach { destination ->
                            val selected = currentRoute == destination.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(destination.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                                        contentDescription = stringResource(destination.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(destination.labelRes),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = cosmic.accentViolet,
                                    selectedTextColor = cosmic.accentViolet,
                                    indicatorColor = cosmic.selectionTint,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag(destination.testTag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_HOME,
                    ) {
                        composable(ROUTE_HOME) {
                            HomeScreen(
                                state = state,
                                onSelectIsoFromDevice = { isoPickerLauncher.launch(arrayOf("*/*")) },
                                onRemoveIso = viewModel::removeSelectedIso,
                                onClearIsoSelection = viewModel::clearSelectedIsos,
                                onCopySelectedIsos = viewModel::transferSelectedIsos,
                                onRequestUsbPermission = onRequestUsbPermission,
                                onRefreshDrives = { viewModel.refreshConnectedDrives(autoInspect = true) },
                                onInspectDrive = { viewModel.inspectSelectedDrive() },
                                onNavigateToUsbDrives = { navigateToTab(ROUTE_USB_DRIVES) },
                                onInstallBootTheme = { viewModel.installCosmicBootTheme() },
                            )
                        }
                        composable(ROUTE_USB_DRIVES) {
                            UsbDrivesScreen(
                                state = state,
                                onRefreshDrives = { viewModel.refreshConnectedDrives(autoInspect = true) },
                                onSelectDrive = viewModel::selectDrive,
                                onRequestUsbPermission = onRequestUsbPermission,
                                onInspectDrive = { lun -> viewModel.inspectSelectedDrive(lun) },
                                onOpenInstallDialog = { force -> installDialogForceMode = force },
                                onUpdateVentoy = { viewModel.updateOrRepairVentoy(isRepair = false) },
                                onRepairVentoy = { viewModel.updateOrRepairVentoy(isRepair = true) },
                                onOpenClearDialog = { showClearDialog = true },
                                onInstallBootTheme = { viewModel.installCosmicBootTheme() },
                            )
                        }
                        composable(ROUTE_SETTINGS) {
                            SettingsScreen(
                                state = state,
                                licenseDocuments = viewModel.licenseDocuments,
                                onSelectThemeMode = viewModel::setThemeMode,
                                onSelectPartitionStyle = viewModel::setDefaultPartitionStyle,
                                onVolumeLabelChanged = viewModel::setDefaultVolumeLabel,
                                onToggleSmallUsbTransfers = viewModel::setSmallUsbTransfers,
                                onToggleAutoInstallTheme = viewModel::setAutoInstallBootTheme,
                                onSelectBootThemeVariant = viewModel::setBootThemeVariant,
                                onOpenLicense = viewModel::openLicenseDocument,
                            )
                        }
                    }
                }
            }
        }
    }

    // Destructive Install Ventoy Confirmation Dialog
    val forceMode = installDialogForceMode
    val selectedDrive = state.selectedDrive
    val inspection = state.inspection
    if (forceMode != null && selectedDrive != null && inspection != null) {
        InstallVentoyDialog(
            drive = selectedDrive,
            inspection = inspection,
            settings = state.settings,
            forceInstall = forceMode,
            onDismiss = { installDialogForceMode = null },
            onConfirm = { request ->
                installDialogForceMode = null
                viewModel.installVentoy(request)
            },
        )
    }

    // Destructive Clear Ventoy Confirmation Dialog
    if (showClearDialog && selectedDrive != null && inspection != null) {
        ClearVentoyDialog(
            drive = selectedDrive,
            inspection = inspection,
            onDismiss = { showClearDialog = false },
            onConfirm = { mode, label ->
                showClearDialog = false
                viewModel.clearVentoy(mode, label)
            },
        )
    }

    // Active Operation Progress Dialog
    state.activeOperation?.let { activeOp ->
        ActiveOperationDialog(
            operation = activeOp,
            onCancel = viewModel::cancelActiveOperation,
        )
    }

    // Operation Result / Error Dialog
    state.feedback?.let { feedback ->
        OperationFeedbackDialog(
            feedback = feedback,
            onDismiss = viewModel::dismissFeedback,
        )
    }

    // Open-Source License Document Viewer Dialog
    val licenseTitle = state.activeLicenseTitle
    val licenseText = state.activeLicenseText
    if (licenseTitle != null && licenseText != null) {
        LicenseViewerDialog(
            title = licenseTitle,
            content = licenseText,
            onDismiss = viewModel::closeLicenseDocument,
        )
    }
}
