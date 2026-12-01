package com.metrolist.android.spotify

import android.net.Uri
import com.metrolist.android.playback.PlayerConnection
import com.metrolist.shared.model.SongItem
import com.metrolist.spotify.Spotify
import com.metrolist.spotify.models.SpotifyTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Spotify-backed queues adapted to v14's SongItem/PlayerConnection playback pipeline.
 *
 * Unlike the legacy Media3 Queue interface, these queues resolve Spotify tracks to
 * Metrofy SongItems and hand the resulting finite queue to PlayerConnection.
 */
class SpotifyQueue(
    private val initialTrack: SpotifyTrack,
    private val mapper: SpotifyYouTubeMapper,
    private val recommendations: SpotifyRecommendationEngine,
) {
    suspend fun load(): List<SongItem> = withContext(Dispatchers.IO) {
        val candidates = buildList {
            add(initialTrack)
            val suggested = runCatching {
                recommendations.getRecommendations(initialTrack, limit = 50)
            }.getOrDefault(emptyList())
            addAll(suggested)
            if (size == 1) {
                initialTrack.artists.mapNotNull { it.id }.take(2).forEach { artistId ->
                    addAll(Spotify.artistTopTracks(artistId).getOrNull()?.tracks.orEmpty())
                }
                initialTrack.album?.id?.takeIf(String::isNotBlank)?.let { albumId ->
                    addAll(Spotify.album(albumId).getOrNull()?.tracks?.items.orEmpty())
                }
            }
        }.filterNot { it.isLocal }.distinctBy { it.id }
        candidates.mapNotNull { track -> mapper.mapToYouTube(track) }
            .distinctBy { it.id }
    }
}

/**
 * Shared paginated Spotify source. It preserves Spotify's source order and
 * advances offsets by the raw API item count, not the filtered track count.
 */
abstract class SpotifyPagedQueue(
    protected val mapper: SpotifyYouTubeMapper,
) {
    protected data class PageResult(
        val tracks: List<SpotifyTrack>,
        val total: Int,
        val rawCount: Int,
    )

    protected abstract suspend fun fetchPage(offset: Int, limit: Int): PageResult

    suspend fun load(startIndex: Int = 0): List<SongItem> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<SpotifyTrack>()
        var offset = 0
        var total = Int.MAX_VALUE
        while (offset < total) {
            val page = fetchPage(offset, PAGE_SIZE)
            tracks += page.tracks.filterNot { it.isLocal }
            total = page.total
            if (page.rawCount <= 0) break
            offset += page.rawCount
        }
        val ordered = tracks.distinctBy { it.id }
        val start = startIndex.coerceIn(0, (ordered.size - 1).coerceAtLeast(0))
        val selected = ordered.drop(start) + ordered.take(start)
        selected.mapNotNull { mapper.mapToYouTube(it) }.distinctBy { it.id }
    }

    private companion object {
        const val PAGE_SIZE = 50
    }
}

class SpotifyPlaylistQueue(
    private val playlistId: String,
    mapper: SpotifyYouTubeMapper,
) : SpotifyPagedQueue(mapper) {
    override suspend fun fetchPage(offset: Int, limit: Int): PageResult {
        val page = Spotify.playlistTracks(playlistId, limit, offset).getOrThrow()
        return PageResult(
            tracks = page.items.mapNotNull { item -> item.track },
            total = page.total,
            rawCount = page.items.size,
        )
    }
}

class SpotifyLikedSongsQueue(
    mapper: SpotifyYouTubeMapper,
) : SpotifyPagedQueue(mapper) {
    override suspend fun fetchPage(offset: Int, limit: Int): PageResult {
        val page = Spotify.likedSongs(limit, offset).getOrThrow()
        return PageResult(
            tracks = page.items.map { it.track },
            total = page.total,
            rawCount = page.items.size,
        )
    }
}

