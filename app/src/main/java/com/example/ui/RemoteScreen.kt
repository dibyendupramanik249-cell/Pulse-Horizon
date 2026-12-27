package com.example.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.HotspotStatus
import com.example.remote.RemoteAppShortcut
import com.example.remote.RemoteClientStatus
import com.example.remote.RemoteSessionState
import com.example.ui.theme.MonoFontFamily
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val KEYBOARD_SENTINEL = "\u200B"

@Composable
fun RemoteScreen(
    hotspotStatus: HotspotStatus,
    remoteState: RemoteSessionState,
    onStartHotspot: () -> Unit,
    onOpenConnectGuide: () -> Unit,
    onMouseDelta: (dxPx: Float, dyPx: Float, dtMs: Long) -> Unit,
    onResetPointer: () -> Unit,
    onScroll: (wheelDelta: Int, horizontal: Boolean) -> Unit,
    onClick: (button: String, action: String) -> Unit,
    onSendText: (String) -> Unit,
    onSendKey: (vkCode: Int, modifiers: List<String>) -> Unit,
    onLaunchApp: (RemoteAppShortcut) -> Unit,
    onSyncClipboardNow: () -> Unit,
    onSensitivityChanged: (Float) -> Unit,
    onAutoKeyboardChanged: (Boolean) -> Unit,
    onDynamicClipboardChanged: (Boolean) -> Unit,
    onClearPcTypingSignal: () -> Unit,
    onLockPc: () -> Unit = {},
    onOpenStartMenu: () -> Unit = {},
    onToggleScreenShareToPc: () -> Unit = {},
    onDynamicScreenSyncChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    var keyboardActive by remember { mutableStateOf(false) }
    var dragLockActive by remember { mutableStateOf(false) }
    var selectTextMode by remember { mutableStateOf(false) }
    var appSearchQuery by remember { mutableStateOf("") }
    var customCommand by remember { mutableStateOf("") }
    var typedPreview by remember { mutableStateOf("") }
    var imeBuffer by remember {
        mutableStateOf(TextFieldValue(KEYBOARD_SENTINEL, selection = TextRange(1)))
    }

    val openAndroidKeyboard = {
        keyboardActive = true
        runCatching { focusRequester.requestFocus() }
        keyboardController?.show()
    }

    val closeAndroidKeyboard = {
        keyboardActive = false
        keyboardController?.hide()
        onClearPcTypingSignal()
    }

    LaunchedEffect(remoteState.pcTypingFocusDetected, remoteState.autoKeyboardOnFocus) {
        if (remoteState.autoKeyboardOnFocus &&
            remoteState.pcTypingFocusDetected &&
            remoteState.status == RemoteClientStatus.CONNECTED
        ) {
            keyboardActive = true
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "remote_status_bar") {
            RemoteStatusBanner(
                hotspotStatus = hotspotStatus,
                remoteState = remoteState,
                onStartHotspot = onStartHotspot,
                onOpenConnectGuide = onOpenConnectGuide
            )
        }

        item(key = "remote_app_launcher") {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Apps,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Touch App Launcher",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        if (remoteState.lastStatusNote.isNotBlank()) {
                            Text(
                                text = remoteState.lastStatusNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = onOpenStartMenu,
                            enabled = remoteState.status == RemoteClientStatus.CONNECTED,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("remote_start_button")
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Start Search")
                        }
                        OutlinedButton(
                            onClick = onLockPc,
                            enabled = remoteState.status == RemoteClientStatus.CONNECTED,
                            modifier = Modifier
                                .height(44.dp)
                                .testTag("remote_lock_pc_button")
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Lock PC")
                        }
                    }

                    OutlinedTextField(
                        value = appSearchQuery,
                        onValueChange = { appSearchQuery = it },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        placeholder = { Text("Search installed & Store apps…") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_search_input")
                    )

                    val filteredApps = remember(remoteState.apps, appSearchQuery) {
                        val q = appSearchQuery.trim().lowercase()
                        if (q.isEmpty()) remoteState.apps
                        else remoteState.apps.filter {
                            it.label.lowercase().contains(q) || it.command.lowercase().contains(q)
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredApps, key = { it.id }) { app ->
                            Surface(
                                onClick = { onLaunchApp(app) },
                                enabled = remoteState.status == RemoteClientStatus.CONNECTED,
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .width(88.dp)
                                    .height(74.dp)
                                    .testTag("launch_app_${app.id}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = iconForRemoteApp(app.command),
                                        contentDescription = "Open ${app.label}",
                                        tint = if (remoteState.status == RemoteClientStatus.CONNECTED) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customCommand,
                            onValueChange = { customCommand = it },
                            placeholder = { Text("Run app or URL on PC (e.g. code, winword)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_app_input")
                        )
                        FilledTonalButton(
                            onClick = {
                                val cmd = customCommand.trim()
                                if (cmd.isNotEmpty()) {
                                    onLaunchApp(
                                        RemoteAppShortcut(
                                            id = "custom",
                                            label = cmd,
                                            command = cmd,
                                            isBuiltIn = false
                                        )
                                    )
                                    customCommand = ""
                                }
                            },
                            enabled = remoteState.status == RemoteClientStatus.CONNECTED && customCommand.isNotBlank(),
                            modifier = Modifier
                                .height(56.dp)
                                .testTag("custom_app_launch_button")
                        ) {
                            Text("Open")
                        }
                    }
                }
            }
        }

        item(key = "remote_trackpad") {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (remoteState.status == RemoteClientStatus.CONNECTED) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TouchApp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Precision Touchpad",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = "1-tap: Left • 2-tap: Right • 2-finger: Scroll",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    val dotColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .testTag("remote_trackpad_surface")
                            .remotePointerSurface(
                                enabled = remoteState.status == RemoteClientStatus.CONNECTED,
                                selectTextMode = selectTextMode,
                                dragLockActive = dragLockActive,
                                onResetPointer = onResetPointer,
                                onMouseDelta = onMouseDelta,
                                onScroll = onScroll,
                                onClick = onClick
                            )
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val step = 28.dp.toPx()
                                var x = step
                                while (x < size.width) {
                                    var y = step
                                    while (y < size.height) {
                                        drawCircle(
                                            color = dotColor,
                                            radius = 1.4.dp.toPx(),
                                            center = Offset(x, y)
                                        )
                                        y += step
                                    }
                                    x += step
                                }
                            }

                            if (dragLockActive) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = "DRAG LOCKED",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            if (remoteState.status != RemoteClientStatus.CONNECTED) {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Mouse,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Touchpad unlocks when Windows agent connects",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Ergonomic Left / Drag / Right / Keyboard bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { onClick("left", "click") },
                            enabled = remoteState.status == RemoteClientStatus.CONNECTED,
                            modifier = Modifier
                                .weight(1.2f)
                                .height(48.dp)
                                .testTag("mouse_left_click_button")
                        ) {
                            Text("Left Click")
                        }
                        FilterChip(
                            selected = dragLockActive,
                            onClick = {
                                if (remoteState.status == RemoteClientStatus.CONNECTED) {
                                    dragLockActive = !dragLockActive
                                    onClick("left", if (dragLockActive) "down" else "up")
                                }
                            },
                            label = { Text("Drag") },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("mouse_drag_lock_chip")
                        )
                        FilterChip(
                            selected = selectTextMode,
                            onClick = {
                                if (remoteState.status == RemoteClientStatus.CONNECTED) {
                                    selectTextMode = !selectTextMode
                                }
                            },
                            leadingIcon = { Icon(Icons.Rounded.TextFields, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Select") },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("select_text_mode_chip")
                        )
                        FilledTonalButton(
                            onClick = { onClick("right", "click") },
                            enabled = remoteState.status == RemoteClientStatus.CONNECTED,
                            modifier = Modifier
                                .weight(1.2f)
                                .height(48.dp)
                                .testTag("mouse_right_click_button")
                        ) {
                            Text("Right Click")
                        }
                    }

                    AnimatedVisibility(visible = selectTextMode && remoteState.status == RemoteClientStatus.CONNECTED) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Drag on touchpad to select text area, then copy:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = { onSendKey(0x43, listOf("ctrl")) },
                                modifier = Modifier.testTag("copy_selected_text_button")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy Selection")
                            }
                        }
                    }

                    // Live Keyboard Input Bar + Auto-open Android IME
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                if (keyboardActive) closeAndroidKeyboard() else openAndroidKeyboard()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("toggle_keyboard_button")
                        ) {
                            Icon(
                                imageVector = if (keyboardActive) Icons.Rounded.KeyboardHide else Icons.Rounded.Keyboard,
                                contentDescription = null
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(if (keyboardActive) "Hide Android Keyboard" else "Type with Android Keyboard")
                        }
                    }

                    AnimatedVisibility(visible = keyboardActive || remoteState.pcTypingFocusDetected) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Keyboard,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Box(modifier = Modifier.weight(1f)) {
                                    if (typedPreview.isEmpty()) {
                                        Text(
                                            text = "Keyboard live — type directly to Windows…",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        Text(
                                            text = typedPreview.takeLast(36),
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    BasicTextField(
                                        value = imeBuffer,
                                        onValueChange = { updated ->
                                            val text = updated.text
                                            when {
                                                text.isEmpty() -> {
                                                    onSendKey(0x08, emptyList()) // VK_BACK
                                                    if (typedPreview.isNotEmpty()) {
                                                        typedPreview = typedPreview.dropLast(1)
                                                    }
                                                }
                                                text.startsWith(KEYBOARD_SENTINEL) -> {
                                                    val inserted = text.removePrefix(KEYBOARD_SENTINEL)
                                                    if (inserted.isNotEmpty()) {
                                                        if (inserted.contains('\n')) {
                                                            val parts = inserted.split('\n')
                                                            parts.forEachIndexed { i, part ->
                                                                if (part.isNotEmpty()) onSendText(part)
                                                                if (i < parts.lastIndex) onSendKey(0x0D, emptyList())
                                                            }
                                                        } else {
                                                            onSendText(inserted)
                                                        }
                                                        typedPreview += inserted.replace('\n', ' ')
                                                    }
                                                }
                                                else -> {
                                                    val cleaned = text.replace(KEYBOARD_SENTINEL, "")
                                                    if (cleaned.isNotEmpty()) {
                                                        onSendText(cleaned)
                                                        typedPreview += cleaned
                                                    }
                                                }
                                            }
                                            imeBuffer = TextFieldValue(KEYBOARD_SENTINEL, selection = TextRange(1))
                                        },
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                        keyboardActions = KeyboardActions(
                                            onSend = { onSendKey(0x0D, emptyList()) }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(focusRequester)
                                            .testTag("live_keyboard_input")
                                    )
                                }

                                IconButton(
                                    onClick = { onSendKey(0x0D, emptyList()) },
                                    modifier = Modifier.testTag("keyboard_enter_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardReturn,
                                        contentDescription = "Send Enter key"
                                    )
                                }
                            }
                        }
                    }

                    // Quick PC Keys & Media Remote
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            QuickKeyChip("Esc") { onSendKey(0x1B, emptyList()) }
                        }
                        item {
                            QuickKeyChip("Win") { onSendKey(0x5B, emptyList()) }
                        }
                        item {
                            QuickKeyChip("Alt+Tab") { onSendKey(0x09, listOf("alt")) }
                        }
                        item {
                            QuickKeyChip("Ctrl+C") { onSendKey(0x43, listOf("ctrl")) }
                        }
                        item {
                            QuickKeyChip("Ctrl+V") { onSendKey(0x56, listOf("ctrl")) }
                        }
                        item {
                            QuickKeyChip("Ctrl+Z") { onSendKey(0x5A, listOf("ctrl")) }
                        }
                        item {
                            AssistChip(
                                onClick = { onSendKey(0x25, emptyList()) },
                                label = { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Left arrow", modifier = Modifier.size(16.dp)) }
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { onSendKey(0x26, emptyList()) },
                                label = { Icon(Icons.Rounded.ArrowUpward, contentDescription = "Up arrow", modifier = Modifier.size(16.dp)) }
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { onSendKey(0x28, emptyList()) },
                                label = { Icon(Icons.Rounded.ArrowDownward, contentDescription = "Down arrow", modifier = Modifier.size(16.dp)) }
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { onSendKey(0x27, emptyList()) },
                                label = { Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Right arrow", modifier = Modifier.size(16.dp)) }
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { onSendKey(0xB3, emptyList()) },
                                label = { Icon(Icons.Rounded.PlayArrow, contentDescription = "Play/Pause media", modifier = Modifier.size(16.dp)) }
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { onSendKey(0xAF, emptyList()) },
                                label = { Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Volume Up", modifier = Modifier.size(16.dp)) }
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { onSendKey(0xAD, emptyList()) },
                                label = { Icon(Icons.AutoMirrored.Rounded.VolumeOff, contentDescription = "Mute", modifier = Modifier.size(16.dp)) }
                            )
                        }
                    }
                }
            }
        }

        item(key = "dynamic_sync_share_card") {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Dynamic Sync & Screen Share",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Button(
                        onClick = onToggleScreenShareToPc,
                        enabled = remoteState.status == RemoteClientStatus.CONNECTED,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("share_screen_to_pc_button")
                    ) {
                        Icon(
                            imageVector = if (remoteState.isScreenSharingToPc) Icons.Rounded.StopScreenShare else Icons.Rounded.ScreenShare,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (remoteState.isScreenSharingToPc) "Stop Sharing Screen to Windows" else "Share Android Screen to Windows")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Dynamic PC Live View & Scroll Sync",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Mirror PC screen live on Android so scrolling or camera/app updates sync in real time.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = remoteState.dynamicScreenSync,
                            onCheckedChange = onDynamicScreenSyncChanged,
                            enabled = remoteState.status == RemoteClientStatus.CONNECTED,
                            modifier = Modifier.testTag("dynamic_screen_sync_switch")
                        )
                    }

                    val pcBitmap = remember(remoteState.pcScreenFrameSeq) {
                        remoteState.pcScreenFrameJpeg?.let { bytes ->
                            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
                        }
                    }
                    if (remoteState.dynamicScreenSync && pcBitmap != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .testTag("dynamic_pc_live_view")
                                .remotePointerSurface(
                                    enabled = remoteState.status == RemoteClientStatus.CONNECTED,
                                    selectTextMode = selectTextMode,
                                    dragLockActive = dragLockActive,
                                    onResetPointer = onResetPointer,
                                    onMouseDelta = onMouseDelta,
                                    onScroll = onScroll,
                                    onClick = onClick
                                )
                        ) {
                            Image(
                                bitmap = pcBitmap,
                                contentDescription = "Live PC Screen Sync",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }

        item(key = "dynamic_clipboard_card") {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Column {
                                Text(
                                    text = "Dynamic Clipboard Sync",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Copy on phone, then long-press or Ctrl+V paste normally across Windows apps.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = remoteState.dynamicClipboardSync,
                            onCheckedChange = onDynamicClipboardChanged,
                            modifier = Modifier.testTag("dynamic_clipboard_switch")
                        )
                    }

                    if (remoteState.lastSyncedClipboard.isNotEmpty()) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Synced: \"${remoteState.lastSyncedClipboard.take(90)}\"",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onSyncClipboardNow,
                            enabled = remoteState.status == RemoteClientStatus.CONNECTED,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("push_clipboard_now_button")
                        ) {
                            Text("Sync Phone Clipboard → PC")
                        }
                    }
                }
            }
        }

        item(key = "precision_tuning_card") {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Accuracy & Keyboard Behavior",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Dynamic Cursor Sensitivity",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = String.format(java.util.Locale.US, "%.2fx", remoteState.sensitivity),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = remoteState.sensitivity,
                            onValueChange = onSensitivityChanged,
                            valueRange = 0.5f..2.8f,
                            modifier = Modifier.testTag("remote_sensitivity_slider")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Open Android Keyboard",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Automatically pops up keyboard when you click a text box on Windows.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = remoteState.autoKeyboardOnFocus,
                            onCheckedChange = onAutoKeyboardChanged,
                            modifier = Modifier.testTag("auto_keyboard_switch")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteStatusBanner(
    hotspotStatus: HotspotStatus,
    remoteState: RemoteSessionState,
    onStartHotspot: () -> Unit,
    onOpenConnectGuide: () -> Unit
) {
    val isConnected = remoteState.status == RemoteClientStatus.CONNECTED
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (isConnected) {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            1.dp,
            if (isConnected) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DesktopWindows,
                        contentDescription = null,
                        tint = if (isConnected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = when (remoteState.status) {
                                RemoteClientStatus.DISCONNECTED -> "Remote PC Inactive"
                                RemoteClientStatus.WAITING_FOR_PC -> "Waiting for Windows Agent"
                                RemoteClientStatus.CONNECTED -> remoteState.pcName ?: "Windows PC Connected"
                            },
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = when {
                                hotspotStatus !is HotspotStatus.Active ->
                                    "Start Local-Only Hotspot first, then run PulseBeam-Remote.cmd on Windows."
                                remoteState.status == RemoteClientStatus.WAITING_FOR_PC ->
                                    "Open ${hotspotStatus.portalUrl} on Windows & run PulseBeam-Remote.cmd."
                                else ->
                                    "UDP + TCP local link • ${remoteState.pcHostAddress ?: ""}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (isConnected) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = remoteState.rttLatencyMs?.let { "${it} ms" } ?: "<5 ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            if (hotspotStatus !is HotspotStatus.Active) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onStartHotspot,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("remote_start_hotspot_button")
                    ) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Start Hotspot")
                    }
                    OutlinedButton(
                        onClick = onOpenConnectGuide,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Setup Guide")
                    }
                }
            } else if (!isConnected) {
                TextButton(
                    onClick = onOpenConnectGuide,
                    modifier = Modifier.testTag("remote_open_guide_button")
                ) {
                    Text("Need help connecting Windows? View 4-step Setup Guide")
                }
            }
        }
    }
}

