package com.metrolist.android.qobuz

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.metrolist.android.ui.screens.settings.SettingsSubScreenGroup
import com.metrolist.android.ui.screens.settings.SettingsSubScreenItem
import com.metrolist.android.ui.screens.settings.listChooserSettingsItem
import com.metrolist.android.ui.screens.settings.switchSettingsItem
import com.metrolist.shared.settings.Settings
import kotlinx.coroutines.launch

private data class EndpointEditor(
    val key: String,
    val title: String,
    val value: String,
    val save: (String) -> Unit,
)

@Composable
fun QobuzSettingsSection() {
    val settings = Settings.shared
    var editingEndpoint by remember { mutableStateOf<EndpointEditor?>(null) }
    var endpointDraft by remember(editingEndpoint?.key) {
        mutableStateOf(editingEndpoint?.value.orEmpty())
    }

    editingEndpoint?.let { editor ->
        AlertDialog(
            onDismissRequest = { editingEndpoint = null },
            title = { Text(editor.title) },
            text = {
                OutlinedTextField(
                    value = endpointDraft,
                    onValueChange = { endpointDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("https://example.com (blank = default)") },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        editor.save(endpointDraft.trim())
                        editingEndpoint = null
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingEndpoint = null }) { Text("Cancel") }
            },
        )
    }

    SettingsSubScreenGroup(
        title = "Audio quality (experimental)",
        items = listOf(
            switchSettingsItem(
                title = "Use Qobuz for lossless playback",
                description = "Experimental. Uses third-party services (not run by us) to fetch FLAC or Hi-Res streams when the song exists on Qobuz. May stop working at any time without warning — when it does, playback falls back automatically to the standard YouTube source. Lossless streams use 3–10× more data and storage than the standard AAC.\n\nChanging this setting (or quality / backend / country) reloads the currently playing track to apply the new source immediately. No app restart required.",
                checked = settings.enableQobuz,
                onCheckedChange = { settings.enableQobuz = it },
                wrapTitle = true,
            ),
        ),
    )

    if (!settings.enableQobuz) return

    val quality = runCatching { QobuzAudioQuality.valueOf(settings.qobuzAudioQuality) }
        .getOrDefault(QobuzAudioQuality.CD_QUALITY)
    val backend = runCatching { QobuzBackend.valueOf(settings.qobuzBackend) }
        .getOrDefault(QobuzBackend.MONOKENNY)
    val countries = listOf("US", "IT", "FR", "GB", "DE", "ES", "NL", "NZ", "JP", "BR")

    SettingsSubScreenGroup(
        title = "Qobuz",
        items = listOf(
            listChooserSettingsItem(
                title = "Stream quality",
                options = QobuzAudioQuality.entries,
                selectedOption = quality,
                optionToString = { it.displayLabel() },
                onOptionSelected = { settings.qobuzAudioQuality = it.name },
            ),
            listChooserSettingsItem(
                title = "Resolver backend",
                options = QobuzBackend.entries,
                selectedOption = backend,
                optionToString = { it.displayLabel() },
                onOptionSelected = { settings.qobuzBackend = it.name },
            ),
            listChooserSettingsItem(
                title = "Country code",
                description = "Two-letter ISO code (e.g. US, IT, FR). Affects catalog and availability.",
                options = countries,
                selectedOption = settings.qobuzCountry.takeIf { it in countries } ?: "US",
                optionToString = { it },
                onOptionSelected = { settings.qobuzCountry = it },
            ),
        ),
    )

    SettingsSubScreenGroup(
        title = "Custom endpoints (advanced)",
        description = "Override the resolver base URLs, e.g. to point at a self-hosted instance. Leave blank to use the built-in default.",
        items = listOf(
            endpointItem("squid", "Squid endpoint", settings.qobuzSquidEndpoint) { settings.qobuzSquidEndpoint = it },
            endpointItem("kenny", "Monokenny endpoint", settings.qobuzKennyEndpoint) { settings.qobuzKennyEndpoint = it },
            endpointItem("trypt", "TrypT endpoint", settings.qobuzTryptEndpoint) { settings.qobuzTryptEndpoint = it },
            endpointItem("jumo", "Jumo endpoint", settings.qobuzJumoEndpoint) { settings.qobuzJumoEndpoint = it },
        ).map { item ->
            item.copy(onClick = {
                editingEndpoint = when (item.title) {
                    "Squid endpoint" -> EndpointEditor("squid", item.title, settings.qobuzSquidEndpoint) { settings.qobuzSquidEndpoint = it }
                    "Monokenny endpoint" -> EndpointEditor("kenny", item.title, settings.qobuzKennyEndpoint) { settings.qobuzKennyEndpoint = it }
                    "TrypT endpoint" -> EndpointEditor("trypt", item.title, settings.qobuzTryptEndpoint) { settings.qobuzTryptEndpoint = it }
                    else -> EndpointEditor("jumo", item.title, settings.qobuzJumoEndpoint) { settings.qobuzJumoEndpoint = it }
                }
            })
        },
    )

    QobuzBackendHealthSection(currentBackend = backend)
}

