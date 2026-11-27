package com.example.data.tagging

import com.example.domain.model.AudioTrackMetadata
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure Kotlin audio metadata writer supporting:
 * - FLAC: Vorbis Comments + METADATA_BLOCK_PICTURE (Front Cover)
 * - MP3: ID3v2.3 UTF-16 frames (TIT2, TPE1, TALB, TYER, TRCK, TCON) + APIC cover art
 */
object AudioMetadataTagger {

    fun validateAudioFileHeader(file: File, extension: String): Boolean {
        if (!file.exists() || file.length() < 64L) return false
        val header = ByteArray(16)
        FileInputStream(file).use { it.read(header) }
        val ascii4 = String(header, 0, 4, Charsets.US_ASCII)

        // Reject accidental HTML error pages
        val headText = String(header, Charsets.UTF_8).trimStart()
        if (headText.startsWith("<") || headText.startsWith("{")) return false

        return when (extension.lowercase().trimStart('.')) {
            "flac" -> ascii4 == "fLaC"
            "wav" -> ascii4 == "RIFF"
            "ogg" -> ascii4 == "OggS"
            "m4a", "alac", "aac" -> String(header, 4, 4, Charsets.US_ASCII) == "ftyp"
            "mp3" -> ascii4.startsWith("ID3") || ((header[0].toInt() and 0xFF) == 0xFF && (header[1].toInt() and 0xE0) == 0xE0)
            else -> true
        }
    }

    fun embedMetadata(
        inputFile: File,
        outputFile: File,
        extension: String,
        metadata: AudioTrackMetadata,
        coverArtBytes: ByteArray?,
        coverMimeType: String = "image/jpeg"
    ): Boolean {
        return runCatching {
            when (extension.lowercase().trimStart('.')) {
                "flac" -> writeFlacTags(inputFile, outputFile, metadata, coverArtBytes, coverMimeType)
                "mp3" -> writeMp3Id3v2Tags(inputFile, outputFile, metadata, coverArtBytes, coverMimeType)
                else -> {
                    inputFile.copyTo(outputFile, overwrite = true)
                    false
                }
            }
        }.getOrElse {
            inputFile.copyTo(outputFile, overwrite = true)
            false
        }
    }