/** Album tracks are a bounded Spotify page and use the same ordered resolver. */
class SpotifyAlbumQueue(
    private val albumId: String,
    mapper: SpotifyYouTubeMapper,
) : SpotifyPagedQueue(mapper) {
    override suspend fun fetchPage(offset: Int, limit: Int): PageResult {
        val album = Spotify.album(albumId).getOrThrow()
        val tracks = album.tracks?.items.orEmpty()
        return PageResult(tracks, album.totalTracks.coerceAtLeast(tracks.size), tracks.size)
    }
}

/**
 * Routes Spotify track/album/playlist/artist links to native Metrofy playback.
 * Detail destinations are intentionally deferred until Phase 2b-2.
 */
class SpotifyDeepLinkHandler(
    private val mapper: SpotifyYouTubeMapper,
    private val recommendations: SpotifyRecommendationEngine,
) {
    suspend fun play(
        uri: Uri,
        player: PlayerConnection,
    ): Boolean {
        val destination = destination(uri) ?: return false
        val (songs, title) = when (destination.type) {
            "track" -> {
                val track = Spotify.track(destination.id).getOrThrow()
                SpotifyQueue(track, mapper, recommendations).load() to track.name
            }
            "album" -> {
                val songs = SpotifyAlbumQueue(destination.id, mapper).load()
                songs to "Spotify album"
            }
            "playlist" -> {
                val songs = SpotifyPlaylistQueue(destination.id, mapper).load()
                songs to "Spotify playlist"
            }
            "artist" -> {
                val tracks = Spotify.artistTopTracks(destination.id).getOrThrow().tracks
                val songs = tracks.filterNot { it.isLocal }.mapNotNull { mapper.mapToYouTube(it) }.distinctBy { it.id }
                songs to "Spotify artist"
            }
            else -> return false
        }
        if (songs.isEmpty()) return false
        player.playQueue(songs, queueTitle = title, finite = true, startVideo = false)
        return true
    }

    private fun parse(uri: Uri): SpotifyDeepLinkDestination? {
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()
        val parts = when (scheme) {
            "spotify" -> {
                if (!host.isNullOrBlank()) {
                    listOf(host) + uri.pathSegments.filter(String::isNotBlank)
                } else {
                    uri.toString().removePrefix("spotify:")
                        .substringBefore('?').split(':').filter(String::isNotBlank)
                }
            }
            "https", "http" -> {
                if (host !in setOf("open.spotify.com", "play.spotify.com", "www.open.spotify.com", "www.play.spotify.com")) return null
                uri.pathSegments.filterNot { it.startsWith("intl-") || it == "embed" }
            }
            else -> return null
        }
        if (parts.size < 2) return null
        val type = parts[0].lowercase()
        val id = parts[1].substringBefore('?').substringBefore('#')
        if (type !in setOf("track", "album", "playlist", "artist") || id.isBlank()) return null
        return SpotifyDeepLinkDestination(type, id)
    }

    companion object {
        fun destination(uri: Uri): SpotifyDeepLinkDestination? {
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase()
            val parts = when (scheme) {
                "spotify" -> {
                    if (!host.isNullOrBlank()) {
                        listOf(host) + uri.pathSegments.filter(String::isNotBlank)
                    } else {
                        uri.toString().removePrefix("spotify:")
                            .substringBefore('?').split(':').filter(String::isNotBlank)
                    }
                }
                "https", "http" -> {
                    if (host !in setOf("open.spotify.com", "play.spotify.com", "www.open.spotify.com", "www.play.spotify.com")) return null
                    uri.pathSegments.filterNot { it.startsWith("intl-") || it == "embed" }
                }
                else -> return null
            }
            if (parts.size < 2) return null
            val type = parts[0].lowercase()
            val id = parts[1].substringBefore('?').substringBefore('#')
            if (type !in setOf("track", "album", "playlist", "artist") || id.isBlank()) return null
            return SpotifyDeepLinkDestination(type, id)
        }

        fun isSpotifyLink(uri: Uri): Boolean = destination(uri) != null
    }
}

data class SpotifyDeepLinkDestination(val type: String, val id: String)