private fun endpointItem(
    key: String,
    title: String,
    value: String,
    onSave: (String) -> Unit,
) = SettingsSubScreenItem(
    title = title,
    description = value.ifBlank { "Default" },
    onClick = {},
)

private fun QobuzAudioQuality.displayLabel(): String =
    when (this) {
        QobuzAudioQuality.AAC_320 -> "AAC 320 kbps"
        QobuzAudioQuality.CD_QUALITY -> "CD quality (FLAC 16-bit / 44.1 kHz)"
        QobuzAudioQuality.HI_RES_LOSSLESS -> "Hi-Res (FLAC up to 24-bit / 192 kHz)"
    }

private fun QobuzBackend.displayLabel(): String =
    when (this) {
        QobuzBackend.MONOKENNY -> "Monokenny"
        QobuzBackend.JUMO -> "Jumo"
        QobuzBackend.SQUID -> "Squid"
        QobuzBackend.TRYPT -> "TrypT HiFi"
    }

@Composable
private fun QobuzBackendHealthSection(currentBackend: QobuzBackend) {
    val scope = rememberCoroutineScope()
    var results by remember { mutableStateOf<List<QobuzBackendHealthChecker.Result>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    val refresh: () -> Unit = {
        if (!loading) {
            loading = true
            scope.launch {
                val settings = Settings.shared
                QobuzAudioProvider.configureEndpoints(
                    squid = settings.qobuzSquidEndpoint,
                    kenny = settings.qobuzKennyEndpoint,
                    trypt = settings.qobuzTryptEndpoint,
                    jumo = settings.qobuzJumoEndpoint,
                )
                results = QobuzBackendHealthChecker.checkAll()
                loading = false
            }
        }
    }
    LaunchedEffect(Unit) { refresh() }

    SettingsSubScreenGroup(
        title = "Backend status",
        description = "Live reachability of every Qobuz resolver.",
        items = listOf(
            SettingsSubScreenItem(
                title = if (loading && results.isEmpty()) "Checking…" else "Refresh resolver status",
                description = "The selected backend is marked with •",
                trailingContent = {
                    if (loading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Button(onClick = refresh) { Text("Refresh") }
                    }
                },
            ),
        ),
    )

    results.forEach { result ->
        val active = result.target.backend == currentBackend.toResolverBackend()
        val status = when (result.status) {
            QobuzBackendHealthChecker.Status.ONLINE -> "Online"
            QobuzBackendHealthChecker.Status.REACHABLE -> "Reachable"
            QobuzBackendHealthChecker.Status.OFFLINE -> "Offline"
        }
        SettingsSubScreenGroup(
            items = listOf(
                SettingsSubScreenItem(
                    title = result.target.name + if (active) " •" else "",
                    description = listOfNotNull(status, result.latencyMs?.let { "$it ms" }, result.message)
                        .joinToString(" • "),
                ),
            ),
        )
    }
}
