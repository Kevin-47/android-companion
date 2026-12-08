package com.kevingeorge.androidcompanion

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.StateFlow

/**
 * ViewModel for MainActivity.
 * Exposes shared connection, clipboard sync, history, file transfer,
 * notification mirroring, and mDNS discovery state from [ClipboardState].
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
    val clipboardHistory: StateFlow<List<ClipboardHistoryItem>> = ClipboardState.clipboardHistory
    val transfers: StateFlow<List<TransferProgress>> = ClipboardState.transfers
    val notificationMirrorEnabled: StateFlow<Boolean> = ClipboardState.notificationMirrorEnabled
    val mirroredAppPackages: StateFlow<Set<String>> = ClipboardState.mirroredAppPackages

    fun updateServerAddress(address: String?) {
        ClipboardState.updateServerAddress(address)
    }

    fun updateAutoPushOnFocus(enabled: Boolean) {
        ClipboardState.updateAutoPushOnFocus(enabled)
    }

    fun clearClipboardHistory() {
        ClipboardState.clearClipboardHistory()
    }

    fun clearCompletedTransfers() {
        ClipboardState.clearCompletedTransfers()
    }

    fun updateNotificationMirrorEnabled(enabled: Boolean) {
        ClipboardState.updateNotificationMirrorEnabled(enabled)
    }

    fun updateMirroredAppPackages(packages: Set<String>) {
        ClipboardState.updateMirroredAppPackages(packages)
    }
}
