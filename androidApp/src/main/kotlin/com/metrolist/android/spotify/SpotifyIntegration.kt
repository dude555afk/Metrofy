package com.metrolist.android.spotify

import android.content.Context
import android.util.LruCache
import com.metrolist.innertubex.InnerTube
import com.metrolist.shared.api.YouTubeRepository
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.toSongItem
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.model.YTItem
import com.metrolist.spotify.Spotify
import com.metrolist.spotify.SpotifyMapper
import com.metrolist.spotify.models.SpotifyArtist
import com.metrolist.spotify.models.SpotifyTrack
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import timber.log.Timber

class SpotifyMetadataRegistry {
    private val entries = LruCache<String, SpotifyTrack>(1024)
    fun register(youtubeId: String, track: SpotifyTrack) { entries.put(youtubeId, track) }
    fun get(youtubeId: String): SpotifyTrack? = entries.get(youtubeId)
    fun invalidate(youtubeId: String) { entries.remove(youtubeId) }
    fun clearAll() { entries.evictAll() }
}

class SpotifyTrackMatcher(private val metadata: SpotifyMetadataRegistry) {
    private val mutex = Mutex()

    suspend fun resolve(
        mediaId: String,
        title: String,
        artist: String,
        durationSeconds: Int,
        maxDurationDifferenceSeconds: Int? = null,
    ): SpotifyTrack? {
        metadata.get(mediaId)?.takeIf { compatible(it, durationSeconds, maxDurationDifferenceSeconds) }?.let { return it }
        if (!Spotify.isAuthenticated() || title.isBlank()) return null
        return mutex.withLock {
            metadata.get(mediaId)?.takeIf { compatible(it, durationSeconds, maxDurationDifferenceSeconds) }?.let { return@withLock it }
            Spotify.search(
                query = listOf(title, artist).filter(String::isNotBlank).joinToString(" "),
                types = listOf("track"),
                limit = 10,
            ).getOrNull()?.tracks?.items.orEmpty()
                .map { candidate ->
                    candidate to SpotifyMapper.matchScore(
                        spotifyTitle = title,
                        spotifyArtist = artist,
                        spotifyDurationMs = durationSeconds * 1000,
                        candidateTitle = candidate.name,
                        candidateArtist = candidate.artists.firstOrNull()?.name.orEmpty(),
                        candidateDurationSec = candidate.durationMs / 1000,
                    )
                }
                .maxByOrNull { it.second }
                ?.takeIf { (track, score) -> score >= 0.72 && compatible(track, durationSeconds, maxDurationDifferenceSeconds) }
                ?.first
                ?.also { metadata.register(mediaId, it) }
        }
    }

    private fun compatible(track: SpotifyTrack, seconds: Int, maxDifference: Int?): Boolean =
        maxDifference == null || seconds <= 0 || track.durationMs <= 0 ||
            kotlin.math.abs(track.durationMs / 1000 - seconds) <= maxDifference
}

class SpotifyMatchPreferenceLearner(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("spotify_match_preferences", Context.MODE_PRIVATE)
    private val variants = listOf("live", "video", "slowed", "sped up", "cover", "karaoke", "instrumental", "remix")

    fun recordManualChoice(spotifyTitle: String?, selectedYouTubeTitle: String) {
        if (spotifyTitle?.let(::classify) != null && spotifyTitle.let(::classify) != "studio") return
        val key = "variant_${classify(selectedYouTubeTitle)}"
        prefs.edit().putInt(key, (prefs.getInt(key, 0) + 1).coerceAtMost(10_000)).apply()
    }

    fun scoreAdjustment(spotifyTitle: String, candidateTitle: String): Double {
        if (classify(spotifyTitle) != "studio") return 0.0
        val variant = classify(candidateTitle)
        if (variant == "studio") return 0.0
        val variantCount = prefs.getInt("variant_$variant", 0)
        val studioCount = prefs.getInt("variant_studio", 0)
        val evidence = variantCount + studioCount
        if (evidence < 3) return 0.0
        return (((variantCount + 1.0) / (evidence + 2.0) - 0.25) * 0.24).coerceIn(-0.12, 0.12)
    }

    private fun classify(title: String): String {
        val value = title.lowercase()
        return variants.firstOrNull { it in value } ?: "studio"
    }
}

