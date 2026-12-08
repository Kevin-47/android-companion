package com.kevingeorge.androidcompanion

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel for MainActivity backed by [CompanionRepository].
 * Author: kevingeorge
 */
class MainViewModel(private val repository: CompanionRepository) : ViewModel() {

    val connectionStatus: StateFlow<ConnectionStatus> = repository.connectionStatus
    val serverAddress: StateFlow<String?> = repository.serverAddress
    val lastError: StateFlow<String?> = repository.lastError
    val lastSyncedText: StateFlow<String?> = repository.lastSyncedText
    val lastPushedText: StateFlow<String?> = repository.lastPushedText
    val autoPushOnFocus: StateFlow<Boolean> = repository.autoPushOnFocus
    val discoveredDevices: StateFlow<List<DiscoveredDevice>> = repository.discoveredDevices
    val isDiscovering: StateFlow<Boolean> = repository.isDiscovering
    val clipboardHistory: StateFlow<List<ClipboardHistoryItem>> = repository.clipboardHistory
    val transfers: StateFlow<List<TransferProgress>> = repository.transfers
    val notificationMirrorEnabled: StateFlow<Boolean> = repository.notificationMirrorEnabled
    val mirroredAppPackages: StateFlow<Set<String>> = repository.mirroredAppPackages
    val savedProfiles: StateFlow<List<SavedPcProfile>> = repository.savedProfiles
    val activeProfile: StateFlow<SavedPcProfile?> = repository.activeProfile
    val isNetworkAvailable: StateFlow<Boolean> = repository.isNetworkAvailable
    val authPromptNonce: StateFlow<String?> = repository.authPromptNonce

    suspend fun initializePersistence() {
        repository.initialize()
    }

    fun saveAndSelectProfile(profile: SavedPcProfile) {
        viewModelScope.launch { repository.saveAndSelectProfile(profile) }
    }

    fun removeProfile(profileId: String) {
        viewModelScope.launch { repository.removeProfile(profileId) }
    }

    fun clearCertificatePin(profileId: String) {
        viewModelScope.launch { repository.updateCertificatePin(profileId, "") }
    }

    fun updateAutoPushOnFocus(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoPushOnFocus(enabled) }
    }

    fun clearClipboardHistory() {
        repository.clearClipboardHistory()
    }

    fun clearCompletedTransfers() {
        repository.clearCompletedTransfers()
    }

    fun updateNotificationMirrorEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setNotificationMirrorEnabled(enabled) }
    }

    fun updateMirroredAppPackages(packages: Set<String>) {
        viewModelScope.launch { repository.setMirroredAppPackages(packages) }
    }

    fun dismissAuthPrompt() {
        repository.dismissAuthPrompt()
    }
}
