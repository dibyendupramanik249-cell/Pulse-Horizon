package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.IconButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.HotspotStatus
import com.example.model.ReceivedFileItem
import com.example.qr.QrScannerDialog
import com.example.qr.QrShareDialog
import com.example.remote.RemoteClientStatus
import kotlinx.coroutines.launch
import java.io.File

private enum class PulseTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    TRANSFER("Transfer", Icons.Rounded.SwapHoriz, Icons.Outlined.SwapHoriz, "tab_transfer"),
    REMOTE("Remote", Icons.Rounded.TouchApp, Icons.Outlined.TouchApp, "tab_remote"),
    CONNECT("Connect", Icons.Rounded.Router, Icons.Outlined.Router, "tab_connect"),
    RECEIVED("Received", Icons.Rounded.DownloadDone, Icons.Outlined.DownloadDone, "tab_received"),
    SHIELD("Shield", Icons.Rounded.Shield, Icons.Outlined.Shield, "tab_shield")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PulseBeamApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val hotspotStatus by viewModel.hotspotStatus.collectAsStateWithLifecycle()
    val sharedFiles by viewModel.sharedFiles.collectAsStateWithLifecycle()
    val receivedFiles by viewModel.receivedFiles.collectAsStateWithLifecycle()
    val activeTransfer by viewModel.activeTransfer.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val idleRemainingSeconds by viewModel.idleRemainingSeconds.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    val remoteState by viewModel.remoteState.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDiagnostics()
                viewModel.pushPhoneClipboardIfChanged()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var currentTab by rememberSaveable { mutableStateOf(PulseTab.TRANSFER) }
    var showQrShareDialog by rememberSaveable { mutableStateOf(false) }
    var showQrScannerDialog by rememberSaveable { mutableStateOf(false) }

    if (currentTab != PulseTab.TRANSFER) {
        BackHandler { currentTab = PulseTab.TRANSFER }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.startSession()
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val ok = viewModel.startScreenShareToPc(result.resultCode, data)
            if (!ok) {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Could not start screen sharing")
                }
            }
        }
    }

    val localNetworkPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshDiagnostics()
        if (!granted) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    "Local Network permission is required on Android 17+ to connect with Windows."
                )
            }
        }
    }

    val hotspotPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        viewModel.refreshDiagnostics()
        if (viewModel.hasHotspotPermission()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.startSession()
            }
        } else {
            val msg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN &&
                !viewModel.hasLocalNetworkPermission()
            ) {
                "Local Network permission is required on Android 17+ to connect with Windows."
            } else {
                "Permission is required to start the local-only hotspot."
            }
            coroutineScope.launch {
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    val openDocumentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addSharedUris(uris)
        }
    }

    val pickMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addSharedUris(uris)
        }
    }

    val startHotspotFlow = {
        if (viewModel.hasHotspotPermission()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.startSession()
            }
        } else {
            hotspotPermissionLauncher.launch(viewModel.requiredHotspotPermissions())
        }
    }

    val openLocationSettings: () -> Unit = {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        }
    }

    val openSystemHotspotSettings: () -> Unit = {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
        }
    }

    val copyValue: (String, String) -> Unit = { label, value ->
        clipboardManager.setText(AnnotatedString(value))
        coroutineScope.launch {
            snackbarHostState.showSnackbar("Copied $label")
        }
    }

    val openReceivedFile: (ReceivedFileItem) -> Unit = { item ->
        try {
            val uri = when {
                item.contentUriString != null -> Uri.parse(item.contentUriString)
                item.localFilePath != null -> FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    File(item.localFilePath)
                )
                else -> null
            }
            if (uri != null) {
                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, item.mimeType)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(viewIntent, "Open ${item.name}"))
            }
        } catch (_: Throwable) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Saved in ${item.locationLabel}")
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = "PulseBeam",
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    actions = {
                        if (hotspotStatus is HotspotStatus.Active) {
                            IconButton(
                                onClick = { showQrShareDialog = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("topbar_show_qr_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCode2,
                                    contentDescription = "Show Hotspot QR Code"
                                )
                            }
                        }
                        IconButton(
                            onClick = { showQrScannerDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("topbar_scan_qr_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCodeScanner,
                                contentDescription = "Scan Browser QR Code"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        PulseTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        receivedCount = receivedFiles.size,
                                        remoteConnected = remoteState.status == RemoteClientStatus.CONNECTED
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        PulseTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        receivedCount = receivedFiles.size,
                                        remoteConnected = remoteState.status == RemoteClientStatus.CONNECTED
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    when (currentTab) {
                        PulseTab.TRANSFER -> TransferScreen(
                            hotspotStatus = hotspotStatus,
                            idleRemainingSeconds = idleRemainingSeconds,
                            activeTransfer = activeTransfer,
                            sharedFiles = sharedFiles,
                            requirePin = settings.requirePin,
                            onStartHotspot = startHotspotFlow,
                            onStopHotspot = { viewModel.stopSession() },
                            onOpenLocationSettings = openLocationSettings,
                            onOpenConnectGuide = { currentTab = PulseTab.CONNECT },
                            onShowQr = { showQrShareDialog = true },
                            onScanQr = { showQrScannerDialog = true },
                            onCopyValue = copyValue,
                            onPickDocuments = { openDocumentsLauncher.launch(arrayOf("*/*")) },
                            onPickMedia = {
                                pickMediaLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            onRemoveSharedFile = { viewModel.removeSharedFile(it) }
                        )

                        PulseTab.REMOTE -> RemoteScreen(
                            hotspotStatus = hotspotStatus,
                            remoteState = remoteState,
                            onStartHotspot = startHotspotFlow,
                            onOpenConnectGuide = { currentTab = PulseTab.CONNECT },
                            onMouseDelta = { dx, dy, dt -> viewModel.sendMouseDelta(dx, dy, dt) },
                            onResetPointer = { viewModel.resetPointerEngine() },
                            onScroll = { delta, horiz -> viewModel.sendScroll(delta, horiz) },
                            onClick = { btn, act -> viewModel.sendMouseClick(btn, act) },
                            onSendText = { text -> viewModel.sendRemoteText(text) },
                            onSendKey = { code, mods -> viewModel.sendRemoteKey(code, mods) },
                            onLaunchApp = { app -> viewModel.launchRemoteApp(app) },
                            onSyncClipboardNow = {
                                val pushed = viewModel.pushPhoneClipboardIfChanged(force = true)
                                coroutineScope.launch {
                                    if (pushed != null) {
                                        snackbarHostState.showSnackbar("Clipboard synced to Windows")
                                    } else {
                                        snackbarHostState.showSnackbar("Phone clipboard is empty")
                                    }
                                }
                            },
                            onSensitivityChanged = { viewModel.setRemoteSensitivity(it) },
                            onAutoKeyboardChanged = { viewModel.setAutoKeyboardOnFocus(it) },
                            onDynamicClipboardChanged = { viewModel.setDynamicClipboardSync(it) },
                            onClearPcTypingSignal = { viewModel.clearPcTypingSignal() },
                            onLockPc = { viewModel.lockPc() },
                            onOpenStartMenu = { viewModel.openStartMenu() },
                            onToggleScreenShareToPc = {
                                if (remoteState.isScreenSharingToPc) {
                                    viewModel.stopScreenShareToPc()
                                } else {
                                    val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                                    if (mgr != null) {
                                        mediaProjectionLauncher.launch(mgr.createScreenCaptureIntent())
                                    }
                                }
                            },
                            onDynamicScreenSyncChanged = { viewModel.setDynamicScreenSync(it) }
                        )

                        PulseTab.CONNECT -> ConnectScreen(
                            hotspotStatus = hotspotStatus,
                            diagnostics = diagnostics,
                            settings = settings,
                            onRefreshDiagnostics = {
                                viewModel.refreshDiagnostics()
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Diagnostics refreshed")
                                }
                            },
                            onRequestHotspotPermission = startHotspotFlow,
                            onRequestLocalNetworkPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
                                    localNetworkPermissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                                }
                            },
                            onOpenLocationSettings = openLocationSettings,
                            onOpenSystemHotspotSettings = openSystemHotspotSettings,
                            onStartHotspot = startHotspotFlow,
                            onStopHotspot = { viewModel.stopSession() },
                            onPreferredPortSelected = { port ->
                                viewModel.updatePreferredPort(port)
                                val label = if (port == 0) "Auto" else port.toString()
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Preferred port set to $label")
                                }
                            },
                            onSaveDeviceLabel = { label ->
                                viewModel.updateDeviceLabel(label)
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Device display name saved")
                                }
                            },
                            onShowQr = { showQrShareDialog = true },
                            onScanQr = { showQrScannerDialog = true },
                            onCopyValue = copyValue
                        )

                        PulseTab.RECEIVED -> ReceivedScreen(
                            receivedFiles = receivedFiles,
                            onOpenFile = openReceivedFile,
                            onClearHistory = { viewModel.clearReceivedHistory() }
                        )

                        PulseTab.SHIELD -> ShieldScreen(
                            settings = settings,
                            onAutoOffSelected = { viewModel.updateAutoOffMinutes(it) },
                            onRequirePinChanged = { viewModel.updateRequirePin(it) },
                            onVerifyChecksumsChanged = { viewModel.updateVerifyChecksums(it) }
                        )
                    }
                }
            }
        }
    }

    val activeHotspot = hotspotStatus as? HotspotStatus.Active
    if (showQrShareDialog && activeHotspot != null) {
        QrShareDialog(
            status = activeHotspot,
            requirePin = settings.requirePin,
            onDismiss = { showQrShareDialog = false },
            onCopyValue = copyValue,
            onOpenScanner = { showQrScannerDialog = true }
        )
    }

    if (showQrScannerDialog) {
        QrScannerDialog(
            onDismiss = { showQrScannerDialog = false },
            onQrDecoded = { raw ->
                showQrScannerDialog = false
                val outcome = viewModel.handleScannedQr(raw)
                if (outcome.copyValue != null) {
                    clipboardManager.setText(AnnotatedString(outcome.copyValue))
                }
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(outcome.message)
                }
            }
        )
    }
}

@Composable
private fun TabIconWithBadge(
    tab: PulseTab,
    selected: Boolean,
    receivedCount: Int,
    remoteConnected: Boolean
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    when {
        tab == PulseTab.RECEIVED && receivedCount > 0 -> {
            BadgedBox(badge = { Badge { Text(receivedCount.toString()) } }) {
                Icon(imageVector = icon, contentDescription = tab.label)
            }
        }
        tab == PulseTab.REMOTE && remoteConnected -> {
            BadgedBox(badge = { Badge(containerColor = MaterialTheme.colorScheme.secondary) }) {
                Icon(imageVector = icon, contentDescription = tab.label)
            }
        }
        else -> {
            Icon(imageVector = icon, contentDescription = tab.label)
        }
    }
}