class SpotifyYouTubeMapper(
    context: Context,
    private val youtube: YouTubeRepository,
    private val database: MusicDatabase,
    private val preferences: SpotifyMatchPreferenceLearner,
    private val metadata: SpotifyMetadataRegistry,
) {
    private data class CachedMatch(val youtubeId: String)
    private val prefs = context.applicationContext.getSharedPreferences("spotify_youtube_matches", Context.MODE_PRIVATE)
    private val memory = LruCache<String, SongItem>(256)
    private val mutex = Mutex()

    suspend fun mapToYouTube(track: SpotifyTrack): SongItem? {
        memory.get(track.id)?.let { return it }
        val cachedId = prefs.getString(track.id, null)
        if (cachedId != null) {
            database.dao().getSongById(cachedId)?.toSongItem()?.let {
                memory.put(track.id, it)
                metadata.register(it.id, track)
                return it
            }
        }
        return mutex.withLock {
            memory.get(track.id)?.let { return@withLock it }
            val query = SpotifyMapper.buildSearchQuery(track)
            val candidates = youtube.search(query, recordSearchHistory = false).filterIsInstance<SongItem>()
            val best = candidates.map { song ->
                val score = SpotifyMapper.matchScore(
                    spotifyTitle = track.name,
                    spotifyArtist = track.artists.firstOrNull()?.name.orEmpty(),
                    spotifyDurationMs = track.durationMs,
                    candidateTitle = song.title,
                    candidateArtist = song.artists.firstOrNull()?.name.orEmpty(),
                    candidateDurationSec = (song.duration ?: 0L).toInt(),
                ) + preferences.scoreAdjustment(track.name, song.title)
                song to score
            }.maxByOrNull { it.second }?.takeIf { it.second >= 0.72 }?.first
            if (best != null) {
                prefs.edit().putString(track.id, best.id).apply()
                memory.put(track.id, best)
                metadata.register(best.id, track)
            }
            best
        }
    }

    fun recordManualChoice(track: SpotifyTrack, selected: SongItem) {
        preferences.recordManualChoice(track.name, selected.title)
        memory.put(track.id, selected)
        prefs.edit().putString(track.id, selected.id).apply()
        metadata.register(selected.id, track)
    }

    fun clearCache() {
        memory.evictAll()
        prefs.edit().clear().apply()
        metadata.clearAll()
    }
}

class SpotifyProfileCache(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("spotify_profile_cache", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val ttlMs = 6L * 60 * 60 * 1000

    @Volatile private var tracks: List<SpotifyTrack> = emptyList()
    @Volatile private var artists: List<SpotifyArtist> = emptyList()
    @Volatile private var refreshedAt = 0L
    private val mutex = Mutex()

    suspend fun refresh(force: Boolean = false): Boolean = mutex.withLock {
        if (!force && System.currentTimeMillis() - refreshedAt < ttlMs && tracks.isNotEmpty()) return@withLock true
        if (!Spotify.isAuthenticated()) return@withLock false
        val newTracks = Spotify.topTracks(limit = 100).getOrNull()?.items.orEmpty()
        val newArtists = Spotify.topArtists(limit = 50).getOrNull()?.items.orEmpty()
        if (newTracks.isEmpty() && newArtists.isEmpty()) return@withLock false
        tracks = newTracks
        artists = newArtists
        refreshedAt = System.currentTimeMillis()
        prefs.edit()
            .putString("tracks", json.encodeToString(newTracks))
            .putString("artists", json.encodeToString(newArtists))
            .putLong("timestamp", refreshedAt)
            .apply()
        true
    }

    fun getTopTracks(): List<SpotifyTrack> {
        restoreIfNeeded()
        return tracks
    }

    fun getTopArtists(): List<SpotifyArtist> {
        restoreIfNeeded()
        return artists
    }

    private fun restoreIfNeeded() {
        if (tracks.isNotEmpty() || artists.isNotEmpty()) return
        runCatching {
            tracks = json.decodeFromString(prefs.getString("tracks", "[]").orEmpty())
            artists = json.decodeFromString(prefs.getString("artists", "[]").orEmpty())
            refreshedAt = prefs.getLong("timestamp", 0L)
        }.onFailure { Timber.w(it, "Unable to restore Spotify profile cache") }
    }
}

class SpotifyRecommendationEngine(private val profileCache: SpotifyProfileCache) {
    suspend fun getRecommendations(seedTrack: SpotifyTrack, limit: Int = 50): List<SpotifyTrack> {
        profileCache.refresh()
        val topArtists = profileCache.getTopArtists()
        val affinity = topArtists.mapIndexed { index, artist ->
            artist.id to (1f - index.toFloat() / topArtists.size.coerceAtLeast(1))
        }.toMap()
        val artistIds = (seedTrack.artists.mapNotNull { it.id } + topArtists.take(8).map { it.id }).distinct().take(8)
        val candidates = artistIds.flatMap { id -> Spotify.artistTopTracks(id).getOrNull()?.tracks.orEmpty() }
        return candidates.distinctBy { it.id }
            .filterNot { it.id == seedTrack.id }
            .sortedByDescending { track -> track.artists.mapNotNull { it.id }.maxOfOrNull { affinity[it] ?: 0f } ?: 0f }
            .take(limit)
    }
}
