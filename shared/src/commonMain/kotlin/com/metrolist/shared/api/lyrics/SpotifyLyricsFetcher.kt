package com.metrolist.shared.api.lyrics

/** Platform bridge for authenticated Spotify lyrics retrieval. */
interface SpotifyLyricsFetcher {
    suspend fun getLyrics(
        mediaId: String,
        title: String,
        artist: String,
        durationMs: Long?,
        album: String? = null,
    ): String?
}
