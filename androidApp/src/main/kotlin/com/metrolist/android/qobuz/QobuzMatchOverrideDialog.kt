package com.metrolist.android.qobuz

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.metrolist.android.spotify.SpotifyMetadataRegistry
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

@Composable
fun QobuzMatchOverrideDialog(
    song: SongItem,
    onDismiss: () -> Unit,
) {
    val settings = Settings.shared
    val metadataRegistry: SpotifyMetadataRegistry = koinInject()
    val spotifyTrack = metadataRegistry.get(song.id)
    val quality = runCatching { QobuzAudioQuality.valueOf(settings.qobuzAudioQuality) }
        .getOrDefault(QobuzAudioQuality.CD_QUALITY)
    val backend = runCatching { QobuzBackend.valueOf(settings.qobuzBackend) }
        .getOrDefault(QobuzBackend.MONOKENNY)
    val query = QobuzAudioProvider.Query(
        mediaId = song.id,
        title = spotifyTrack?.name?.takeIf(String::isNotBlank) ?: song.title,
        artists = spotifyTrack?.artists?.map { it.name }?.filter(String::isNotBlank)
            ?.takeIf { it.isNotEmpty() } ?: song.artists.map { it.name },
        album = spotifyTrack?.album?.name ?: song.album?.name,
        isrc = spotifyTrack?.isrc?.takeIf(String::isNotBlank),
        durationMs = spotifyTrack?.durationMs?.takeIf { it > 0 }?.toLong()
            ?: song.duration?.takeIf { it > 0 }?.times(1000L),
        countryCode = settings.qobuzCountry,
        backend = backend.toResolverBackend(),
        qualityCode = QobuzAudioProvider.qualityCodeFor(quality),
    )

    var loading by remember { mutableStateOf(true) }
    var candidates by remember { mutableStateOf<List<QobuzAudioProvider.CandidateMetadata>>(emptyList()) }
    val current = remember(song.id, settings.qobuzMatchOverridesJson) {
        QobuzMatchOverrides.decode(settings.qobuzMatchOverridesJson)[song.id]
    }
    var selectedTrackId by remember(current) { mutableStateOf(current?.qobuzTrackId) }

    LaunchedEffect(song.id, settings.qobuzAudioQuality, settings.qobuzBackend, settings.qobuzCountry) {
        loading = true
        QobuzAudioProvider.configureEndpoints(
            squid = settings.qobuzSquidEndpoint,
            kenny = settings.qobuzKennyEndpoint,
            trypt = settings.qobuzTryptEndpoint,
            jumo = settings.qobuzJumoEndpoint,
        )
        candidates = withContext(Dispatchers.IO) {
            runCatching { QobuzAudioProvider.searchCandidates(query) }.getOrDefault(emptyList())
        }
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Override Qobuz match") },
        text = {
            Column {
                current?.let {
                    Text(
                        text = "Current: ${it.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                when {
                    loading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(vertical = 16.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("Searching Qobuz…")
                        }
                    }
                    candidates.isEmpty() -> Text(
                        "No Qobuz candidates found",
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                    ) {
                        items(candidates, key = { it.trackId }) { candidate ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedTrackId = candidate.trackId }
                                    .padding(vertical = 8.dp),
                            ) {
                                RadioButton(
                                    selected = selectedTrackId == candidate.trackId,
                                    onClick = { selectedTrackId = candidate.trackId },
                                )
                                Column(modifier = Modifier.padding(start = 8.dp)) {
                                    Text(candidate.title, style = MaterialTheme.typography.bodyMedium)
                                    val subtitle = buildString {
                                        append(candidate.artist)
                                        candidate.album?.takeIf(String::isNotBlank)?.let {
                                            if (isNotEmpty()) append(" • ")
                                            append(it)
                                        }
                                        if (candidate.hires) {
                                            if (isNotEmpty()) append(" • ")
                                            append("Hi-Res")
                                            candidate.bitDepth?.let { append(" ${it}bit") }
                                            candidate.samplingRateKhz?.let { append("/${formatKhz(it)}kHz") }
                                        }
                                    }
                                    if (subtitle.isNotBlank()) {
                                        Text(
                                            subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selectedTrackId != null && selectedTrackId != current?.qobuzTrackId,
                onClick = {
                    val candidate = candidates.firstOrNull { it.trackId == selectedTrackId }
                    if (candidate != null) {
                        val overrides = QobuzMatchOverrides.decode(settings.qobuzMatchOverridesJson)
                        overrides[song.id] = QobuzMatchOverride(
                            qobuzTrackId = candidate.trackId,
                            label = buildString {
                                append(candidate.title)
                                if (candidate.artist.isNotBlank()) append(" — ${candidate.artist}")
                            },
                            hires = candidate.hires,
                            bitDepth = candidate.bitDepth,
                            samplingRateKhz = candidate.samplingRateKhz,
                        )
                        settings.qobuzMatchOverridesJson = QobuzMatchOverrides.encode(overrides)
                        QobuzAudioProvider.invalidate(song.id)
                    }
                    onDismiss()
                },
            ) { Text("Save match") }
        },
        dismissButton = {
            Row {
                if (current != null) {
                    TextButton(
                        onClick = {
                            val overrides = QobuzMatchOverrides.decode(settings.qobuzMatchOverridesJson)
                            overrides.remove(song.id)
                            settings.qobuzMatchOverridesJson = QobuzMatchOverrides.encode(overrides)
                            QobuzAudioProvider.invalidate(song.id)
                            onDismiss()
                        },
                    ) { Text("Auto-match") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

private fun formatKhz(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
