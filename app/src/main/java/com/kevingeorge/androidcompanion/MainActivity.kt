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
import androidx.activity.viewModels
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

/**
 * Main entry point for android-companion.
 * Handles QR/manual/mDNS pairing, Share Sheet text forwarding, and clipboard push.
 * Author: kevingeorge
 */
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private lateinit var nsdDiscoveryManager: NsdDiscoveryManager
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
                applyAndConnectAddress(parsed.displayAddress())
            } else {
                val errorMsg = "Could not parse server address from QR code"
                Log.w(TAG, "$errorMsg: $contents")
                ClipboardState.updateStatus(ConnectionStatus.ERROR, errorMsg)
                showToast(errorMsg)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nsdDiscoveryManager = NsdDiscoveryManager(this)

        val storedAddress = getStoredAddress()
        viewModel.updateServerAddress(storedAddress.ifEmpty { null })
        viewModel.updateAutoPushOnFocus(getAutoPushPref())
        viewModel.updateNotificationMirrorEnabled(getNotificationMirrorPref())
        viewModel.updateMirroredAppPackages(getMirroredAppsPref())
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
            val hasNotificationAccess by hasNotificationAccessState
            val installedApps = remember { loadInstalledApps() }
            var selectedTab by remember { mutableIntStateOf(0) }
            var showManualDialog by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                val initialAddress = viewModel.serverAddress.value
                if (!initialAddress.isNullOrEmpty() &&
                    viewModel.connectionStatus.value == ConnectionStatus.DISCONNECTED
                ) {
                    checkPermissionAndStartOrReconnectService(initialAddress)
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
                                    onScanClick = { launchQrScanner() },
                                    onManualEntryClick = { showManualDialog = true },
                                    onSendClipboardClick = { pushCurrentClipboardToPc(showFeedback = true) },
                                    onSendFilesClick = { pickFilesLauncher.launch(arrayOf("*/*")) },
                                    onClearCompletedTransfers = { viewModel.clearCompletedTransfers() },
                                    onAutoPushToggle = { enabled ->
                                        viewModel.updateAutoPushOnFocus(enabled)
                                        saveAutoPushPref(enabled)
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
                                        applyAndConnectAddress(device.displayAddress)
                                    },
                                    onToggleServiceClick = {
                                        val isRunning = connectionStatus == ConnectionStatus.CONNECTED ||
                                            connectionStatus == ConnectionStatus.CONNECTING
                                        if (isRunning) {
                                            stopSyncService()
                                        } else {
                                            serverAddress?.let { address ->
                                                checkPermissionAndStartOrReconnectService(address)
                                            } ?: showToast("Scan PC QR code or enter address first")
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
                                        saveNotificationMirrorPref(enabled)
                                    },
                                    onToggleAppPackage = { pkg ->
                                        val updated = mirroredPackages.toMutableSet().apply {
                                            if (!add(pkg)) remove(pkg)
                                        }
                                        viewModel.updateMirroredAppPackages(updated)
                                        saveMirroredAppsPref(updated)
                                    },
                                    onClearAllowlist = {
                                        viewModel.updateMirroredAppPackages(emptySet())
                                        saveMirroredAppsPref(emptySet())
                                    }
                                )
                            }
                        }

                        if (showManualDialog) {
                            ManualAddressDialog(
                                initialValue = serverAddress.orEmpty(),
                                onDismiss = { showManualDialog = false },
                                onConfirm = { input ->
                                    val parsed = ConnectionConfig.parse(input)
                                    if (parsed != null) {
                                        showManualDialog = false
                                        applyAndConnectAddress(parsed.displayAddress())
                                    } else {
                                        showToast("Enter a valid IP or host:port (e.g. 192.168.1.5:8081)")
                                    }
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
        onScanClick: () -> Unit,
        onManualEntryClick: () -> Unit,
        onSendClipboardClick: () -> Unit,
        onSendFilesClick: () -> Unit,
        onClearCompletedTransfers: () -> Unit,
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
        onDismiss: () -> Unit,
        onConfirm: (String) -> Unit
    ) {
        var text by remember { mutableStateOf(initialValue) }

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("PC Server Address") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Host or IP:Port") },
                    placeholder = { Text("192.168.1.5:8081") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = { onConfirm(text) }) {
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

    private fun applyAndConnectAddress(address: String) {
        viewModel.updateServerAddress(address)
        saveServerAddress(address)
        checkPermissionAndStartOrReconnectService(address)
    }

    private fun launchQrScanner() {
        val options = ScanOptions().apply {
            setPrompt("Scan QR code from windows-companion")
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setOrientationLocked(false)
        }
        scanQrCodeLauncher.launch(options)
    }

    private fun checkPermissionAndStartOrReconnectService(address: String) {
        if (address.isBlank()) {
            showToast("Server address is invalid.")
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED
            ) {
                startOrReconnectService(address)
            } else {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            startOrReconnectService(address)
        }
    }

    private fun startOrReconnectService(address: String) {
        val serviceIntent = Intent(this, ClipboardSyncService::class.java).apply {
            action = ClipboardSyncService.ACTION_CONNECT
            putExtra(ClipboardSyncService.EXTRA_SERVER_ADDRESS, address)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
        Log.d(TAG, "Sent ACTION_CONNECT for $address")
    }

    private fun stopSyncService() {
        val serviceIntent = Intent(this, ClipboardSyncService::class.java)
        stopService(serviceIntent)
        Log.d(TAG, "Sent stopService intent")
    }

    private fun saveServerAddress(address: String) {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()?.apply {
            putString(KEY_SERVER_ADDRESS, address)
            apply()
        }
    }

    private fun getStoredAddress(): String {
        val sharedPref = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return sharedPref.getString(KEY_SERVER_ADDRESS, "")
            ?: sharedPref.getString(LEGACY_KEY_SERVER_IP, "")
            ?: ""
    }

    private fun saveAutoPushPref(enabled: Boolean) {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()?.apply {
            putBoolean(KEY_AUTO_PUSH_ON_FOCUS, enabled)
            apply()
        }
    }

    private fun getAutoPushPref(): Boolean {
        val sharedPref = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return sharedPref.getBoolean(KEY_AUTO_PUSH_ON_FOCUS, false)
    }

    private fun saveNotificationMirrorPref(enabled: Boolean) {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()?.apply {
            putBoolean(KEY_NOTIFICATION_MIRROR_ENABLED, enabled)
            apply()
        }
    }

    private fun getNotificationMirrorPref(): Boolean {
        val sharedPref = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return sharedPref.getBoolean(KEY_NOTIFICATION_MIRROR_ENABLED, false)
    }

    private fun saveMirroredAppsPref(packages: Set<String>) {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()?.apply {
            putStringSet(KEY_MIRRORED_APP_PACKAGES, packages)
            apply()
        }
    }

    private fun getMirroredAppsPref(): Set<String> {
        val sharedPref = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return sharedPref.getStringSet(KEY_MIRRORED_APP_PACKAGES, emptySet())?.toSet() ?: emptySet()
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
        private const val PREFS_NAME = "companion_prefs"
        private const val KEY_SERVER_ADDRESS = "server_address"
        private const val LEGACY_KEY_SERVER_IP = "server_ip"
        private const val KEY_AUTO_PUSH_ON_FOCUS = "auto_push_on_focus"
        private const val KEY_NOTIFICATION_MIRROR_ENABLED = "notification_mirror_enabled"
        private const val KEY_MIRRORED_APP_PACKAGES = "mirrored_app_packages"
        const val ACTION_PUSH_CLIPBOARD_FROM_TILE = "com.kevingeorge.androidcompanion.PUSH_FROM_TILE"
    }
}
