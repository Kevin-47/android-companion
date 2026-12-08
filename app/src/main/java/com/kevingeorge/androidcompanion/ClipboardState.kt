package com.kevingeorge.androidcompanion

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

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
}
