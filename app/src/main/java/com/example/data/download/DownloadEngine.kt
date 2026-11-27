package com.example.data.download

import android.content.Context
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadEntity
import com.example.data.storage.MediaStoreAudioSaver
import com.example.data.storage.PathTemplateFormatter
import com.example.data.tagging.AudioMetadataTagger
import com.example.domain.model.AppSettings
import com.example.domain.model.AudioFormatOption
import com.example.domain.model.AudioSearchResult
import com.example.domain.model.AudioTrackMetadata
import com.example.domain.model.DownloadStatus
import com.example.domain.model.DownloadTask
import com.example.domain.quality.QualityResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class DownloadEngine(
    private val context: Context,
    private val httpClient: OkHttpClient,
    private val downloadDao: DownloadDao,
    private val audioSaver: MediaStoreAudioSaver,
    private val settingsProvider: () -> AppSettings
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dispatchMutex = Mutex()
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val fallbackPlans = ConcurrentHashMap<String, List<AudioFormatOption>>()

    val queueTasks: Flow<List<DownloadTask>> = downloadDao.observeQueueTasks().map { list ->
        list.map { it.toDomain() }
    }

    val completedHistory: Flow<List<DownloadTask>> = downloadDao.observeCompletedHistory().map { list ->
        list.map { it.toDomain() }
    }

    init {
        scope.launch {
            downloadDao.markInterruptedAsFailed()
            val persistedQueuedIds = downloadDao.getQueuedTaskIds()
            if (persistedQueuedIds.isNotEmpty()) {
                dispatchMutex.withLock {
                    persistedQueuedIds.forEach { id ->
                        if (!pendingQueue.contains(id)) pendingQueue.addLast(id)
                    }
                }
                scheduleNextQueuedTasks()
            }
        }
    }

    fun cancelTask(taskId: String) {
        scope.launch {
            activeJobs[taskId]?.cancel()
            activeJobs.remove(taskId)
            val existing = downloadDao.getById(taskId)?.toDomain() ?: return@launch
            if (!existing.status.isTerminal) {
                downloadDao.upsert(
                    DownloadEntity.fromDomain(
                        existing.copy(
                            status = DownloadStatus.CANCELLED,
                            speedBytesPerSec = 0L,
                            errorMessage = "Cancelado por el usuario"
                        )
                    )
                )
            }
            scheduleNextQueuedTasks()
        }
    }

    fun deleteTask(taskId: String) {
        scope.launch {
            activeJobs[taskId]?.cancel()
            activeJobs.remove(taskId)
            fallbackPlans.remove(taskId)
            downloadDao.deleteById(taskId)
        }
    }

    fun clearFinishedQueueItems() {
        scope.launch {
            downloadDao.clearFailedAndCancelled()
        }
    }

    fun onConcurrencySettingUpdated() {
        scope.launch {
            scheduleNextQueuedTasks()
        }
    }

    private val pendingQueue = ArrayDeque<String>()

    private suspend fun scheduleNextQueuedTasks() = dispatchMutex.withLock {
        val maxConcurrent = settingsProvider().maxConcurrentDownloads.coerceIn(1, 4)
        // Collect queued tasks via active job tracking
        // Because we can launch tasks immediately when below permit count:
        while (activeJobs.size < maxConcurrent) {
            val nextId = pendingQueue.removeFirstOrNull() ?: break
            val entity = downloadDao.getById(nextId) ?: continue
            val task = entity.toDomain()
            if (task.status == DownloadStatus.QUEUED && !activeJobs.containsKey(task.id)) {
                launchDownloadJob(task)
            }
        }
    }

    suspend fun enqueueAndStart(
        track: AudioSearchResult,
        editedMetadata: AudioTrackMetadata = track.metadata,
        manualQuality: AudioFormatOption? = null
    ): DownloadTask? {
        val settings = settingsProvider()
        val plan = QualityResolver.resolvePlan(
            availableOptions = track.availableQualities,
            autoMaxQuality = settings.autoMaxQuality && manualQuality == null,
            manualSelection = manualQuality,
            preferredLosslessCodec = settings.preferredLosslessCodec
        ) ?: return null

        val taskId = UUID.randomUUID().toString()
        val formattedPath = PathTemplateFormatter.format(
            template = settings.folderTemplate,
            metadata = editedMetadata,
            extension = plan.primary.containerExtension
        )

        val task = DownloadTask(
            id = taskId,
            trackId = track.id,
            providerName = track.providerName,
            metadata = editedMetadata,
            selectedQuality = plan.primary,
            fallbackChain = plan.fallbackChain,
            fallbackUsed = false,
            status = DownloadStatus.QUEUED,
            progress = 0f,
            bytesDownloaded = 0L,
            totalBytes = plan.primary.fileSizeBytes ?: 0L,
            speedBytesPerSec = 0L,
            attempt = 1,
            maxAttempts = settings.autoRetryCount + 1,
            outputRelativePath = formattedPath.displayRelativePath
        )

        fallbackPlans[taskId] = plan.fallbackChain
        downloadDao.upsert(DownloadEntity.fromDomain(task))
        dispatchMutex.withLock {
            pendingQueue.addLast(taskId)
        }
        scheduleNextQueuedTasks()
        return task
    }

    fun retryQueuedTask(taskId: String) {
        scope.launch {
            val existing = downloadDao.getById(taskId)?.toDomain() ?: return@launch
            val settings = settingsProvider()
            downloadDao.upsert(
                DownloadEntity.fromDomain(
                    existing.copy(
                        status = DownloadStatus.QUEUED,
                        progress = 0f,
                        bytesDownloaded = 0L,
                        speedBytesPerSec = 0L,
                        attempt = 1,
                        maxAttempts = settings.autoRetryCount + 1,
                        errorMessage = null
                    )
                )
            )
            dispatchMutex.withLock {
                if (!pendingQueue.contains(taskId)) pendingQueue.addLast(taskId)
            }
            scheduleNextQueuedTasks()
        }
    }

    private fun launchDownloadJob(initialTask: DownloadTask) {
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                executeDownloadWithFallbackAndRetries(initialTask)
            } finally {
                activeJobs.remove(initialTask.id)
                fallbackPlans.remove(initialTask.id)
                scheduleNextQueuedTasks()
            }
        }
        activeJobs[initialTask.id] = job
        job.start()
    }

    private suspend fun executeDownloadWithFallbackAndRetries(initialTask: DownloadTask) {
        val settings = settingsProvider()
        val candidates = listOf(initialTask.selectedQuality) +
            (fallbackPlans[initialTask.id] ?: emptyList())

        var currentTask = initialTask
        var lastError = "No se pudo completar la descarga."

        for ((candidateIndex, candidateQuality) in candidates.withIndex()) {
            val isFallback = candidateIndex > 0
            val formattedPath = PathTemplateFormatter.format(
                template = settings.folderTemplate,
                metadata = currentTask.metadata,
                extension = candidateQuality.containerExtension
            )

            currentTask = currentTask.copy(
                selectedQuality = candidateQuality,
                fallbackUsed = isFallback,
                outputRelativePath = formattedPath.displayRelativePath,
                totalBytes = candidateQuality.fileSizeBytes ?: 0L,
                bytesDownloaded = 0L,
                progress = 0f
            )

            val maxAttempts = (settings.autoRetryCount + 1).coerceAtLeast(1)
            for (attempt in 1..maxAttempts) {
                currentTask = currentTask.copy(
                    status = DownloadStatus.DOWNLOADING,
                    attempt = attempt,
                    maxAttempts = maxAttempts,
                    errorMessage = if (isFallback) "Fallback a ${candidateQuality.technicalSpecsLabel()}" else null
                )
                downloadDao.upsert(DownloadEntity.fromDomain(currentTask))

                val tempRaw = File(context.cacheDir, "dl_${currentTask.id}_raw.${candidateQuality.containerExtension}")
                val tempTagged = File(context.cacheDir, "dl_${currentTask.id}_tag.${candidateQuality.containerExtension}")

                try {
                    streamToFile(candidateQuality.downloadUrl, tempRaw) { downloaded, total, speed ->
                        val effectiveTotal = if (total > 0) total else (candidateQuality.fileSizeBytes ?: 0L)
                        val pct = if (effectiveTotal > 0) {
                            (downloaded.toFloat() / effectiveTotal.toFloat()).coerceIn(0f, 0.99f)
                        } else 0f

                        currentTask = currentTask.copy(
                            bytesDownloaded = downloaded,
                            totalBytes = effectiveTotal,
                            progress = pct,
                            speedBytesPerSec = speed
                        )
                        downloadDao.upsert(DownloadEntity.fromDomain(currentTask))
                    }

                    if (!AudioMetadataTagger.validateAudioFileHeader(tempRaw, candidateQuality.containerExtension)) {
                        throw PermanentStreamException("El archivo recibido no es un stream de audio válido.")
                    }

                    // Tagging Phase
                    currentTask = currentTask.copy(
                        status = DownloadStatus.TAGGING,
                        progress = 0.96f,
                        speedBytesPerSec = 0L
                    )
                    downloadDao.upsert(DownloadEntity.fromDomain(currentTask))

                    val finalTempFile = if (settings.embedMetadataAndCover) {
                        val coverPair = currentTask.metadata.coverArtUrl?.let { fetchCoverArtBytes(it) }
                        AudioMetadataTagger.embedMetadata(
                            inputFile = tempRaw,
                            outputFile = tempTagged,
                            extension = candidateQuality.containerExtension,
                            metadata = currentTask.metadata,
                            coverArtBytes = coverPair?.first,
                            coverMimeType = coverPair?.second ?: "image/jpeg"
                        )
                        tempTagged
                    } else {
                        tempRaw
                    }

                    val saved = audioSaver.saveToMusicLibrary(
                        sourceFile = finalTempFile,
                        outputPath = formattedPath,
                        mimeType = audioSaver.resolveMimeType(candidateQuality.containerExtension),
                        title = currentTask.metadata.title,
                        artist = currentTask.metadata.artist,
                        album = currentTask.metadata.album
                    )

                    val finalSize = finalTempFile.length()
                    currentTask = currentTask.copy(
                        status = DownloadStatus.COMPLETED,
                        progress = 1f,
                        bytesDownloaded = finalSize,
                        totalBytes = finalSize,
                        speedBytesPerSec = 0L,
                        outputRelativePath = saved.displayPath,
                        outputContentUri = saved.contentUri,
                        errorMessage = null,
                        completedAtEpochMs = System.currentTimeMillis()
                    )
                    downloadDao.upsert(DownloadEntity.fromDomain(currentTask))
                    tempRaw.delete()
                    tempTagged.delete()
                    return
                } catch (e: CancellationException) {
                    tempRaw.delete()
                    tempTagged.delete()
                    throw e
                } catch (e: PermanentStreamException) {
                    tempRaw.delete()
                    tempTagged.delete()
                    lastError = e.message ?: "Formato no disponible"
                    break // Skip remaining retries for this quality and try next fallback!
                } catch (e: IOException) {
                    tempRaw.delete()
                    tempTagged.delete()
                    lastError = "Error de red: ${e.message ?: "conexión interrumpida"}"
                    if (attempt < maxAttempts) {
                        delay(1200L * attempt)
                    }
                } catch (e: Exception) {
                    tempRaw.delete()
                    tempTagged.delete()
                    lastError = e.message ?: "Error inesperado en la descarga"
                    break
                }
            }
        }

        downloadDao.upsert(
            DownloadEntity.fromDomain(
                currentTask.copy(
                    status = DownloadStatus.FAILED,
                    speedBytesPerSec = 0L,
                    errorMessage = lastError
                )
            )
        )
    }

    private suspend fun streamToFile(
        url: String,
        dest: File,
        onProgress: suspend (downloaded: Long, total: Long, speedBytesPerSec: Long) -> Unit
    ) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "SonoraHiRes/1.0 (Android)")
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (response.code in listOf(403, 404, 410, 415, 451)) {
                throw PermanentStreamException("Recurso no disponible en esta calidad (HTTP ${response.code})")
            }
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }

            val body = response.body ?: throw IOException("Cuerpo de respuesta vacío")
            val contentLength = body.contentLength()
            val buffer = ByteArray(16 * 1024)
            var totalRead = 0L
            var windowBytes = 0L
            var lastTickMs = System.currentTimeMillis()

            body.byteStream().use { input ->
                FileOutputStream(dest).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        totalRead += read
                        windowBytes += read

                        val now = System.currentTimeMillis()
                        val elapsed = now - lastTickMs
                        if (elapsed >= 250L) {
                            val speed = (windowBytes * 1000L) / elapsed.coerceAtLeast(1L)
                            onProgress(totalRead, contentLength, speed)
                            lastTickMs = now
                            windowBytes = 0L
                        }
                    }
                }
            }
            onProgress(totalRead, contentLength, 0L)
        }
    }

    private fun fetchCoverArtBytes(coverUrl: String): Pair<ByteArray, String>? {
        return runCatching {
            val req = Request.Builder()
                .url(coverUrl)
                .header("User-Agent", "SonoraHiRes/1.0")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val mime = resp.header("Content-Type")?.substringBefore(';')?.lowercase() ?: "image/jpeg"
                val bytes = resp.body?.bytes() ?: return null
                if (bytes.size > 4_000_000) return null // Keep embedded art reasonable (<4 MB)
                bytes to if (mime.contains("png")) "image/png" else "image/jpeg"
            }
        }.getOrNull()
    }

    private class PermanentStreamException(message: String) : Exception(message)
}
