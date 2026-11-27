package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppSettings
import com.example.domain.model.DownloadStatus
import com.example.domain.model.DownloadTask
import com.example.ui.components.AlbumCoverThumb
import com.example.ui.components.QualityBadge
import com.example.ui.components.formatBytes
import com.example.ui.components.formatSpeed
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.MasterGold
import com.example.ui.theme.MasterGoldContainer
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun QueueScreen(
    tasks: List<DownloadTask>,
    settings: AppSettings,
    onCancelTask: (String) -> Unit,
    onRetryTask: (String) -> Unit,
    onDeleteTask: (String) -> Unit,
    onClearFinished: () -> Unit,
    onNavigateToExplore: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBackground),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                QueueTelemetryHeader(
                    activeCount = tasks.count { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.TAGGING },
                    queuedCount = tasks.count { it.status == DownloadStatus.QUEUED },
                    maxConcurrent = settings.maxConcurrentDownloads,
                    retries = settings.autoRetryCount
                )
            }

            if (tasks.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 32.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(StudioSurface)
                            .border(1.dp, StudioBorder, RoundedCornerShape(18.dp))
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Downloading,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "La cola de descargas está vacía",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Explora pistas Lossless o pega un enlace directo para iniciar descargas concurrentes con etiquetado automático.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        FilledTonalButton(
                            onClick = onNavigateToExplore,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Ir a Explorar")
                        }
                    }
                }
            } else {
                val hasTerminal = tasks.any { it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELLED }
                if (hasTerminal) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = onClearFinished) {
                                Text("Limpiar finalizadas", color = TextSecondary)
                            }
                        }
                    }
                }
                items(tasks, key = { it.id }) { task ->
                    QueueTaskCard(
                        task = task,
                        onCancel = { onCancelTask(task.id) },
                        onRetry = { onRetryTask(task.id) },
                        onDelete = { onDeleteTask(task.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueTelemetryHeader(
    activeCount: Int,
    queuedCount: Int,
    maxConcurrent: Int,
    retries: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(StudioSurface)
            .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Cola de descargas",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "$activeCount activas · $queuedCount en espera",
                style = MaterialTheme.typography.labelMedium,
                color = ElectricCyan
            )
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(StudioSurfaceElevated)
                .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Filled.Speed, contentDescription = null, tint = MasterGold, modifier = Modifier.size(16.dp))
            Text(
                text = "${maxConcurrent}x · ${retries} reintentos",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun QueueTaskCard(
    task: DownloadTask,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    val (statusBg, statusFg) = when (task.status) {
        DownloadStatus.DOWNLOADING -> ElectricCyanContainer to ElectricCyan
        DownloadStatus.TAGGING -> MasterGoldContainer to MasterGold
        DownloadStatus.QUEUED -> StudioSurfaceElevated to TextSecondary
        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> CoralContainer to CoralError
        DownloadStatus.COMPLETED -> ElectricCyanContainer to ElectricCyan
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
            .testTag("queue_item_${task.id}"),
        color = StudioSurface
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AlbumCoverThumb(
                    coverArtUrl = task.metadata.coverArtUrl,
                    contentDescription = task.metadata.title,
                    size = 54.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.metadata.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${task.metadata.artist} · ${task.metadata.album}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!task.status.isTerminal) {
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("cancel_download_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Cancelar descarga", tint = TextSecondary)
                    }
                } else {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_queue_button")
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Quitar de la cola", tint = TextMuted)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(statusBg)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (task.status == DownloadStatus.TAGGING) {
                        Icon(Icons.AutoMirrored.Filled.Label, contentDescription = null, tint = statusFg, modifier = Modifier.size(12.dp))
                    } else if (task.attempt > 1 && task.status == DownloadStatus.DOWNLOADING) {
                        Icon(Icons.Filled.Autorenew, contentDescription = null, tint = statusFg, modifier = Modifier.size(12.dp))
                    }
                    val statusText = when {
                        task.status == DownloadStatus.DOWNLOADING && task.attempt > 1 ->
                            "Reintentando (${task.attempt}/${task.maxAttempts})"
                        task.status == DownloadStatus.TAGGING -> "Etiquetando metadatos"
                        else -> task.status.label
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusFg
                    )
                }

                QualityBadge(format = task.selectedQuality, showMaxCrown = !task.fallbackUsed)

                if (task.fallbackUsed) {
                    Text(
                        text = "Fallback",
                        style = MaterialTheme.typography.labelSmall,
                        color = MasterGold
                    )
                }
            }

            if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.TAGGING || task.status == DownloadStatus.QUEUED) {
                LinearProgressIndicator(
                    progress = { if (task.status == DownloadStatus.TAGGING) 0.96f else task.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (task.status == DownloadStatus.TAGGING) MasterGold else ElectricCyan,
                    trackColor = StudioSurfaceElevated
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val pct = (task.progress * 100).toInt().coerceIn(0, 100)
                    val bytesLabel = if (task.totalBytes > 0) {
                        "${formatBytes(task.bytesDownloaded)} / ${formatBytes(task.totalBytes)} ($pct%)"
                    } else {
                        "${formatBytes(task.bytesDownloaded)} ($pct%)"
                    }
                    Text(
                        text = bytesLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Text(
                        text = formatSpeed(task.speedBytesPerSec),
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                }
            }

            if (task.errorMessage != null) {
                Text(
                    text = task.errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (task.status == DownloadStatus.FAILED) CoralError else MasterGold
                )
            }

            if (task.status == DownloadStatus.FAILED || task.status == DownloadStatus.CANCELLED) {
                FilledTonalButton(
                    onClick = onRetry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("retry_download_button"),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = ElectricCyanContainer,
                        contentColor = ElectricCyan
                    )
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Reintentar descarga")
                }
            }
        }
    }
}
