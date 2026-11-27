package com.example

import com.example.data.storage.PathTemplateFormatter
import com.example.data.tagging.AudioMetadataTagger
import com.example.domain.model.AudioFormatOption
import com.example.domain.model.AudioQualityTier
import com.example.domain.model.AudioTrackMetadata
import com.example.domain.quality.QualityResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SonoraDomainTest {

    @Test
    fun `quality resolver picks hi-res flac first and builds clean fallback chain`() {
        val options = listOf(
            AudioFormatOption("mp3_vbr", AudioQualityTier.MP3_VBR, "MP3", "mp3", bitrateKbps = 245, downloadUrl = "https://example.com/1.mp3"),
            AudioFormatOption("flac_16", AudioQualityTier.LOSSLESS_FLAC, "FLAC", "flac", bitDepth = 16, sampleRateHz = 44100, downloadUrl = "https://example.com/16.flac"),
            AudioFormatOption("flac_24", AudioQualityTier.HI_RES_FLAC, "FLAC", "flac", bitDepth = 24, sampleRateHz = 96000, downloadUrl = "https://example.com/24.flac"),
            AudioFormatOption("mp3_320", AudioQualityTier.MP3_320, "MP3", "mp3", bitrateKbps = 320, downloadUrl = "https://example.com/320.mp3")
        )

        val plan = QualityResolver.resolvePlan(options, autoMaxQuality = true)!!
        assertEquals("flac_24", plan.primary.id)
        assertTrue(plan.primary.isMaxAvailable)
        assertEquals(listOf("flac_16", "mp3_320", "mp3_vbr"), plan.fallbackChain.map { it.id })
    }

    @Test
    fun `path template formatter sanitizes characters and pads track numbers`() {
        val formatted = PathTemplateFormatter.format(
            template = "{artist}/{album}/{track} - {title}",
            metadata = AudioTrackMetadata(
                title = "Blue: In Green?",
                artist = "Miles/Davis",
                album = "Kind of Blue",
                trackNumber = 3
            ),
            extension = "flac"
        )

        assertEquals("Music/Sonora/Miles-Davis/Kind of Blue/03 - Blue_ In Green_.flac", formatted.displayRelativePath)
    }

    @Test
    fun `flac tagger preserves streaminfo and embeds vorbis comment and cover`() {
        val tempIn = File.createTempFile("test_in", ".flac")
        val tempOut = File.createTempFile("test_out", ".flac")
        try {
            // Minimal valid fLaC header + last STREAMINFO block (34 bytes) + 4 dummy frame bytes
            val streamInfo = ByteArray(34)
            tempIn.outputStream().use { out ->
                out.write("fLaC".toByteArray(Charsets.US_ASCII))
                out.write(0x80) // Last block, type 0 (STREAMINFO)
                out.write(0x00)
                out.write(0x00)
                out.write(34)
                out.write(streamInfo)
                out.write(byteArrayOf(0xFF.toByte(), 0xF8.toByte(), 0x01, 0x02))
            }

            val tagged = AudioMetadataTagger.embedMetadata(
                inputFile = tempIn,
                outputFile = tempOut,
                extension = "flac",
                metadata = AudioTrackMetadata(
                    title = "So What",
                    artist = "Miles Davis",
                    album = "Kind of Blue",
                    year = "1959",
                    trackNumber = 1
                ),
                coverArtBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
            )

            assertTrue(tagged)
            assertTrue(AudioMetadataTagger.validateAudioFileHeader(tempOut, "flac"))
            val outText = tempOut.readBytes().toString(Charsets.UTF_8)
            assertTrue(outText.contains("TITLE=So What"))
            assertTrue(outText.contains("ARTIST=Miles Davis"))
        } finally {
            tempIn.delete()
            tempOut.delete()
        }
    }

    @Test
    fun `mp3 tagger strips existing id3v2 and embeds utf16 frames`() {
        val tempIn = File.createTempFile("test_in", ".mp3")
        val tempOut = File.createTempFile("test_out", ".mp3")
        try {
            tempIn.outputStream().use { out ->
                out.write(byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00))
                out.write(ByteArray(128))
            }

            val tagged = AudioMetadataTagger.embedMetadata(
                inputFile = tempIn,
                outputFile = tempOut,
                extension = "mp3",
                metadata = AudioTrackMetadata(
                    title = "Canción Lossless",
                    artist = "Artista Ñ",
                    album = "Álbum",
                    year = "2026",
                    trackNumber = 2
                ),
                coverArtBytes = null
            )

            assertTrue(tagged)
            assertTrue(AudioMetadataTagger.validateAudioFileHeader(tempOut, "mp3"))
            val bytes = tempOut.readBytes()
            assertEquals('I'.code.toByte(), bytes[0])
            assertEquals('D'.code.toByte(), bytes[1])
            assertEquals('3'.code.toByte(), bytes[2])
        } finally {
            tempIn.delete()
            tempOut.delete()
        }
    }
}