    private fun writeFlacTags(
        inputFile: File,
        outputFile: File,
        metadata: AudioTrackMetadata,
        coverArtBytes: ByteArray?,
        coverMimeType: String
    ): Boolean {
        FileInputStream(inputFile).use { input ->
            val magic = ByteArray(4)
            if (input.read(magic) != 4 || String(magic, Charsets.US_ASCII) != "fLaC") {
                inputFile.copyTo(outputFile, overwrite = true)
                return false
            }

            val preservedBlocks = mutableListOf<Pair<Int, ByteArray>>()
            var isLastBlock = false
            while (!isLastBlock) {
                val blockHeader = ByteArray(4)
                if (input.read(blockHeader) != 4) {
                    throw IllegalStateException("Cabecera de metadatos FLAC truncada")
                }
                val firstByte = blockHeader[0].toInt() and 0xFF
                isLastBlock = (firstByte and 0x80) != 0
                val blockType = firstByte and 0x7F
                val blockLen = ((blockHeader[1].toInt() and 0xFF) shl 16) or
                    ((blockHeader[2].toInt() and 0xFF) shl 8) or
                    (blockHeader[3].toInt() and 0xFF)

                if (blockLen < 0 || blockLen > 16 * 1024 * 1024) {
                    throw IllegalStateException("Longitud de bloque FLAC inválida: $blockLen")
                }

                val payload = ByteArray(blockLen)
                var offset = 0
                while (offset < blockLen) {
                    val read = input.read(payload, offset, blockLen - offset)
                    if (read <= 0) break
                    offset += read
                }
                if (offset < blockLen) {
                    throw IllegalStateException("Bloque de metadatos FLAC truncado")
                }

                // Preserve STREAMINFO (0), APPLICATION (2), SEEKTABLE (3), CUESHEET (5).
                // Replace VORBIS_COMMENT (4), PICTURE (6), and PADDING (1).
                if (blockType != 1 && blockType != 4 && blockType != 6) {
                    preservedBlocks.add(blockType to payload)
                }
            }

            val vorbisPayload = buildFlacVorbisComment(metadata)
            val newBlocks = preservedBlocks.toMutableList()
            newBlocks.add(4 to vorbisPayload)
            if (coverArtBytes != null && coverArtBytes.isNotEmpty()) {
                newBlocks.add(6 to buildFlacPictureBlock(coverArtBytes, coverMimeType))
            }

            FileOutputStream(outputFile).use { out ->
                out.write("fLaC".toByteArray(Charsets.US_ASCII))
                newBlocks.forEachIndexed { index, (type, payload) ->
                    val lastFlag = if (index == newBlocks.lastIndex) 0x80 else 0x00
                    val len = payload.size
                    out.write(lastFlag or (type and 0x7F))
                    out.write((len ushr 16) and 0xFF)
                    out.write((len ushr 8) and 0xFF)
                    out.write(len and 0xFF)
                    out.write(payload)
                }
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                }
            }
            return true
        }
    }

    private fun buildFlacVorbisComment(metadata: AudioTrackMetadata): ByteArray {
        val comments = mutableListOf<String>()
        if (metadata.title.isNotBlank()) comments.add("TITLE=${metadata.title}")
        if (metadata.artist.isNotBlank()) comments.add("ARTIST=${metadata.artist}")
        if (metadata.album.isNotBlank()) comments.add("ALBUM=${metadata.album}")
        metadata.year?.takeIf { it.isNotBlank() }?.let { comments.add("DATE=$it") }
        metadata.trackNumber?.takeIf { it > 0 }?.let { comments.add("TRACKNUMBER=$it") }
        metadata.genre?.takeIf { it.isNotBlank() }?.let { comments.add("GENRE=$it") }
        comments.add("ENCODER=Sonora Hi-Res")

        val vendor = "Sonora Hi-Res Tagger".toByteArray(Charsets.UTF_8)
        val baos = ByteArrayOutputStream()
        writeLeInt(baos, vendor.size)
        baos.write(vendor)
        writeLeInt(baos, comments.size)
        comments.forEach { entry ->
            val bytes = entry.toByteArray(Charsets.UTF_8)
            writeLeInt(baos, bytes.size)
            baos.write(bytes)
        }
        return baos.toByteArray()
    }

    private fun buildFlacPictureBlock(coverBytes: ByteArray, mimeType: String): ByteArray {
        val mimeBytes = mimeType.toByteArray(Charsets.US_ASCII)
        val baos = ByteArrayOutputStream()
        writeBeInt(baos, 3) // Front cover
        writeBeInt(baos, mimeBytes.size)
        baos.write(mimeBytes)
        writeBeInt(baos, 0) // Description length
        writeBeInt(baos, 0) // Width
        writeBeInt(baos, 0) // Height
        writeBeInt(baos, 0) // Color depth
        writeBeInt(baos, 0) // Indexed colors
        writeBeInt(baos, coverBytes.size)
        baos.write(coverBytes)
        return baos.toByteArray()
    }

    private fun writeMp3Id3v2Tags(
        inputFile: File,
        outputFile: File,
        metadata: AudioTrackMetadata,
        coverArtBytes: ByteArray?,
        coverMimeType: String
    ): Boolean {
        val framesBaos = ByteArrayOutputStream()
        if (metadata.title.isNotBlank()) writeId3TextFrame(framesBaos, "TIT2", metadata.title)
        if (metadata.artist.isNotBlank()) writeId3TextFrame(framesBaos, "TPE1", metadata.artist)
        if (metadata.album.isNotBlank()) writeId3TextFrame(framesBaos, "TALB", metadata.album)
        metadata.year?.takeIf { it.isNotBlank() }?.let { writeId3TextFrame(framesBaos, "TYER", it.take(4)) }
        metadata.trackNumber?.takeIf { it > 0 }?.let { writeId3TextFrame(framesBaos, "TRCK", it.toString()) }
        metadata.genre?.takeIf { it.isNotBlank() }?.let { writeId3TextFrame(framesBaos, "TCON", it) }
        if (coverArtBytes != null && coverArtBytes.isNotEmpty()) {
            writeId3ApicFrame(framesBaos, coverArtBytes, coverMimeType)
        }

        val framesPayload = framesBaos.toByteArray()
        val syncSafeSize = encodeSyncSafeInt(framesPayload.size)

        FileInputStream(inputFile).use { input ->
            val header = ByteArray(10)
            val readHeader = input.read(header)
            var audioOffsetToSkip = 0L
            if (readHeader == 10 && header[0] == 'I'.code.toByte() && header[1] == 'D'.code.toByte() && header[2] == '3'.code.toByte()) {
                val existingSize = ((header[6].toInt() and 0x7F) shl 21) or
                    ((header[7].toInt() and 0x7F) shl 14) or
                    ((header[8].toInt() and 0x7F) shl 7) or
                    (header[9].toInt() and 0x7F)
                val hasFooter = (header[5].toInt() and 0x10) != 0
                audioOffsetToSkip = 10L + existingSize + if (hasFooter) 10L else 0L
            }

            FileOutputStream(outputFile).use { out ->
                // ID3v2.3 Header
                out.write("ID3".toByteArray(Charsets.US_ASCII))
                out.write(3) // Version 2.3
                out.write(0) // Revision 0
                out.write(0) // Flags
                out.write(syncSafeSize)
                out.write(framesPayload)

                if (audioOffsetToSkip > 0) {
                    // Re-open or skip remaining bytes after the 10-byte header
                    var toSkip = audioOffsetToSkip - 10L
                    val skipBuf = ByteArray(8192)
                    while (toSkip > 0) {
                        val skipped = input.read(skipBuf, 0, minOf(skipBuf.size.toLong(), toSkip).toInt())
                        if (skipped <= 0) break
                        toSkip -= skipped
                    }
                } else if (readHeader > 0) {
                    out.write(header, 0, readHeader)
                }

                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                }
            }
        }
        return true
    }

    private fun writeId3TextFrame(out: ByteArrayOutputStream, frameId: String, text: String) {
        val textBytes = text.toByteArray(Charsets.UTF_16LE)
        val payload = ByteArray(3 + textBytes.size)
        payload[0] = 0x01 // UTF-16 with BOM
        payload[1] = 0xFF.toByte()
        payload[2] = 0xFE.toByte()
        System.arraycopy(textBytes, 0, payload, 3, textBytes.size)

        out.write(frameId.toByteArray(Charsets.US_ASCII))
        writeBeInt(out, payload.size)
        out.write(0)
        out.write(0)
        out.write(payload)
    }

    private fun writeId3ApicFrame(out: ByteArrayOutputStream, imageBytes: ByteArray, mimeType: String) {
        val mimeBytes = mimeType.toByteArray(Charsets.ISO_8859_1)
        val payloadBaos = ByteArrayOutputStream()
        payloadBaos.write(0x00) // ISO-8859-1 encoding
        payloadBaos.write(mimeBytes)
        payloadBaos.write(0x00) // Null terminator
        payloadBaos.write(0x03) // Cover (front)
        payloadBaos.write(0x00) // Empty description

        payloadBaos.write(imageBytes)
        val payload = payloadBaos.toByteArray()

        out.write("APIC".toByteArray(Charsets.US_ASCII))
        writeBeInt(out, payload.size)
        out.write(0)
        out.write(0)
        out.write(payload)
    }

    private fun writeLeInt(out: ByteArrayOutputStream, value: Int) {
        val buf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()
        out.write(buf)
    }

    private fun writeBeInt(out: ByteArrayOutputStream, value: Int) {
        val buf = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(value).array()
        out.write(buf)
    }

    private fun encodeSyncSafeInt(value: Int): ByteArray = byteArrayOf(
        ((value ushr 21) and 0x7F).toByte(),
        ((value ushr 14) and 0x7F).toByte(),
        ((value ushr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte()
    )
}
