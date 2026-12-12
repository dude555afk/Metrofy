# Metrofy porting notes

## Project identity and Android namespace

- Android application ID: `com.metrofy.app`.
- Android Gradle namespace and Kotlin package namespace: `com.metrolist.android`. Keep this namespace unchanged unless a dedicated package-migration task is approved.
- The Android app is built from the `:androidApp` module and shared code from `:shared`.

## Required rule for all remaining feature ports

- Inspect Metrofy `main` first and copy its actual feature logic, preference keys, defaults, user-facing strings, and menu placement. Do not rewrite simplified equivalents or invent new settings.
- Preserve exact preference key names, default values, labels, visibility conditions, and navigation hierarchy.
- Make only the minimum mechanical adaptations required by v14: Hilt → Koin, Navigation 2 → Navigation 3, and legacy UI widgets → v14-native components.
- Keep `main` untouched.

## Dependency injection

Metrofy v2 uses **Koin**, not Hilt. Any Metrofy-specific Spotify services, repositories, data sources, use cases, and ViewModels ported from the legacy `main` branch must be registered and resolved through Koin.

- Add Android bindings to the existing Koin module(s), primarily `androidApp/src/main/kotlin/com/metrolist/android/di/AppModule.kt`.
- Add shared bindings to the appropriate shared Koin module when platform-independent.
- Use Koin DSL definitions such as `single`, `factory`, `viewModel`, `get()`, and constructor parameters.
- Follow the existing `startKoin { modules(coreModule, sharedModule, appModule) }` startup flow in `App.kt`.
- Do **not** copy Hilt annotations or modules from legacy `main`: `@Inject`, `@HiltViewModel`, `@AndroidEntryPoint`, `@Module`, `@InstallIn`, `@Provides`, or Hilt scopes. Translate their lifetime and dependency semantics into Koin definitions instead.

## Upstream services

Metrofy must not use MetrolistGroup's Sentry project or updater endpoints. Sentry initialization/reporting and the upstream updater are disabled in this branch. Keep them disabled unless Metrofy-owned endpoints and an explicit opt-in decision are introduced.

## Phase 2a: Spotify foundation

- The legacy `:spotify` Kotlin/JVM module is included as `:spotify` and consumed by `:androidApp`.
- The module compiles with the Java 25 toolchain while emitting JVM 21 bytecode for Android compatibility.
- Android Spotify services are registered in `spotifyModule` using Koin; do not introduce Hilt.
- Spotify sign-in uses OAuth Authorization Code with PKCE and the redirect URI `metrofy://spotify/callback`.
- Register that exact redirect URI in the Spotify Developer Dashboard and provide the public client ID as `SPOTIFY_CLIENT_ID` (local environment for local builds; GitHub Actions repository secret for CI builds). Builds without it remain compilable but the Connect button is disabled.
- Spotify matching/profile data and OAuth tokens are stored locally. Do not add Qobuz, Smart Shuffle, lyrics widgets, Music Alarm, or AI services in Phase 2a.


## Phase 2b-2: Spotify detail routes

- Spotify album, playlist, and artist destinations are Navigation 3 `Screen` routes.
- Detail state is supplied by `SpotifyDetailViewModel`, registered in `viewModelsModule` through Koin.
- Detail pages reuse v14's shared `AlbumContent` and `SongListItem` collection presentation, including its expressive collection header, play/shuffle actions, and native track rows.
- Spotify HTTPS/app links for albums, playlists, and artists navigate directly to their corresponding detail routes. Track links continue through the Spotify Smart Queue playback handler.
- Home/Search/Library Spotify surfaces, Canvas, Spotify lyrics, Qobuz, Smart Shuffle, lyrics widgets, Music Alarm, and AI services remain out of scope for this slice.


## Phase 2b-2b: Spotify Search and Library

