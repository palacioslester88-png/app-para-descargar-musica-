package com.example.domain.provider

import com.example.domain.model.AudioSearchResult

sealed class ProviderSearchOutcome {
    data class Success(val results: List<AudioSearchResult>) : ProviderSearchOutcome()
    data class Error(val providerName: String, val message: String, val isNetworkError: Boolean = false) : ProviderSearchOutcome()
}

sealed class ProviderInspectOutcome {
    data class Success(val results: List<AudioSearchResult>) : ProviderInspectOutcome()
    data class NotFound(val message: String) : ProviderInspectOutcome()
    data class Error(val message: String, val isNetworkError: Boolean = false) : ProviderInspectOutcome()
}

/**
 * Extensible plugin contract for audio catalog and stream providers.
 * Implement this interface to plug in self-hosted servers, Creative Commons catalogs, or licensed APIs.
 */
interface AudioSourceProvider {
    val id: String
    val displayName: String
    val description: String
    val isConfigured: Boolean

    fun supportsUrl(url: String): Boolean
    suspend fun search(query: String): ProviderSearchOutcome
    suspend fun inspectUrl(url: String): ProviderInspectOutcome
}
