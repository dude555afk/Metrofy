package com.metrolist.android.qobuz

import com.metrolist.android.spotify.SpotifyMetadataRegistry
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.shared.db.daos.DatabaseDao
import com.metrolist.shared.db.entities.QobuzMatchEntity
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.youtube.playback.DefaultStreamResolver
import com.metrolist.shared.youtube.playback.PlaybackResource
import com.metrolist.shared.youtube.playback.StreamResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Android Qobuz adapter around v14's native resolver. Qobuz is attempted only
 * for audio playback with song metadata; every miss or backend failure falls
 * through to the unmodified v14 YouTube resolver.
 */
class QobuzStreamResolver(
    private val delegate: DefaultStreamResolver,
    private val metadataRegistry: SpotifyMetadataRegistry,
    private val databaseDao: DatabaseDao,
) : StreamResolver by delegate {

    private val missUntilMs = ConcurrentHashMap<String, Long>()

    @Volatile
    private var lastSettingsFingerprint: String = ""

    override suspend fun resolve(
        videoId: String,
        hints: ContentHints,
        audioQuality: AudioQuality,
        sourceSong: SongItem?,
    ): PlaybackResource =
        resolveQobuz(videoId, hints, sourceSong)
            ?: delegate.resolve(videoId, hints, audioQuality, sourceSong)

    override suspend fun refresh(
        videoId: String,
        hints: ContentHints,
        audioQuality: AudioQuality,
        sourceSong: SongItem?,
    ): PlaybackResource {
        QobuzAudioProvider.invalidate(videoId)
        missUntilMs.remove(videoId)
        return resolveQobuz(videoId, hints, sourceSong)
            ?: delegate.refresh(videoId, hints, audioQuality, sourceSong)
    }

    override suspend fun resolveRemote(
        videoId: String,
        hints: ContentHints,
        audioQuality: AudioQuality,
        sourceSong: SongItem?,
        refresh: Boolean,
        excludedProfiles: Set<String>,
    ): PlaybackResource {
        if (refresh) {
            QobuzAudioProvider.invalidate(videoId)
            missUntilMs.remove(videoId)
        }
        return resolveQobuz(videoId, hints, sourceSong)
            ?: delegate.resolveRemote(
                videoId = videoId,
                hints = hints,
                audioQuality = audioQuality,
                sourceSong = sourceSong,
                refresh = refresh,
                excludedProfiles = excludedProfiles,
            )
    }

    private suspend fun resolveQobuz(
        videoId: String,
        hints: ContentHints,
        sourceSong: SongItem?,
    ): PlaybackResource? {
        val settings = Settings.shared
        if (!settings.enableQobuz || hints.wantVideo || sourceSong == null || sourceSong.isLocal) return null

        val quality = runCatching { QobuzAudioQuality.valueOf(settings.qobuzAudioQuality) }
            .getOrDefault(QobuzAudioQuality.CD_QUALITY)
        val backend = runCatching { QobuzBackend.valueOf(settings.qobuzBackend) }
            .getOrDefault(QobuzBackend.MONOKENNY)
        val country = settings.qobuzCountry.trim().uppercase().takeIf { it.matches(Regex("[A-Z]{2}")) } ?: "US"
        val manualOverride = QobuzMatchOverrides.decode(settings.qobuzMatchOverridesJson)[videoId]
        val savedMatch = withContext(Dispatchers.IO) { databaseDao.getQobuzMatch(videoId) }
        val fingerprint = listOf(
            settings.enableQobuz.toString(),
            quality.name,
            backend.name,
            country,
            settings.qobuzSquidEndpoint,
            settings.qobuzKennyEndpoint,
            settings.qobuzTryptEndpoint,
            settings.qobuzJumoEndpoint,
            settings.qobuzMatchOverridesJson,
        ).joinToString("|")
        if (fingerprint != lastSettingsFingerprint) {
            lastSettingsFingerprint = fingerprint
            missUntilMs.clear()
            QobuzAudioProvider.invalidate(videoId)
            manualOverride?.let { QobuzAudioProvider.invalidate(it.providerMediaId()) }
        }

        val now = System.currentTimeMillis()
        if ((missUntilMs[videoId] ?: 0L) > now && manualOverride == null && savedMatch == null) return null

        QobuzAudioProvider.configureEndpoints(
            squid = settings.qobuzSquidEndpoint,
            kenny = settings.qobuzKennyEndpoint,
            trypt = settings.qobuzTryptEndpoint,
            jumo = settings.qobuzJumoEndpoint,
        )

        val spotifyTrack = metadataRegistry.get(videoId)
        val title = spotifyTrack?.name?.takeIf(String::isNotBlank) ?: sourceSong.title
        val artists = spotifyTrack?.artists?.map { it.name }?.filter(String::isNotBlank)
            ?.takeIf { it.isNotEmpty() }
            ?: sourceSong.artists.map { it.name }.filter(String::isNotBlank)
        if (title.isBlank() || artists.isEmpty()) return null

        val query = QobuzAudioProvider.Query(
            mediaId = videoId,
            title = title,
            artists = artists,
            album = spotifyTrack?.album?.name?.takeIf(String::isNotBlank) ?: sourceSong.album?.name,
            isrc = spotifyTrack?.isrc?.takeIf(String::isNotBlank),
            durationMs = spotifyTrack?.durationMs?.takeIf { it > 0 }?.toLong()
                ?: sourceSong.duration?.takeIf { it > 0 }?.times(1000L),
            countryCode = country,
            backend = backend.toResolverBackend(),
            qualityCode = QobuzAudioProvider.qualityCodeFor(quality),
        )

        var effectiveQuery = query
        if ((savedMatch != null && !savedMatch.hires || manualOverride?.hires == false) && query.qualityCode > 6) {
            effectiveQuery = effectiveQuery.copy(qualityCode = 6)
        }
        if (manualOverride != null) {
            effectiveQuery = effectiveQuery.copy(mediaId = manualOverride.providerMediaId())
        } else if (savedMatch != null) {
            QobuzAudioProvider.primeKnownTrack(
                query = effectiveQuery,
                trackId = savedMatch.qobuzTrackId,
                hires = savedMatch.hires,
                bitDepth = savedMatch.bitDepth,
                samplingRateKhz = savedMatch.samplingRateKhz,
                isrc = query.isrc,
            )
        }

        val resolved = try {
            withContext(Dispatchers.IO) {
                runCatching { QobuzAudioProvider.resolve(effectiveQuery) }.getOrNull()
                    ?: if (manualOverride != null || savedMatch != null) {
                        QobuzAudioProvider.ResolverBackend.entries
                            .filter { it != effectiveQuery.backend }
                            .take(2)
                            .firstNotNullOfOrNull { alternate ->
                                runCatching {
                                    QobuzAudioProvider.resolve(effectiveQuery.copy(backend = alternate))
                                }.getOrNull()
                            }
                    } else {
                        null
                    }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }

        if (resolved == null) {
            if (manualOverride == null && savedMatch == null) {
                missUntilMs[videoId] = now + MISS_TTL_MS
            }
            return null
        }

        withContext(Dispatchers.IO) {
            databaseDao.upsertQobuzMatch(
                QobuzMatchEntity(
                    youtubeId = videoId,
                    qobuzTrackId = resolved.trackId,
                    hires = resolved.hires,
                    bitDepth = resolved.bitDepth,
                    samplingRateKhz = resolved.samplingRateKhz,
                ),
            )
        }

        return PlaybackResource(
            videoId = videoId,
            url = resolved.mediaUri,
            headers = mapOf("User-Agent" to QobuzAudioProvider.BROWSER_USER_AGENT),
            loudnessDb = null,
            expiresAt = Instant.fromEpochMilliseconds(resolved.expiresAtMs),
            mimeType = resolved.mimeType,
            codecs = resolved.codecs,
            bitrate = resolved.bitrate,
            sampleRate = resolved.sampleRate,
            durationSeconds = sourceSong.duration,
            clientName = "qobuz",
            profileId = "qobuz_${effectiveQuery.backend.name.lowercase()}",
            requireBoundedRange = false,
            useRangeChunks = false,
        )
    }

    private companion object {
        const val MISS_TTL_MS = 24 * 60 * 60 * 1000L
    }
}