- Spotify Search is an opt-in source mode on the native Search destination, controlled by the Spotify integration setting. Search results use the Spotify API and route album, artist, and playlist selections to the Navigation 3 Spotify detail destinations.
- Spotify track selection resolves through the Phase 2b-1 Spotify queue and the existing YouTube matching layer before playback.
- Spotify Library is an opt-in replacement surface controlled by the Spotify integration setting. It loads saved playlists, albums, artists, and Liked Songs; Liked Songs playback uses `SpotifyLikedSongsQueue`.
- Spotify browse state is provided by `SpotifyBrowseViewModel`, registered through Koin. The library albums query uses the Spotify `libraryV3` Albums filter.
- Spotify uses Metrofy main's exact preference keys and defaults in the v14 shared Settings store, surfaced through reactive StateFlows.
- Spotify remains under Settings → Integrations. Home retains main's top tracks, new releases, personalized feed sections, and Spotify-only behavior using v14-native Home components.
- Canvas, Spotify lyrics, Qobuz, Smart Shuffle, lyrics widgets, Music Alarm, and AI services remain out of scope.


## Required Spotify behavior

- Preference keys: `enableSpotify` (false), `enableSpotifyCanvas` (true), `useSpotifySearch` (false), `useSpotifyHome` (false), and `spotifyHomeOnly` (false), matching Metrofy main.
- Keep Spotify in the existing Settings → Integrations group. Do not add a Library-specific toggle or a second Integrations navigation level.
- Search, Library, and Home collect reactive StateFlows backed by the shared Settings store.
- Home includes top tracks, new releases, and supported personalized Spotify feed sections. Spotify-only mode suppresses the normal v14 Home content.
## Phase 2c: Qobuz

- Port Metrofy main's `qobuz/` resolver, backend health checks, JSON match overrides, and multi-backend matching logic; preserve FLAC/Hi-Res quality negotiation, ISRC-aware matching, endpoint overrides, and the provider's fallback quality ladder.
- Integrate Qobuz as an Android `StreamResolver` decorator around v14's `DefaultStreamResolver`. Attempt Qobuz only for audio playback with usable song metadata; any miss or resolver failure falls back to the untouched v14 YouTube resolver.
- Preserve the exact main preference keys and defaults: `enableQobuz` (false), `qobuzAudioQuality` (`CD_QUALITY`), `qobuzBackend` (`MONOKENNY`), `qobuzCountry` (`US`), `qobuzMatchOverrides` (empty), `qobuzSquidEndpoint`, `qobuzKennyEndpoint`, `qobuzTryptEndpoint`, and `qobuzJumoEndpoint` (all empty).
- Keep all Qobuz settings at the same location as main: **Settings → Integrations → Spotify**, after Spotify's own options/preload section. Include quality, backend, country, custom endpoints, and live backend health.
- Persist successful automatic matches in the shared Room database and manual overrides in the existing `qobuzMatchOverrides` preference. Expose manual match correction from the player menu.
- Qobuz settings and match-override changes invalidate the active stream and reload the current track so changes apply without an app restart.
- Do not port Smart Shuffle, lyrics widgets, Lock-Screen Lyrics, Music Alarm, or AI services in Phase 2c.


## Phase 3c: Music Alarm and AI lyrics services

- Music Alarm is exposed from Settings → Player & Audio, matching Metrofy main's player-settings location. It supports multiple playlist alarms, random-song-first playback, exact-alarm fallback, and rescheduling after boot, time/time-zone changes, and app replacement.
- Preserve main's alarm preference keys: `alarmEnabled`, `alarmHour`, `alarmMinute`, `alarmPlaylistId`, `alarmRandomSong`, `alarmNextTriggerAt`, and `alarmEntries`. Scheduled entries are mirrored into device-protected storage for pre-unlock boot rescheduling.
- v14's shared `LyricsTranslationClient` / `AiProviderPresets` provide DeepL, Mistral-compatible chat completions, and OpenRouter translation through Ktor. Keep that shared pipeline rather than introducing parallel Android-only OkHttp clients. The Koin-managed `LyricsTranslationClient` also exposes `streamOpenRouterLyrics`, a Ktor SSE path that emits content chunks and a validated, line-aligned result. Provider/model/API-key controls remain in the native Player & Audio → AI Lyrics Translation page. A one-time migration maps main's `aiProvider`, `openRouterApiKey`, `openRouterBaseUrl`, `openRouterModel`, `deeplApiKey`, `deeplFormality`, `translateLanguage`, `translateMode`, and `aiSystemPrompt` settings to v14's corresponding preferences.
- SponsorBlock, Quick Settings, PCM normalization, and release flavors remain Phase 3d.
