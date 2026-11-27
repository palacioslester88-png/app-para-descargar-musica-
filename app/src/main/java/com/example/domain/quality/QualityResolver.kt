package com.example.domain.quality

import com.example.domain.model.AudioFormatOption

data class ResolvedQualityPlan(
    val primary: AudioFormatOption,
    val fallbackChain: List<AudioFormatOption>
)

/**
 * Deterministic audio quality ranker and fallback resolver.
 * Prioritizes Hi-Res Lossless (24-bit/96kHz+) -> Lossless 16-bit (FLAC/ALAC) -> WAV -> 320 kbps -> lower bitrates.
 */
object QualityResolver {

    fun rankAndMarkQualities(
        options: List<AudioFormatOption>,
        preferredLosslessCodec: String = "FLAC"
    ): List<AudioFormatOption> {
        if (options.isEmpty()) return emptyList()

        val sorted = options.sortedWith(
            compareByDescending<AudioFormatOption> { it.tier.rank }
                .thenByDescending { option ->
                    if (option.tier.isLossless && option.codec.equals(preferredLosslessCodec, ignoreCase = true)) 1 else 0
                }
                .thenByDescending { it.bitDepth ?: 0 }
                .thenByDescending { it.sampleRateHz ?: 0 }
                .thenByDescending { it.bitrateKbps ?: 0 }
                .thenByDescending { it.fileSizeBytes ?: 0L }
        )

        return sorted.mapIndexed { index, option ->
            option.copy(isMaxAvailable = index == 0)
        }
    }

    fun resolvePlan(
        availableOptions: List<AudioFormatOption>,
        autoMaxQuality: Boolean,
        manualSelection: AudioFormatOption? = null,
        preferredLosslessCodec: String = "FLAC"
    ): ResolvedQualityPlan? {
        val ranked = rankAndMarkQualities(availableOptions, preferredLosslessCodec)
        if (ranked.isEmpty()) return null

        val chosen = if (autoMaxQuality || manualSelection == null) {
            ranked.first()
        } else {
            ranked.firstOrNull { it.id == manualSelection.id } ?: ranked.first()
        }

        val fallbacks = ranked.filter { it.id != chosen.id && it.tier.rank <= chosen.tier.rank }
        return ResolvedQualityPlan(
            primary = chosen,
            fallbackChain = fallbacks
        )
    }
}
