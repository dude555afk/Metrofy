package com.metrolist.android.spotify

import com.metrolist.shared.api.lyrics.SpotifyLyricsFetcher
import com.metrolist.shared.settings.Settings
import com.metrolist.spotify.Spotify
import java.util.Locale

class SpotifyLyricsProvider(
    private val matcher: SpotifyTrackMatcher,
) : SpotifyLyricsFetcher {
    override suspend fun getLyrics(
        mediaId: String,
        title: String,
        artist: String,
        durationMs: Long?,
        album: String?,
    ): String? {
        if (!Settings.shared.enableSpotifyLyrics || !Spotify.isAuthenticated()) return null
        val track = matcher.resolve(
            mediaId = mediaId,
            title = title,
            artist = artist,
            durationSeconds = ((durationMs ?: 0L) / 1000L).toInt(),
            maxDurationDifferenceSeconds = 5,
        ) ?: return null
        val lyrics = Spotify.lyrics(track.id).getOrThrow()
        return lyrics.lines.joinToString("\n") { line ->
            if (lyrics.synced) "[${formatTimestamp(line.startTimeMs)}]${line.words}" else line.words
        }
    }

    private fun formatTimestamp(milliseconds: Long): String {
        val minutes = milliseconds / 60_000
        val seconds = (milliseconds % 60_000) / 1_000
        val hundredths = (milliseconds % 1_000) / 10
        return String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, hundredths)
    }
}
