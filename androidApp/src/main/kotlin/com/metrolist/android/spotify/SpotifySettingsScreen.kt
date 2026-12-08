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
import com.metrolist.android.qobuz.QobuzSettingsSection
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
    val spotifyLyricsEnabled by SpotifySurfacePreferences.lyricsEnabled(context).collectAsState()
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
        Text("Account", style = MaterialTheme.typography.titleLarge)
        Text(
            if (connected) "Spotify account connected." else "Spotify not logged in",
            style = MaterialTheme.typography.bodyMedium,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Options", style = MaterialTheme.typography.titleMedium)
            RowSwitch(
                "Use Spotify as source",
                spotifyEnabled,
                connected,
                description = "Load playlists, liked songs and recommendations from your Spotify account",
            ) { SpotifySurfacePreferences.setEnabled(context, it) }
            RowSwitch(
                "Enable Spotify Canvas",
                canvasEnabled,
                description = "Play Spotify Canvas videos behind the full-screen player when available",
            ) { SpotifySurfacePreferences.setCanvasEnabled(context, it) }
            RowSwitch(
                "Enable Spotify Lyrics",
                spotifyLyricsEnabled,
                description = "Use Spotify's synced lyrics when available",
            ) { SpotifySurfacePreferences.setLyricsEnabled(context, it) }
            if (connected && spotifyEnabled) {
                RowSwitch(
                    "Use Spotify for search",
                    useSpotifySearch,
                    description = "Search results will come from Spotify instead of YouTube Music",
                ) { SpotifySurfacePreferences.setSearchEnabled(context, it) }
                RowSwitch(
                    "Use Spotify for home",
                    useSpotifyHome,
                    description = "Home screen will show personalized content from Spotify",
                ) { SpotifySurfacePreferences.setHomeEnabled(context, it) }
                if (useSpotifyHome) RowSwitch(
                    "Spotify-only home",
                    spotifyHomeOnly,
                    description = "Show only Spotify content on the home screen. When disabled, local content like Speed Dial and Quick Picks will also appear.",
                ) { SpotifySurfacePreferences.setHomeOnlyEnabled(context, it) }
            }
        }
        QobuzSettingsSection()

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
    description: String? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title)
            description?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}
