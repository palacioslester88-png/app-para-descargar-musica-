package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AppSettings
import com.example.domain.model.AudioSearchResult
import com.example.ui.SearchUiState
import com.example.ui.components.AlbumCoverThumb
import com.example.ui.components.LicensePill
import com.example.ui.components.QualityBadge
import com.example.ui.components.formatDuration
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.MasterGold
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

private val quickPresetQueries = listOf(
    "Bach FLAC",
    "Miles Davis",
    "Acoustic Guitar 24bit",
    "Classical Piano",
    "Ambient Electronic"
)

@Composable
fun ExploreScreen(
    query: String,
    searchState: SearchUiState,
    settings: AppSettings,
    onQueryChange: (String) -> Unit,
    onSearch: (String?) -> Unit,
    onToggleAutoMaxQuality: (Boolean) -> Unit,
    onQuickDownloadMax: (AudioSearchResult) -> Unit,
    onInspectTrack: (AudioSearchResult) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current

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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                StudioHeroCard(
                    autoMaxQuality = settings.autoMaxQuality,
                    onToggleAutoMax = onToggleAutoMaxQuality
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_input"),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.search_placeholder),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Filled.Search, contentDescription = "Buscar", tint = ElectricCyan)
                        },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (query.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            onQueryChange("")
                                            onSearch("")
                                        },
                                        modifier = Modifier.testTag("clear_search_button")
                                    ) {
                                        Icon(Icons.Filled.Clear, contentDescription = "Limpiar búsqueda")
                                    }
                                } else {
                                    IconButton(
                                        onClick = {
                                            val clip = clipboard.getText()?.text?.trim().orEmpty()
                                            if (clip.isNotEmpty()) {
                                                onQueryChange(clip)
                                                onSearch(clip)
                                            }
                                        },
                                        modifier = Modifier.testTag("paste_url_button")
                                    ) {
                                        Icon(
                                            Icons.Filled.ContentPaste,
                                            contentDescription = "Pegar URL",
                                            tint = TextSecondary
                                        )
                                    }
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = StudioBorder,
                            focusedContainerColor = StudioSurface,
                            unfocusedContainerColor = StudioSurface
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                keyboard?.hide()
                                onSearch(null)
                            }
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                keyboard?.hide()
                                onSearch(null)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("search_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Analizar fuentes", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(quickPresetQueries) { preset ->
                            AssistChip(
                                onClick = {
                                    keyboard?.hide()
                                    onSearch(preset)
                                },
                                label = { Text(preset, style = MaterialTheme.typography.labelMedium) },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = StudioSurfaceElevated,
                                    labelColor = TextSecondary
                                ),
                                border = AssistChipDefaults.assistChipBorder(
                                    enabled = true,
                                    borderColor = StudioBorder
                                )
                            )
                        }
                    }
                }
            }

            when (searchState) {
                is SearchUiState.Idle -> {
                    item {
                        IdleStudioGuideCard(onPresetClick = { onSearch(it) })
                    }
                }

                is SearchUiState.Loading -> {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(color = ElectricCyan)
                            Text(
                                text = "Consultando fuentes e inspeccionando calidades Lossless…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }

                is SearchUiState.Empty -> {
                    item {
                        StatusFeedbackCard(
                            title = "Sin coincidencias",
                            message = searchState.message,
                            isError = false,
                            onRetry = null
                        )
                    }
                }

                is SearchUiState.Error -> {
                    item {
                        StatusFeedbackCard(
                            title = if (searchState.isNetworkError) "Sin conexión" else "Aviso de proveedor",
                            message = searchState.message,
                            isError = true,
                            onRetry = { onSearch(null) }
                        )
                    }
                }

                is SearchUiState.Success -> {
                    if (searchState.warnings.isNotEmpty()) {
                        item {
                            Text(
                                text = searchState.warnings.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MasterGold
                            )
                        }
                    }
                    item {
                        Text(
                            text = "${searchState.results.size} pistas con inspección de calidad",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                    }
                    items(searchState.results, key = { it.id }) { track ->
                        TrackResultCard(
                            track = track,
                            autoMaxQuality = settings.autoMaxQuality,
                            onQuickDownload = { onQuickDownloadMax(track) },
                            onInspect = { onInspectTrack(track) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioHeroCard(
    autoMaxQuality: Boolean,
    onToggleAutoMax: (Boolean) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .border(1.dp, StudioBorder, RoundedCornerShape(22.dp))
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_studio_hero),
            contentDescription = "Estudio de audio Lossless",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp)
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x99090D18),
                            Color(0xEB090D18)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Sonora Hi-Res",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = "Priorización automática FLAC 24-bit/16-bit, fallback limpio y etiquetado completo.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioSurface.copy(alpha = 0.85f))
                    .border(1.dp, if (autoMaxQuality) ElectricCyan.copy(alpha = 0.5f) else StudioBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = if (autoMaxQuality) MasterGold else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.auto_max_quality),
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            text = if (autoMaxQuality) "Prioridad Lossless + fallback automático" else "Selección manual por pista",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
                Switch(
                    checked = autoMaxQuality,
                    onCheckedChange = onToggleAutoMax,
                    modifier = Modifier.testTag("auto_quality_toggle"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = ElectricCyan
                    )
                )
            }
        }
    }
}

@Composable
private fun TrackResultCard(
    track: AudioSearchResult,
    autoMaxQuality: Boolean,
    onQuickDownload: () -> Unit,
    onInspect: () -> Unit
) {
    val maxFormat = track.maxQuality

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onInspect)
            .testTag("track_result_card_${track.id}"),
        color = StudioSurface
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AlbumCoverThumb(
                    coverArtUrl = track.metadata.coverArtUrl,
                    contentDescription = track.metadata.album,
                    size = 64.dp
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = track.metadata.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${track.metadata.artist} · ${track.metadata.album}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LicensePill(sourceType = track.sourceType)
                        Text(
                            text = "${formatDuration(track.durationSeconds)} · ${track.availableQualities.size} formatos",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }

            if (maxFormat != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    QualityBadge(format = maxFormat, showMaxCrown = true)
                    Text(
                        text = maxFormat.formattedSize(),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onInspect,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("inspect_quality_button"),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = StudioSurfaceElevated,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Calidades (${track.availableQualities.size})", maxLines = 1)
                }

                Button(
                    onClick = onQuickDownload,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("download_max_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (autoMaxQuality) "Máxima" else "Descargar", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun IdleStudioGuideCard(onPresetClick: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(StudioSurface)
            .border(1.dp, StudioBorder, RoundedCornerShape(18.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Listo para inspeccionar audio Hi-Res",
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = "Busca grabaciones de dominio público / Creative Commons en Internet Archive, pega una URL directa (.flac, .mp3, .m4a) o conecta tu servidor propio Navidrome/Subsonic en la pestaña Fuentes.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        FilledTonalButton(
            onClick = { onPresetClick("Bach FLAC") },
            modifier = Modifier.height(48.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = ElectricCyanContainer,
                contentColor = ElectricCyan
            )
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Probar búsqueda Lossless: Bach FLAC")
        }
    }
}

@Composable
private fun StatusFeedbackCard(
    title: String,
    message: String,
    isError: Boolean,
    onRetry: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(StudioSurface)
            .border(1.dp, if (isError) CoralError.copy(alpha = 0.5f) else StudioBorder, RoundedCornerShape(16.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isError) {
                Icon(Icons.Filled.WifiOff, contentDescription = null, tint = CoralError)
            }
            Text(text = title, style = MaterialTheme.typography.titleMedium)
        }
        Text(text = message, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        AnimatedVisibility(visible = onRetry != null) {
            FilledTonalButton(
                onClick = { onRetry?.invoke() },
                modifier = Modifier.height(48.dp)
            ) {
                Text("Reintentar")
            }
        }
    }
}
