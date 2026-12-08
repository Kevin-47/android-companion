package com.kevingeorge.androidcompanion

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Represents a Windows Companion instance discovered on the local network via mDNS/NSD.
 * Author: kevingeorge
 */
data class DiscoveredDevice(
    val name: String,
    val host: String,
    val port: Int
) {
    val displayAddress: String
        get() {
            val formattedHost = if (host.contains(":") && !host.startsWith("[")) "[$host]" else host
            return "$formattedHost:$port"
        }
}

/**
 * Tracks an active or recent file transfer between Android and Windows.
 * Author: kevingeorge
 */
data class TransferProgress(
    val transferId: String,
    val fileName: String,
    val direction: Direction,
    val bytesTransferred: Long,
    val totalBytes: Long,
    val status: Status,
    val errorMessage: String? = null
) {
    enum class Direction { UPLOAD, DOWNLOAD }
    enum class Status { IN_PROGRESS, COMPLETED, FAILED }

    val progressFraction: Float
        get() = if (totalBytes > 0L) {
            (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            if (status == Status.COMPLETED) 1f else 0f
        }
}

/**
 * Shared reactive state for connection status, server address, clipboard history,
 * file transfers, and notification mirroring settings.
 * Author: kevingeorge
 */
object ClipboardState {
    private val _connectionStatus = MutableStateFlow(ConnectionStatus.DISCONNECTED)
    val connectionStatus = _connectionStatus.asStateFlow()

    private val _serverAddress = MutableStateFlow<String?>(null)
    val serverAddress = _serverAddress.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError = _lastError.asStateFlow()

    private val _lastSyncedText = MutableStateFlow<String?>(null)
    val lastSyncedText = _lastSyncedText.asStateFlow()

    private val _lastPushedText = MutableStateFlow<String?>(null)
    val lastPushedText = _lastPushedText.asStateFlow()

    private val _autoPushOnFocus = MutableStateFlow(false)
    val autoPushOnFocus = _autoPushOnFocus.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    val discoveredDevices = _discoveredDevices.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering = _isDiscovering.asStateFlow()

    private val _clipboardHistory = MutableStateFlow<List<ClipboardHistoryItem>>(emptyList())
    val clipboardHistory = _clipboardHistory.asStateFlow()

    private val _transfers = MutableStateFlow<List<TransferProgress>>(emptyList())
    val transfers = _transfers.asStateFlow()

    private val _notificationMirrorEnabled = MutableStateFlow(false)
    val notificationMirrorEnabled = _notificationMirrorEnabled.asStateFlow()

    private val _mirroredAppPackages = MutableStateFlow<Set<String>>(emptySet())
    val mirroredAppPackages = _mirroredAppPackages.asStateFlow()

    private val _savedProfiles = MutableStateFlow<List<SavedPcProfile>>(emptyList())
    val savedProfiles = _savedProfiles.asStateFlow()

    private val _activeProfile = MutableStateFlow<SavedPcProfile?>(null)
    val activeProfile = _activeProfile.asStateFlow()

    private val _isNetworkAvailable = MutableStateFlow(true)
    val isNetworkAvailable = _isNetworkAvailable.asStateFlow()

    private val _authPromptNonce = MutableStateFlow<String?>(null)
    val authPromptNonce = _authPromptNonce.asStateFlow()

    fun updateStatus(status: ConnectionStatus, errorMessage: String? = null) {
        _connectionStatus.value = status
        _lastError.value = when (status) {
            ConnectionStatus.ERROR -> errorMessage
            ConnectionStatus.CONNECTED, ConnectionStatus.DISCONNECTED -> null
            ConnectionStatus.CONNECTING -> _lastError.value
        }
    }

    fun updateServerAddress(address: String?) {
        _serverAddress.value = address
    }

    fun updateLastSyncedText(text: String?) {
        _lastSyncedText.value = text
        if (!text.isNullOrBlank()) {
            recordHistory(text, ClipboardHistoryItem.SyncDirection.FROM_PC)
        }
    }

    fun updateLastPushedText(text: String?) {
        _lastPushedText.value = text
        if (!text.isNullOrBlank()) {
            recordHistory(text, ClipboardHistoryItem.SyncDirection.TO_PC)
        }
    }

    private fun recordHistory(text: String, direction: ClipboardHistoryItem.SyncDirection) {
        val now = System.currentTimeMillis()
        val item = ClipboardHistoryItem(
            id = "${direction.name}-$now-${text.hashCode()}",
            text = text,
            direction = direction,
            timestamp = now
        )
        _clipboardHistory.value = ClipboardHistoryBuffer.add(_clipboardHistory.value, item)
    }

    fun clearClipboardHistory() {
        _clipboardHistory.value = emptyList()
    }

    fun upsertTransfer(transfer: TransferProgress) {
        val current = _transfers.value.toMutableList()
        val index = current.indexOfFirst { it.transferId == transfer.transferId }
        if (index >= 0) {
            current[index] = transfer
        } else {
            current.add(0, transfer)
        }
        _transfers.value = current.take(10)
    }

    fun clearCompletedTransfers() {
        _transfers.value = _transfers.value.filter { it.status == TransferProgress.Status.IN_PROGRESS }
    }

    fun updateAutoPushOnFocus(enabled: Boolean) {
        _autoPushOnFocus.value = enabled
    }

    fun updateNotificationMirrorEnabled(enabled: Boolean) {
        _notificationMirrorEnabled.value = enabled
    }

    fun updateMirroredAppPackages(packages: Set<String>) {
        _mirroredAppPackages.value = packages
    }

    fun updateSavedProfiles(profiles: List<SavedPcProfile>, activeProfileId: String?) {
        _savedProfiles.value = profiles
        _activeProfile.value = profiles.firstOrNull { it.id == activeProfileId }
            ?: profiles.firstOrNull()
    }

    fun updateNetworkAvailable(available: Boolean) {
        _isNetworkAvailable.value = available
    }

    fun updateAuthPromptNonce(nonce: String?) {
        _authPromptNonce.value = nonce
    }

    fun setDiscovering(discovering: Boolean) {
        _isDiscovering.value = discovering
    }

    fun addOrUpdateDiscoveredDevice(device: DiscoveredDevice) {
        val current = _discoveredDevices.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.name == device.name }
        if (existingIdx >= 0) {
            current[existingIdx] = device
        } else {
            current.add(device)
        }
        _discoveredDevices.value = current
    }

    fun removeDiscoveredDevice(serviceName: String) {
        _discoveredDevices.value = _discoveredDevices.value.filterNot { it.name == serviceName }
    }

    fun clearDiscoveredDevices() {
        _discoveredDevices.value = emptyList()
    }
}
