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
 * Shared reactive state for connection status, server address, and recent sync metadata.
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
    }

    fun updateLastPushedText(text: String?) {
        _lastPushedText.value = text
    }

    fun updateAutoPushOnFocus(enabled: Boolean) {
        _autoPushOnFocus.value = enabled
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
