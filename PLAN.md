# Project: Matinee — Native Android TV / Fire TV Easynews Streaming App

Build a production-ready, native Android TV application (`matinee.apk`, package `com.matinee.tv`) in Kotlin using Jetpack Compose for TV (androidx.tv:tv-material:1.1.0 and androidx.tv:tv-foundation:1.0.0) and embedded LibVLC (org.videolan.android:libvlc-all:3.7.6) with its built-in VLCVideoLayout.

The app is a gift for non-technical family members running two Amazon Fire TV Sticks:
- Fire TV Stick 4K Max (2nd Gen) — Fire OS 8 (Android 11 / API 30)
- Fire TV Stick 4K (1st Gen) — Fire OS 6 (Android 7.1 / API 25)

## Brand Identity & Visual Design System
Design a **clean, modern, cinematic dark-mode TV UI** inspired by the provided **Matinee** vintage-gold-on-midnight-obsidian logo:
- **Color Palette (Derived from the Logo):**
  - Primary Canvas / Background: Deep midnight obsidian (`#0B1016` / `#0E141C`) with elevated dark slate cards (`#151D27`) and subtle thin hairline borders (`#242E3B`).
  - Primary Brand Accent: Warm antique gold (`#D4B06A` / `#E5C585`) used sparingly and cleanly for D-pad focus rings, active navigation indicators, primary "Play" highlights, star ratings, and Matt's Score badges.
  - Typography & Surfaces: Crisp, modern sans-serif typography (high legibility from 10 feet away), generous breathing room, and subtle dark gradient scrims—keeping the interface sleek and contemporary rather than cluttered or overly ornate.
- **Logo & Asset Integration Across the App:**
  - Reference the source files in `design_assets/` at the project root (`design_assets/matinee_banner.png`, `design_assets/matinee_icon.png`, and optional `design_assets/home_mockup.jpg`). Do NOT bundle `design_assets/` into the APK.
  - Copy and resize `design_assets/matinee_banner.png` into `app/src/main/res/drawable-xhdpi/tv_banner.png` as the official Android TV / Fire TV app banner, and `design_assets/matinee_icon.png` into the standard `res/mipmap-*` launcher icon folders.
  - Extract / provide clean vector or high-res PNG pieces of the logo in `res/drawable/` to use cohesively throughout the UI:
    1. **Full Matinee Logo** (wordmark + projector): Used on the Splash screen, Login/Onboarding header, and Settings "About Matinee" header.
    2. **Compact Projector Icon + Matinee Wordmark**: Anchored cleanly on the far left of the **Top Navigation Bar**.
    3. **Stylized Gold Movie Projector Icon**: Used as a subtle accent on curated section headers (e.g., *Matt’s Most Recently Reviewed*), empty-state illustrations (e.g., empty My List or Search results), and the subtle buffering/loading indicator.

## Global Technical Constraints
- App Identity: App name `Matinee`, applicationId `com.matinee.tv`, release output `matinee.apk`.
- SDK Compatibility: minSdk = 25, targetSdk = 34, compileSdk = 35. Enable Core Library Desugaring in Gradle so java.time and modern APIs work on Fire OS 6 (API 25).
- APK Size Optimization (ARM-Only): In app/build.gradle.kts defaultConfig, configure `ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a") }` to strip unused x86/x86_64 LibVLC binaries. This cuts the APK size roughly in half (~45–55 MB) while preserving full compatibility with both Fire TV Sticks and ARM64 Android TV emulators on Apple Silicon macOS.
- TV-First Manifest: Include CATEGORY_LEANBACK_LAUNCHER, android.hardware.touchscreen (required=false), android.software.leanback (required=true), and the Matinee app banner drawable (`@drawable/tv_banner`).
- 100% D-Pad Remote Navigation: Every screen, dialog, carousel, and player control must be fully navigable with a Fire TV remote (Up/Down/Left/Right/Select/Back/Play-Pause). Zero touch-only controls. Visible antique-gold focus rings and smooth scaling on all focused elements.
- Code Style: Clean MVVM architecture, Coroutines/Flow, OkHttp/Retrofit, Coil for images, Room for local watch history/continue watching, My List watchlist, and ratings cache. Wrap network and file I/O in try/catch blocks with friendly, non-technical error messages for the user.
- Configuration: Store the free TMDB API key (v3 or Read Access Token), TRAKT_CLIENT_ID, TRAKT_CLIENT_SECRET, optional MDBLIST_API_KEY, optional LETTERBOXD_PROFILE_URL (default: `https://boxd.it/16UQT`), and UPDATE_MANIFEST_URL in local.properties / BuildConfig at build time so end users never see, enter, or manage API keys.
- Credential Privacy: Easynews credentials and Trakt OAuth tokens (access_token, refresh_token) must be stored locally encrypted at rest, read in memory only when communicating over HTTPS with members.easynews.com or trakt.tv, never sent to any third-party server, never displayed on screen after login, and never written to Logcat or crash logs.

