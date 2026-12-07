package com.metrolist.android.di

import com.metrolist.android.spotify.SpotifyOAuthManager
import com.metrolist.android.spotify.SpotifyLyricsProvider
import com.metrolist.android.spotify.SpotifyDeepLinkHandler
import com.metrolist.android.spotify.SpotifyMatchPreferenceLearner
import com.metrolist.android.spotify.SpotifyMetadataRegistry
import com.metrolist.android.spotify.SpotifyProfileCache
import com.metrolist.android.spotify.SpotifyRecommendationEngine
import com.metrolist.android.spotify.SpotifyTrackMatcher
import com.metrolist.android.spotify.SpotifyYouTubeMapper
import com.metrolist.shared.api.YouTubeRepository
import com.metrolist.shared.api.lyrics.SpotifyLyricsFetcher
import com.metrolist.shared.db.MusicDatabase
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val spotifyModule =
    module {
        single { SpotifyOAuthManager(androidContext()) }
        single<SpotifyLyricsFetcher> { SpotifyLyricsProvider(get()) }
        single { SpotifyMetadataRegistry() }
        single { SpotifyMatchPreferenceLearner(androidContext()) }
        single { SpotifyTrackMatcher(get()) }
        single { SpotifyProfileCache(androidContext()) }
        single { SpotifyRecommendationEngine(get()) }
        single { SpotifyDeepLinkHandler(get(), get()) }
        single {
            SpotifyYouTubeMapper(
                context = androidContext(),
                youtube = get<YouTubeRepository>(),
                database = get<MusicDatabase>(),
                preferences = get(),
                metadata = get(),
            )
        }
    }
