package com.metrolist.android.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.metrolist.android.spotify.SpotifyYouTubeMapper
import com.metrolist.spotify.Spotify
import com.metrolist.spotify.models.SpotifyAlbum
import com.metrolist.spotify.models.SpotifyArtist
import com.metrolist.spotify.models.SpotifyPlaylist
import com.metrolist.spotify.models.SpotifyTrack
import com.metrolist.spotify.models.SpotifyHomeFeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SpotifyBrowseState(
    val tracks: List<SpotifyTrack> = emptyList(),
    val albums: List<SpotifyAlbum> = emptyList(),
    val artists: List<SpotifyArtist> = emptyList(),
    val playlists: List<SpotifyPlaylist> = emptyList(),
    val likedSongs: List<SpotifyTrack> = emptyList(),
    val homeFeed: SpotifyHomeFeed? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

class SpotifyBrowseViewModel(
    private val mapper: SpotifyYouTubeMapper,
) : ViewModel() {
    private val _state = MutableStateFlow(SpotifyBrowseState())
    val state = _state.asStateFlow()

    fun search(query: String) {
        if (query.isBlank()) {
            _state.value = _state.value.copy(tracks = emptyList(), albums = emptyList(), artists = emptyList(), playlists = emptyList(), error = null)
            return
        }
        viewModelScope.launch {
            if (!Spotify.isAuthenticated()) {
                _state.value = _state.value.copy(loading = false, error = "Connect your Spotify account in Settings.")
                return@launch
            }
            _state.value = _state.value.copy(loading = true, error = null)
            val result = withContext(Dispatchers.IO) {
                Spotify.search(query, types = listOf("track", "album", "artist", "playlist"), limit = 20)
            }
            result.onSuccess {
                _state.value = _state.value.copy(
                    tracks = it.tracks?.items.orEmpty(),
                    albums = it.albums?.items.orEmpty(),
                    artists = it.artists?.items.orEmpty(),
                    playlists = it.playlists?.items.orEmpty(),
                    loading = false,
                )
            }.onFailure {
                _state.value = _state.value.copy(loading = false, error = it.message ?: "Spotify search failed")
            }
        }
    }

    fun loadLibrary() {
        viewModelScope.launch {
            if (!Spotify.isAuthenticated()) {
                _state.value = _state.value.copy(loading = false, error = "Connect your Spotify account in Settings.")
                return@launch
            }
            _state.value = _state.value.copy(loading = true, error = null)
            withContext(Dispatchers.IO) {
                val playlistsResult = Spotify.myPlaylists(limit = 50)
                val artistsResult = Spotify.myArtists(limit = 50)
                val likedResult = Spotify.likedSongs(limit = 50)
                val albumsResult = Spotify.myAlbums(limit = 50)
                val playlists = playlistsResult.getOrNull()?.items.orEmpty()
                val artists = artistsResult.getOrNull()?.items.orEmpty()
                val liked = likedResult.getOrNull()?.items.orEmpty().map { it.track }
                val albums = albumsResult.getOrNull()?.items.orEmpty()
                val failure = listOf(playlistsResult, artistsResult, likedResult, albumsResult)
                    .firstOrNull { it.isFailure }?.exceptionOrNull()?.message
                _state.value = _state.value.copy(
                    playlists = playlists,
                    artists = artists,
                    likedSongs = liked,
                    albums = albums,
                    loading = false,
                    error = failure?.takeIf { playlists.isEmpty() && artists.isEmpty() && liked.isEmpty() && albums.isEmpty() },
                )
            }
        }
    }

    fun loadHome() {
        viewModelScope.launch {
            if (!Spotify.isAuthenticated()) { _state.value = _state.value.copy(homeFeed = null, loading = false); return@launch }
            _state.value = _state.value.copy(loading = true, error = null)
            val result = withContext(Dispatchers.IO) { Spotify.home(sectionItemsLimit = 10) }
            result.onSuccess { _state.value = _state.value.copy(homeFeed = it, loading = false) }
                .onFailure { _state.value = _state.value.copy(homeFeed = null, loading = false, error = it.message) }
        }
    }
    fun clearHome() { _state.value = _state.value.copy(homeFeed = null) }

    fun clearSearch() {
        _state.value = SpotifyBrowseState()
    }
}
