package com.metrolist.android.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.metrolist.android.spotify.SpotifyYouTubeMapper
import com.metrolist.spotify.Spotify
import com.metrolist.spotify.models.SpotifyAlbum
import com.metrolist.spotify.models.SpotifyArtist
import com.metrolist.spotify.models.SpotifyPlaylist
import com.metrolist.spotify.models.SpotifyTrack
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
            _state.value = _state.value.copy(loading = true, error = null)
            withContext(Dispatchers.IO) {
                val playlists = Spotify.myPlaylists(limit = 50).getOrNull()?.items.orEmpty()
                val artists = Spotify.myArtists(limit = 50).getOrNull()?.items.orEmpty()
                val liked = Spotify.likedSongs(limit = 50).getOrNull()?.items.orEmpty().map { it.track }
                val albums = liked.mapNotNull { it.album }.distinctBy { it.id }.map { simple ->
                    SpotifyAlbum(
                        id = simple.id,
                        name = simple.name,
                        albumType = simple.albumType,
                        artists = simple.artists,
                        images = simple.images,
                        releaseDate = simple.releaseDate,
                        uri = simple.uri,
                    )
                }
                _state.value = _state.value.copy(
                    playlists = playlists,
                    artists = artists,
                    likedSongs = liked,
                    albums = albums,
                    loading = false,
                )
            }
        }
    }

    fun clearSearch() {
        _state.value = SpotifyBrowseState()
    }
}
