package com.example.data.storage

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

data class SavedAudioResult(
    val contentUri: String,
    val displayPath: String
)

class MediaStoreAudioSaver(private val context: Context) {

    fun saveToMusicLibrary(
        sourceFile: File,
        outputPath: FormattedOutputPath,
        mimeType: String,
        title: String,
        artist: String,
        album: String
    ): SavedAudioResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relativeDir = buildString {
                append(Environment.DIRECTORY_MUSIC)
                append("/Sonora")
                if (outputPath.subFolders.isNotEmpty()) {
                    append("/")
                    append(outputPath.subFolders.joinToString("/"))
                }
            }

            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, outputPath.fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(MediaStore.Audio.Media.TITLE, title)
                put(MediaStore.Audio.Media.ARTIST, artist)
                put(MediaStore.Audio.Media.ALBUM, album)
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.RELATIVE_PATH, relativeDir)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }

            val resolver = context.contentResolver
            val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri: Uri = resolver.insert(collection, values)
                ?: throw IllegalStateException("No se pudo crear la entrada en MediaStore.")

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input ->
                        input.copyTo(out)
                    }
                } ?: throw IllegalStateException("No se pudo abrir flujo de salida de MediaStore.")

                val publishValues = ContentValues().apply {
                    put(MediaStore.Audio.Media.IS_PENDING, 0)
                }
                resolver.update(uri, publishValues, null, null)

                return SavedAudioResult(
                    contentUri = uri.toString(),
                    displayPath = "$relativeDir/${outputPath.fileName}"
                )
            } catch (t: Throwable) {
                resolver.delete(uri, null, null)
                throw t
            }
        } else {
            // API 24-28: App-specific external Music directory requires zero broad storage permissions
            val musicRoot = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
            var targetDir = File(musicRoot, "Sonora")
            outputPath.subFolders.forEach { folder ->
                targetDir = File(targetDir, folder)
            }
            if (!targetDir.exists()) targetDir.mkdirs()
            val destFile = File(targetDir, outputPath.fileName)
            sourceFile.copyTo(destFile, overwrite = true)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                destFile
            )
            return SavedAudioResult(
                contentUri = uri.toString(),
                displayPath = outputPath.displayRelativePath
            )
        }
    }

    fun resolveMimeType(extension: String): String = when (extension.lowercase().trimStart('.')) {
        "flac" -> "audio/flac"
        "m4a", "alac", "aac" -> "audio/mp4"
        "wav" -> "audio/wav"
        "ogg" -> "audio/ogg"
        else -> "audio/mpeg"
    }
}
