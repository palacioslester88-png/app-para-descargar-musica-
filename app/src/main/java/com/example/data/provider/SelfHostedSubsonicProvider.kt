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
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Adapter for user-owned OpenSubsonic / Navidrome / Subsonic servers over HTTPS.
 * Uses salted MD5 token authentication (t + s) instead of raw password query parameters.
 */
class SelfHostedSubsonicProvider(
    private val httpClient: OkHttpClient,
    private val settingsProvider: () -> AppSettings
) : AudioSourceProvider {

    override val id: String = "subsonic_selfhosted"
    override val displayName: String = "Servidor Propio (Subsonic/Navidrome)"
    override val description: String = "Conecta tu biblioteca personal FLAC/ALAC en casa o NAS vía HTTPS"

    private val random = SecureRandom()

    override val isConfigured: Boolean
        get() {
            val s = settingsProvider()
            return s.customServerBaseUrl.isNotBlank() &&
                s.customServerUsername.isNotBlank() &&
                s.customServerApiKey.isNotBlank()
        }

    override fun supportsUrl(url: String): Boolean {
        val base = settingsProvider().customServerBaseUrl.trim().lowercase()
        return base.isNotEmpty() && url.lowercase().startsWith(base)
    }

    override suspend fun search(query: String): ProviderSearchOutcome = withContext(Dispatchers.IO) {
        val settings = settingsProvider()
        if (!isConfigured || query.isBlank()) {
            return@withContext ProviderSearchOutcome.Success(emptyList())
        }

        val cleanBase = settings.customServerBaseUrl.trim().trimEnd('/')
        val baseHttp = cleanBase.toHttpUrlOrNull()
        if (baseHttp == null || !baseHttp.isHttps) {
            return@withContext ProviderSearchOutcome.Error(
                displayName,
                "La URL del servidor propio debe ser un enlace HTTPS válido."
            )
        }

        val auth = generateTokenAuth(settings.customServerApiKey)
        val url = baseHttp.newBuilder()
            .addPathSegments("rest/search3.view")
            .addAuthParams(settings.customServerUsername, auth)
            .addQueryParameter("f", "json")
            .addQueryParameter("query", query.trim())
            .addQueryParameter("songCount", "12")
            .build()

        return@withContext try {
            val req = Request.Builder().url(url).build()
            val raw = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext ProviderSearchOutcome.Error(displayName, "HTTP ${resp.code} en servidor propio")
                }
                resp.body?.string() ?: ""
            }

            val subsonicResp = JSONObject(raw).optJSONObject("subsonic-response")
            if (subsonicResp?.optString("status") != "ok") {
                val errMsg = subsonicResp?.optJSONObject("error")?.optString("message")
                    ?: "Error de autenticación Subsonic"
                return@withContext ProviderSearchOutcome.Error(displayName, errMsg)
            }

            val songs = subsonicResp.optJSONObject("searchResult3")?.optJSONArray("song") ?: JSONArray()
            val results = mutableListOf<AudioSearchResult>()

            for (i in 0 until songs.length()) {
                val song = songs.optJSONObject(i) ?: continue
                val songId = song.optString("id")
                if (songId.isBlank()) continue
                val suffix = song.optString("suffix", "flac").lowercase()
                val bitRate = song.optInt("bitRate", 0).takeIf { it > 0 }
                val samplingRate = song.optInt("samplingRate", 44100).takeIf { it > 0 }
                val bitDepth = song.optInt("bitDepth", 16).takeIf { it > 0 }
                val size = song.optLong("size", 0L).takeIf { it > 0L }
                val coverId = song.optString("coverArt")

                val originalUrl = baseHttp.newBuilder()
                    .addPathSegments("rest/download.view")
                    .addQueryParameter("id", songId)
                    .addAuthParams(settings.customServerUsername, auth)
                    .build()
                    .toString()

                val mp3320Url = baseHttp.newBuilder()
                    .addPathSegments("rest/stream.view")
                    .addQueryParameter("id", songId)
                    .addQueryParameter("format", "mp3")
                    .addQueryParameter("maxBitRate", "320")
                    .addAuthParams(settings.customServerUsername, auth)
                    .build()
                    .toString()

                val aac256Url = baseHttp.newBuilder()
                    .addPathSegments("rest/stream.view")
                    .addQueryParameter("id", songId)
                    .addQueryParameter("format", "aac")
                    .addQueryParameter("maxBitRate", "256")
                    .addAuthParams(settings.customServerUsername, auth)
                    .build()
                    .toString()

                val originalTier = when (suffix) {
                    "flac" -> if ((bitDepth ?: 16) >= 24 || (samplingRate ?: 44100) > 48000) {
                        AudioQualityTier.HI_RES_FLAC
                    } else {
                        AudioQualityTier.LOSSLESS_FLAC
                    }
                    "m4a", "alac" -> AudioQualityTier.LOSSLESS_ALAC
                    "wav" -> AudioQualityTier.WAV_PCM
                    else -> AudioQualityTier.MP3_320
                }

                val formats = QualityResolver.rankAndMarkQualities(
                    listOf(
                        AudioFormatOption(
                            id = "${songId}_orig",
                            tier = originalTier,
                            codec = suffix.uppercase(java.util.Locale.US),
                            containerExtension = suffix,
                            sampleRateHz = samplingRate,
                            bitDepth = bitDepth,
                            bitrateKbps = if (originalTier.isLossless) null else bitRate,
                            fileSizeBytes = size,
                            downloadUrl = originalUrl
                        ),
                        AudioFormatOption(
                            id = "${songId}_mp3_320",
                            tier = AudioQualityTier.MP3_320,
                            codec = "MP3",
                            containerExtension = "mp3",
                            bitrateKbps = 320,
                            downloadUrl = mp3320Url
                        ),
                        AudioFormatOption(
                            id = "${songId}_aac_256",
                            tier = AudioQualityTier.AAC_256,
                            codec = "AAC",
                            containerExtension = "m4a",
                            bitrateKbps = 256,
                            downloadUrl = aac256Url
                        )
                    ),
                    preferredLosslessCodec = settings.preferredLosslessCodec
                )

                val coverUrl = if (coverId.isNotBlank()) {
                    baseHttp.newBuilder()
                        .addPathSegments("rest/getCoverArt.view")
                        .addQueryParameter("id", coverId)
                        .addQueryParameter("size", "600")
                        .addAuthParams(settings.customServerUsername, auth)
                        .build()
                        .toString()
                } else null

                results.add(
                    AudioSearchResult(
                        id = "subsonic_$songId",
                        providerId = id,
                        providerName = displayName,
                        sourceType = SourceLicenseType.SELF_HOSTED,
                        metadata = AudioTrackMetadata(
                            title = song.optString("title", "Sin título"),
                            artist = song.optString("artist", "Artista Desconocido"),
                            album = song.optString("album", "Biblioteca"),
                            year = song.optInt("year", 0).takeIf { it > 0 }?.toString(),
                            trackNumber = song.optInt("track", 0).takeIf { it > 0 },
                            genre = song.optString("genre").ifBlank { null },
                            coverArtUrl = coverUrl
                        ),
                        durationSeconds = song.optInt("duration", 0).takeIf { it > 0 },
                        availableQualities = formats,
                        sourcePageUrl = cleanBase
                    )
                )
            }

            ProviderSearchOutcome.Success(results)
        } catch (e: IOException) {
            ProviderSearchOutcome.Error(displayName, "No se pudo conectar al servidor propio", isNetworkError = true)
        } catch (e: Exception) {
            ProviderSearchOutcome.Error(displayName, e.message ?: "Error al consultar servidor propio")
        }
    }

    override suspend fun inspectUrl(url: String): ProviderInspectOutcome {
        return ProviderInspectOutcome.NotFound("Usa el buscador integrado para explorar tu servidor Subsonic/Navidrome.")
    }

    private fun HttpUrl.Builder.addAuthParams(username: String, auth: Pair<String, String>): HttpUrl.Builder {
        return addQueryParameter("u", username)
            .addQueryParameter("t", auth.first)
            .addQueryParameter("s", auth.second)
            .addQueryParameter("v", "1.16.1")
            .addQueryParameter("c", "SonoraAndroid")
    }

    private fun generateTokenAuth(secret: String): Pair<String, String> {
        val saltBytes = ByteArray(8)
        random.nextBytes(saltBytes)
        val salt = saltBytes.joinToString("") { "%02x".format(it) }
        val md5 = MessageDigest.getInstance("MD5")
            .digest((secret + salt).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return md5 to salt
    }
}
