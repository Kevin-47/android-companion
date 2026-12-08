package com.kevingeorge.androidcompanion

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.kevingeorge.androidcompanion.ui.theme.AndroidCompanionTheme
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

/**
 * Main entry point for android-companion.
 * Handles QR/manual/mDNS pairing, Share Sheet text forwarding, and clipboard push.
 * Author: kevingeorge
 */
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModel()
    private val nsdDiscoveryManager: NsdDiscoveryManager by inject()
    private var pendingTilePush = false
    private val hasNotificationAccessState = mutableStateOf(false)

    private val pickFilesLauncher =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) {
                sendFilesToService(uris)
                showToast("Sending ${uris.size} file(s) to Windows")
            }
        }

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (!isGranted) {
                Log.w(TAG, "Notification permission denied; foreground notification will be hidden")
                showToast("Notification permission denied. Sync will run without status notification.")
            }
            viewModel.serverAddress.value?.let { address ->
                startOrReconnectService(address)
            } ?: showToast("Server address not set. Scan QR code or enter address.")
        }

    private val scanQrCodeLauncher: ActivityResultLauncher<ScanOptions> =
        registerForActivityResult(ScanContract()) { result ->
            val contents = result.contents
            if (contents == null) {
                showToast("QR scan cancelled")
                return@registerForActivityResult
            }

            val parsed = ConnectionConfig.parse(contents)
            if (parsed != null) {
                val profile = SavedPcProfile.fromConnectionConfig(parsed)
                applyAndConnectProfile(profile)
            } else {
                val errorMsg = "Could not parse server address from QR code"
                Log.w(TAG, "$errorMsg: $contents")
                ClipboardState.updateStatus(ConnectionStatus.ERROR, errorMsg)
                showToast(errorMsg)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hasNotificationAccessState.value = isNotificationListenerEnabled()

        handleIncomingIntent(intent)

        setContent {
            val connectionStatus by viewModel.connectionStatus.collectAsStateWithLifecycle()
            val serverAddress by viewModel.serverAddress.collectAsStateWithLifecycle()
            val lastError by viewModel.lastError.collectAsStateWithLifecycle()
            val lastSyncedText by viewModel.lastSyncedText.collectAsStateWithLifecycle()
            val lastPushedText by viewModel.lastPushedText.collectAsStateWithLifecycle()
            val autoPushOnFocus by viewModel.autoPushOnFocus.collectAsStateWithLifecycle()
            val discoveredDevices by viewModel.discoveredDevices.collectAsStateWithLifecycle()
            val isDiscovering by viewModel.isDiscovering.collectAsStateWithLifecycle()
            val clipboardHistory by viewModel.clipboardHistory.collectAsStateWithLifecycle()
            val transfers by viewModel.transfers.collectAsStateWithLifecycle()
            val mirrorEnabled by viewModel.notificationMirrorEnabled.collectAsStateWithLifecycle()
            val mirroredPackages by viewModel.mirroredAppPackages.collectAsStateWithLifecycle()
            val savedProfiles by viewModel.savedProfiles.collectAsStateWithLifecycle()
            val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
            val isNetworkAvailable by viewModel.isNetworkAvailable.collectAsStateWithLifecycle()
            val authPromptNonce by viewModel.authPromptNonce.collectAsStateWithLifecycle()
            val hasNotificationAccess by hasNotificationAccessState
            val installedApps = remember { loadInstalledApps() }
            var selectedTab by remember { mutableIntStateOf(0) }
            var showManualDialog by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                viewModel.initializePersistence()
                val initialProfile = viewModel.activeProfile.value
                val initialAddress = initialProfile?.displayAddress() ?: viewModel.serverAddress.value
                if (!initialAddress.isNullOrEmpty() &&
                    viewModel.connectionStatus.value == ConnectionStatus.DISCONNECTED
                ) {
                    checkPermissionAndStartOrReconnectService(
                        address = initialAddress,
                        useTls = initialProfile?.useTls ?: false,
                        pairingToken = initialProfile?.pairingToken.orEmpty(),
                        certPin = initialProfile?.certPinSha256.orEmpty()
                    )
                }
            }

            AndroidCompanionTheme {
                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            val tabs = listOf("Sync", "History", "Remote", "Mirror")
                            tabs.forEachIndexed { index, label ->
                                NavigationBarItem(
                                    selected = selectedTab == index,
                                    onClick = { selectedTab = index },
                                    icon = {
                                        val badge = when (index) {
                                            1 -> if (clipboardHistory.isNotEmpty()) "${clipboardHistory.size}" else "H"
                                            2 -> "R"
                                            3 -> "M"
                                            else -> "S"
                                        }
                                        Text(badge, style = MaterialTheme.typography.labelLarge)
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            when (selectedTab) {
                                0 -> MainScreen(
                                    connectionStatus = connectionStatus,
                                    serverAddress = serverAddress,
                                    lastError = lastError,
                                    lastSyncedText = lastSyncedText,
                                    lastPushedText = lastPushedText,
                                    autoPushOnFocus = autoPushOnFocus,
                                    discoveredDevices = discoveredDevices,
                                    isDiscovering = isDiscovering,
                                    transfers = transfers,
                                    savedProfiles = savedProfiles,
                                    activeProfileId = activeProfile?.id,
                                    isNetworkAvailable = isNetworkAvailable,
                                    onScanClick = { launchQrScanner() },
                                    onManualEntryClick = { showManualDialog = true },
                                    onSendClipboardClick = { pushCurrentClipboardToPc(showFeedback = true) },
                                    onSendFilesClick = { pickFilesLauncher.launch(arrayOf("*/*")) },
                                    onClearCompletedTransfers = { viewModel.clearCompletedTransfers() },
                                    onSelectProfile = { profile -> applyAndConnectProfile(profile) },
                                    onDeleteProfile = { profileId -> viewModel.removeProfile(profileId) },
                                    onClearProfilePin = { profileId ->
                                        viewModel.clearCertificatePin(profileId)
                                        showToast("Cleared TLS certificate pin")
                                    },
                                    onAutoPushToggle = { enabled ->
                                        viewModel.updateAutoPushOnFocus(enabled)
                                    },
                                    onToggleDiscoveryClick = {
                                        if (isDiscovering) {
                                            nsdDiscoveryManager.stopDiscovery()
                                        } else {
                                            nsdDiscoveryManager.startDiscovery()
                                        }
                                    },
                                    onDiscoveredDeviceClick = { device ->
                                        nsdDiscoveryManager.stopDiscovery()
                                        val profile = SavedPcProfile(
                                            id = "${device.host}:${device.port}:ws",
                                            name = device.name,
                                            host = device.host,
                                            port = device.port
                                        )
                                        applyAndConnectProfile(profile)
                                    },
                                    onToggleServiceClick = {
                                        val isRunning = connectionStatus == ConnectionStatus.CONNECTED ||
                                            connectionStatus == ConnectionStatus.CONNECTING
                                        if (isRunning) {
                                            stopSyncService()
                                        } else {
                                            val profile = activeProfile
                                            val addr = profile?.displayAddress() ?: serverAddress
                                            if (!addr.isNullOrBlank()) {
                                                checkPermissionAndStartOrReconnectService(
                                                    address = addr,
                                                    useTls = profile?.useTls ?: false,
                                                    pairingToken = profile?.pairingToken.orEmpty(),
                                                    certPin = profile?.certPinSha256.orEmpty()
                                                )
                                            } else {
                                                showToast("Scan PC QR code or enter address first")
                                            }
                                        }
                                    }
                                )
                                1 -> HistoryTab(
                                    history = clipboardHistory,
                                    isConnected = connectionStatus == ConnectionStatus.CONNECTED,
                                    onCopyClick = { text -> copyToPhoneClipboard(text) },
                                    onResendClick = { text ->
                                        sendTextToService(text)
                                        showToast("Sent to PC")
                                    },
                                    onOpenUrlOnPhone = { url -> openUrlOnPhone(url) },
                                    onOpenUrlOnPc = { url ->
                                        sendCommandToPc(
                                            RemoteCommand(RemoteCommand.CommandAction.OPEN_URL, url)
                                        )
                                        showToast("Opening URL on PC")
                                    },
                                    onClearHistory = { viewModel.clearClipboardHistory() }
                                )
                                2 -> RemoteTab(
                                    isConnected = connectionStatus == ConnectionStatus.CONNECTED,
                                    onSendCommand = { cmd ->
                                        sendCommandToPc(cmd)
                                        if (cmd.action == RemoteCommand.CommandAction.OPEN_URL) {
                                            showToast("Sent URL to PC")
                                        }
                                    }
                                )
                                3 -> MirrorTab(
                                    hasNotificationAccess = hasNotificationAccess,
                                    mirrorEnabled = mirrorEnabled,
                                    allowedPackages = mirroredPackages,
                                    installedApps = installedApps,
                                    onOpenNotificationAccessSettings = {
                                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                    },
                                    onMirrorToggle = { enabled ->
                                        viewModel.updateNotificationMirrorEnabled(enabled)
                                    },
                                    onToggleAppPackage = { pkg ->
                                        val updated = mirroredPackages.toMutableSet().apply {
                                            if (!add(pkg)) remove(pkg)
                                        }
                                        viewModel.updateMirroredAppPackages(updated)
                                    },
                                    onClearAllowlist = {
                                        viewModel.updateMirroredAppPackages(emptySet())
                                    }
                                )
                            }
                        }

                        if (showManualDialog) {
                            ManualAddressDialog(
                                initialValue = serverAddress.orEmpty(),
                                initialName = activeProfile?.name.orEmpty(),
                                initialUseTls = activeProfile?.useTls ?: false,
                                initialToken = activeProfile?.pairingToken.orEmpty(),
                                onDismiss = { showManualDialog = false },
                                onConfirm = { input, name, useTls, token ->
                                    val parsed = ConnectionConfig.parse(input)
                                    if (parsed != null) {
                                        showManualDialog = false
                                        val merged = parsed.copy(
                                            useTls = parsed.useTls || useTls,
                                            pairingToken = parsed.pairingToken.ifBlank { token.trim() }
                                        )
                                        val profile = SavedPcProfile.fromConnectionConfig(
                                            config = merged,
                                            name = name.ifBlank { merged.displayAddress() }
                                        )
                                        applyAndConnectProfile(profile)
                                    } else {
                                        showToast("Enter a valid IP or host:port (e.g. 192.168.1.5:8081)")
                                    }
                                }
                            )
                        }

                        val pendingNonce = authPromptNonce
                        if (!pendingNonce.isNullOrBlank()) {
                            PinAuthDialog(
                                onDismiss = { viewModel.dismissAuthPrompt() },
                                onSubmitPin = { pin ->
                                    submitAuthPinToService(pendingNonce, pin)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        hasNotificationAccessState.value = isNotificationListenerEnabled()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return

        if (pendingTilePush) {
            pendingTilePush = false
            pushCurrentClipboardToPc(showFeedback = true)
        } else if (viewModel.autoPushOnFocus.value &&
            viewModel.connectionStatus.value == ConnectionStatus.CONNECTED
        ) {
            pushCurrentClipboardToPc(showFeedback = false)
        }
    }

    override fun onDestroy() {
        nsdDiscoveryManager.stopDiscovery()
        super.onDestroy()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (streamUri != null) {
                    sendFilesToService(listOf(streamUri))
                    showToast("Sending shared file to Windows")
                } else if (intent.type == "text/plain") {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                    if (!sharedText.isNullOrEmpty()) {
                        sendTextToService(sharedText)
                        showToast("Sent shared text to Windows")
                    }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                val streamUris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (!streamUris.isNullOrEmpty()) {
                    sendFilesToService(streamUris)
                    showToast("Sending ${streamUris.size} shared files to Windows")
                }
            }
            ACTION_PUSH_CLIPBOARD_FROM_TILE -> {
                pendingTilePush = true
            }
        }
    }

    private fun pushCurrentClipboardToPc(showFeedback: Boolean) {
        val clipboardManager = ContextCompat.getSystemService(this, ClipboardManager::class.java)
        val clip = clipboardManager?.primaryClip
        val text = if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0)?.text?.toString()
        } else {
            null
        }

        if (text.isNullOrEmpty()) {
            if (showFeedback) showToast("Clipboard is empty")
            return
        }

        if (!showFeedback &&
            (text == viewModel.lastSyncedText.value || text == viewModel.lastPushedText.value)
        ) {
            return
        }

        sendTextToService(text)
        if (showFeedback) {
            showToast("Clipboard sent to PC")
        }
    }

    private fun sendTextToService(text: String) {
        val serviceIntent = Intent(this, ClipboardSyncService::class.java).apply {
            action = ClipboardSyncService.ACTION_SEND_TEXT
            putExtra(ClipboardSyncService.EXTRA_TEXT, text)
        }
        startCompanionService(serviceIntent)
    }

    private fun sendFilesToService(uris: List<Uri>) {
        val serviceIntent = Intent(this, ClipboardSyncService::class.java).apply {
            action = ClipboardSyncService.ACTION_SEND_FILES
            putParcelableArrayListExtra(ClipboardSyncService.EXTRA_FILE_URIS, ArrayList(uris))
        }
        startCompanionService(serviceIntent)
    }

    private fun sendCommandToPc(command: RemoteCommand) {
        val serviceIntent = Intent(this, ClipboardSyncService::class.java).apply {
            action = ClipboardSyncService.ACTION_SEND_COMMAND
            putExtra(ClipboardSyncService.EXTRA_COMMAND_JSON, command.toJson())
        }
        startCompanionService(serviceIntent)
    }

    private fun startCompanionService(serviceIntent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
    }

    private fun copyToPhoneClipboard(text: String) {
        val clipboardManager = ContextCompat.getSystemService(this, ClipboardManager::class.java)
        clipboardManager?.setPrimaryClip(ClipData.newPlainText("History Copy", text))
        showToast("Copied to phone clipboard")
    }

    private fun openUrlOnPhone(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            showToast("Unable to open URL: ${e.message}")
        }
    }

    @Composable
    fun MainScreen(
        connectionStatus: ConnectionStatus,
        serverAddress: String?,
        lastError: String?,
        lastSyncedText: String?,
        lastPushedText: String?,
        autoPushOnFocus: Boolean,
        discoveredDevices: List<DiscoveredDevice>,
        isDiscovering: Boolean,
        transfers: List<TransferProgress>,
        savedProfiles: List<SavedPcProfile>,
        activeProfileId: String?,
        isNetworkAvailable: Boolean,
        onScanClick: () -> Unit,
        onManualEntryClick: () -> Unit,
        onSendClipboardClick: () -> Unit,
        onSendFilesClick: () -> Unit,
        onClearCompletedTransfers: () -> Unit,
        onSelectProfile: (SavedPcProfile) -> Unit,
        onDeleteProfile: (String) -> Unit,
        onClearProfilePin: (String) -> Unit,
        onAutoPushToggle: (Boolean) -> Unit,
        onToggleDiscoveryClick: () -> Unit,
        onDiscoveredDeviceClick: (DiscoveredDevice) -> Unit,
        onToggleServiceClick: () -> Unit
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("android-companion", style = MaterialTheme.typography.headlineLarge)
            Text(
                "Windows Companion Bridge",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val (statusText, statusColor) = when (connectionStatus) {
                ConnectionStatus.DISCONNECTED -> "Disconnected" to MaterialTheme.colorScheme.onSurfaceVariant
                ConnectionStatus.CONNECTING -> "Connecting..." to Color(0xFFFFA500)
                ConnectionStatus.CONNECTED -> "Connected" to Color(0xFF2E7D32)
                ConnectionStatus.ERROR -> "Connection Error" to MaterialTheme.colorScheme.error
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Status: ")
                Text(statusText, color = statusColor, style = MaterialTheme.typography.titleMedium)
                if (connectionStatus == ConnectionStatus.CONNECTING) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(18.dp),
                        strokeWidth = 2.dp
                    )
                }
            }

            Text(
                "PC Address: ${serverAddress ?: "Not Set"}",
                style = MaterialTheme.typography.bodyMedium
            )

            if (!isNetworkAvailable) {
                Text(
                    "Wi-Fi / Network offline — will auto-reconnect when available",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
            }

            if (!lastSyncedText.isNullOrEmpty()) {
                Text(
                    text = "Received from PC: $lastSyncedText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }

            if (!lastPushedText.isNullOrEmpty()) {
                Text(
                    text = "Sent to PC: $lastPushedText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onScanClick,
                modifier = Modifier.fillMaxWidth(0.85f)
            ) {
                Text("Scan PC QR Code")
            }

            OutlinedButton(
                onClick = onManualEntryClick,
                modifier = Modifier.fillMaxWidth(0.85f)
            ) {
                Text("Enter Address Manually")
            }

            Button(
                onClick = onToggleServiceClick,
                enabled = !serverAddress.isNullOrEmpty() && connectionStatus != ConnectionStatus.CONNECTING,
                modifier = Modifier.fillMaxWidth(0.85f)
            ) {
                val buttonText = when (connectionStatus) {
                    ConnectionStatus.DISCONNECTED, ConnectionStatus.ERROR -> "Connect"
                    ConnectionStatus.CONNECTING -> "Connecting..."
                    ConnectionStatus.CONNECTED -> "Disconnect"
                }
                Text(buttonText)
            }

            Button(
                onClick = onSendClipboardClick,
                enabled = connectionStatus == ConnectionStatus.CONNECTED,
                modifier = Modifier.fillMaxWidth(0.85f)
            ) {
                Text("Send Clipboard to PC")
            }

            OutlinedButton(
                onClick = onSendFilesClick,
                enabled = connectionStatus == ConnectionStatus.CONNECTED,
                modifier = Modifier.fillMaxWidth(0.85f)
            ) {
                Text("Send Files / Images to PC")
            }

            TransfersCard(
                transfers = transfers,
                onClearCompleted = onClearCompletedTransfers
            )

            SavedPcsCard(
                profiles = savedProfiles,
                activeProfileId = activeProfileId,
                onSelectProfile = onSelectProfile,
                onDeleteProfile = onDeleteProfile,
                onClearPin = onClearProfilePin
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Auto-push clipboard on open",
                    style = MaterialTheme.typography.bodyMedium
                )
                Switch(
                    checked = autoPushOnFocus,
                    onCheckedChange = onAutoPushToggle
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(0.95f)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Nearby PCs (mDNS)", style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = onToggleDiscoveryClick) {
                            Text(if (isDiscovering) "Stop" else "Scan LAN")
                        }
                    }

                    if (isDiscovering && discoveredDevices.isEmpty()) {
                        Text(
                            "Searching for windows-companion on Wi-Fi...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (discoveredDevices.isEmpty()) {
                        Text(
                            "No devices discovered yet. Tap Scan LAN to search.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        discoveredDevices.forEachIndexed { index, device ->
                            if (index > 0) HorizontalDivider()
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onDiscoveredDeviceClick(device) }
                                    .padding(vertical = 6.dp)
                            ) {
                                Text(device.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    device.displayAddress,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (connectionStatus == ConnectionStatus.ERROR) {
                Text(
                    text = lastError ?: "Connection failed. Check windows-companion server, Wi-Fi, and address.",
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    @Composable
    private fun ManualAddressDialog(
        initialValue: String,
        initialName: String,
        initialUseTls: Boolean,
        initialToken: String,
        onDismiss: () -> Unit,
        onConfirm: (address: String, name: String, useTls: Boolean, token: String) -> Unit
    ) {
        var text by remember { mutableStateOf(initialValue) }
        var name by remember { mutableStateOf(initialName) }
        var useTls by remember { mutableStateOf(initialUseTls) }
        var token by remember { mutableStateOf(initialToken) }

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("PC Server Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("PC Name (optional)") },
                        placeholder = { Text("Workstation") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("Host or IP:Port") },
                        placeholder = { Text("192.168.1.5:8081") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it },
                        label = { Text("Pairing Token / PIN (optional)") },
                        singleLine = true
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Use TLS (wss://)", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = useTls, onCheckedChange = { useTls = it })
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { onConfirm(text, name, useTls, token) }) {
                    Text("Connect")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        )
    }

    @Composable
    private fun PinAuthDialog(
        onDismiss: () -> Unit,
        onSubmitPin: (String) -> Unit
    ) {
        var pin by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Enter PC Pairing PIN") },
            text = {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.take(12) },
                    label = { Text("6-digit PIN from windows-companion") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { if (pin.isNotBlank()) onSubmitPin(pin.trim()) }
                ) {
                    Text("Verify")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        )
    }

    private fun applyAndConnectProfile(profile: SavedPcProfile) {
        viewModel.saveAndSelectProfile(profile)
        checkPermissionAndStartOrReconnectService(
            address = profile.displayAddress(),
            useTls = profile.useTls,
            pairingToken = profile.pairingToken,
            certPin = profile.certPinSha256
        )
    }

    private fun submitAuthPinToService(nonce: String, pin: String) {
        val serviceIntent = Intent(this, ClipboardSyncService::class.java).apply {
            action = ClipboardSyncService.ACTION_SUBMIT_AUTH_PIN
            putExtra(ClipboardSyncService.EXTRA_AUTH_NONCE, nonce)
            putExtra(ClipboardSyncService.EXTRA_AUTH_PIN, pin)
        }
        startCompanionService(serviceIntent)
    }

    private fun launchQrScanner() {
        val options = ScanOptions().apply {
            setPrompt("Scan QR code from windows-companion")
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setOrientationLocked(false)
        }
        scanQrCodeLauncher.launch(options)
    }

    private var pendingConnectTls = false
    private var pendingConnectToken = ""
    private var pendingConnectPin = ""

    private fun checkPermissionAndStartOrReconnectService(
        address: String,
        useTls: Boolean = false,
        pairingToken: String = "",
        certPin: String = ""
    ) {
        if (address.isBlank()) {
            showToast("Server address is invalid.")
            return
        }
        pendingConnectTls = useTls
        pendingConnectToken = pairingToken
        pendingConnectPin = certPin

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED
            ) {
                startOrReconnectService(address, useTls, pairingToken, certPin)
            } else {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            startOrReconnectService(address, useTls, pairingToken, certPin)
        }
    }

    private fun startOrReconnectService(
        address: String,
        useTls: Boolean = pendingConnectTls,
        pairingToken: String = pendingConnectToken,
        certPin: String = pendingConnectPin
    ) {
        val serviceIntent = Intent(this, ClipboardSyncService::class.java).apply {
            action = ClipboardSyncService.ACTION_CONNECT
            putExtra(ClipboardSyncService.EXTRA_SERVER_ADDRESS, address)
            putExtra(ClipboardSyncService.EXTRA_USE_TLS, useTls)
            putExtra(ClipboardSyncService.EXTRA_PAIRING_TOKEN, pairingToken)
            putExtra(ClipboardSyncService.EXTRA_CERT_PIN, certPin)
        }
        startCompanionService(serviceIntent)
        Log.d(TAG, "Sent ACTION_CONNECT for $address (tls=$useTls)")
    }

    private fun stopSyncService() {
        val serviceIntent = Intent(this, ClipboardSyncService::class.java)
        stopService(serviceIntent)
        Log.d(TAG, "Sent stopService intent")
    }

    private fun isNotificationListenerEnabled(): Boolean {
        return packageName in NotificationManagerCompat.getEnabledListenerPackages(this)
    }

    private fun loadInstalledApps(): List<InstalledAppInfo> {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(0L)
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(launcherIntent, 0)
        }
        return resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == packageName) return@mapNotNull null
                val label = info.loadLabel(packageManager)?.toString()?.ifBlank { pkg } ?: pkg
                InstalledAppInfo(packageName = pkg, label = label)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val TAG = "MainActivity"
        const val ACTION_PUSH_CLIPBOARD_FROM_TILE = "com.kevingeorge.androidcompanion.PUSH_FROM_TILE"
    }
}
