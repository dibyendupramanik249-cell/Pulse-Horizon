package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import com.example.model.ActiveTransferProgress
import com.example.model.ConnectionDiagnostics
import com.example.model.HotspotStatus
import com.example.model.ReceivedFileItem
import com.example.model.SessionSettings
import com.example.model.SharedFileItem
import com.example.remote.RemoteAppShortcut
import com.example.remote.RemoteSessionState
import com.example.service.TransferSessionManager
import kotlinx.coroutines.flow.StateFlow

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val manager = TransferSessionManager.getInstance(application)

    val hotspotStatus: StateFlow<HotspotStatus> = manager.hotspotStatus
    val sharedFiles: StateFlow<List<SharedFileItem>> = manager.sharedFiles
    val receivedFiles: StateFlow<List<ReceivedFileItem>> = manager.receivedFiles
    val activeTransfer: StateFlow<ActiveTransferProgress?> = manager.activeTransfer
    val settings: StateFlow<SessionSettings> = manager.settings
    val idleRemainingSeconds: StateFlow<Int?> = manager.idleRemainingSeconds
    val diagnostics: StateFlow<ConnectionDiagnostics> = manager.diagnostics
    val remoteState: StateFlow<RemoteSessionState> = manager.remoteState

    fun hasHotspotPermission(): Boolean = manager.hasHotspotPermission()

    fun hasLocalNetworkPermission(): Boolean = manager.hasLocalNetworkPermission()

    fun requiredHotspotPermissions(): Array<String> = manager.requiredHotspotPermissions()

    fun refreshDiagnostics() = manager.refreshDiagnostics()

    fun startSession() = manager.startSession()

    fun stopSession() = manager.stopSession()

    fun addSharedUris(uris: List<Uri>) = manager.addSharedUris(uris)

    fun removeSharedFile(id: String) = manager.removeSharedFile(id)

    fun clearReceivedHistory() = manager.clearReceivedHistory()

    fun updateAutoOffMinutes(minutes: Int) = manager.updateAutoOffMinutes(minutes)

    fun updateRequirePin(requirePin: Boolean) = manager.updateRequirePin(requirePin)

    fun updateVerifyChecksums(verify: Boolean) = manager.updateVerifyChecksums(verify)

    fun updatePreferredPort(port: Int) = manager.updatePreferredPort(port)

    fun updateDeviceLabel(label: String) = manager.updateDeviceLabel(label)

    fun sendMouseDelta(rawDxPx: Float, rawDyPx: Float, dtMs: Long) =
        manager.sendMouseDelta(rawDxPx, rawDyPx, dtMs)

    fun resetPointerEngine() = manager.resetPointerEngine()

    fun sendScroll(wheelDelta: Int, horizontal: Boolean = false) =
        manager.sendScroll(wheelDelta, horizontal)

    fun sendMouseClick(button: String = "left", action: String = "click") =
        manager.sendMouseClick(button, action)

    fun sendRemoteText(text: String) = manager.sendRemoteText(text)

    fun sendRemoteKey(vkCode: Int, modifiers: List<String> = emptyList()) =
        manager.sendRemoteKey(vkCode, modifiers)

    fun launchRemoteApp(shortcut: RemoteAppShortcut) = manager.launchRemoteApp(shortcut)

    fun lockPc() = manager.lockPc()

    fun openStartMenu() = manager.openStartMenu()

    fun startScreenShareToPc(resultCode: Int, data: Intent): Boolean =
        manager.startScreenShareToPc(resultCode, data)

    fun stopScreenShareToPc() = manager.stopScreenShareToPc()

    fun setDynamicScreenSync(enabled: Boolean) = manager.setDynamicScreenSync(enabled)

    fun setRemoteSensitivity(value: Float) = manager.setRemoteSensitivity(value)

    fun setAutoKeyboardOnFocus(enabled: Boolean) = manager.setAutoKeyboardOnFocus(enabled)

    fun setDynamicClipboardSync(enabled: Boolean) = manager.setDynamicClipboardSync(enabled)

    fun clearPcTypingSignal() = manager.clearPcTypingSignal()

    fun pushPhoneClipboardIfChanged(force: Boolean = false): String? =
        manager.pushPhoneClipboardIfChanged(force)

    fun handleScannedQr(rawText: String): TransferSessionManager.QrScanOutcome =
        manager.handleScannedQr(rawText)
}
