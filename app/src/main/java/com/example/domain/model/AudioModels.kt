package com.example.domain.model

enum class AudioQualityTier(
    val rank: Int,
    val isLossless: Boolean,
    val displayCategory: String
) {
    HI_RES_FLAC(rank = 100, isLossless = true, displayCategory = "Hi-Res Lossless"),
    LOSSLESS_FLAC(rank = 90, isLossless = true, displayCategory = "Lossless"),
    LOSSLESS_ALAC(rank = 88, isLossless = true, displayCategory = "Lossless"),
    WAV_PCM(rank = 85, isLossless = true, displayCategory = "Sin compresión"),
    MP3_320(rank = 60, isLossless = false, displayCategory = "Alta calidad"),
    AAC_256(rank = 55, isLossless = false, displayCategory = "Alta calidad"),
    OGG_VORBIS(rank = 50, isLossless = false, displayCategory = "Comprimido"),
    MP3_VBR(rank = 45, isLossless = false, displayCategory = "Comprimido"),
    MP3_128(rank = 20, isLossless = false, displayCategory = "Estándar")
}

enum class SourceLicenseType(val label: String) {
    PUBLIC_DOMAIN("Dominio Público"),
    CREATIVE_COMMONS("Creative Commons"),
    SELF_HOSTED("Servidor Propio"),
    DIRECT_URL("URL Directa")
}

data class AudioFormatOption(
    val id: String,
    val tier: AudioQualityTier,
    val codec: String,
    val containerExtension: String,
    val sampleRateHz: Int? = null,
    val bitDepth: Int? = null,
    val bitrateKbps: Int? = null,
    val fileSizeBytes: Long? = null,
    val downloadUrl: String,
    val isMaxAvailable: Boolean = false
) {
    fun technicalSpecsLabel(): String {
        val parts = mutableListOf<String>()
        parts.add(codec)
        if (bitDepth != null && sampleRateHz != null) {
            val khz = if (sampleRateHz % 1000 == 0) {
                "${sampleRateHz / 1000} kHz"
            } else {
                String.format(java.util.Locale.US, "%.1f kHz", sampleRateHz / 1000.0)
            }
            parts.add("${bitDepth}-bit/$khz")
        } else if (bitrateKbps != null) {
            parts.add("$bitrateKbps kbps")
        } else if (tier.isLossless) {
            parts.add("Lossless")
        }
        return parts.joinToString(" · ")
    }

    fun formattedSize(): String {
        val bytes = fileSizeBytes ?: return "Tamaño N/D"
        return when {
            bytes >= 1_048_576L -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1_048_576.0)
            bytes >= 1024L -> String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}

data class AudioTrackMetadata(
    val title: String,
    val artist: String,
    val album: String,
    val year: String? = null,
    val trackNumber: Int? = null,
    val genre: String? = null,
    val coverArtUrl: String? = null
)

data class AudioSearchResult(
    val id: String,
    val providerId: String,
    val providerName: String,
    val sourceType: SourceLicenseType,
    val metadata: AudioTrackMetadata,
    val durationSeconds: Int? = null,
    val availableQualities: List<AudioFormatOption>,
    val sourcePageUrl: String
) {
    val maxQuality: AudioFormatOption?
        get() = availableQualities.firstOrNull { it.isMaxAvailable } ?: availableQualities.firstOrNull()
}
