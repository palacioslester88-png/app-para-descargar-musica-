package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.model.AudioFormatOption
import com.example.domain.model.AudioQualityTier
import com.example.domain.model.AudioTrackMetadata
import com.example.domain.model.DownloadStatus
import com.example.domain.model.DownloadTask

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val trackId: String,
    val providerName: String,
    val title: String,
    val artist: String,
    val album: String,
    val year: String?,
    val trackNumber: Int?,
    val genre: String?,
    val coverArtUrl: String?,
    val qualityId: String,
    val qualityTier: String,
    val codec: String,
    val containerExtension: String,
    val sampleRateHz: Int?,
    val bitDepth: Int?,
    val bitrateKbps: Int?,
    val fileSizeBytes: Long?,
    val downloadUrl: String,
    val isMaxAvailable: Boolean,
    val fallbackUsed: Boolean,
    val status: String,
    val progress: Float,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val attempt: Int,
    val maxAttempts: Int,
    val outputRelativePath: String,
    val outputContentUri: String?,
    val errorMessage: String?,
    val createdAtEpochMs: Long,
    val completedAtEpochMs: Long?
) {
    fun toDomain(): DownloadTask {
        val tierEnum = runCatching { AudioQualityTier.valueOf(qualityTier) }
            .getOrDefault(AudioQualityTier.MP3_VBR)
        val statusEnum = runCatching { DownloadStatus.valueOf(status) }
            .getOrDefault(DownloadStatus.QUEUED)

        return DownloadTask(
            id = id,
            trackId = trackId,
            providerName = providerName,
            metadata = AudioTrackMetadata(
                title = title,
                artist = artist,
                album = album,
                year = year,
                trackNumber = trackNumber,
                genre = genre,
                coverArtUrl = coverArtUrl
            ),
            selectedQuality = AudioFormatOption(
                id = qualityId,
                tier = tierEnum,
                codec = codec,
                containerExtension = containerExtension,
                sampleRateHz = sampleRateHz,
                bitDepth = bitDepth,
                bitrateKbps = bitrateKbps,
                fileSizeBytes = fileSizeBytes,
                downloadUrl = downloadUrl,
                isMaxAvailable = isMaxAvailable
            ),
            fallbackUsed = fallbackUsed,
            status = statusEnum,
            progress = progress,
            bytesDownloaded = bytesDownloaded,
            totalBytes = totalBytes,
            speedBytesPerSec = speedBytesPerSec,
            attempt = attempt,
            maxAttempts = maxAttempts,
            outputRelativePath = outputRelativePath,
            outputContentUri = outputContentUri,
            errorMessage = errorMessage,
            createdAtEpochMs = createdAtEpochMs,
            completedAtEpochMs = completedAtEpochMs
        )
    }

    companion object {
        fun fromDomain(task: DownloadTask): DownloadEntity = DownloadEntity(
            id = task.id,
            trackId = task.trackId,
            providerName = task.providerName,
            title = task.metadata.title,
            artist = task.metadata.artist,
            album = task.metadata.album,
            year = task.metadata.year,
            trackNumber = task.metadata.trackNumber,
            genre = task.metadata.genre,
            coverArtUrl = task.metadata.coverArtUrl,
            qualityId = task.selectedQuality.id,
            qualityTier = task.selectedQuality.tier.name,
            codec = task.selectedQuality.codec,
            containerExtension = task.selectedQuality.containerExtension,
            sampleRateHz = task.selectedQuality.sampleRateHz,
            bitDepth = task.selectedQuality.bitDepth,
            bitrateKbps = task.selectedQuality.bitrateKbps,
            fileSizeBytes = task.selectedQuality.fileSizeBytes,
            downloadUrl = task.selectedQuality.downloadUrl,
            isMaxAvailable = task.selectedQuality.isMaxAvailable,
            fallbackUsed = task.fallbackUsed,
            status = task.status.name,
            progress = task.progress,
            bytesDownloaded = task.bytesDownloaded,
            totalBytes = task.totalBytes,
            speedBytesPerSec = task.speedBytesPerSec,
            attempt = task.attempt,
            maxAttempts = task.maxAttempts,
            outputRelativePath = task.outputRelativePath,
            outputContentUri = task.outputContentUri,
            errorMessage = task.errorMessage,
            createdAtEpochMs = task.createdAtEpochMs,
            completedAtEpochMs = task.completedAtEpochMs
        )
    }
}
