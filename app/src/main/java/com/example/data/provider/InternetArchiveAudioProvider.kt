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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

class InternetArchiveAudioProvider(
    private val httpClient: OkHttpClient
) : AudioSourceProvider {

    override val id: String = "internet_archive"
    override val displayName: String = "Internet Archive Audio"
    override val description: String = "Colección pública y Creative Commons con FLAC 24-bit/16-bit y MP3"
    override val isConfigured: Boolean = true

    override fun supportsUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("archive.org/details/") || lower.contains("archive.org/download/")
    }

    override suspend fun search(query: String): ProviderSearchOutcome = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return@withContext ProviderSearchOutcome.Success(emptyList())
        }

        try {
            val safeTerms = sanitizeLuceneQuery(cleanQuery)
            if (safeTerms.isBlank()) {
                return@withContext ProviderSearchOutcome.Success(emptyList())
            }
            val searchUrl = "https://archive.org/advancedsearch.php"
                .toHttpUrlOrNull()!!
                .newBuilder()
                .addQueryParameter("q", "mediatype:audio AND (format:\"Flac\" OR format:\"24bit Flac\" OR format:\"VBR MP3\") AND ($safeTerms)")
                .addQueryParameter("fl[]", "identifier")
                .addQueryParameter("fl[]", "title")
                .addQueryParameter("fl[]", "creator")
                .addQueryParameter("fl[]", "date")
                .addQueryParameter("sort[]", "downloads desc")
                .addQueryParameter("rows", "8")
                .addQueryParameter("page", "1")
                .addQueryParameter("output", "json")
                .build()

            val request = Request.Builder()
                .url(searchUrl)
                .header("User-Agent", "SonoraHiRes/1.0 (Android)")
                .build()

            val bodyJson = httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext ProviderSearchOutcome.Error(
                        providerName = displayName,
                        message = "Error HTTP ${response.code} al consultar Internet Archive"
                    )
                }
                response.body?.string() ?: ""
            }

            val root = JSONObject(bodyJson)
            val docs = root.optJSONObject("response")?.optJSONArray("docs") ?: JSONArray()
            val identifiers = mutableListOf<String>()
            for (i in 0 until docs.length()) {
                val id = docs.optJSONObject(i)?.optString("identifier").orEmpty()
                if (id.isNotBlank()) identifiers.add(id)
            }

            val results = coroutineScope {
                identifiers.take(6).map { identifier ->
                    async { fetchItemTracks(identifier, maxTracksPerItem = 4) }
                }.awaitAll().flatten()
            }

            ProviderSearchOutcome.Success(results)
        } catch (e: IOException) {
            ProviderSearchOutcome.Error(
                providerName = displayName,
                message = "Sin conexión al consultar $displayName",
                isNetworkError = true
            )
        } catch (e: Exception) {
            ProviderSearchOutcome.Error(
                providerName = displayName,
                message = e.message ?: "Error al procesar resultados"
            )
        }
    }

    override suspend fun inspectUrl(url: String): ProviderInspectOutcome = withContext(Dispatchers.IO) {
        val regex = Regex("archive\\.org/(?:details|download)/([^/?#]+)")
        val match = regex.find(url.trim())
            ?: return@withContext ProviderInspectOutcome.NotFound("Enlace de Internet Archive no válido.")
        val identifier = match.groupValues[1]

        return@withContext try {
            val tracks = fetchItemTracks(identifier, maxTracksPerItem = 30)
            if (tracks.isEmpty()) {
                ProviderInspectOutcome.NotFound("No se encontraron archivos de audio compatibles en $identifier.")
            } else {
                ProviderInspectOutcome.Success(tracks)
            }
        } catch (e: IOException) {
            ProviderInspectOutcome.Error("Sin conexión al inspeccionar la URL.", isNetworkError = true)
        } catch (e: Exception) {
            ProviderInspectOutcome.Error(e.message ?: "No se pudo inspeccionar el elemento.")
        }
    }

    private fun fetchItemTracks(identifier: String, maxTracksPerItem: Int): List<AudioSearchResult> {
        val encodedId = URLEncoder.encode(identifier, "UTF-8").replace("+", "%20")
        val metaRequest = Request.Builder()
            .url("https://archive.org/metadata/$encodedId")
            .header("User-Agent", "SonoraHiRes/1.0 (Android)")
            .build()

        val metaJson = httpClient.newCall(metaRequest).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string() ?: return emptyList()
        }

        val root = JSONObject(metaJson)
        val metadataObj = root.optJSONObject("metadata") ?: JSONObject()
        val files = root.optJSONArray("files") ?: return emptyList()

        val itemTitle = extractString(metadataObj.opt("title")).ifBlank { identifier }
        val itemCreator = extractString(metadataObj.opt("creator")).ifBlank { "Artista Desconocido" }
        val itemDate = extractString(metadataObj.opt("date")).take(4).ifBlank { null }
        val licenseUrl = extractString(metadataObj.opt("licenseurl")).lowercase()
        val licenseType = if (licenseUrl.contains("creativecommons")) {
            SourceLicenseType.CREATIVE_COMMONS
        } else {
            SourceLicenseType.PUBLIC_DOMAIN
        }

        var coverArtFile: String? = null
        val groupedByStem = linkedMapOf<String, MutableList<JSONObject>>()

        for (i in 0 until files.length()) {
            val fileObj = files.optJSONObject(i) ?: continue
            if (fileObj.optString("private").equals("true", ignoreCase = true)) continue
            val name = fileObj.optString("name")
            if (name.isBlank()) continue
            val format = fileObj.optString("format")
            val lowerName = name.lowercase()

            if (coverArtFile == null && (lowerName.endsWith(".jpg") || lowerName.endsWith(".png")) &&
                !lowerName.contains("_thumb") && !lowerName.contains("spectrogram")
            ) {
                coverArtFile = name
            }

            if (isSupportedAudioFile(lowerName, format)) {
                val original = fileObj.optString("original").ifBlank { name }
                val stem = original.substringBeforeLast('.')
                groupedByStem.getOrPut(stem) { mutableListOf() }.add(fileObj)
            }
        }

        val coverUrl = if (coverArtFile != null) {
            buildDownloadUrl(identifier, coverArtFile)
        } else {
            "https://archive.org/services/img/$identifier"
        }

        val results = mutableListOf<AudioSearchResult>()
        var trackIndex = 1

        for ((stem, variants) in groupedByStem) {
            if (results.size >= maxTracksPerItem) break

            val formatOptions = variants.mapNotNull { fileObj ->
                mapArchiveFileToFormatOption(identifier, fileObj)
            }.distinctBy { "${it.tier}_${it.codec}_${it.bitrateKbps}" }

            if (formatOptions.isEmpty()) continue
            val rankedFormats = QualityResolver.rankAndMarkQualities(formatOptions)

            val firstMetaSource = variants.firstOrNull { it.optString("title").isNotBlank() } ?: variants.first()
            val cleanStemTitle = stem.substringAfterLast('/')
                .replace('_', ' ')
                .replace(Regex("^\\d+[\\s._-]+"), "")
                .trim()
                .ifBlank { itemTitle }

            val trackTitle = firstMetaSource.optString("title").ifBlank { cleanStemTitle }
            val trackArtist = firstMetaSource.optString("artist").ifBlank {
                firstMetaSource.optString("creator").ifBlank { itemCreator }
            }
            val trackAlbum = firstMetaSource.optString("album").ifBlank { itemTitle }
            val trackNumber = firstMetaSource.optString("track")
                .substringBefore('/')
                .toIntOrNull() ?: trackIndex
            val durationSec = parseDurationSeconds(firstMetaSource.optString("length"))

            results.add(
                AudioSearchResult(
                    id = "${identifier}__${stem.hashCode()}",
                    providerId = id,
                    providerName = displayName,
                    sourceType = licenseType,
                    metadata = AudioTrackMetadata(
                        title = trackTitle,
                        artist = trackArtist,
                        album = trackAlbum,
                        year = itemDate,
                        trackNumber = trackNumber,
                        genre = extractString(metadataObj.opt("subject")).substringBefore(';').ifBlank { null },
                        coverArtUrl = coverUrl
                    ),
                    durationSeconds = durationSec,
                    availableQualities = rankedFormats,
                    sourcePageUrl = "https://archive.org/details/$identifier"
                )
            )
            trackIndex++
        }

        return results
    }

    private fun mapArchiveFileToFormatOption(identifier: String, fileObj: JSONObject): AudioFormatOption? {
        val name = fileObj.optString("name")
        val lowerName = name.lowercase()
        val format = fileObj.optString("format").lowercase()
        val sizeBytes = fileObj.optString("size").toLongOrNull()
        val bitrate = fileObj.optString("bitrate").toIntOrNull()
        val downloadUrl = buildDownloadUrl(identifier, name)

        return when {
            format.contains("24bit flac") || (lowerName.endsWith(".flac") && format.contains("24")) -> AudioFormatOption(
                id = "${identifier}_$name",
                tier = AudioQualityTier.HI_RES_FLAC,
                codec = "FLAC",
                containerExtension = "flac",
                bitDepth = 24,
                sampleRateHz = 96000,
                fileSizeBytes = sizeBytes,
                downloadUrl = downloadUrl
            )
            lowerName.endsWith(".flac") || format == "flac" -> AudioFormatOption(
                id = "${identifier}_$name",
                tier = AudioQualityTier.LOSSLESS_FLAC,
                codec = "FLAC",
                containerExtension = "flac",
                bitDepth = 16,
                sampleRateHz = 44100,
                fileSizeBytes = sizeBytes,
                downloadUrl = downloadUrl
            )
            lowerName.endsWith(".m4a") && (format.contains("alac") || format.contains("apple lossless")) -> AudioFormatOption(
                id = "${identifier}_$name",
                tier = AudioQualityTier.LOSSLESS_ALAC,
                codec = "ALAC",
                containerExtension = "m4a",
                bitDepth = 16,
                sampleRateHz = 44100,
                fileSizeBytes = sizeBytes,
                downloadUrl = downloadUrl
            )
            lowerName.endsWith(".wav") || format.contains("wave") -> AudioFormatOption(
                id = "${identifier}_$name",
                tier = AudioQualityTier.WAV_PCM,
                codec = "WAV",
                containerExtension = "wav",
                bitDepth = 16,
                sampleRateHz = 44100,
                fileSizeBytes = sizeBytes,
                downloadUrl = downloadUrl
            )
            lowerName.endsWith(".ogg") || format.contains("ogg") -> AudioFormatOption(
                id = "${identifier}_$name",
                tier = AudioQualityTier.OGG_VORBIS,
                codec = "OGG",
                containerExtension = "ogg",
                bitrateKbps = bitrate ?: 192,
                fileSizeBytes = sizeBytes,
                downloadUrl = downloadUrl
            )
            lowerName.endsWith(".mp3") -> {
                val (tier, kbps) = when {
                    (bitrate ?: 0) >= 300 -> AudioQualityTier.MP3_320 to 320
                    format.contains("vbr") -> AudioQualityTier.MP3_VBR to (bitrate ?: 245)
                    format.contains("64") || (bitrate ?: 999) <= 128 -> AudioQualityTier.MP3_128 to (bitrate ?: 128)
                    else -> AudioQualityTier.MP3_VBR to (bitrate ?: 192)
                }
                AudioFormatOption(
                    id = "${identifier}_$name",
                    tier = tier,
                    codec = "MP3",
                    containerExtension = "mp3",
                    bitrateKbps = kbps,
                    fileSizeBytes = sizeBytes,
                    downloadUrl = downloadUrl
                )
            }
            else -> null
        }
    }

    private fun isSupportedAudioFile(lowerName: String, format: String): Boolean {
        if (lowerName.endsWith("_spectrogram.png")) return false
        return lowerName.endsWith(".flac") ||
            lowerName.endsWith(".mp3") ||
            lowerName.endsWith(".ogg") ||
            lowerName.endsWith(".wav") ||
            (lowerName.endsWith(".m4a") && (format.contains("ALAC", true) || format.contains("AAC", true)))
    }

    private fun buildDownloadUrl(identifier: String, fileName: String): String {
        val encodedId = URLEncoder.encode(identifier, "UTF-8").replace("+", "%20")
        val encodedPath = fileName.split("/").joinToString("/") { segment ->
            URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
        }
        return "https://archive.org/download/$encodedId/$encodedPath"
    }

    private fun extractString(value: Any?): String {
        return when (value) {
            is String -> value.trim()
            is JSONArray -> (0 until value.length()).mapNotNull { value.optString(it).takeIf(String::isNotBlank) }.joinToString(", ")
            else -> ""
        }
    }

    private fun sanitizeLuceneQuery(raw: String): String {
        return raw.replace(Regex("[+\\-&|!(){}\\[\\]^\"~*?:\\\\/]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun parseDurationSeconds(raw: String): Int? {
        if (raw.isBlank()) return null
        raw.toDoubleOrNull()?.let { return it.toInt() }
        val parts = raw.split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> null
        }
    }
}
