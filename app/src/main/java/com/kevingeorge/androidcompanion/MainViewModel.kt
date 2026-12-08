package com.kevingeorge.androidcompanion

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.StateFlow

/**
 * ViewModel for MainActivity.
 * Exposes shared connection and clipboard sync state from [ClipboardState].
 * Author: kevingeorge
 */
class MainViewModel : ViewModel() {

    val connectionStatus: StateFlow<ConnectionStatus> = ClipboardState.connectionStatus
    val serverAddress: StateFlow<String?> = ClipboardState.serverAddress
    val lastError: StateFlow<String?> = ClipboardState.lastError
    val lastSyncedText: StateFlow<String?> = ClipboardState.lastSyncedText

    fun updateServerAddress(address: String?) {
        ClipboardState.updateServerAddress(address)
    }
}
