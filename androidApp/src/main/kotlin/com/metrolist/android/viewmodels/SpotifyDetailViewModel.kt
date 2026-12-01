package com.metrolist.android.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.metrolist.android.spotify.SpotifyAlbumQueue
import com.metrolist.android.spotify.SpotifyPlaylistQueue
import com.metrolist.android.spotify.SpotifyYouTubeMapper
import com.metrolist.shared.model.AlbumItem
import com.metrolist.shared.model.ArtistTiny
import com.metrolist.shared.model.SongItem
import com.metrolist.spotify.Spotify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SpotifyDetailState(
    val collection: AlbumItem? = null,
    val description: String? = null,
    val songs: List<SongItem> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
)

class SpotifyDetailViewModel(
    private val kind: String,
    private val id: String,
    private val mapper: SpotifyYouTubeMapper,
) : ViewModel() {
    private val _state = MutableStateFlow(SpotifyDetailState())
    val state = _state.asStateFlow()

    init {
        load()
    }

    fun retry() = load()

    private fun load() {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, error = null)
            try {
                val loaded = withContext(Dispatchers.IO) {
                    when (kind) {
                        "album" -> {
                            val album = Spotify.album(id).getOrThrow()
                            val songs = SpotifyAlbumQueue(id, mapper).load()
                            SpotifyDetailState(
                                collection = AlbumItem(
                                    id = album.id,
                                    title = album.name,
                                    thumbnail = album.images.firstOrNull()?.url,
                                    artists = album.artists.map { ArtistTiny(it.id, it.name, null) },
                                    year = album.releaseDate?.take(4),
                                    type = album.albumType,
                                    songCount = album.totalTracks,
                                ),
                                description = album.releaseDate,
                                songs = songs,
                                isLoading = false,
                            )
                        }
                        "playlist" -> {
                            val playlist = Spotify.playlist(id).getOrThrow()
                            val songs = SpotifyPlaylistQueue(id, mapper).load()
                            SpotifyDetailState(
                                collection = AlbumItem(
                                    id = playlist.id,
                                    title = playlist.name,
                                    thumbnail = playlist.images.firstOrNull()?.url,
                                    artists = listOf(ArtistTiny(playlist.owner?.id, playlist.owner?.displayName ?: "Spotify")),
                                    type = "Playlist",
                                    songCount = playlist.tracks?.total,
                                ),
                                description = playlist.description,
                                songs = songs,
                                isLoading = false,
                            )
                        }
                        "artist" -> {
                            val artist = Spotify.artist(id).getOrThrow()
                            val tracks = Spotify.artistTopTracks(id).getOrThrow().tracks
                            val songs = tracks.filterNot { it.isLocal }.mapNotNull { mapper.mapToYouTube(it) }
                                .distinctBy { it.id }
                            SpotifyDetailState(
                                collection = AlbumItem(
                                    id = artist.id,
                                    title = artist.name,
                                    thumbnail = artist.images.firstOrNull()?.url,
                                    artists = emptyList(),
                                    type = "Artist",
                                    songCount = songs.size,
                                ),
                                description = artist.genres.takeIf { it.isNotEmpty() }?.joinToString(" · "),
                                songs = songs,
                                isLoading = false,
                            )
                        }
                        else -> error("Unsupported Spotify detail type: $kind")
                    }
                }
                _state.value = loaded
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.value = _state.value.copy(isLoading = false, error = error.message ?: "Unable to load Spotify collection")
            }
        }
    }
}
