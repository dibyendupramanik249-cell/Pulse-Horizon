package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.SessionSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pulseSettingsStore: DataStore<Preferences> by preferencesDataStore(name = "pulsebeam_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val AUTO_OFF_MINUTES = intPreferencesKey("auto_off_minutes")
        val REQUIRE_PIN = booleanPreferencesKey("require_pin")
        val VERIFY_CHECKSUMS = booleanPreferencesKey("verify_checksums")
        val PREFERRED_PORT = intPreferencesKey("preferred_port")
        val DEVICE_LABEL = stringPreferencesKey("device_label")
    }

    val settingsFlow: Flow<SessionSettings> = context.pulseSettingsStore.data.map { prefs ->
        SessionSettings(
            autoOffMinutes = prefs[Keys.AUTO_OFF_MINUTES] ?: 10,
            requirePin = prefs[Keys.REQUIRE_PIN] ?: true,
            verifyChecksums = prefs[Keys.VERIFY_CHECKSUMS] ?: true,
            preferredPort = prefs[Keys.PREFERRED_PORT] ?: 8765,
            deviceLabel = prefs[Keys.DEVICE_LABEL] ?: ""
        )
    }

    suspend fun setAutoOffMinutes(minutes: Int) {
        context.pulseSettingsStore.edit { it[Keys.AUTO_OFF_MINUTES] = minutes.coerceIn(0, 60) }
    }

    suspend fun setRequirePin(requirePin: Boolean) {
        context.pulseSettingsStore.edit { it[Keys.REQUIRE_PIN] = requirePin }
    }

    suspend fun setVerifyChecksums(verify: Boolean) {
        context.pulseSettingsStore.edit { it[Keys.VERIFY_CHECKSUMS] = verify }
    }

    suspend fun setPreferredPort(port: Int) {
        context.pulseSettingsStore.edit { it[Keys.PREFERRED_PORT] = port.coerceIn(0, 65535) }
    }

    suspend fun setDeviceLabel(label: String) {
        context.pulseSettingsStore.edit { it[Keys.DEVICE_LABEL] = label.trim().take(32) }
    }
}
