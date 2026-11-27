package com.example.data.storage

import com.example.domain.model.AudioTrackMetadata

data class FormattedOutputPath(
    val subFolders: List<String>,
    val fileName: String,
    val displayRelativePath: String
)

object PathTemplateFormatter {

    private val invalidCharsRegex = Regex("[\\\\:*?\"<>|\\u0000-\\u001F]")

    fun format(
        template: String,
        metadata: AudioTrackMetadata,
        extension: String
    ): FormattedOutputPath {
        val trackFormatted = metadata.trackNumber?.takeIf { it > 0 }?.let {
            String.format(java.util.Locale.US, "%02d", it)
        } ?: "01"

        val replacements = mapOf(
            "{artist}" to sanitizeSegment(metadata.artist.ifBlank { "Artista Desconocido" }),
            "{album}" to sanitizeSegment(metadata.album.ifBlank { "Sencillos" }),
            "{title}" to sanitizeSegment(metadata.title.ifBlank { "Pista Sin Título" }),
            "{track}" to trackFormatted,
            "{year}" to sanitizeSegment(metadata.year ?: "0000")
        )

        var resolved = template.ifBlank { "{artist}/{album}/{track} - {title}" }
        for ((token, value) in replacements) {
            resolved = resolved.replace(token, value, ignoreCase = true)
        }

        val rawParts = resolved.split("/")
            .map { sanitizeSegment(it) }
            .filter { it.isNotBlank() }

        val folders = if (rawParts.size > 1) rawParts.dropLast(1) else emptyList()
        val baseFileName = rawParts.lastOrNull() ?: sanitizeSegment(metadata.title)
        val cleanExt = extension.lowercase().trimStart('.')
        val fullFileName = "$baseFileName.$cleanExt"

        val relativeFolder = (listOf("Music", "Sonora") + folders).joinToString("/")
        return FormattedOutputPath(
            subFolders = folders,
            fileName = fullFileName,
            displayRelativePath = "$relativeFolder/$fullFileName"
        )
    }

    private fun sanitizeSegment(input: String): String {
        return input
            .replace("/", "-")
            .replace(invalidCharsRegex, "_")
            .trim()
            .trim('.')
            .take(80)
            .ifEmpty { "Unknown" }
    }
}
