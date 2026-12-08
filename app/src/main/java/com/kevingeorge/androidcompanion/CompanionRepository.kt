package com.kevingeorge.androidcompanion

import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first

/**
 * Repository mediating between Jetpack DataStore persistence and reactive [ClipboardState].
 * Author: kevingeorge
 */
class CompanionRepository(private val store: CompanionPreferencesStore) {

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
    val savedProfiles: StateFlow<List<SavedPcProfile>> = ClipboardState.savedProfiles
    val activeProfile: StateFlow<SavedPcProfile?> = ClipboardState.activeProfile
    val isNetworkAvailable: StateFlow<Boolean> = ClipboardState.isNetworkAvailable
    val authPromptNonce: StateFlow<String?> = ClipboardState.authPromptNonce

    suspend fun initialize() {
        store.migrateLegacySharedPrefsIfNeeded()
        val settings = store.settingsFlow.first()
        ClipboardState.updateSavedProfiles(settings.profiles, settings.activeProfileId)
        ClipboardState.updateAutoPushOnFocus(settings.autoPushOnFocus)
        ClipboardState.updateNotificationMirrorEnabled(settings.notificationMirrorEnabled)
        ClipboardState.updateMirroredAppPackages(settings.mirroredAppPackages)

        val active = settings.profiles.firstOrNull { it.id == settings.activeProfileId }
            ?: settings.profiles.firstOrNull()
        ClipboardState.updateServerAddress(active?.displayAddress())
    }

    suspend fun saveAndSelectProfile(profile: SavedPcProfile) {
        val current = ClipboardState.savedProfiles.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.id == profile.id }
        val updatedProfile = profile.copy(lastConnectedAt = System.currentTimeMillis())
        if (existingIdx >= 0) {
            // Preserve existing TOFU pin if the incoming profile didn't specify one
            val existingPin = current[existingIdx].certPinSha256
            current[existingIdx] = if (updatedProfile.certPinSha256.isBlank() && existingPin.isNotBlank()) {
                updatedProfile.copy(certPinSha256 = existingPin)
            } else {
                updatedProfile
            }
        } else {
            current.add(0, updatedProfile)
        }
        val sorted = current.sortedByDescending { it.lastConnectedAt }
        ClipboardState.updateSavedProfiles(sorted, updatedProfile.id)
        ClipboardState.updateServerAddress(updatedProfile.displayAddress())
        store.saveProfiles(sorted, updatedProfile.id)
    }

    suspend fun removeProfile(profileId: String) {
        val remaining = ClipboardState.savedProfiles.value.filterNot { it.id == profileId }
        val currentActive = ClipboardState.activeProfile.value?.id
        val nextActiveId = if (currentActive == profileId) remaining.firstOrNull()?.id else currentActive
        ClipboardState.updateSavedProfiles(remaining, nextActiveId)
        val nextActive = remaining.firstOrNull { it.id == nextActiveId }
        ClipboardState.updateServerAddress(nextActive?.displayAddress())
        store.saveProfiles(remaining, nextActiveId)
    }

    suspend fun updateCertificatePin(profileId: String, pinSha256: String) {
        val updated = ClipboardState.savedProfiles.value.map { profile ->
            if (profile.id == profileId) profile.copy(certPinSha256 = pinSha256) else profile
        }
        val activeId = ClipboardState.activeProfile.value?.id
        ClipboardState.updateSavedProfiles(updated, activeId)
        store.saveProfiles(updated, activeId)
    }

    suspend fun setAutoPushOnFocus(enabled: Boolean) {
        ClipboardState.updateAutoPushOnFocus(enabled)
        store.setAutoPushOnFocus(enabled)
    }

    suspend fun setNotificationMirrorEnabled(enabled: Boolean) {
        ClipboardState.updateNotificationMirrorEnabled(enabled)
        store.setNotificationMirrorEnabled(enabled)
    }

    suspend fun setMirroredAppPackages(packages: Set<String>) {
        ClipboardState.updateMirroredAppPackages(packages)
        store.setMirroredAppPackages(packages)
    }

    fun clearClipboardHistory() = ClipboardState.clearClipboardHistory()

    fun clearCompletedTransfers() = ClipboardState.clearCompletedTransfers()

    fun dismissAuthPrompt() = ClipboardState.updateAuthPromptNonce(null)
}
