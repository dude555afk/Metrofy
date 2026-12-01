package com.metrolist.android.spotify

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.metrolist.android.BuildConfig
import org.koin.compose.koinInject

@Composable
fun SpotifySettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val oauthManager: SpotifyOAuthManager = koinInject()
    val profileCache: SpotifyProfileCache = koinInject()
    val matchMapper: SpotifyYouTubeMapper = koinInject()
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf(oauthManager.isConnected()) }
    val spotifyEnabled by SpotifySurfacePreferences.enabled(context).collectAsState()
    val canvasEnabled by SpotifySurfacePreferences.canvasEnabled(context).collectAsState()
    val useSpotifySearch by SpotifySurfacePreferences.searchEnabled(context).collectAsState()
    val useSpotifyHome by SpotifySurfacePreferences.homeEnabled(context).collectAsState()
    val spotifyHomeOnly by SpotifySurfacePreferences.homeOnlyEnabled(context).collectAsState()

    DisposableEffect(lifecycleOwner, oauthManager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) connected = oauthManager.isConnected()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Spotify account", style = MaterialTheme.typography.titleLarge)
        Text(
            if (connected) "Your Spotify account is connected."
            else "Connect Spotify to enable track matching and listening-profile metadata.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Options", style = MaterialTheme.typography.titleMedium)
            RowSwitch("Enable Spotify", spotifyEnabled, connected) { SpotifySurfacePreferences.setEnabled(context, it) }
            RowSwitch("Enable Spotify Canvas", canvasEnabled, connected) { SpotifySurfacePreferences.setCanvasEnabled(context, it) }
            if (connected && spotifyEnabled) {
                RowSwitch("Use Spotify for Search", useSpotifySearch) { SpotifySurfacePreferences.setSearchEnabled(context, it) }
                RowSwitch("Use Spotify for Home", useSpotifyHome) { SpotifySurfacePreferences.setHomeEnabled(context, it) }
                if (useSpotifyHome) RowSwitch("Spotify Home Only", spotifyHomeOnly) { SpotifySurfacePreferences.setHomeOnlyEnabled(context, it) }
            }
        }
        if (connected) {
            OutlinedButton(
                onClick = {
                    oauthManager.disconnect()
                    connected = false
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Disconnect")
            }
        } else {
            Button(
                onClick = {
                    if (!oauthManager.beginLogin(context)) {
                        Toast.makeText(context, "Spotify OAuth client ID is not configured in this build.", Toast.LENGTH_LONG).show()
                    }
                },
                enabled = BuildConfig.SPOTIFY_CLIENT_ID.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Connect Spotify")
            }
            if (BuildConfig.SPOTIFY_CLIENT_ID.isBlank()) {
                Text(
                    "This build needs SPOTIFY_CLIENT_ID configured at build time before login can start.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        OutlinedButton(
            onClick = {
                scope.launch {
                    refreshing = true
                    val refreshed = profileCache.refresh(force = true)
                    refreshing = false
                    Toast.makeText(
                        context,
                        if (refreshed) "Spotify listening profile refreshed." else "Unable to refresh Spotify profile.",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
            enabled = connected && !refreshing,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (refreshing) "Refreshing profile…" else "Refresh listening profile")
        }
        OutlinedButton(
            onClick = {
                matchMapper.clearCache()
                Toast.makeText(context, "Spotify match cache cleared.", Toast.LENGTH_SHORT).show()
            },
            enabled = connected,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Clear Spotify match cache")
        }
    }
}


@Composable
private fun RowSwitch(
    title: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Text(title, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}