Execute this build strictly one phase at a time, verifying compilation at the end of each phase before moving to the next.

---

## Phase 1: Project Scaffolding, Encrypted Storage, Easynews Login & Optional Trakt Auth [COMPLETED]

> **Phase 1 Completed & Verified:**
> - **Built:** Gradle project (`com.matinee.tv`, `minSdk = 25`, `targetSdk = 34`, `compileSdk = 36`, ARM-only `abiFilters`), `MatineeTheme` (obsidian/slate/antique-gold), processed TV banner/launcher/logo drawables, `TinkAeadProvider` + `CredentialManager` (DataStore + Tink AES256-GCM with KeyStore corruption recovery & `Mutex`-synchronized Trakt token refresh), `EasynewsAuthTester`, `TraktAuthApi` (Device Code Flow & revoke), `LetterboxdProfileResolver`, `MatineeTopBar`, `OnboardingSettingsScreen`, `SettingsViewModel`, `HomePlaceholderScreen`, and `MainActivity` launch routing.
> - **Verified:** `./gradlew assembleDebug --no-daemon` succeeded (`BUILD SUCCESSFUL`), and `app/build/outputs/apk/debug/app-debug.apk` contains only `arm64-v8a` and `armeabi-v7a` native libraries.
1. Initialize the Gradle project (`com.matinee.tv`) with Kotlin, Jetpack Compose for TV, Navigation, Retrofit + OkHttp, Coil, Room, Jetpack DataStore (androidx.datastore:datastore-preferences:1.3.0), Google Tink (com.google.crypto.tink:tink-android:1.24.0), and LibVLC (org.videolan.android:libvlc-all:3.7.6). Do NOT use deprecated EncryptedSharedPreferences.
   - Configure `ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a") }` inside `defaultConfig` in `app/build.gradle.kts` to keep the APK size lean.
   - **Design Assets & Theme Setup:** Inspect `design_assets/matinee_banner.png`, `design_assets/matinee_icon.png`, and `design_assets/home_mockup.jpg` in the project root as your visual reference for branding, color palette, and layout. Copy and resize only the required production assets into `app/src/main/res/drawable-xhdpi/tv_banner.png` (320x180 TV banner), `app/src/main/res/mipmap-*` (launcher icons), and `app/src/main/res/drawable/` (in-app logo, wordmark, and projector icon), keeping the raw `design_assets/` folder outside `app/` so it is never packaged into the APK.
   - Set up the **Matinee** Material/TV Compose Theme (`MatineeTheme`) using the midnight obsidian background, dark slate surfaces, and warm antique gold accent palette derived from the logo.
2. Create a secure CredentialManager using Jetpack DataStore + Google Tink (AEAD AES256_GCM via AndroidKeysetManager, with graceful corruption recovery for older API 25 / Fire OS 6 KeyStore quirks) to encrypt and store:
   - The user's Easynews username and password.
   - Optional Trakt.tv OAuth tokens (access_token, refresh_token, created_at, expires_in). Because Trakt access tokens expire after 7 days and refresh tokens are single-use, implement a synchronized token-refresh routine that atomically persists both the new access_token and new refresh_token via POST https://auth.trakt.tv/oauth/token before issuing subsequent authenticated requests.
   - Playback & Ratings preferences (stored in DataStore): `autoSelectEnglishAudio` (Boolean, default `true`), `subtitlesOffByDefault` (Boolean, default `true`), and `letterboxdProfileUrl` (String, default `BuildConfig.LETTERBOXD_PROFILE_URL` = `https://boxd.it/16UQT`).
