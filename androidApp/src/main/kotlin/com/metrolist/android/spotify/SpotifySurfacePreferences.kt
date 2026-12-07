package com.metrolist.android.spotify

import android.content.Context
import androidx.compose.runtime.snapshotFlow
import com.metrolist.shared.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** Reactive facade over Metrofy main's exact Spotify settings keys and defaults. */
object SpotifySurfacePreferences {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val enabledState = MutableStateFlow(Settings.shared.enableSpotify)
    private val canvasState = MutableStateFlow(Settings.shared.enableSpotifyCanvas)
    private val lyricsState = MutableStateFlow(Settings.shared.enableSpotifyLyrics)
    private val searchState = MutableStateFlow(Settings.shared.useSpotifySearch)
    private val homeState = MutableStateFlow(Settings.shared.useSpotifyHome)
    private val homeOnlyState = MutableStateFlow(Settings.shared.spotifyHomeOnly)

    init {
        scope.launch { snapshotFlow { Settings.shared.enableSpotify }.collect { enabledState.value = it } }
        scope.launch { snapshotFlow { Settings.shared.enableSpotifyCanvas }.collect { canvasState.value = it } }
        scope.launch { snapshotFlow { Settings.shared.enableSpotifyLyrics }.collect { lyricsState.value = it } }
        scope.launch { snapshotFlow { Settings.shared.useSpotifySearch }.collect { searchState.value = it } }
        scope.launch { snapshotFlow { Settings.shared.useSpotifyHome }.collect { homeState.value = it } }
        scope.launch { snapshotFlow { Settings.shared.spotifyHomeOnly }.collect { homeOnlyState.value = it } }
    }

    @Suppress("UNUSED_PARAMETER") fun enabled(context: Context): StateFlow<Boolean> = enabledState.asStateFlow()
    @Suppress("UNUSED_PARAMETER") fun canvasEnabled(context: Context): StateFlow<Boolean> = canvasState.asStateFlow()
    @Suppress("UNUSED_PARAMETER") fun lyricsEnabled(context: Context): StateFlow<Boolean> = lyricsState.asStateFlow()
    @Suppress("UNUSED_PARAMETER") fun searchEnabled(context: Context): StateFlow<Boolean> = searchState.asStateFlow()
    @Suppress("UNUSED_PARAMETER") fun homeEnabled(context: Context): StateFlow<Boolean> = homeState.asStateFlow()
    @Suppress("UNUSED_PARAMETER") fun homeOnlyEnabled(context: Context): StateFlow<Boolean> = homeOnlyState.asStateFlow()

    @Suppress("UNUSED_PARAMETER") fun setEnabled(context: Context, value: Boolean) { Settings.shared.enableSpotify = value; enabledState.value = value }
    @Suppress("UNUSED_PARAMETER") fun setCanvasEnabled(context: Context, value: Boolean) {
        Settings.shared.enableSpotifyCanvas = value
        val sources = Settings.shared.canvasEnabledSources.split(",").map(String::trim).filter(String::isNotBlank).filterNot { it == "SPOTIFY_CANVAS" }.toMutableList()
        if (value) sources += "SPOTIFY_CANVAS"
        Settings.shared.canvasEnabledSources = sources.distinct().joinToString(",")
        canvasState.value = value
    }
    @Suppress("UNUSED_PARAMETER") fun setLyricsEnabled(context: Context, value: Boolean) { Settings.shared.enableSpotifyLyrics = value; lyricsState.value = value }
    @Suppress("UNUSED_PARAMETER") fun setSearchEnabled(context: Context, value: Boolean) { Settings.shared.useSpotifySearch = value; searchState.value = value }
    @Suppress("UNUSED_PARAMETER") fun setHomeEnabled(context: Context, value: Boolean) { Settings.shared.useSpotifyHome = value; homeState.value = value }
    @Suppress("UNUSED_PARAMETER") fun setHomeOnlyEnabled(context: Context, value: Boolean) { Settings.shared.spotifyHomeOnly = value; homeOnlyState.value = value }
}
