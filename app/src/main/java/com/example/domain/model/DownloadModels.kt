package com.example.domain.model

enum class DownloadStatus(val label: String, val isTerminal: Boolean) {
    QUEUED("En cola", false),
    DOWNLOADING("Descargando", false),
    TAGGING("Etiquetando", false),
    COMPLETED("Completado", true),
    FAILED("Error", true),
    CANCELLED("Cancelado", true)
}

data class DownloadTask(
    val id: String,
    val trackId: String,
    val providerName: String,
    val metadata: AudioTrackMetadata,
    val selectedQuality: AudioFormatOption,
    val fallbackChain: List<AudioFormatOption> = emptyList(),
    val fallbackUsed: Boolean = false,
    val status: DownloadStatus,
    val progress: Float = 0f,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val attempt: Int = 1,
    val maxAttempts: Int = 3,
    val outputRelativePath: String = "",
    val outputContentUri: String? = null,
    val errorMessage: String? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val completedAtEpochMs: Long? = null
)

data class AppSettings(
    val autoMaxQuality: Boolean = true,
    val preferredLosslessCodec: String = "FLAC",
    val maxConcurrentDownloads: Int = 2,
    val autoRetryCount: Int = 3,
    val embedMetadataAndCover: Boolean = true,
    val folderTemplate: String = "{artist}/{album}/{track} - {title}",
    val customServerBaseUrl: String = "",
    val customServerUsername: String = "",
    val customServerApiKey: String = "",
    val jamendoClientId: String = "",
    val acknowledgedResponsibleUse: Boolean = false
)