@Composable
private fun QuickKeyChip(
    label: String,
    onClick: () -> Unit
) {
    AssistChip(
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium
            )
        }
    )
}

@Composable
private fun Modifier.remotePointerSurface(
    enabled: Boolean,
    selectTextMode: Boolean,
    dragLockActive: Boolean,
    onResetPointer: () -> Unit,
    onMouseDelta: (dxPx: Float, dyPx: Float, dtMs: Long) -> Unit,
    onScroll: (wheelDelta: Int, horizontal: Boolean) -> Unit,
    onClick: (button: String, action: String) -> Unit
): Modifier {
    val currentEnabled by rememberUpdatedState(enabled)
    val currentSelectText by rememberUpdatedState(selectTextMode)
    val currentDragLock by rememberUpdatedState(dragLockActive)
    val currentReset by rememberUpdatedState(onResetPointer)
    val currentDelta by rememberUpdatedState(onMouseDelta)
    val currentScroll by rememberUpdatedState(onScroll)
    val currentClick by rememberUpdatedState(onClick)

    return this.pointerInput(Unit) {
        var lastTapUpMs = 0L
        awaitEachGesture {
            val firstDown = awaitFirstDown(requireUnconsumed = false)
            if (!currentEnabled) return@awaitEachGesture
            firstDown.consume()
            currentReset()

            val downTime = System.currentTimeMillis()
            var prevTime = downTime
            var totalMove = 0f
            var maxPointers = 1
            var twoFingerScrollAccumY = 0f
            var twoFingerScrollAccumX = 0f
            var selectionDragging = false

            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) break
                maxPointers = maxOf(maxPointers, pressed.size)

                val now = System.currentTimeMillis()
                val dt = (now - prevTime).coerceAtLeast(1L)
                prevTime = now

                if (pressed.size == 1 && maxPointers == 1) {
                    val change = pressed.first()
                    val delta = change.positionChange()
                    val dist = hypot(delta.x, delta.y)
                    totalMove += dist
                    if (currentSelectText && !currentDragLock && !selectionDragging && totalMove > 6f) {
                        selectionDragging = true
                        currentClick("left", "down")
                    }
                    if (dist > 0.25f) {
                        currentDelta(delta.x, delta.y, dt)
                    }
                    change.consume()
                } else if (pressed.size >= 2) {
                    val avgDy = pressed.map { it.positionChange().y }.average().toFloat()
                    val avgDx = pressed.map { it.positionChange().x }.average().toFloat()
                    totalMove += hypot(avgDx, avgDy)
                    twoFingerScrollAccumY += avgDy
                    twoFingerScrollAccumX += avgDx

                    if (abs(twoFingerScrollAccumY) >= 14f) {
                        val wheel = (-twoFingerScrollAccumY * 4.5f).roundToInt()
                        currentScroll(wheel, false)
                        twoFingerScrollAccumY = 0f
                    }
                    if (abs(twoFingerScrollAccumX) >= 18f) {
                        val hWheel = (twoFingerScrollAccumX * 4.5f).roundToInt()
                        currentScroll(hWheel, true)
                        twoFingerScrollAccumX = 0f
                    }
                    pressed.forEach { it.consume() }
                }
            }

            if (selectionDragging) {
                currentClick("left", "up")
            } else {
                val elapsed = System.currentTimeMillis() - downTime
                if (totalMove < 14f && elapsed < 260L) {
                    if (maxPointers >= 2) {
                        currentClick("right", "click")
                    } else {
                        val now = System.currentTimeMillis()
                        if (now - lastTapUpMs < 260L) {
                            currentClick("left", "dbl")
                            lastTapUpMs = 0L
                        } else {
                            currentClick("left", "click")
                            lastTapUpMs = now
                        }
                    }
                }
            }
        }
    }
}

private fun iconForRemoteApp(command: String): ImageVector {
    val cmd = command.lowercase()
    return when {
        cmd.contains("explorer") -> Icons.Rounded.Folder
        cmd.contains("browser") || cmd.contains("chrome") || cmd.contains("edge") -> Icons.Rounded.Language
        cmd.contains("notepad") || cmd.contains("word") -> Icons.Rounded.EditNote
        cmd.contains("terminal") || cmd.contains("cmd") || cmd.contains("powershell") -> Icons.Rounded.Terminal
        cmd.contains("calc") -> Icons.Rounded.Calculate
        cmd.contains("settings") -> Icons.Rounded.Settings
        cmd.contains("snip") -> Icons.Rounded.ScreenshotMonitor
        else -> Icons.Rounded.DesktopWindows
    }
}
