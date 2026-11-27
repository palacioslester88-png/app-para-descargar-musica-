package com.example.data.provider

import com.example.domain.model.AudioFormatOption
import com.example.domain.model.AudioQualityTier
import com.example.domain.model.AudioSearchResult
import com.example.domain.model.AudioTrackMetadata
import com.example.domain.model.SourceLicenseType
import com.example.domain.provider.AudioSourceProvider
import com.example.domain.provider.ProviderInspectOutcome
import com.example.domain.provider.ProviderSearchOutcome
import com.example.domain.quality.QualityResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLDecoder

class DirectAudioUrlProvider(
    private val httpClient: OkHttpClient
) : AudioSourceProvider {

    override val id: String = "direct_url"
    override val displayName: String = "Inspector URL Directa"
    override val description: String = "Analiza enlaces directos HTTP/HTTPS a archivos FLAC, ALAC, WAV, MP3 u OGG"
    override val isConfigured: Boolean = true

    private val supportedExtensions = listOf(".flac", ".m4a", ".alac", ".wav", ".mp3", ".ogg", ".aac")

    override fun supportsUrl(url: String): Boolean {
        val parsed = url.trim().toHttpUrlOrNull() ?: return false
        val path = parsed.encodedPath.lowercase()
        return (parsed.isHttps || url.trim().lowercase().startsWith("http://")) &&
            supportedExtensions.any { path.endsWith(it) }
    }

    override suspend fun search(query: String): ProviderSearchOutcome {
        return if (supportsUrl(query)) {
            when (val inspected = inspectUrl(query)) {
                is ProviderInspectOutcome.Success -> ProviderSearchOutcome.Success(inspected.results)
                is ProviderInspectOutcome.NotFound -> ProviderSearchOutcome.Success(emptyList())
                is ProviderInspectOutcome.Error -> ProviderSearchOutcome.Error(displayName, inspected.message, inspected.isNetworkError)
            }
        } else {
            ProviderSearchOutcome.Success(emptyList())
        }
    }

    override suspend fun inspectUrl(url: String): ProviderInspectOutcome = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        val parsedUrl = cleanUrl.toHttpUrlOrNull()
            ?: return@withContext ProviderInspectOutcome.Error("URL directa inválida.")
        if (!parsedUrl.isHttps) {
            return@withContext ProviderInspectOutcome.Error("Por seguridad, solo se permiten enlaces HTTPS cifrados.")
        }
        try {
            val headRequest = Request.Builder()
                .url(parsedUrl)
                .head()
                .header("User-Agent", "SonoraHiRes/1.0")
                .build()

            var contentLength: Long? = null
            var contentType: String? = null
            var isOk = false

            httpClient.newCall(headRequest).execute().use { resp ->
                if (resp.isSuccessful) {
                    isOk = true
                    contentLength = resp.header("Content-Length")?.toLongOrNull()
                    contentType = resp.header("Content-Type")?.lowercase()
                }
            }

            if (!isOk) {
                val rangeRequest = Request.Builder()
                    .url(cleanUrl)
                    .header("Range", "bytes=0-0")
                    .header("User-Agent", "SonoraHiRes/1.0")
                    .build()
                httpClient.newCall(rangeRequest).execute().use { resp ->
                    if (resp.isSuccessful || resp.code == 206) {
                        isOk = true
                        contentType = resp.header("Content-Type")?.lowercase()
                        val contentRange = resp.header("Content-Range")
                        contentLength = contentRange?.substringAfter('/')?.toLongOrNull()
                            ?: resp.header("Content-Length")?.toLongOrNull()
                    }
                }
            }

            if (!isOk) {
                return@withContext ProviderInspectOutcome.NotFound("El recurso en la URL no respondió correctamente.")
            }

            val rawFileName = URLDecoder.decode(
                cleanUrl.substringBefore('?').substringAfterLast('/'),
                "UTF-8"
            ).ifBlank { "pista_directa.flac" }

            val ext = rawFileName.substringAfterLast('.', "mp3").lowercase()
            val titlePart = rawFileName.substringBeforeLast('.').replace('_', ' ').trim()
            val (artist, title) = if (titlePart.contains(" - ")) {
                titlePart.substringBefore(" - ").trim() to titlePart.substringAfter(" - ").trim()
            } else {
                "Fuente Directa" to titlePart
            }

            val option = buildFormatOption(cleanUrl, ext, contentType, contentLength)
            val ranked = QualityResolver.rankAndMarkQualities(listOf(option))

            ProviderInspectOutcome.Success(
                listOf(
                    AudioSearchResult(
                        id = "direct_${cleanUrl.hashCode()}",
                        providerId = id,
                        providerName = displayName,
                        sourceType = SourceLicenseType.DIRECT_URL,
                        metadata = AudioTrackMetadata(
                            title = title.ifBlank { "Audio Directo" },
                            artist = artist,
                            album = "Enlaces Directos"
                        ),
                        availableQualities = ranked,
                        sourcePageUrl = cleanUrl
                    )
                )
            )
        } catch (e: IOException) {
            ProviderInspectOutcome.Error("Sin conexión al inspeccionar el enlace directo.", isNetworkError = true)
        } catch (e: Exception) {
            ProviderInspectOutcome.Error(e.message ?: "Error al inspeccionar URL.")
        }
    }

    private fun buildFormatOption(
        url: String,
        ext: String,
        contentType: String?,
        sizeBytes: Long?
    ): AudioFormatOption {
        val resolvedExt = when {
            contentType?.contains("flac") == true -> "flac"
            contentType?.contains("wav") == true -> "wav"
            contentType?.contains("ogg") == true -> "ogg"
            contentType?.contains("mp4") == true || contentType?.contains("aac") == true -> "m4a"
            else -> ext
        }

        return when (resolvedExt) {
            "flac" -> AudioFormatOption(
                id = "direct_flac_${url.hashCode()}",
                tier = AudioQualityTier.LOSSLESS_FLAC,
                codec = "FLAC",
                containerExtension = "flac",
                bitDepth = 16,
                sampleRateHz = 44100,
                fileSizeBytes = sizeBytes,
                downloadUrl = url
            )
            "alac", "m4a" -> AudioFormatOption(
                id = "direct_m4a_${url.hashCode()}",
                tier = AudioQualityTier.LOSSLESS_ALAC,
                codec = "ALAC/M4A",
                containerExtension = "m4a",
                fileSizeBytes = sizeBytes,
                downloadUrl = url
            )
            "wav" -> AudioFormatOption(
                id = "direct_wav_${url.hashCode()}",
                tier = AudioQualityTier.WAV_PCM,
                codec = "WAV",
                containerExtension = "wav",
                bitDepth = 16,
                sampleRateHz = 44100,
                fileSizeBytes = sizeBytes,
                downloadUrl = url
            )
            "ogg" -> AudioFormatOption(
                id = "direct_ogg_${url.hashCode()}",
                tier = AudioQualityTier.OGG_VORBIS,
                codec = "OGG",
                containerExtension = "ogg",
                bitrateKbps = 256,
                fileSizeBytes = sizeBytes,
                downloadUrl = url
            )
            else -> AudioFormatOption(
                id = "direct_mp3_${url.hashCode()}",
                tier = AudioQualityTier.MP3_320,
                codec = "MP3",
                containerExtension = "mp3",
                bitrateKbps = 320,
                fileSizeBytes = sizeBytes,
                downloadUrl = url
            )
        }
    }
}
