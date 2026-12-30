package com.example.service

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Base64
import com.example.data.FileStorageHelper
import com.example.data.IntegrityUtils
import com.example.data.SettingsRepository
import com.example.qr.QrPayloadHelper
import com.example.qr.ScannedQrPayload
import com.example.model.ActiveTransferProgress
import com.example.model.ConnectionDiagnostics
import com.example.model.FileEntryStatus
import com.example.model.HotspotStatus
import com.example.model.ReceivedFileItem
import com.example.model.SessionSettings
import com.example.model.SharedFileItem
import com.example.network.HotspotStartResult
import com.example.network.LocalHotspotController
import com.example.network.LocalTransferServer
import com.example.remote.PointerMotionEngine
import com.example.remote.RemoteAppShortcut
import com.example.remote.RemoteControlServer
import com.example.remote.RemoteSessionState
import com.example.remote.ScreenShareStreamer
import com.example.remote.WindowsCompanionScript
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.security.SecureRandom
import java.util.UUID

class TransferSessionManager private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val settingsRepository = SettingsRepository(appContext)
    private val storageHelper = FileStorageHelper(appContext)
    private val hotspotController = LocalHotspotController(appContext)

    private var server: LocalTransferServer? = null
    private var remoteServer: RemoteControlServer? = null
    private var screenShareStreamer: ScreenShareStreamer? = null
    private var pendingProjectionResult: Pair<Int, Intent>? = null
    private var remoteStateCollectJob: Job? = null
    private val pointerMotionEngine = PointerMotionEngine()
    private val clipboardManager =
        appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    @Volatile
    private var lastAppliedClipFromPc: String? = null
    private var clipListenerRegistered = false
    private val clipChangedListener = ClipboardManager.OnPrimaryClipChangedListener {
        pushPhoneClipboardIfChanged()
    }
    private var idleWatchdogJob: Job? = null
    private var lastActivityMs: Long = System.currentTimeMillis()

    private val _hotspotStatus = MutableStateFlow<HotspotStatus>(HotspotStatus.Inactive)
    val hotspotStatus: StateFlow<HotspotStatus> = _hotspotStatus.asStateFlow()

    private val _sharedFiles = MutableStateFlow<List<SharedFileItem>>(emptyList())
    val sharedFiles: StateFlow<List<SharedFileItem>> = _sharedFiles.asStateFlow()

    private val _receivedFiles = MutableStateFlow<List<ReceivedFileItem>>(emptyList())
    val receivedFiles: StateFlow<List<ReceivedFileItem>> = _receivedFiles.asStateFlow()

    private val _activeTransfer = MutableStateFlow<ActiveTransferProgress?>(null)
    val activeTransfer: StateFlow<ActiveTransferProgress?> = _activeTransfer.asStateFlow()

    private val _settings = MutableStateFlow(SessionSettings())
    val settings: StateFlow<SessionSettings> = _settings.asStateFlow()

    private val _idleRemainingSeconds = MutableStateFlow<Int?>(null)
    val idleRemainingSeconds: StateFlow<Int?> = _idleRemainingSeconds.asStateFlow()

    private val _diagnostics = MutableStateFlow(ConnectionDiagnostics())
    val diagnostics: StateFlow<ConnectionDiagnostics> = _diagnostics.asStateFlow()

    private val _remoteState = MutableStateFlow(RemoteSessionState())
    val remoteState: StateFlow<RemoteSessionState> = _remoteState.asStateFlow()

    init {
        scope.launch {
            settingsRepository.settingsFlow.collect { loaded ->
                _settings.value = loaded
            }
        }
        refreshDiagnostics()
    }

    fun hasHotspotPermission(): Boolean = hotspotController.hasRequiredPermission()

    fun hasLocalNetworkPermission(): Boolean = hotspotController.hasLocalNetworkPermission()

    fun requiredHotspotPermissions(): Array<String> = hotspotController.requiredHotspotPermissions()

    fun refreshDiagnostics() {
        _diagnostics.value = ConnectionDiagnostics(
            hasWifiPermission = hotspotController.hasWifiPermission(),
            hasLocalNetworkPermission = hotspotController.hasLocalNetworkPermission(),
            requiresLocalNetworkPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN,
            isLocationServiceReady = hotspotController.isLocationEnabledIfRequired(),
            requiresLocationForHotspot = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU,
            detectedHotspotIpv4 = LocalHotspotController.findHotspotIpv4Address()
        )
    }

    fun startSession() {
        val current = _hotspotStatus.value
        if (current is HotspotStatus.Starting || current is HotspotStatus.Active) return

        _hotspotStatus.value = HotspotStatus.Starting
        storageHelper.clearIncomingStaging()

        hotspotController.start(
            onResult = { result ->
                when (result) {
                    is HotspotStartResult.Failed -> {
                        _hotspotStatus.value = HotspotStatus.Error(
                            message = result.message,
                            requiresLocationEnable = result.requiresLocationEnable,
                            requiresPermission = result.requiresPermission
                        )
                    }

                    is HotspotStartResult.Started -> {
                        scope.launch(Dispatchers.IO) {
                            try {
                                val creds = result.credentials
                                val stableIp = hotspotController.waitForStableHotspotIpv4(creds.ipAddress)
                                val pin = generatePin()
                                val currentSettings = _settings.value

                                val label = currentSettings.deviceLabel.ifBlank {
                                    "${Build.MANUFACTURER} ${Build.MODEL}".trim()
                                }
                                val remoteToken = generateRemoteToken()
                                val remoteCtrl = RemoteControlServer(
                                    authToken = remoteToken,
                                    onClipboardFromPc = { pcText ->
                                        scope.launch {
                                            lastAppliedClipFromPc = pcText
                                            clipboardManager?.setPrimaryClip(
                                                ClipData.newPlainText("PulseBeam", pcText)
                                            )
                                        }
                                    },
                                    onClientActivity = { markActivity() }
                                )
                                val preferredRemotePort = if (currentSettings.preferredPort == 0) 0 else currentSettings.preferredPort + 1
                                val (remoteTcpPort, remoteUdpPort) = remoteCtrl.start(preferredRemotePort)
                                remoteServer = remoteCtrl
                                remoteStateCollectJob?.cancel()
                                remoteStateCollectJob = scope.launch {
                                    remoteCtrl.state.collect { st ->
                                        _remoteState.value = st
                                    }
                                }

                                val localServer = LocalTransferServer(
                                    context = appContext,
                                    storageHelper = storageHelper,
                                    pin = pin,
                                    requirePin = currentSettings.requirePin,
                                    verifyChecksums = currentSettings.verifyChecksums,
                                    sharedFilesProvider = { _sharedFiles.value.filter { it.status == FileEntryStatus.READY } },
                                    onProgress = { progress -> _activeTransfer.value = progress },
                                    onFileReceived = { item ->
                                        _receivedFiles.update { list -> listOf(item) + list }
                                    },
                                    onClientActivity = { markActivity() },
                                    deviceName = label,
                                    remoteScriptProvider = {
                                        WindowsCompanionScript.buildCmdScript(
                                            hostIp = stableIp,
                                            tcpPort = remoteTcpPort,
                                            udpPort = remoteUdpPort,
                                            token = remoteToken,
                                            e2eeKeyBase64 = Base64.encodeToString(remoteCtrl.e2eeKey, Base64.NO_WRAP)
                                        )
                                    }
                                )
                                val boundPort = localServer.start(currentSettings.preferredPort)
                                server = localServer
                                registerClipboardListener()
                                markActivity()
                                _hotspotStatus.value = HotspotStatus.Active(
                                    ssid = creds.ssid,
                                    passphrase = creds.passphrase,
                                    ipAddress = stableIp,
                                    port = boundPort,
                                    pin = pin,
                                    usingExistingHotspot = creds.usingExistingHotspot
                                )
                                refreshDiagnostics()
                                startForegroundService()
                                startIdleWatchdog()
                            } catch (t: Throwable) {
                                remoteServer?.destroy()
                                remoteServer = null
                                hotspotController.stop()
                                _hotspotStatus.value = HotspotStatus.Error(
                                    message = "Failed to start local portal: ${t.message ?: "Unknown error"}"
                                )
                            }
                        }
                    }
                }
            },
            onStoppedUnexpectedly = {
                stopSession()
            }
        )
    }

    fun stopSession() {
        idleWatchdogJob?.cancel()
        idleWatchdogJob = null
        remoteStateCollectJob?.cancel()
        remoteStateCollectJob = null
        _idleRemainingSeconds.value = null
        unregisterClipboardListener()
        screenShareStreamer?.stop()
        screenShareStreamer = null
        remoteServer?.destroy()
        remoteServer = null
        _remoteState.value = RemoteSessionState()
        pointerMotionEngine.reset()
        server?.stop()
        server = null
        hotspotController.stop()
        storageHelper.clearIncomingStaging()
        _activeTransfer.value = null
        _hotspotStatus.value = HotspotStatus.Inactive
        refreshDiagnostics()
        stopForegroundService()
    }

    fun addSharedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        markActivity()
        uris.forEach { uri ->
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val meta = storageHelper.queryUriMetadata(uri)
            val id = UUID.randomUUID().toString()
            val pendingItem = SharedFileItem(
                id = id,
                uri = uri,
                name = meta.name,
                sizeBytes = meta.sizeBytes,
                mimeType = meta.mimeType,
                sha256 = null,
                status = FileEntryStatus.HASHING
            )
            _sharedFiles.update { list -> listOf(pendingItem) + list }

            scope.launch(Dispatchers.IO) {
                try {
                    val hash = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                        IntegrityUtils.sha256Hex(stream)
                    } ?: throw IllegalStateException("Cannot read selected file")
                    _sharedFiles.update { list ->
                        list.map { item ->
                            if (item.id == id) {
                                item.copy(sha256 = hash, status = FileEntryStatus.READY)
                            } else {
                                item
                            }
                        }
                    }
                } catch (t: Throwable) {
                    _sharedFiles.update { list ->
                        list.map { item ->
                            if (item.id == id) {
                                item.copy(
                                    status = FileEntryStatus.ERROR,
                                    errorMessage = t.message ?: "Hashing failed"
                                )
                            } else {
                                item
                            }
                        }
                    }
                }
            }
        }
    }

    fun removeSharedFile(id: String) {
        _sharedFiles.update { list -> list.filterNot { it.id == id } }
    }

    fun clearReceivedHistory() {
        _receivedFiles.value = emptyList()
    }

    fun updateAutoOffMinutes(minutes: Int) {
        scope.launch {
            settingsRepository.setAutoOffMinutes(minutes)
            markActivity()
        }
    }

    fun updateRequirePin(requirePin: Boolean) {
        scope.launch { settingsRepository.setRequirePin(requirePin) }
    }

    fun updateVerifyChecksums(verify: Boolean) {
        scope.launch { settingsRepository.setVerifyChecksums(verify) }
    }

    fun updatePreferredPort(port: Int) {
        scope.launch { settingsRepository.setPreferredPort(port) }
    }

    fun updateDeviceLabel(label: String) {
        scope.launch { settingsRepository.setDeviceLabel(label) }
    }

    fun sendMouseDelta(rawDxPx: Float, rawDyPx: Float, dtMs: Long) {
        val rs = remoteServer ?: return
        val state = _remoteState.value
        val delta = pointerMotionEngine.processDelta(
            rawDxPx = rawDxPx,
            rawDyPx = rawDyPx,
            dtMs = dtMs,
            sensitivity = state.sensitivity,
            rttLatencyMs = state.rttLatencyMs
        )
        rs.sendMouseMove(delta.dx, delta.dy)
    }

    fun resetPointerEngine() {
        pointerMotionEngine.reset()
    }

    fun sendScroll(wheelDelta: Int, horizontal: Boolean = false) {
        remoteServer?.sendScroll(wheelDelta, horizontal)
    }

    fun sendMouseClick(button: String = "left", action: String = "click") {
        remoteServer?.sendClick(button, action)
    }

    fun sendRemoteText(text: String) {
        remoteServer?.sendUnicodeText(text)
    }

    fun sendRemoteKey(vkCode: Int, modifiers: List<String> = emptyList()) {
        remoteServer?.sendVirtualKey(vkCode, modifiers)
    }

    fun launchRemoteApp(shortcut: RemoteAppShortcut) {
        remoteServer?.launchApp(shortcut)
    }

    fun lockPc() {
        remoteServer?.lockPc()
    }

    fun openStartMenu() {
        remoteServer?.openStartMenu()
    }

    fun startScreenShareToPc(resultCode: Int, data: Intent): Boolean {
        if (remoteServer == null) return false
        pendingProjectionResult = resultCode to data
        val intent = Intent(appContext, HotspotTransferService::class.java).apply {
            action = HotspotTransferService.ACTION_ENABLE_MEDIA_PROJECTION
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.startForegroundService(intent)
        } else {
            appContext.startService(intent)
        }
        return true
    }

    fun onMediaProjectionServiceReady() {
        val pending = pendingProjectionResult ?: return
        pendingProjectionResult = null
        val (resultCode, data) = pending
        val rs = remoteServer ?: return
        screenShareStreamer?.stop()
        val streamer = ScreenShareStreamer(
            context = appContext,
            onFrame = { bytes, w, h -> remoteServer?.sendScreenFrameToPc(bytes, w, h) },
            onStopped = {
                remoteServer?.setScreenSharingToPc(false)
                screenShareStreamer = null
            }
        )
        val started = streamer.start(resultCode, data)
        if (started) {
            screenShareStreamer = streamer
            rs.setScreenSharingToPc(true)
        } else {
            rs.setScreenSharingToPc(false)
        }
    }

    fun stopScreenShareToPc() {
        pendingProjectionResult = null
        screenShareStreamer?.stop()
        screenShareStreamer = null
        remoteServer?.setScreenSharingToPc(false)
        if (_hotspotStatus.value is HotspotStatus.Active) {
            startForegroundService()
        }
    }

    fun setDynamicScreenSync(enabled: Boolean) {
        remoteServer?.setDynamicScreenSync(enabled)
    }

    fun setRemoteSensitivity(value: Float) {
        remoteServer?.setSensitivity(value)
    }

    fun setAutoKeyboardOnFocus(enabled: Boolean) {
        remoteServer?.setAutoKeyboardOnFocus(enabled)
    }

    fun setDynamicClipboardSync(enabled: Boolean) {
        remoteServer?.setDynamicClipboardSync(enabled)
    }

    fun clearPcTypingSignal() {
        remoteServer?.clearPcTypingSignal()
    }

    fun pushPhoneClipboardIfChanged(force: Boolean = false): String? {
        val rs = remoteServer ?: return null
        if (!force && !_remoteState.value.dynamicClipboardSync) return null
        val text = runCatching {
            clipboardManager?.primaryClip?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)
                ?.coerceToText(appContext)
                ?.toString()
        }.getOrNull().orEmpty()
        if (text.isNotEmpty() && (force || (text != lastAppliedClipFromPc && text != _remoteState.value.lastSyncedClipboard))) {
            lastAppliedClipFromPc = null
            rs.sendClipboardToPc(text)
            return text
        }
        return null
    }

    data class QrScanOutcome(
        val success: Boolean,
        val message: String,
        val copyLabel: String? = null,
        val copyValue: String? = null
    )

    fun handleScannedQr(rawText: String): QrScanOutcome {
        return when (val parsed = QrPayloadHelper.parseScannedPayload(rawText)) {
            is ScannedQrPayload.BrowserLoginChallenge -> {
                val activeServer = server
                if (activeServer == null) {
                    QrScanOutcome(
                        success = false,
                        message = "Start your Local-Only Hotspot first, then scan the Windows browser QR."
                    )
                } else {
                    val ok = activeServer.approveQrChallenge(
                        challengeId = parsed.challengeId,
                        browserPublicKeyBase64Url = parsed.browserPublicKeyBase64Url
                    )
                    if (ok) {
                        markActivity()
                        QrScanOutcome(
                            success = true,
                            message = "Windows browser unlocked with 100% E2EE (X25519 + ChaCha20)!"
                        )
                    } else {
                        QrScanOutcome(
                            success = false,
                            message = "QR expired or does not match this session. Click Refresh QR in browser."
                        )
                    }
                }
            }

            is ScannedQrPayload.WifiCredentials -> {
                val toCopy = parsed.password.ifBlank { parsed.ssid }
                QrScanOutcome(
                    success = true,
                    message = "Scanned Wi-Fi \"${parsed.ssid}\" (password copied)",
                    copyLabel = "Wi-Fi Password",
                    copyValue = toCopy
                )
            }

            is ScannedQrPayload.PortalLink -> {
                QrScanOutcome(
                    success = true,
                    message = "Scanned Portal URL: ${parsed.url}",
                    copyLabel = "Portal URL",
                    copyValue = parsed.url
                )
            }

            is ScannedQrPayload.RawText -> {
                QrScanOutcome(
                    success = true,
                    message = "Scanned QR code text copied",
                    copyLabel = "QR Text",
                    copyValue = parsed.text
                )
            }
        }
    }

    private fun registerClipboardListener() {
        if (!clipListenerRegistered) {
            clipboardManager?.addPrimaryClipChangedListener(clipChangedListener)
            clipListenerRegistered = true
        }
    }

    private fun unregisterClipboardListener() {
        if (clipListenerRegistered) {
            clipboardManager?.removePrimaryClipChangedListener(clipChangedListener)
            clipListenerRegistered = false
        }
    }

    private fun generateRemoteToken(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return IntegrityUtils.run { bytes.toHexString() }
    }

    private fun markActivity() {
        lastActivityMs = System.currentTimeMillis()
    }

    private fun startIdleWatchdog() {
        idleWatchdogJob?.cancel()
        idleWatchdogJob = scope.launch {
            while (isActive && _hotspotStatus.value is HotspotStatus.Active) {
                val timeoutMinutes = _settings.value.autoOffMinutes
                if (timeoutMinutes <= 0) {
                    _idleRemainingSeconds.value = null
                } else if (_activeTransfer.value != null) {
                    markActivity()
                    _idleRemainingSeconds.value = timeoutMinutes * 60
                } else {
                    val elapsedSec = ((System.currentTimeMillis() - lastActivityMs) / 1000L).toInt()
                    val remaining = (timeoutMinutes * 60) - elapsedSec
                    _idleRemainingSeconds.value = remaining.coerceAtLeast(0)
                    if (remaining <= 0) {
                        stopSession()
                        break
                    }
                }
                delay(1000L)
            }
        }
    }

    private fun startForegroundService() {
        val intent = Intent(appContext, HotspotTransferService::class.java).apply {
            action = HotspotTransferService.ACTION_START
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appContext.startForegroundService(intent)
            } else {
                appContext.startService(intent)
            }
        }
    }

    private fun stopForegroundService() {
        val intent = Intent(appContext, HotspotTransferService::class.java).apply {
            action = HotspotTransferService.ACTION_STOP
        }
        appContext.startService(intent)
    }

    private fun generatePin(): String {
        val rng = SecureRandom()
        return (100000 + rng.nextInt(900000)).toString()
    }

    companion object {
        @Volatile
        private var instance: TransferSessionManager? = null

        fun getInstance(context: Context): TransferSessionManager {
            return instance ?: synchronized(this) {
                instance ?: TransferSessionManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
