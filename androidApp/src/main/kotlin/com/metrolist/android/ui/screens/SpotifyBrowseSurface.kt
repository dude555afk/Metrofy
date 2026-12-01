package com.metrolist.android.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ListItem
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.metrolist.android.viewmodels.SpotifyBrowseState
import com.metrolist.spotify.models.SpotifyAlbum
import com.metrolist.spotify.models.SpotifyArtist
import com.metrolist.spotify.models.SpotifyPlaylist
import com.metrolist.spotify.models.SpotifyTrack

@Composable
fun SpotifySearchSurface(
    query: String,
    state: SpotifyBrowseState,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onTrackClick: (SpotifyTrack) -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    contentPadding: PaddingValues = PaddingValues(bottom = 16.dp),
) {
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            label = { Text("Search Spotify") },
        )
        TextButton(onClick = onSearch, modifier = Modifier.align(Alignment.End).padding(end = 16.dp)) { Text("Search") }
        if (state.loading) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(12.dp))
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
        LazyColumn(contentPadding = contentPadding) {
            if (state.tracks.isNotEmpty()) {
                item { SpotifySectionHeader("Songs") }
                items(state.tracks, key = { "track:${it.id}" }) { track ->
                    ListItem(
                        headlineContent = { Text(track.name, maxLines = 1) },
                        supportingContent = { Text(track.artists.joinToString { it.name }, maxLines = 1) },
                        modifier = Modifier.clickable { onTrackClick(track) },
                    )
                }
            }
            if (state.albums.isNotEmpty()) {
                item { SpotifySectionHeader("Albums") }
                items(state.albums, key = { "album:${it.id}" }) { album ->
                    SpotifyCollectionRow(album.name, album.artists.joinToString { it.name }, album.images.firstOrNull()?.url) { onAlbumClick(album.id) }
                }
            }
            if (state.artists.isNotEmpty()) {
                item { SpotifySectionHeader("Artists") }
                items(state.artists, key = { "artist:${it.id}" }) { artist ->
                    SpotifyCollectionRow(artist.name, "Artist", artist.images.firstOrNull()?.url) { onArtistClick(artist.id) }
                }
            }
            if (state.playlists.isNotEmpty()) {
                item { SpotifySectionHeader("Playlists") }
                items(state.playlists, key = { "playlist:${it.id}" }) { playlist ->
                    SpotifyCollectionRow(playlist.name, playlist.owner?.displayName ?: "Playlist", playlist.images.firstOrNull()?.url) { onPlaylistClick(playlist.id) }
                }
            }
        }
    }
}

@Composable
fun SpotifyLibrarySurface(
    state: SpotifyBrowseState,
    onRefresh: () -> Unit,
    onLikedSongsClick: () -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    contentPadding: PaddingValues = PaddingValues(bottom = 16.dp),
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Your Spotify library", style = MaterialTheme.typography.titleLarge)
            Text("Refresh", color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable(onClick = onRefresh))
        }
        if (state.loading) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(12.dp))
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
        LazyColumn(contentPadding = contentPadding) {
            item { SpotifySectionHeader("Liked Songs") }
            item {
                ElevatedCard(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clickable(onClick = onLikedSongsClick)) {
                    ListItem(headlineContent = { Text("Liked Songs") }, supportingContent = { Text("${state.likedSongs.size} loaded tracks") })
                }
            }
            if (state.playlists.isNotEmpty()) {
                item { SpotifySectionHeader("Playlists") }
                items(state.playlists, key = { "library-playlist:${it.id}" }) { p ->
                    SpotifyCollectionRow(p.name, p.owner?.displayName ?: "Playlist", p.images.firstOrNull()?.url) { onPlaylistClick(p.id) }
                }
            }
            if (state.albums.isNotEmpty()) {
                item { SpotifySectionHeader("Albums") }
                items(state.albums, key = { "library-album:${it.id}" }) { a ->
                    SpotifyCollectionRow(a.name, a.artists.joinToString { it.name }, a.images.firstOrNull()?.url) { onAlbumClick(a.id) }
                }
            }
            if (state.artists.isNotEmpty()) {
                item { SpotifySectionHeader("Artists") }
                items(state.artists, key = { "library-artist:${it.id}" }) { a ->
                    SpotifyCollectionRow(a.name, "Artist", a.images.firstOrNull()?.url) { onArtistClick(a.id) }
                }
            }
        }
    }
}

@Composable
private fun SpotifySectionHeader(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 6.dp))
}

@Composable
private fun SpotifyCollectionRow(title: String, subtitle: String, image: String?, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title, maxLines = 1) },
        supportingContent = { Text(subtitle, maxLines = 1) },
        leadingContent = {
            if (image != null) AsyncImage(model = image, contentDescription = null, modifier = Modifier.size(52.dp))
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}
