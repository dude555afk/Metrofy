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
    val homeTopTracks: List<SpotifyTrack> = emptyList(),
    val homeNewReleases: List<SpotifyAlbum> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

class SpotifyBrowseViewModel(
    private val mapper: SpotifyYouTubeMapper,
    private val profileCache: com.metrolist.android.spotify.SpotifyProfileCache,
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
            if (!Spotify.isAuthenticated()) {
                _state.value = _state.value.copy(homeFeed = null, homeTopTracks = emptyList(), homeNewReleases = emptyList(), loading = false)
                return@launch
            }
            _state.value = _state.value.copy(loading = true, error = null)
            val (topTracks, releasesResult, feedResult) = withContext(Dispatchers.IO) {
                profileCache.refresh()
                val topTracks = profileCache.getTopTracks()
                    .filterNot { com.metrolist.shared.settings.Settings.shared.hideExplicit && it.explicit }
                    .take(20)
                val releases = Spotify.newReleases(limit = 20)
                val feed = Spotify.home(sectionItemsLimit = 10)
                Triple(topTracks, releases, feed)
            }
            val releases = releasesResult.getOrNull()?.albums?.items.orEmpty()
            val feed = feedResult.getOrNull()
            val supportedSections = feed?.sections.orEmpty().mapNotNull { section ->
                if (section.title == null) return@mapNotNull null
                val playlists = section.items.filterIsInstance<com.metrolist.spotify.models.SpotifyHomeFeedItem.Playlist>()
                val albums = section.items.filterIsInstance<com.metrolist.spotify.models.SpotifyHomeFeedItem.Album>()
                val artists = section.items.filterIsInstance<com.metrolist.spotify.models.SpotifyHomeFeedItem.Artist>()
                val dominant = listOf(playlists, albums, artists).maxByOrNull { it.size }.orEmpty()
                if (dominant.isEmpty()) null else section.copy(items = dominant)
            }
            _state.value = _state.value.copy(
                homeFeed = feed?.copy(sections = supportedSections),
                homeTopTracks = topTracks,
                homeNewReleases = releases,
                loading = false,
                error = listOfNotNull(releasesResult.exceptionOrNull()?.message, feedResult.exceptionOrNull()?.message)
                    .takeIf { feed == null && releases.isEmpty() && topTracks.isEmpty() }?.joinToString(),
            )
        }
    }
    fun clearHome() {
        _state.value = _state.value.copy(homeFeed = null, homeTopTracks = emptyList(), homeNewReleases = emptyList())
    }

    fun clearSearch() {
        _state.value = SpotifyBrowseState()
    }
}
