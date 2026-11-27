package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sonoraSettingsStore: DataStore<Preferences> by preferencesDataStore(name = "sonora_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val AUTO_MAX_QUALITY = booleanPreferencesKey("auto_max_quality")
        val PREFERRED_LOSSLESS_CODEC = stringPreferencesKey("preferred_lossless_codec")
        val MAX_CONCURRENT_DOWNLOADS = intPreferencesKey("max_concurrent_downloads")
        val AUTO_RETRY_COUNT = intPreferencesKey("auto_retry_count")
        val EMBED_METADATA_COVER = booleanPreferencesKey("embed_metadata_cover")
        val FOLDER_TEMPLATE = stringPreferencesKey("folder_template")
        val CUSTOM_SERVER_URL = stringPreferencesKey("custom_server_url")
        val CUSTOM_SERVER_USER = stringPreferencesKey("custom_server_user")
        val CUSTOM_SERVER_KEY = stringPreferencesKey("custom_server_key")
        val JAMENDO_CLIENT_ID = stringPreferencesKey("jamendo_client_id")
        val ACKNOWLEDGED_RESPONSIBLE_USE = booleanPreferencesKey("acknowledged_responsible_use")
    }

    val settingsFlow: Flow<AppSettings> = context.sonoraSettingsStore.data.map { prefs ->
        AppSettings(
            autoMaxQuality = prefs[Keys.AUTO_MAX_QUALITY] ?: true,
            preferredLosslessCodec = prefs[Keys.PREFERRED_LOSSLESS_CODEC] ?: "FLAC",
            maxConcurrentDownloads = (prefs[Keys.MAX_CONCURRENT_DOWNLOADS] ?: 2).coerceIn(1, 4),
            autoRetryCount = (prefs[Keys.AUTO_RETRY_COUNT] ?: 3).coerceIn(0, 5),
            embedMetadataAndCover = prefs[Keys.EMBED_METADATA_COVER] ?: true,
            folderTemplate = prefs[Keys.FOLDER_TEMPLATE] ?: "{artist}/{album}/{track} - {title}",
            customServerBaseUrl = prefs[Keys.CUSTOM_SERVER_URL] ?: "",
            customServerUsername = prefs[Keys.CUSTOM_SERVER_USER] ?: "",
            customServerApiKey = prefs[Keys.CUSTOM_SERVER_KEY] ?: "",
            jamendoClientId = prefs[Keys.JAMENDO_CLIENT_ID] ?: "",
            acknowledgedResponsibleUse = prefs[Keys.ACKNOWLEDGED_RESPONSIBLE_USE] ?: false
        )
    }

    suspend fun updateAutoMaxQuality(enabled: Boolean) {
        context.sonoraSettingsStore.edit { it[Keys.AUTO_MAX_QUALITY] = enabled }
    }

    suspend fun updatePreferredLosslessCodec(codec: String) {
        context.sonoraSettingsStore.edit { it[Keys.PREFERRED_LOSSLESS_CODEC] = codec }
    }

    suspend fun updateMaxConcurrentDownloads(count: Int) {
        context.sonoraSettingsStore.edit { it[Keys.MAX_CONCURRENT_DOWNLOADS] = count.coerceIn(1, 4) }
    }

    suspend fun updateAutoRetryCount(count: Int) {
        context.sonoraSettingsStore.edit { it[Keys.AUTO_RETRY_COUNT] = count.coerceIn(0, 5) }
    }

    suspend fun updateEmbedMetadataAndCover(enabled: Boolean) {
        context.sonoraSettingsStore.edit { it[Keys.EMBED_METADATA_COVER] = enabled }
    }

    suspend fun updateFolderTemplate(template: String) {
        val cleaned = template.trim().ifEmpty { "{artist}/{album}/{track} - {title}" }
        context.sonoraSettingsStore.edit { it[Keys.FOLDER_TEMPLATE] = cleaned }
    }

    suspend fun updateCustomServer(baseUrl: String, username: String, apiKey: String) {
        context.sonoraSettingsStore.edit {
            it[Keys.CUSTOM_SERVER_URL] = baseUrl.trim()
            it[Keys.CUSTOM_SERVER_USER] = username.trim()
            it[Keys.CUSTOM_SERVER_KEY] = apiKey.trim()
        }
    }

    suspend fun updateJamendoClientId(clientId: String) {
        context.sonoraSettingsStore.edit { it[Keys.JAMENDO_CLIENT_ID] = clientId.trim() }
    }

    suspend fun acknowledgeResponsibleUse() {
        context.sonoraSettingsStore.edit { it[Keys.ACKNOWLEDGED_RESPONSIBLE_USE] = true }
    }
}
