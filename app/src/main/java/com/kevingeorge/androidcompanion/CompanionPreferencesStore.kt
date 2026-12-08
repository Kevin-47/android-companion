package com.kevingeorge.androidcompanion

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.companionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "companion_datastore"
)

/**
 * Jetpack DataStore persistence for multi-PC profiles and user preferences,
 * with automatic one-time migration from legacy SharedPreferences.
 * Author: kevingeorge
 */
class CompanionPreferencesStore(private val context: Context) {

    data class PersistedSettings(
        val profiles: List<SavedPcProfile> = emptyList(),
        val activeProfileId: String? = null,
        val autoPushOnFocus: Boolean = false,
        val notificationMirrorEnabled: Boolean = false,
        val mirroredAppPackages: Set<String> = emptySet()
    )

    val settingsFlow: Flow<PersistedSettings> = context.companionDataStore.data.map { prefs ->
        PersistedSettings(
            profiles = SavedPcProfile.decodeList(prefs[KEY_PROFILES_JSON]),
            activeProfileId = prefs[KEY_ACTIVE_PROFILE_ID],
            autoPushOnFocus = prefs[KEY_AUTO_PUSH] ?: false,
            notificationMirrorEnabled = prefs[KEY_MIRROR_ENABLED] ?: false,
            mirroredAppPackages = prefs[KEY_MIRROR_PACKAGES] ?: emptySet()
        )
    }

    suspend fun migrateLegacySharedPrefsIfNeeded() {
        val prefs = context.companionDataStore.data.first()
        if (prefs[KEY_MIGRATED_LEGACY] == true) return

        val legacy = context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
        val legacyAddress = legacy.getString(LEGACY_KEY_SERVER_ADDRESS, null)
            ?: legacy.getString(LEGACY_KEY_SERVER_IP, null)
        val legacyAutoPush = legacy.getBoolean(LEGACY_KEY_AUTO_PUSH, false)
        val legacyMirror = legacy.getBoolean(LEGACY_KEY_MIRROR_ENABLED, false)
        val legacyPackages = legacy.getStringSet(LEGACY_KEY_MIRROR_PACKAGES, emptySet())?.toSet()
            ?: emptySet()

        context.companionDataStore.edit { store ->
            store[KEY_MIGRATED_LEGACY] = true
            store[KEY_AUTO_PUSH] = legacyAutoPush
            store[KEY_MIRROR_ENABLED] = legacyMirror
            store[KEY_MIRROR_PACKAGES] = legacyPackages

            val parsed = ConnectionConfig.parse(legacyAddress)
            if (parsed != null) {
                val profile = SavedPcProfile.fromConnectionConfig(parsed)
                store[KEY_PROFILES_JSON] = SavedPcProfile.encodeList(listOf(profile))
                store[KEY_ACTIVE_PROFILE_ID] = profile.id
            }
        }
    }

    suspend fun saveProfiles(profiles: List<SavedPcProfile>, activeProfileId: String?) {
        context.companionDataStore.edit { store ->
            store[KEY_PROFILES_JSON] = SavedPcProfile.encodeList(profiles)
            if (activeProfileId != null) {
                store[KEY_ACTIVE_PROFILE_ID] = activeProfileId
            } else {
                store.remove(KEY_ACTIVE_PROFILE_ID)
            }
        }
    }

    suspend fun setAutoPushOnFocus(enabled: Boolean) {
        context.companionDataStore.edit { it[KEY_AUTO_PUSH] = enabled }
    }

    suspend fun setNotificationMirrorEnabled(enabled: Boolean) {
        context.companionDataStore.edit { it[KEY_MIRROR_ENABLED] = enabled }
    }

    suspend fun setMirroredAppPackages(packages: Set<String>) {
        context.companionDataStore.edit { it[KEY_MIRROR_PACKAGES] = packages }
    }

    companion object {
        private val KEY_PROFILES_JSON = stringPreferencesKey("saved_profiles_json")
        private val KEY_ACTIVE_PROFILE_ID = stringPreferencesKey("active_profile_id")
        private val KEY_AUTO_PUSH = booleanPreferencesKey("auto_push_on_focus")
        private val KEY_MIRROR_ENABLED = booleanPreferencesKey("notification_mirror_enabled")
        private val KEY_MIRROR_PACKAGES = stringSetPreferencesKey("mirrored_app_packages")
        private val KEY_MIGRATED_LEGACY = booleanPreferencesKey("migrated_legacy_prefs")

        private const val LEGACY_PREFS_NAME = "companion_prefs"
        private const val LEGACY_KEY_SERVER_ADDRESS = "server_address"
        private const val LEGACY_KEY_SERVER_IP = "server_ip"
        private const val LEGACY_KEY_AUTO_PUSH = "auto_push_on_focus"
        private const val LEGACY_KEY_MIRROR_ENABLED = "notification_mirror_enabled"
        private const val LEGACY_KEY_MIRROR_PACKAGES = "mirrored_app_packages"
    }
}
