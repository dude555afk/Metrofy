@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.metrolist.android.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.metrolist.android.LocalMiniPlayerBottomInset
import com.metrolist.android.playback.LocalPlayerConnection
import com.metrolist.android.viewmodels.SpotifyDetailViewModel
import com.metrolist.shared.ui.screens.AlbumContent
import com.metrolist.shared.ui.screens.albumContentText
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun SpotifyDetailScreen(
    kind: String,
    id: String,
    onBackClick: () -> Unit,
    onArtistClick: (String) -> Unit,
    viewModel: SpotifyDetailViewModel = koinViewModel(
        key = "spotify:$kind:$id",
        parameters = { parametersOf(kind, id) },
    ),
) {
    val state by viewModel.state.collectAsState()
    val playerConnection = LocalPlayerConnection.current
    val currentSong by playerConnection?.currentSong?.collectAsState(initial = null)
        ?: androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(null) }
    val isPlaying by playerConnection?.isPlaying?.collectAsState(initial = false)
        ?: androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

    val collection = state.collection
    when {
        state.isLoading && collection == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        state.error != null && collection == null -> Box(
            Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(state.error ?: "Unable to load Spotify collection", color = MaterialTheme.colorScheme.error)
            Button(onClick = viewModel::retry, modifier = Modifier.padding(top = 16.dp)) { Text("Retry") }
        }
        collection != null -> AlbumContent(
            album = collection,
            songs = state.songs,
            text = albumContentText(),
            onPlayAll = { songs ->
                if (songs.isNotEmpty()) playerConnection?.playQueue(
                    songs,
                    queueTitle = collection.title,
                    finite = true,
                    startVideo = false,
                )
            },
            onShuffle = { songs ->
                if (songs.isNotEmpty()) playerConnection?.shuffleQueue(
                    songs,
                    queueTitle = collection.title,
                    finite = true,
                )
            },
            onArtistClick = onArtistClick,
            onTrackClick = { song, queue, index ->
                if (song.id == currentSong?.id) {
                    playerConnection?.togglePlayPause()
                } else {
                    playerConnection?.playQueue(
                        queue,
                        startIndex = index,
                        queueTitle = collection.title,
                        finite = true,
                        startVideo = false,
                    )
                }
            },
            onTrackMenuClick = {},
            onBackClick = onBackClick,
            currentSongId = currentSong?.id,
            isPlaying = isPlaying,
            description = state.description,
            contentPadding = PaddingValues(bottom = LocalMiniPlayerBottomInset.current + 16.dp),
            paginationContent = if (state.isLoading) {
                { Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            } else if (state.error != null) {
                { Text(state.error ?: "", modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
            } else {
                null
            },
        )
    }
}
