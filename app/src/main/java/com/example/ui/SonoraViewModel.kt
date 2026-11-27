package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.SonoraApplication
import com.example.domain.model.AppSettings
import com.example.domain.model.AudioFormatOption
import com.example.domain.model.AudioSearchResult
import com.example.domain.model.AudioTrackMetadata
import com.example.domain.model.DownloadTask
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

sealed class SearchUiState {
    data object Idle : SearchUiState()
    data object Loading : SearchUiState()
    data class Success(
        val query: String,
        val results: List<AudioSearchResult>,
        val warnings: List<String> = emptyList()
    ) : SearchUiState()

    data class Empty(val query: String, val message: String) : SearchUiState()
    data class Error(val message: String, val isNetworkError: Boolean) : SearchUiState()
}

class SonoraViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SonoraApplication
    private val providerRegistry = app.providerRegistry
    private val downloadEngine = app.downloadEngine
    private val settingsRepo = app.settingsRepository

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchState = MutableStateFlow<SearchUiState>(SearchUiState.Idle)
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _inspectedTrack = MutableStateFlow<AudioSearchResult?>(null)
    val inspectedTrack: StateFlow<AudioSearchResult?> = _inspectedTrack.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppSettings()
    )

    val queueTasks: StateFlow<List<DownloadTask>> = downloadEngine.queueTasks.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val completedHistory: StateFlow<List<DownloadTask>> = downloadEngine.completedHistory.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun onQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun executeSearch(explicitQuery: String? = null) {
        val q = (explicitQuery ?: _searchQuery.value).trim()
        if (explicitQuery != null) {
            _searchQuery.value = q
        }
        if (q.isBlank()) {
            _searchState.value = SearchUiState.Idle
            return
        }

        viewModelScope.launch {
            _searchState.value = SearchUiState.Loading
            val aggregated = providerRegistry.searchOrInspect(q)

            _searchState.value = when {
                aggregated.tracks.isNotEmpty() -> SearchUiState.Success(
                    query = q,
                    results = aggregated.tracks,
                    warnings = aggregated.providerErrors
                )
                aggregated.allNetworkFailed -> SearchUiState.Error(
                    message = "Sin conexión a internet. Verifica tu red e inténtalo de nuevo.",
                    isNetworkError = true
                )
                aggregated.providerErrors.isNotEmpty() -> SearchUiState.Error(
                    message = aggregated.providerErrors.first(),
                    isNetworkError = false
                )
                else -> SearchUiState.Empty(
                    query = q,
                    message = "No se encontraron pistas compatibles para \"$q\"."
                )
            }
        }
    }

    fun openQualityInspector(track: AudioSearchResult) {
        _inspectedTrack.value = track
    }

    fun closeQualityInspector() {
        _inspectedTrack.value = null
    }

    fun downloadTrack(
        track: AudioSearchResult,
        editedMetadata: AudioTrackMetadata = track.metadata,
        manualQuality: AudioFormatOption? = null
    ) {
        viewModelScope.launch {
            val task = downloadEngine.enqueueAndStart(
                track = track,
                editedMetadata = editedMetadata,
                manualQuality = manualQuality
            )
            _inspectedTrack.value = null
            if (task != null) {
                _snackbarMessages.tryEmit(
                    "En cola (${task.selectedQuality.technicalSpecsLabel()}): ${editedMetadata.title}"
                )
            } else {
                _snackbarMessages.tryEmit("No hay formatos de audio disponibles para esta pista.")
            }
        }
    }

    fun cancelDownload(taskId: String) = downloadEngine.cancelTask(taskId)
    fun retryDownload(taskId: String) = downloadEngine.retryQueuedTask(taskId)
    fun deleteDownload(taskId: String) = downloadEngine.deleteTask(taskId)
    fun clearFinishedQueue() = downloadEngine.clearFinishedQueueItems()

    fun setAutoMaxQuality(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateAutoMaxQuality(enabled) }
    }

    fun setPreferredLosslessCodec(codec: String) {
        viewModelScope.launch { settingsRepo.updatePreferredLosslessCodec(codec) }
    }

    fun setMaxConcurrentDownloads(count: Int) {
        viewModelScope.launch {
            settingsRepo.updateMaxConcurrentDownloads(count)
            downloadEngine.onConcurrencySettingUpdated()
        }
    }

    fun setAutoRetryCount(count: Int) {
        viewModelScope.launch { settingsRepo.updateAutoRetryCount(count) }
    }

    fun setEmbedMetadataAndCover(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateEmbedMetadataAndCover(enabled) }
    }

    fun setFolderTemplate(template: String) {
        viewModelScope.launch {
            settingsRepo.updateFolderTemplate(template)
            _snackbarMessages.tryEmit("Plantilla de carpetas actualizada")
        }
    }

    fun saveCustomServer(baseUrl: String, username: String, apiKey: String) {
        val trimmedUrl = baseUrl.trim()
        if (trimmedUrl.isNotEmpty()) {
            val parsed = trimmedUrl.toHttpUrlOrNull()
            if (parsed == null || !parsed.isHttps) {
                _snackbarMessages.tryEmit("La URL del servidor propio debe usar HTTPS válido.")
                return
            }
        }
        viewModelScope.launch {
            settingsRepo.updateCustomServer(trimmedUrl, username, apiKey)
            _snackbarMessages.tryEmit(
                if (trimmedUrl.isEmpty()) "Servidor propio desvinculado"
                else "Configuración de servidor propio guardada"
            )
        }
    }

    fun saveJamendoClientId(clientId: String) {
        viewModelScope.launch {
            settingsRepo.updateJamendoClientId(clientId)
            _snackbarMessages.tryEmit("Client ID de Jamendo guardado")
        }
    }

    fun acknowledgeResponsibleUse() {
        viewModelScope.launch { settingsRepo.acknowledgeResponsibleUse() }
    }

    fun showToastMessage(msg: String) {
        _snackbarMessages.tryEmit(msg)
    }
}