3. Build a clean, modern TV-friendly Onboarding / Settings Screen featuring the **Matinee** logo at the top:
   - Easynews Section: Simple username and password inputs for members.easynews.com (entered once and saved), plus a "Test & Save Login" button that makes a lightweight authenticated HTTPS request to Easynews to verify credentials before saving.
   - Optional Trakt.tv Sync Section ("Sync Watch History, My List & Ratings Across TVs"):
     - Implements Trakt's TV Device Code Flow: calls POST https://auth.trakt.tv/oauth/device/code, displays the returned user_code in large high-contrast text along with the returned verification_url (e.g., https://auth.trakt.tv/activate—always display the URL from the API response rather than hardcoding), and polls POST https://auth.trakt.tv/oauth/device/token strictly at the returned interval until authorized or expires_in elapses.
     - Displays connected Trakt account status and a "Disconnect Trakt" button that calls POST https://auth.trakt.tv/oauth/revoke and clears stored Trakt tokens.
   - Playback Preferences Section:
     - D-pad toggle for "Auto-Select English Audio" (default ON).
     - D-pad toggle for "Subtitles Off by Default" (default ON).
   - App Info Section: A "Check for Updates" button, linked Letterboxd profile status (showing the resolved profile username from `https://boxd.it/16UQT`), and current app version display (BuildConfig.VERSION_NAME).
   - Attribution Footer: Credit TMDB (including the TMDB logo asset/badge and the required text: "This product uses the TMDB API but is not endorsed or certified by TMDB.") to comply with TMDB's free non-commercial terms.
4. If no Easynews credentials are saved on launch, route directly to the Login screen; otherwise, route to the Home screen (Trakt remains optional and can be connected anytime from Settings).

---

## Phase 2: Modern Cinematic Browse, Search, My List & Details UI (TMDB + MDBList + Letterboxd RSS + Trakt Sync & Ratings) [COMPLETED]

> **Phase 2 Completed & Verified:**
> - **Built:** Room database (`MatineeDatabase` with `ratings_cache`, `letterboxd_profile_ratings`, `watchlist_items`, `playback_progress`, `watched_items`, `user_ratings`), `TmdbApi` (hardcoded `include_adult=false` interceptor, dynamic 60-day rolling release window, genres, search, detail & season endpoints), `MdbListApi` + `RatingsRepository` (7-day Room cache for RT Critic, RT Audience, and normalized Letterboxd scores), `LetterboxdRepository` (`XmlPullParser` RSS parser with 6-hour throttle, persistent Room storage, and lazy TMDB poster hydration for *Matt’s Most Recently Reviewed* / *Matt’s Score*), `TraktApi` + `TraktSyncRepository` (read/write sync for Continue Watching, My List, Watched status, and 0.5–5.0 star ratings), shared TV UI components (`PosterCard`, `SectionHeader`, `EmptyStateView`, `RatingBadgeRow`, `StarRatingDialog`, `ChooseSourceDialog`, `PlaybackNoticeDialog`), and full D-pad screens (`HomeScreen`, `BrowseScreen` for Movies & TV Shows, `MyListScreen`, `SearchScreen`, `MovieDetailScreen`, `TvDetailScreen`) wired in `MainActivity` with lifecycle sync.
> - **Verified:** `./gradlew assembleDebug --no-daemon` succeeded (`BUILD SUCCESSFUL`, KSP + Kotlin compilation + APK packaging clean).
1. Integrate The Movie Database (TMDB) API using the BuildConfig API key.
   - Safety Filter Layer 1: Hardcode include_adult=false on EVERY TMDB endpoint (trending, popular, discover, search, recommendations).
   - Implement dynamic date calculation (using java.time with Core Library Desugaring) for rolling release-date windows.
2. Integrate Optional MDBList API for Rotten Tomatoes & Letterboxd Community Scores:
   - Add a `RatingsRepository` that queries the MDBList API (`https://api.mdblist.com/tmdb/{movie|show}/{tmdbId}?apikey=<MDBLIST_API_KEY>`) when a user opens a Movie or TV Show Detail screen.
   - Parse the `ratings` array for:
     - Rotten Tomatoes Critic Score (`source == "tomatoes"`, percentage).
     - Rotten Tomatoes Audience Score (`source == "popcorn"`, percentage).
     - Letterboxd Community Score (`source == "letterboxd"`, normalized to a 0.0–5.0 star scale, e.g., `4.1 / 5`).
   - Cache results in a local Room DB table (`ratings_cache` keyed by `mediaType` + `tmdbId` with a `fetchedAt` timestamp) for 7 days so repeated visits don't consume API quota (easily staying under MDBList's 1,000 requests/day free tier).
   - If `MDBLIST_API_KEY` is blank, the request fails, or a title has no scores yet, fail silently and simply omit the missing badges from the UI.
