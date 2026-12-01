# Metrofy porting notes

## Project identity and Android namespace

- Android application ID: `com.metrofy.app`.
- Android Gradle namespace and Kotlin package namespace: `com.metrolist.android`. Keep this namespace unchanged unless a dedicated package-migration task is approved.
- The Android app is built from the `:androidApp` module and shared code from `:shared`.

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
