package com.example.model

import android.net.Uri

sealed interface HotspotStatus {
    data object Inactive : HotspotStatus
    data object Starting : HotspotStatus
    data class Active(
        val ssid: String,
        val passphrase: String,
        val ipAddress: String,
        val port: Int,
        val pin: String,
        val usingExistingHotspot: Boolean = false
    ) : HotspotStatus {
        val portalUrl: String get() = "http://$ipAddress:$port"
        val quickLinkUrl: String get() = "http://$ipAddress:$port/?pin=$pin"
    }

    data class Error(
        val message: String,
        val requiresLocationEnable: Boolean = false,
        val requiresPermission: Boolean = false
    ) : HotspotStatus
}

enum class TransferDirection {
    ANDROID_TO_WINDOWS,
    WINDOWS_TO_ANDROID
}

enum class FileEntryStatus {
    HASHING,
    READY,
    TRANSFERRING,
    ERROR
}

data class SharedFileItem(
    val id: String,
    val uri: Uri,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val sha256: String? = null,
    val status: FileEntryStatus = FileEntryStatus.HASHING,
    val errorMessage: String? = null
)

data class ReceivedFileItem(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val sha256: String,
    val locationLabel: String,
    val contentUriString: String?,
    val localFilePath: String?,
    val verified: Boolean,
    val timestampMs: Long
)

data class ActiveTransferProgress(
    val id: String,
    val fileName: String,
    val direction: TransferDirection,
    val bytesTransferred: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val chunkIndex: Int = 0,
    val totalChunks: Int = 0,
    val statusMessage: String = ""
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class SessionSettings(
    val autoOffMinutes: Int = 10,
    val requirePin: Boolean = true,
    val verifyChecksums: Boolean = true,
    val preferredPort: Int = 8765,
    val deviceLabel: String = ""
)

data class ConnectionDiagnostics(
    val hasWifiPermission: Boolean = false,
    val hasLocalNetworkPermission: Boolean = true,
    val requiresLocalNetworkPermission: Boolean = false,
    val isLocationServiceReady: Boolean = true,
    val requiresLocationForHotspot: Boolean = false,
    val detectedHotspotIpv4: String? = null
)
