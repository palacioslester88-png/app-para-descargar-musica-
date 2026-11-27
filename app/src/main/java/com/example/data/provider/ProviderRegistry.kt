package com.example.data.provider

import com.example.domain.model.AppSettings
import com.example.domain.model.AudioSearchResult
import com.example.domain.provider.AudioSourceProvider
import com.example.domain.provider.ProviderInspectOutcome
import com.example.domain.provider.ProviderSearchOutcome
import com.example.domain.quality.QualityResolver
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.OkHttpClient

data class AggregatedSearchResult(
    val tracks: List<AudioSearchResult>,
    val providerErrors: List<String>,
    val allNetworkFailed: Boolean
)

class ProviderRegistry(
    httpClient: OkHttpClient,
    private val settingsProvider: () -> AppSettings
) {
    val providers: List<AudioSourceProvider> = listOf(
        InternetArchiveAudioProvider(httpClient),
        DirectAudioUrlProvider(httpClient),
        SelfHostedSubsonicProvider(httpClient, settingsProvider),
        JamendoProvider(httpClient, settingsProvider)
    )

    suspend fun searchOrInspect(input: String): AggregatedSearchResult {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            return AggregatedSearchResult(emptyList(), emptyList(), false)
        }

        val isUrl = trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)

        if (isUrl) {
            val matching = providers.filter { it.supportsUrl(trimmed) }
            if (matching.isEmpty()) {
                return AggregatedSearchResult(
                    tracks = emptyList(),
                    providerErrors = listOf("URL no compatible. Usa un enlace de archive.org o un enlace directo a .flac / .mp3 / .m4a / .wav."),
                    allNetworkFailed = false
                )
            }
            val tracks = mutableListOf<AudioSearchResult>()
            val errors = mutableListOf<String>()
            var networkErrors = 0
            for (provider in matching) {
                when (val outcome = provider.inspectUrl(trimmed)) {
                    is ProviderInspectOutcome.Success -> tracks.addAll(outcome.results)
                    is ProviderInspectOutcome.NotFound -> errors.add(outcome.message)
                    is ProviderInspectOutcome.Error -> {
                        errors.add(outcome.message)
                        if (outcome.isNetworkError) networkErrors++
                    }
                }
            }
            return AggregatedSearchResult(
                tracks = rerankAll(tracks),
                providerErrors = errors,
                allNetworkFailed = tracks.isEmpty() && networkErrors == matching.size
            )
        }

        val activeProviders = providers.filter { it.isConfigured }
        val outcomes = coroutineScope {
            activeProviders.map { provider ->
                async { provider.search(trimmed) }
            }.awaitAll()
        }

        val combinedTracks = mutableListOf<AudioSearchResult>()
        val errors = mutableListOf<String>()
        var networkErrorCount = 0

        outcomes.forEach { outcome ->
            when (outcome) {
                is ProviderSearchOutcome.Success -> combinedTracks.addAll(outcome.results)
                is ProviderSearchOutcome.Error -> {
                    errors.add("${outcome.providerName}: ${outcome.message}")
                    if (outcome.isNetworkError) networkErrorCount++
                }
            }
        }

        return AggregatedSearchResult(
            tracks = rerankAll(combinedTracks),
            providerErrors = errors,
            allNetworkFailed = combinedTracks.isEmpty() && networkErrorCount > 0 && networkErrorCount == activeProviders.size
        )
    }

    private fun rerankAll(tracks: List<AudioSearchResult>): List<AudioSearchResult> {
        val preferred = settingsProvider().preferredLosslessCodec
        return tracks.map { track ->
            track.copy(
                availableQualities = QualityResolver.rankAndMarkQualities(
                    options = track.availableQualities,
                    preferredLosslessCodec = preferred
                )
            )
        }
    }
}
