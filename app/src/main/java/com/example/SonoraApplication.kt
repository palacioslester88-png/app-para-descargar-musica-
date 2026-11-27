package com.example

import android.app.Application
import com.example.data.download.DownloadEngine
import com.example.data.local.SettingsRepository
import com.example.data.local.SonoraDatabase
import com.example.data.provider.ProviderRegistry
import com.example.data.storage.MediaStoreAudioSaver
import com.example.domain.model.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class SonoraApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    val database: SonoraDatabase by lazy {
        SonoraDatabase.getInstance(this)
    }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(this)
    }

    val currentSettings: StateFlow<AppSettings> by lazy {
        settingsRepository.settingsFlow.stateIn(
            scope = appScope,
            started = SharingStarted.Eagerly,
            initialValue = AppSettings()
        )
    }

    val providerRegistry: ProviderRegistry by lazy {
        ProviderRegistry(
            httpClient = httpClient,
            settingsProvider = { currentSettings.value }
        )
    }

    val audioSaver: MediaStoreAudioSaver by lazy {
        MediaStoreAudioSaver(this)
    }

    val downloadEngine: DownloadEngine by lazy {
        DownloadEngine(
            context = this,
            httpClient = httpClient,
            downloadDao = database.downloadDao(),
            audioSaver = audioSaver,
            settingsProvider = { currentSettings.value }
        )
    }
}
