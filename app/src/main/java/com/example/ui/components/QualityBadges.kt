package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.domain.model.AudioFormatOption
import com.example.domain.model.AudioQualityTier
import com.example.domain.model.SourceLicenseType
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.MasterGold
import com.example.ui.theme.MasterGoldContainer
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextSecondary

@Composable
fun QualityBadge(
    format: AudioFormatOption,
    showMaxCrown: Boolean = true,
    modifier: Modifier = Modifier
) {
    val isHiRes = format.tier == AudioQualityTier.HI_RES_FLAC
    val isLossless = format.tier.isLossless

    val (bgColor, fgColor, borderColor) = when {
        isHiRes -> Triple(MasterGoldContainer, MasterGold, MasterGold.copy(alpha = 0.5f))
        isLossless -> Triple(ElectricCyanContainer, ElectricCyan, ElectricCyan.copy(alpha = 0.45f))
        format.tier == AudioQualityTier.MP3_320 || format.tier == AudioQualityTier.AAC_256 ->
            Triple(EmeraldContainer, EmeraldVerified, EmeraldVerified.copy(alpha = 0.4f))
        else -> Triple(StudioSurfaceElevated, TextSecondary, StudioBorder)
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (showMaxCrown && format.isMaxAvailable) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = "Máxima calidad",
                tint = if (isHiRes) MasterGold else fgColor,
                modifier = Modifier.size(12.dp)
            )
        }
        Text(
            text = format.technicalSpecsLabel(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun LicensePill(
    sourceType: SourceLicenseType,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(StudioSurfaceElevated)
            .border(1.dp, StudioBorder, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Verified,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(11.dp)
        )
        Text(
            text = sourceType.label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
fun AlbumCoverThumb(
    coverArtUrl: String?,
    contentDescription: String,
    size: Dp = 64.dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(StudioSurfaceElevated)
            .border(1.dp, StudioBorder, shape),
        contentAlignment = Alignment.Center
    ) {
        if (coverArtUrl.isNullOrBlank()) {
            Icon(
                imageVector = Icons.Filled.GraphicEq,
                contentDescription = contentDescription,
                tint = ElectricCyan.copy(alpha = 0.7f),
                modifier = Modifier.size(size * 0.45f)
            )
        } else {
            SubcomposeAsyncImage(
                model = coverArtUrl,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
                error = {
                    Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = null,
                            tint = ElectricCyan.copy(alpha = 0.7f),
                            modifier = Modifier.size(size * 0.45f)
                        )
                    }
                }
            )
        }
    }
}

fun formatDuration(seconds: Int?): String {
    if (seconds == null || seconds <= 0) return "--:--"
    val mins = seconds / 60
    val secs = seconds % 60
    return String.format(java.util.Locale.US, "%d:%02d", mins, secs)
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    return when {
        bytes >= 1_073_741_824L -> String.format(java.util.Locale.US, "%.2f GB", bytes / 1_073_741_824.0)
        bytes >= 1_048_576L -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1_048_576.0)
        bytes >= 1024L -> String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}

fun formatSpeed(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return "--"
    return when {
        bytesPerSec >= 1_048_576L -> String.format(java.util.Locale.US, "%.1f MB/s", bytesPerSec / 1_048_576.0)
        bytesPerSec >= 1024L -> String.format(java.util.Locale.US, "%.0f KB/s", bytesPerSec / 1024.0)
        else -> "$bytesPerSec B/s"
    }
}
