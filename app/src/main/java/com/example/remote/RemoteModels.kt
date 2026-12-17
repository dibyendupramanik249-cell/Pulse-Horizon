package com.example.remote

enum class RemoteClientStatus {
    DISCONNECTED,
    WAITING_FOR_PC,
    CONNECTED
}

data class RemoteAppShortcut(
    val id: String,
    val label: String,
    val command: String,
    val category: String = "System",
    val isBuiltIn: Boolean = true
)

data class RemoteSessionState(
    val status: RemoteClientStatus = RemoteClientStatus.DISCONNECTED,
    val pcHostAddress: String? = null,
    val pcName: String? = null,
    val rttLatencyMs: Long? = null,
    val sensitivity: Float = 1.35f,
    val autoKeyboardOnFocus: Boolean = true,
    val dynamicClipboardSync: Boolean = true,
    val isScreenSharingToPc: Boolean = false,
    val dynamicScreenSync: Boolean = false,
    val pcScreenFrameJpeg: ByteArray? = null,
    val pcScreenFrameSeq: Long = 0L,
    val pcTypingFocusDetected: Boolean = false,
    val lastSyncedClipboard: String = "",
    val lastStatusNote: String = "",
    val apps: List<RemoteAppShortcut> = defaultRemoteApps()
)

fun defaultRemoteApps(): List<RemoteAppShortcut> = listOf(
    RemoteAppShortcut(id = "explorer", label = "Files", command = "explorer", category = "System"),
    RemoteAppShortcut(id = "browser", label = "Browser", command = "browser", category = "Web"),
    RemoteAppShortcut(id = "notepad", label = "Notepad", command = "notepad", category = "Work"),
    RemoteAppShortcut(id = "terminal", label = "Terminal", command = "terminal", category = "Tools"),
    RemoteAppShortcut(id = "calc", label = "Calculator", command = "calc", category = "Tools"),
    RemoteAppShortcut(id = "settings", label = "Settings", command = "settings", category = "System"),
    RemoteAppShortcut(id = "taskmgr", label = "Task Mgr", command = "taskmgr", category = "Tools"),
    RemoteAppShortcut(id = "snip", label = "Snipping", command = "snip", category = "Tools")
)
