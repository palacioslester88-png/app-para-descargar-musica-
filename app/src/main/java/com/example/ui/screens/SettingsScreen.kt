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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.storage.PathTemplateFormatter
import com.example.domain.model.AppSettings
import com.example.domain.model.AudioTrackMetadata
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.MasterGold
import com.example.ui.theme.MasterGoldContainer
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onAutoMaxQualityChange: (Boolean) -> Unit,
    onPreferredCodecChange: (String) -> Unit,
    onEmbedMetadataChange: (Boolean) -> Unit,
    onMaxConcurrentChange: (Int) -> Unit,
    onAutoRetryChange: (Int) -> Unit,
    onSaveTemplate: (String) -> Unit,
    onSaveCustomServer: (String, String, String) -> Unit,
    onSaveJamendoClientId: (String) -> Unit,
    onAcknowledgeResponsibleUse: () -> Unit,
    modifier: Modifier = Modifier
) {
    var templateInput by remember(settings.folderTemplate) { mutableStateOf(settings.folderTemplate) }
    var serverUrl by remember(settings.customServerBaseUrl) { mutableStateOf(settings.customServerBaseUrl) }
    var serverUser by remember(settings.customServerUsername) { mutableStateOf(settings.customServerUsername) }
    var serverKey by remember(settings.customServerApiKey) { mutableStateOf(settings.customServerApiKey) }
    var jamendoId by remember(settings.jamendoClientId) { mutableStateOf(settings.jamendoClientId) }

    val templatePreview = remember(templateInput) {
        PathTemplateFormatter.format(
            template = templateInput,
            metadata = AudioTrackMetadata(
                title = "Nocturne Op. 9",
                artist = "Chopin",
                album = "Master Recordings",
                year = "2024",
                trackNumber = 1
            ),
            extension = "flac"
        ).displayRelativePath
    }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SettingsSectionCard(
                    title = "Calidad y Etiquetado",
                    icon = Icons.Filled.HighQuality
                ) {
                    SettingsSwitchRow(
                        title = "Máxima calidad siempre",
                        subtitle = "Selecciona Lossless/FLAC automáticamente con fallback limpio si no existe.",
                        checked = settings.autoMaxQuality,
                        onCheckedChange = onAutoMaxQualityChange
                    )

                    Text(
                        text = "Códec Lossless preferido (en empate)",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("FLAC", "ALAC").forEach { codec ->
                            val selected = settings.preferredLosslessCodec.equals(codec, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = { onPreferredCodecChange(codec) },
                                label = { Text(codec) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricCyanContainer,
                                    selectedLabelColor = ElectricCyan
                                )
                            )
                        }
                    }

                    SettingsSwitchRow(
                        title = "Incrustar metadatos y carátula HD",
                        subtitle = "Escribe Vorbis Comments / Picture en FLAC e ID3v2.3 + APIC en MP3.",
                        checked = settings.embedMetadataAndCover,
                        onCheckedChange = onEmbedMetadataChange
                    )
                }
            }

            item {
                SettingsSectionCard(
                    title = "Organización de Carpetas",
                    icon = Icons.Filled.Folder
                ) {
                    OutlinedTextField(
                        value = templateInput,
                        onValueChange = { templateInput = it },
                        label = { Text("Plantilla ({artist}, {album}, {track}, {title}, {year})") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Vista previa: $templatePreview",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                    Button(
                        onClick = { onSaveTemplate(templateInput) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_template_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Guardar plantilla")
                    }
                }
            }

            item {
                SettingsSectionCard(
                    title = "Motor de Descargas",
                    icon = Icons.Filled.Tune
                ) {
                    Text(
                        text = "Descargas simultáneas: ${settings.maxConcurrentDownloads}",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = settings.maxConcurrentDownloads.toFloat(),
                        onValueChange = { onMaxConcurrentChange(it.toInt().coerceIn(1, 4)) },
                        valueRange = 1f..4f,
                        steps = 2,
                        colors = SliderDefaults.colors(
                            thumbColor = ElectricCyan,
                            activeTrackColor = ElectricCyan
                        )
                    )

                    Text(
                        text = "Reintentos automáticos de red: ${settings.autoRetryCount}",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = settings.autoRetryCount.toFloat(),
                        onValueChange = { onAutoRetryChange(it.toInt().coerceIn(0, 5)) },
                        valueRange = 0f..5f,
                        steps = 4,
                        colors = SliderDefaults.colors(
                            thumbColor = MasterGold,
                            activeTrackColor = MasterGold
                        )
                    )
                }
            }

            item {
                SettingsSectionCard(
                    title = "Proveedores y APIs Configurables",
                    icon = Icons.Filled.Extension
                ) {
                    ActiveProviderRow(
                        name = "Internet Archive Audio",
                        detail = "Activo · Dominio Público y Creative Commons (FLAC 24-bit/16-bit, MP3)"
                    )
                    ActiveProviderRow(
                        name = "Inspector de URL Directa",
                        detail = "Activo · Analiza enlaces directos .flac, .m4a, .wav, .mp3, .ogg"
                    )

                    HorizontalDivider(color = StudioBorder)

                    Text(
                        text = "Servidor Propio (Navidrome / Subsonic)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text("URL Base (ej. https://musica.midominio.com)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = serverUser,
                            onValueChange = { serverUser = it },
                            label = { Text("Usuario") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = serverKey,
                            onValueChange = { serverKey = it },
                            label = { Text("Contraseña / Token") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Button(
                        onClick = { onSaveCustomServer(serverUrl, serverUser, serverKey) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_subsonic_button")
                    ) {
                        Text("Guardar servidor propio")
                    }

                    HorizontalDivider(color = StudioBorder)

                    Text(
                        text = "Jamendo API v3 (Opcional - Creative Commons)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    OutlinedTextField(
                        value = jamendoId,
                        onValueChange = { jamendoId = it },
                        label = { Text("Jamendo Client ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onSaveJamendoClientId(jamendoId) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_jamendo_button")
                    ) {
                        Text("Guardar Client ID")
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MasterGoldContainer.copy(alpha = 0.45f))
                        .border(1.dp, MasterGold.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Gavel, contentDescription = null, tint = MasterGold)
                        Text(
                            text = "Uso responsable y derechos de autor",
                            style = MaterialTheme.typography.titleMedium,
                            color = MasterGold
                        )
                    }
                    Text(
                        text = "Sonora está diseñado exclusivamente para adquirir grabaciones de dominio público, obras bajo licencias Creative Commons, archivos autorizados y bibliotecas personales propias (Subsonic/Navidrome). No elude DRM ni realiza scraping no autorizado de servicios comerciales. Verifica siempre los derechos del contenido antes de descargarlo.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Text(
                        text = "Extensibilidad: los desarrolladores pueden añadir nuevos proveedores implementando la interfaz AudioSourceProvider y registrándola en ProviderRegistry.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    if (settings.acknowledgedResponsibleUse) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldVerified,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Uso responsable confirmado",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldVerified
                            )
                        }
                    } else {
                        Button(
                            onClick = onAcknowledgeResponsibleUse,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("acknowledge_responsible_use_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MasterGold,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            )
                        ) {
                            Text("Confirmar uso responsable")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(StudioSurface)
            .border(1.dp, StudioBorder, RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
            Text(text = title, style = MaterialTheme.typography.titleLarge)
        }
        content()
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = ElectricCyan
            )
        )
    }
}

@Composable
private fun ActiveProviderRow(name: String, detail: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(StudioSurfaceElevated)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldVerified, modifier = Modifier.size(18.dp))
        Column {
            Text(text = name, style = MaterialTheme.typography.labelLarge)
            Text(text = detail, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
    }
}
