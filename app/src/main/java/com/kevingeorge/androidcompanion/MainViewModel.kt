package com.kevingeorge.androidcompanion

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.StateFlow

/**
 * ViewModel for MainActivity.
 * Exposes shared connection, clipboard sync, and mDNS discovery state from [ClipboardState].
 * Author: kevingeorge
 */
class MainViewModel : ViewModel() {

    val connectionStatus: StateFlow<ConnectionStatus> = ClipboardState.connectionStatus
    val serverAddress: StateFlow<String?> = ClipboardState.serverAddress
    val lastError: StateFlow<String?> = ClipboardState.lastError
    val lastSyncedText: StateFlow<String?> = ClipboardState.lastSyncedText
    val lastPushedText: StateFlow<String?> = ClipboardState.lastPushedText
    val autoPushOnFocus: StateFlow<Boolean> = ClipboardState.autoPushOnFocus
    val discoveredDevices: StateFlow<List<DiscoveredDevice>> = ClipboardState.discoveredDevices
    val isDiscovering: StateFlow<Boolean> = ClipboardState.isDiscovering

    fun updateServerAddress(address: String?) {
        ClipboardState.updateServerAddress(address)
    }

    fun updateAutoPushOnFocus(enabled: Boolean) {
        ClipboardState.updateAutoPushOnFocus(enabled)
    }
}