3. Integrate Public Letterboxd Profile Ratings (`https://boxd.it/16UQT`) — Displayed as "Matt’s Score" & Home Screen Row:
   - Add a `LetterboxdRepository` that resolves the configured profile URL (`https://boxd.it/16UQT`) using OkHttp with redirects enabled to obtain the canonical `https://letterboxd.com/<username>/` URL, then fetches its public RSS feed at `https://letterboxd.com/<username>/rss/`.
   - Parse each `<item>` using Android's `XmlPullParser` to extract:
     - `<tmdb:movieId>` (only include movie entries with a valid TMDB ID)
     - `<letterboxd:memberRating>` (0.5–5.0 stars, nullable if logged without a star rating)
     - `<letterboxd:filmTitle>` and `<letterboxd:filmYear>`
     - `<pubDate>` (parsed into an epoch timestamp `reviewedAt` for reverse-chronological sorting)
   - Upsert parsed entries into a local Room DB table (`letterboxd_profile_ratings` keyed by `tmdbId`, storing `filmTitle`, `filmYear`, `memberRating`, `reviewedAt`, and cached TMDB `posterPath`) so ratings persist locally and accumulate over time beyond the RSS feed's latest ~50 entries.
   - For entries missing a `posterPath`, lazily fetch and cache the poster from TMDB (`/movie/{tmdbId}`) so the Home Screen carousel renders crisp TMDB posters.
   - Refresh in the background on app launch (throttled to once every 6 hours) and fail silently if offline or if no entries exist.
