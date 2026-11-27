package com.example.data.provider

import com.example.domain.model.AppSettings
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * Optional Jamendo v3 API provider for Creative Commons independent music (requires user Client ID).
 */
class JamendoProvider(
    private val httpClient: OkHttpClient,
    private val settingsProvider: () -> AppSettings
) : AudioSourceProvider {

    override val id: String = "jamendo_cc"
    override val displayName: String = "Jamendo Music (CC)"
    override val description: String = "Música independiente Creative Commons (requiere Client ID de Jamendo)"

    override val isConfigured: Boolean
        get() = settingsProvider().jamendoClientId.isNotBlank()

    override fun supportsUrl(url: String): Boolean = url.lowercase().contains("jamendo.com/track/")

    override suspend fun search(query: String): ProviderSearchOutcome = withContext(Dispatchers.IO) {
        val clientId = settingsProvider().jamendoClientId.trim()
        if (clientId.isEmpty() || query.isBlank()) {
            return@withContext ProviderSearchOutcome.Success(emptyList())
        }

        val url = "https://api.jamendo.com/v3.0/tracks/"
            .toHttpUrlOrNull()!!
            .newBuilder()
            .addQueryParameter("client_id", clientId)
            .addQueryParameter("format", "json")
            .addQueryParameter("limit", "10")
            .addQueryParameter("search", query.trim())
            .addQueryParameter("audioformat", "flac")
            .build()

        return@withContext try {
            val req = Request.Builder().url(url).build()
            val body = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext ProviderSearchOutcome.Error(displayName, "Error HTTP ${resp.code} de Jamendo")
                }
                resp.body?.string() ?: ""
            }

            val root = JSONObject(body)
            val tracks = root.optJSONArray("results") ?: JSONArray()
            val results = mutableListOf<AudioSearchResult>()

            for (i in 0 until tracks.length()) {
                val item = tracks.optJSONObject(i) ?: continue
                val trackId = item.optString("id")
                val dlUrl = item.optString("audiodownload")
                val streamUrl = item.optString("audio")
                val allowed = item.optBoolean("audiodownload_allowed", false)

                val options = mutableListOf<AudioFormatOption>()
                if (allowed && dlUrl.isNotBlank()) {
                    options.add(
                        AudioFormatOption(
                            id = "jam_flac_$trackId",
                            tier = AudioQualityTier.LOSSLESS_FLAC,
                            codec = "FLAC",
                            containerExtension = "flac",
                            bitDepth = 16,
                            sampleRateHz = 44100,
                            downloadUrl = dlUrl
                        )
                    )
                }
                if (streamUrl.isNotBlank()) {
                    options.add(
                        AudioFormatOption(
                            id = "jam_mp3_$trackId",
                            tier = AudioQualityTier.MP3_VBR,
                            codec = "MP3",
                            containerExtension = "mp3",
                            bitrateKbps = 192,
                            downloadUrl = streamUrl
                        )
                    )
                }

                if (options.isEmpty()) continue
                val ranked = QualityResolver.rankAndMarkQualities(options)

                results.add(
                    AudioSearchResult(
                        id = "jamendo_$trackId",
                        providerId = id,
                        providerName = displayName,
                        sourceType = SourceLicenseType.CREATIVE_COMMONS,
                        metadata = AudioTrackMetadata(
                            title = item.optString("name", "Sin título"),
                            artist = item.optString("artist_name", "Artista Jamendo"),
                            album = item.optString("album_name", "Jamendo CC"),
                            year = item.optString("releasedate").take(4).ifBlank { null },
                            trackNumber = item.optInt("position", 0).takeIf { it > 0 },
                            coverArtUrl = item.optString("album_image").ifBlank { item.optString("image").ifBlank { null } }
                        ),
                        durationSeconds = item.optInt("duration", 0).takeIf { it > 0 },
                        availableQualities = ranked,
                        sourcePageUrl = item.optString("shareurl", "https://www.jamendo.com")
                    )
                )
            }

            ProviderSearchOutcome.Success(results)
        } catch (e: IOException) {
            ProviderSearchOutcome.Error(displayName, "Sin conexión al consultar Jamendo", isNetworkError = true)
        } catch (e: Exception) {
            ProviderSearchOutcome.Error(displayName, e.message ?: "Error al procesar Jamendo")
        }
    }

    override suspend fun inspectUrl(url: String): ProviderInspectOutcome {
        return ProviderInspectOutcome.NotFound("Usa la búsqueda por nombre cuando Jamendo esté configurado.")
    }
}
