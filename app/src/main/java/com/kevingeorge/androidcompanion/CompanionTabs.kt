package com.kevingeorge.androidcompanion

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Installed app metadata for the notification mirroring allowlist UI.
 * Author: kevingeorge
 */
data class InstalledAppInfo(
    val packageName: String,
    val label: String
)

@Composable
fun SavedPcsCard(
    profiles: List<SavedPcProfile>,
    activeProfileId: String?,
    onSelectProfile: (SavedPcProfile) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onClearPin: (String) -> Unit
) {
    if (profiles.isEmpty()) return

    Card(modifier = Modifier.fillMaxWidth(0.95f)) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Saved PCs", style = MaterialTheme.typography.titleSmall)

            profiles.forEachIndexed { index, profile ->
                if (index > 0) HorizontalDivider()
                val isActive = profile.id == activeProfileId
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectProfile(profile) }
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val title = if (isActive) "${profile.name} (Active)" else profile.name
                            Text(title, style = MaterialTheme.typography.bodyMedium)
                            val flags = buildList {
                                add(if (profile.useTls) "TLS" else "WS")
                                if (profile.pairingToken.isNotBlank()) add("Token")
                                if (profile.certPinSha256.isNotBlank()) add("Pinned")
                            }.joinToString(" · ")
                            Text(
                                "${profile.displayAddress()} · $flags",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (profile.certPinSha256.isNotBlank()) {
                            TextButton(onClick = { onClearPin(profile.id) }) {
                                Text("Unpin")
                            }
                        }
                        TextButton(onClick = { onDeleteProfile(profile.id) }) {
                            Text("Remove")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TransfersCard(
    transfers: List<TransferProgress>,
    onClearCompleted: () -> Unit
) {
    if (transfers.isEmpty()) return

    Card(modifier = Modifier.fillMaxWidth(0.95f)) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("File Transfers", style = MaterialTheme.typography.titleSmall)
                if (transfers.any { it.status != TransferProgress.Status.IN_PROGRESS }) {
                    TextButton(onClick = onClearCompleted) {
                        Text("Clear")
                    }
                }
            }

            transfers.forEachIndexed { index, transfer ->
                if (index > 0) HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val dirLabel = if (transfer.direction == TransferProgress.Direction.UPLOAD) "↑" else "↓"
                    val statusLabel = when (transfer.status) {
                        TransferProgress.Status.IN_PROGRESS -> "In progress"
                        TransferProgress.Status.COMPLETED -> "Completed"
                        TransferProgress.Status.FAILED -> transfer.errorMessage ?: "Failed"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "$dirLabel ${transfer.fileName}",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (transfer.status == TransferProgress.Status.IN_PROGRESS) {
                        LinearProgressIndicator(
                            progress = { transfer.progressFraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryTab(
    history: List<ClipboardHistoryItem>,
    isConnected: Boolean,
    onCopyClick: (String) -> Unit,
    onResendClick: (String) -> Unit,
    onOpenUrlOnPhone: (String) -> Unit,
    onOpenUrlOnPc: (String) -> Unit,
    onClearHistory: () -> Unit
) {
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Clipboard History", style = MaterialTheme.typography.headlineSmall)
            if (history.isNotEmpty()) {
                TextButton(onClick = onClearHistory) {
                    Text("Clear")
                }
            }
        }

        if (history.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Synced and pushed clipboard items will appear here (up to ${ClipboardHistoryBuffer.MAX_ITEMS} recent entries).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(history, key = { it.id }) { item ->
                    val directionLabel = if (item.direction == ClipboardHistoryItem.SyncDirection.FROM_PC) {
                        "PC → Phone"
                    } else {
                        "Phone → PC"
                    }
                    val url = remember(item.text) { item.extractFirstUrl() }

                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = directionLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = timeFormat.format(Date(item.timestamp)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Text(
                                text = item.text,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onCopyClick(item.text) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Copy")
                                }
                                Button(
                                    onClick = { onResendClick(item.text) },
                                    enabled = isConnected,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Send to PC")
                                }
                            }

                            if (url != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TextButton(
                                        onClick = { onOpenUrlOnPhone(url) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Open on Phone")
                                    }
                                    TextButton(
                                        onClick = { onOpenUrlOnPc(url) },
                                        enabled = isConnected,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Open on PC")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RemoteTab(
    isConnected: Boolean,
    onSendCommand: (RemoteCommand) -> Unit
) {
    var volumeLevel by remember { mutableFloatStateOf(50f) }
    var urlInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("PC Remote Control", style = MaterialTheme.typography.headlineSmall)

        if (!isConnected) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Connect to windows-companion on the Sync tab to enable remote controls.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Media Playback", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSendCommand(RemoteCommand(RemoteCommand.CommandAction.MEDIA_PREV)) },
                        enabled = isConnected,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Prev")
                    }
                    Button(
                        onClick = { onSendCommand(RemoteCommand(RemoteCommand.CommandAction.MEDIA_PLAY_PAUSE)) },
                        enabled = isConnected,
                        modifier = Modifier.weight(1.2f)
                    ) {
                        Text("Play / Pause")
                    }
                    OutlinedButton(
                        onClick = { onSendCommand(RemoteCommand(RemoteCommand.CommandAction.MEDIA_NEXT)) },
                        enabled = isConnected,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Next")
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("PC Volume (${volumeLevel.toInt()}%)", style = MaterialTheme.typography.titleMedium)
                    TextButton(
                        onClick = { onSendCommand(RemoteCommand(RemoteCommand.CommandAction.VOLUME_MUTE)) },
                        enabled = isConnected
                    ) {
                        Text("Mute Toggle")
                    }
                }
                Slider(
                    value = volumeLevel,
                    onValueChange = { volumeLevel = it },
                    valueRange = 0f..100f,
                    enabled = isConnected,
                    onValueChangeFinished = {
                        onSendCommand(
                            RemoteCommand(
                                action = RemoteCommand.CommandAction.VOLUME_SET,
                                value = volumeLevel.toInt().toString()
                            )
                        )
                    }
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Quick PC Actions", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSendCommand(RemoteCommand(RemoteCommand.CommandAction.LOCK_PC)) },
                        enabled = isConnected,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Lock PC")
                    }
                    OutlinedButton(
                        onClick = { onSendCommand(RemoteCommand(RemoteCommand.CommandAction.SLEEP_PC)) },
                        enabled = isConnected,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Sleep PC")
                    }
                }

                HorizontalDivider()

                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("Open URL on PC") },
                    placeholder = { Text("https://example.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val trimmed = urlInput.trim()
                        if (trimmed.isNotEmpty()) {
                            onSendCommand(
                                RemoteCommand(
                                    action = RemoteCommand.CommandAction.OPEN_URL,
                                    value = trimmed
                                )
                            )
                            urlInput = ""
                        }
                    },
                    enabled = isConnected && urlInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open URL on Windows")
                }
            }
        }
    }
}

@Composable
fun MirrorTab(
    hasNotificationAccess: Boolean,
    mirrorEnabled: Boolean,
    allowedPackages: Set<String>,
    installedApps: List<InstalledAppInfo>,
    onOpenNotificationAccessSettings: () -> Unit,
    onMirrorToggle: (Boolean) -> Unit,
    onToggleAppPackage: (String) -> Unit,
    onClearAllowlist: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredApps = remember(installedApps, searchQuery) {
        if (searchQuery.isBlank()) {
            installedApps
        } else {
            val q = searchQuery.trim()
            installedApps.filter {
                it.label.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Notification Mirroring", style = MaterialTheme.typography.headlineSmall)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (hasNotificationAccess) {
                        "Notification Listener access is granted."
                    } else {
                        "Grant Notification Access so android-companion can mirror alerts to your PC."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedButton(
                    onClick = onOpenNotificationAccessSettings,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (hasNotificationAccess) "Manage Notification Access" else "Enable Notification Access")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Mirror notifications to PC", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = mirrorEnabled,
                        onCheckedChange = onMirrorToggle,
                        enabled = hasNotificationAccess
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val scopeText = if (allowedPackages.isEmpty()) {
                "Allowlist: All apps"
            } else {
                "Allowlist: ${allowedPackages.size} selected"
            }
            Text(scopeText, style = MaterialTheme.typography.titleSmall)
            if (allowedPackages.isNotEmpty()) {
                TextButton(onClick = onClearAllowlist) {
                    Text("Mirror All")
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("Filter apps") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(2.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(filteredApps, key = { it.packageName }) { app ->
                val isSelected = app.packageName in allowedPackages
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleAppPackage(app.packageName) }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onToggleAppPackage(app.packageName) }
                    )
                    Column(modifier = Modifier.padding(start = 8.dp)) {
                        Text(app.label, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            app.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