4. Integrate Local Watchlist ("My List") & Trakt.tv Read/Write Sync (against https://api.trakt.tv with required headers trakt-api-version: 2, trakt-api-key: BuildConfig.TRAKT_CLIENT_ID, and Authorization: Bearer <access_token>):
   - Create a local Room DB table (`watchlist_items` keyed by `mediaType` + `tmdbId`, storing `title`, `posterPath`, `releaseYear`, `addedAt`) so users can save any Movie or TV Show to **My List** even without Trakt connected.
   - When Trakt is connected, check GET /sync/last_activities on app launch/resume and fetch GET /sync/playback (in-progress movies/episodes), GET /sync/watched/movies, GET /sync/watched/shows, GET /sync/ratings/movies, GET /sync/ratings/shows, GET /sync/watchlist/movies, and GET /sync/watchlist/shows.
   - Merge Trakt playback progress, watchlist ("My List"), and personal ratings with the local Room DB (preferring the most recent timestamp) so Continue Watching, My List, and Your Ratings stay synced across both Fire TV Sticks, while falling back seamlessly to local Room storage if Trakt is disconnected or offline.
   - When a user adds or removes an item from **My List**, immediately update Room DB and (if Trakt is connected) sync via `POST /sync/watchlist` or `POST /sync/watchlist/remove`.
   - Implement `POST /sync/ratings` (and `POST /sync/ratings/remove` to clear a rating) so the user can rate any Movie or TV Show from the remote on a 0.5–5.0 star scale (mapped to Trakt's 1–10 integer scale via `traktScore = (stars * 2).toInt()`).
5. Build a sleek, modern dark-mode TV interface themed around the **Matinee** logo (midnight obsidian canvas + antique gold focus accents) with a **Top Navigation Bar**:
   - **Top Navigation Bar:**
     - Far Left: Compact gold **Projector Icon + Matinee Wordmark**.
     - Center: Clean horizontal D-pad navigation tabs (`Home`, `Movies`, `TV Shows`, `My List`, `Search`, `Settings`) with an antique-gold active underline/highlight and smooth focus transitions. Pressing Up from the top of any screen focuses the Top Navigation Bar; pressing Down returns focus smoothly to the main content.
     - Far Right: Subtle status area (optional current time display).
   - Home: Full-width hero backdrop banner at the top (featuring top New on Digital or Trending picks with quick "Play", "Choose Source", and "+ My List" buttons) + horizontal poster carousels for:
     - Continue Watching (merged Room DB + Trakt playback progress, hidden if empty, showing a subtle gold progress bar on each card)
     - New on Digital (/discover/movie with region=US, with_release_type=4, release_date.gte=<60_days_ago>, release_date.lte=<today>, sort_by=popularity.desc, include_adult=false) so users see fresh movies that actually have clean digital streams available rather than theater-only cam releases
     - **Matt’s Most Recently Reviewed** (populated from the `letterboxd_profile_ratings` Room table sorted by `reviewedAt DESC`, hidden if empty; accented with the small gold Projector Icon next to the section title; each poster card displays the TMDB movie poster, title, and a subtle antique-gold star badge showing Matt's rating—e.g., `★ 4.5`—if rated, and clicking any card opens that movie's Detail screen)
     - Trending Movies This Week (/trending/movie/week)
     - Trending TV Shows This Week (/trending/tv/week)
     - New Episodes / On The Air (/tv/on_the_air and/or /tv/airing_today, prioritizing English-language shows)
     - Most Popular Movies (/movie/popular) & Most Popular TV Shows (/tv/popular)
     - Top Rated Movies (/movie/top_rated) & Top Rated TV Shows (/tv/top_rated)
     - Streaming Service Highlights using /discover/movie and /discover/tv with watch_region=US and with_watch_providers: Top on Netflix (provider ID 8), Popular on Prime Video (provider ID 9), and Top on Apple TV+ (provider ID 350)
   - Search: TV-friendly search input at the top with instant debounced results split into clean Movies and TV Shows rows.
   - Movies / TV Shows: Dedicated genre-browsing screens (Action, Comedy, Drama, Sci-Fi, Family, Documentary, etc.).
   - **My List**: Dedicated screen displaying all movies and TV shows saved by the user (sorted by `addedAt DESC`):
     - Top D-pad filter tabs: **All**, **Movies**, and **TV Shows** so users can view saved Movies and TV Shows separately or together.
     - Clean TV poster grid showing poster, title, and year; clicking any card opens its Movie or TV Show Detail screen.
     - Friendly empty-state message with the subtle gold **Projector Icon** (e.g., *"Your list is empty. Add movies or TV shows from any title page to watch later."*) when no items match the selected tab.
   - Settings: Branded with the **Matinee** logo header, Easynews account status & logout, Trakt.tv connect/disconnect, Playback Preferences (English audio & subtitles-off defaults), manual update check, and TMDB attribution.
6. Build the Movie Detail Screen:
   - Full-bleed TMDB backdrop with dark obsidian gradient scrim, title, year, runtime, and a clean ratings badge row displaying:
     - TMDB score
     - Optional Rotten Tomatoes Critic Score (Tomatometer %) & Audience Score (Popcornmeter %) from MDBList
     - Optional Letterboxd Community Score (e.g., `4.1 / 5`) from MDBList
     - Optional **Matt’s Score** badge (pulled from `https://boxd.it/16UQT` RSS feed, e.g., `Matt’s Score: 4.5★`) whenever that movie has been rated on the profile
     - Optional "Your Rating" badge (from Trakt, e.g., `You: 4.0★`)
   - Subtle "Watched" badge (if completed locally or on Trakt) and synopsis.
   - Action buttons:
     - Primary 1-click "Play" / "Resume" button (automatically selects the best compatible Easynews stream and starts playback immediately).
     - Secondary "Choose Source" button (opens a clean D-pad stream picker modal with resolution filter tabs—All, 4K, 1080p, 720p—and formatted rows displaying resolution, file size, language, and audio/codec badges).
     - Secondary **"+ My List"** / **"✓ In My List"** toggle button (immediately adds/removes the movie from Room `watchlist_items` and syncs with Trakt if connected).
     - Secondary "Rate" button (shown when Trakt is connected; opens a clean D-pad 0.5–5.0 star rating dialog that posts to Trakt and updates the UI immediately).
7. Build the TV Show Detail Screen:
   - Backdrop, title, rating row displaying TMDB score + optional Rotten Tomatoes Critic & Audience scores from MDBList + optional "Your Rating" badge from Trakt, synopsis, Season selector tabs, **"+ My List"** / **"✓ In My List"** toggle button, "Rate" button (when Trakt is connected), and an Episode list showing TMDB episode stills, episode number, title, runtime, description, and subtle "Watched" checkmarks (synced from Room/Trakt).
   - Selecting an episode offers the same 1-click "Play" / "Resume" and "Choose Source" options.

---

## Phase 3: Easynews Search Engine & 4-Layer Safety Filter [COMPLETED]

> **Phase 3 Completed & Verified:**
> - **Built:** `EasynewsModels`, `DeviceCodecCapabilities` (runtime `MediaCodecList` hardware AV1 check), `StreamFilter` (4-layer safety validation, title/year/episode matching, runtime sanity checks, clean metadata extraction, and sensible-size auto-ranking), `EasynewsRepository` (in-memory HTTP Basic Auth `solr-search` queries with `safeO=1`, `!xxx !porn !erotica !nsfw`, and `fex=mp4,mkv,avi,webm,m4v,mov,ts`), credential-scrubbing OkHttp debug logger in `AppContainer`, shared `StreamSearchController`, and D-pad `ChooseSourceDialog` / `StreamSearchDialogs` wired into `HomeScreen`, `MovieDetailScreen`, and `TvDetailScreen`.
> - **Verified:** `./gradlew testDebugUnitTest assembleDebug --no-daemon` succeeded (`BUILD SUCCESSFUL`), with `StreamFilterTest` passing all unit tests.
1. Implement an Easynews repository that queries https://members.easynews.com/2.0/search/solr-search/ using HTTP Basic Auth (Authorization: Basic <base64>) built in memory from CredentialManager.
   - Ensure OkHttp logging interceptors (if any in debug builds) redact all Authorization headers and never print Easynews credentials, Trakt tokens, or authenticated stream URLs.
   - Format movie queries as "<Title> <Year>".
   - Format TV episode queries as "<Show Title> S01E02" (with zero-padded season/episode).
   - Request video files only (fex=mp4,mkv,avi,webm,m4v,mov,ts).
2. Safety Filter Layer 2 (Server-Side):
   - Always pass safeO=1 in the Easynews query parameters.
   - Append "!xxx !porn !erotica !nsfw" to every search query string.
3. Safety Filter Layer 3 (Strict Client-Side Validator):
   Before any result is accepted, run it through a dedicated StreamFilter class that drops any item failing these checks:
   - Adult/Junk Blocklist: Case-insensitive check rejecting any result whose filename, subject, or Usenet newsgroup contains adult or junk keywords (xxx, porn, erotica, adult, nsfw, onlyfans, brazzers, naughty, hentai, jav, sex, camgirl, sample, trailer).
   - Strict Title + Year / Episode Match: Normalize punctuation/casing and require the filename to contain the movie title + release year (allowing +/- 1 year tolerance) OR the TV show title + exact SxxExx (or 1x02) pattern.
   - Runtime Sanity Check: Compare Easynews's reported video duration against TMDB's runtime. Reject anything under 5 minutes or more than +/- 25% different from TMDB's listed runtime (if duration metadata is present).
   - Device Codec Check: Inspect Android's MediaCodecList at runtime. If the device lacks hardware AV1 decoding (such as the 1st Gen Fire TV Stick 4K), filter out or deprioritize AV1 streams in favor of H.264 / H.265 (HEVC).
4. Safety Filter Layer 4 (Clean UI Presentation & Source Picker):
   - Never load or display Easynews video thumbnails—only use TMDB posters/stills.
   - Never display raw Usenet filenames to the user. Parse each valid result into a clean, structured row with readable labels and subtle pill badges:
     - Primary label: Resolution & HDR tag + File Size + Language (e.g., "4K HDR • 8.1 GB • English" or "1080p • 2.4 GB • English").
     - Pill badges (when detected from metadata/filename): Audio format (e.g., "5.1 Audio", "Atmos", "Stereo") and Video codec (e.g., "HEVC", "H.264").
   - In the "Choose Source" modal, provide simple D-pad resolution filter tabs at the top (`All`, `4K`, `1080p`, `720p`—automatically hiding any resolution tab that has zero matching results) with results sorted from best to lowest match.
   - Build an auto-ranking algorithm for the 1-click "Play" button that prefers: English audio, H.264/HEVC, 1080p or 4K (within sensible streaming file sizes, avoiding bloated 60GB+ remuxes unless no smaller option exists).

---

## Phase 4: Embedded LibVLC Video Player (VLCVideoLayout) & Trakt Scrobbling [COMPLETED]

> **Phase 4 Completed & Verified:**
> - **Built:** `TraktApi` scrobble endpoints (`POST /scrobble/start`, `/scrobble/pause`, `/scrobble/stop`) + `TraktSyncRepository` progress persistence (`playback_progress` + `watched_items` at `>= 80%`) and rate-limited scrobbling, `EasynewsRepository.resolvePlayableStreamUrl` (in-memory HTTP Basic Auth redirect/credential resolution), `VideoPlayerViewModel` (resume seek at 2%–85% by saved `positionMs` or Trakt percentage, debounced seek scrobbling, next-episode TMDB + Easynews resolution, `VideoPlayerViewModelTest`), `VideoPlayerScreen` (full-screen `VLCVideoLayout` via `AndroidView`, LibVLC `--network-caching=2500` / `--file-caching=1500` / `--aout=opensles` / `Media.setHWDecoderEnabled(true, false)`, automatic English audio selection & subtitles-off preference enforcement, `FLAG_KEEP_SCREEN_ON`, strict `ON_PAUSE`/`ON_STOP`/`DisposableEffect` release, D-pad HUD with 4s auto-hide, ±10s seek bar, Play/Pause, Stop, Subtitles & Audio track modals, and Next Episode), and full playback wiring in `Dialogs.kt` / `MainActivity.kt` across Home, Movie Detail, and TV Detail.
> - **Verified:** `./gradlew testDebugUnitTest assembleDebug --no-daemon` succeeded (`BUILD SUCCESSFUL`), with `StreamFilterTest` (8/8) and `VideoPlayerViewModelTest` (2/2) passing.
1. Build a full-screen Compose TV video player wrapping LibVLC's built-in org.videolan.libvlc.util.VLCVideoLayout inside a Compose AndroidView.
2. LibVLC Configuration & Wide Format Support:
   - Initialize LibVLC with TV-optimized options: --network-caching=2500, --file-caching=1500, --aout=opensles (or audiotrack with passthrough fallback), and hardware decoding enabled via Media.setHWDecoderEnabled(true, false).
   - Attach the LibVLC MediaPlayer to VLCVideoLayout using mediaPlayer.attachViews(videoLayout, null, true, false) so embedded subtitles (SRT, ASS/SSA, VTT, PGS) render natively with correct aspect ratio.
   - Supports MP4, MKV, AVI, WebM, MOV, MPEG-TS, and all major audio codecs (AAC, AC3, EAC3, DTS, TrueHD, FLAC) out of the box via LibVLC.
   - Automatic Track Selection (applied once playback begins and tracks are loaded, e.g., on MediaPlayer.Event.Playing):
     - If `autoSelectEnglishAudio` is enabled, inspect `mediaPlayer.audioTracks` and automatically select the first English audio track (case-insensitive match on "english", "eng", or "en") via `mediaPlayer.setAudioTrack(id)`.
     - If `subtitlesOffByDefault` is enabled, automatically disable subtitles by calling `mediaPlayer.setSpuTrack(-1)`. Users can still manually turn on any embedded subtitle track or switch audio tracks at any time from the player HUD.
   - If a saved resume position exists (from Room DB or Trakt /sync/playback) and is between 2% and 85%, seek directly to that timestamp on playback start.
3. Authenticated Easynews Streaming:
   - In memory only (never logged or shown in UI), either resolve the authenticated Easynews HTTPS download redirect using OkHttp with Basic Auth OR construct the HTTPS stream URI with properly URL-encoded credentials (https://user:pass@members.easynews.com/...) so LibVLC streams, buffers, seeks, and rewinds seamlessly over HTTPS without ever prompting for login.
   - Keep the screen awake (FLAG_KEEP_SCREEN_ON) while playing and release it on pause/exit.
4. Trakt.tv Scrobbling (Best-Effort Background Sync):
   - When Trakt is connected, send non-blocking scrobble events keyed by TMDB ID (movie.ids.tmdb or show.ids.tmdb + season/episode number) and current progress percentage (0.0–100.0):
     - POST /scrobble/start when playback begins or resumes.
     - POST /scrobble/pause when playback is paused.
     - POST /scrobble/stop when playback stops, exits, or finishes (skip stop scrobbles below 1% progress; Trakt automatically marks items watched at >= 80% progress).
   - Respect Trakt rate limits (do not fire duplicate scrobble calls rapidly on scrub/seek; debounce seek updates) and never block or interrupt playback if Trakt is unreachable.
5. Strict Lifecycle Management (Critical for 1st Gen Fire TV Stick):
   - In DisposableEffect / lifecycle onStop, cleanly call mediaPlayer.stop(), mediaPlayer.detachViews(), mediaPlayer.release(), and libVLC.release() so there are zero memory leaks or background audio glitches.
6. TV Remote Player Controls & HUD Overlay (Compose overlay on top of VLCVideoLayout):
   - Center / Play-Pause button: Toggle play/pause, fire Trakt pause/start scrobble, and reveal the HUD overlay (auto-hides after 4 seconds).
   - Left / Right D-Pad: Rewind / Fast-Forward by 10 seconds using mediaPlayer.time (with visual seek indicator and progress bar).
   - Back button: Cleanly stop playback, save current playback position (mediaPlayer.time and mediaPlayer.length) to Room DB, fire Trakt POST /scrobble/stop, release LibVLC, and exit back to the Detail screen.
   - On-Screen Control Bar (accessible via Up/Down when HUD is visible):
     - Play / Pause
     - Stop / Exit
     - Subtitles Button: Opens a clean D-pad modal listing "Off" (setSpuTrack(-1)) + all embedded subtitle tracks from mediaPlayer.spuTracks.
     - Audio Track Button: Opens a clean D-pad modal listing all audio tracks from mediaPlayer.audioTracks (switching via mediaPlayer.setAudioTrack(id)).
     - Next Episode Button: Shown when watching a TV show; automatically looks up and plays the next episode.

---

## Phase 5: 1-Click In-App Auto-Updater (GitHub Releases) [COMPLETED]

> **Phase 5 Completed & Verified:**
> - **Built:** `REQUEST_INSTALL_PACKAGES` permission + `FileProvider` (`${applicationId}.fileprovider`) in `AndroidManifest.xml` and `res/xml/file_paths.xml`, `AppUpdater` service (OkHttp with `followRedirects(true)` and `followSslRedirects(true)`, JSON manifest parsing & `versionCode` check, chunked `.apk` download to `externalCacheDir` with progress updates, and `ACTION_VIEW` `FileProvider` package installer launch with API 25–30 / unknown-app-sources fallback), `AppUpdateDialog` (antique-gold TV dialog with default-focused "Update Now", release notes, progress bar, cancel, and retry states), and full wiring in `AppContainer`, `SettingsViewModel` ("Check for Updates"), and `MainActivity` (launch check + global dialog overlay).
> - **Verified:** `./gradlew testDebugUnitTest assembleDebug --no-daemon` succeeded (`BUILD SUCCESSFUL`), with `AppUpdaterTest` (3/3), `StreamFilterTest`, and `VideoPlayerViewModelTest` all passing.
1. Add REQUEST_INSTALL_PACKAGES permission and configure a FileProvider in AndroidManifest.xml and res/xml/file_paths.xml.
2. Create an AppUpdater service using OkHttp (with followRedirects(true) and followSslRedirects(true) enabled so GitHub's /releases/latest/download/ 302 redirects to objects.githubusercontent.com resolve cleanly) that fetches UPDATE_MANIFEST_URL on app launch and when triggered from Settings.
   - Example UPDATE_MANIFEST_URL: https://github.com/<user>/matinee-releases/releases/latest/download/version.json
   - Expected JSON format:
   {
     "versionCode": 2,
     "versionName": "1.1.0",
     "apkUrl": "https://github.com/<user>/matinee-releases/releases/latest/download/matinee.apk",
     "releaseNotes": "Faster Easynews search and improved subtitle support."
   }
3. If remote.versionCode > BuildConfig.VERSION_CODE, display a clean, high-contrast TV dialog:
   - Title: "Update Available (v1.1.0)"
   - Body: Release notes + "Press OK to Update"
   - Buttons: "Update Now" (default focused) and "Later".
4. When "Update Now" is clicked:
   - Download the .apk to context.externalCacheDir while showing a download progress bar (following HTTPS redirects cleanly).
   - Once complete, launch the standard Android package installer intent (ACTION_VIEW with application/vnd.android.package-archive and FLAG_GRANT_READ_URI_PERMISSION) using FileProvider, handling both API 25 and API 30 cleanly.

---

## Phase 6: Final Polish & Verification [COMPLETED]

> **Phase 6 Completed & Verified:**
> - **Audited & Polished:** Added `-keep class com.matinee.tv.data.updater.UpdateManifest { *; }` to `app/proguard-rules.pro` for R8-safe `version.json` parsing, updated `TmdbRepository.search()` so network failures/timeouts surface `"Search failed. Check your connection and try again."` instead of a false `"No Matches Found"` state, added `bottom = 36.dp` overscan padding to `MyListScreen` and `BrowseScreen` grids, verified `48.dp` horizontal overscan and `AppContainer` credential/auth-header redaction, wired optional release signing (`keystore.properties` / env vars) in `app/build.gradle.kts`, hardened `.gitignore` (ignoring `local.properties`, `keystore.properties`, `*.jks`, `.kotlin/`, and APKs), added `local.properties.example`, `keystore.properties.example`, `version.json`, and `README.md`, and initialized the Git repository (`main`).
> - **Verified:** `JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home ./gradlew testDebugUnitTest assembleDebug assembleRelease --no-daemon` succeeded (`BUILD SUCCESSFUL`), all 13 unit tests passed, and `app/build/outputs/apk/release/matinee.apk` contains only `arm64-v8a` and `armeabi-v7a` native libraries.
1. Verify the project compiles cleanly with ./gradlew assembleDebug and ./gradlew assembleRelease with minSdk = 25 and the ARM-only abiFilters enabled.
2. Audit all screens for D-pad focus traps, overscan safety margins (5% padding around screen edges), credential and OAuth token redaction in logs, and graceful handling of empty search results or network timeouts.
3. Provide a brief README.md with:
   - Where to place the free TMDB API key, Trakt.tv Client ID / Client Secret, optional MDBList API key (`MDBLIST_API_KEY`), `LETTERBOXD_PROFILE_URL=https://boxd.it/16UQT`, and GitHub Releases UPDATE_MANIFEST_URL in local.properties.
   - Exact steps to test on an Android TV emulator (API 30 ARM64) in Android Studio on macOS.
   - Instructions for publishing a new release via GitHub CLI (`gh release create`) by bumping versionCode and attaching matinee.apk and version.json.