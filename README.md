# 🎵 Great Sage Audio (MuZik)

An advanced, enterprise-grade, AI-powered music player application for Android, built using **Kotlin**, **Jetpack Compose**, and **Clean MVVM Architecture**. The application seamlessly integrates high-performance local library indexing, a custom parallel JioSaavn API backend for full-length online streaming, Firebase-backed real-time multi-device synchronization, custom Digital Signal Processing (DSP) audio effects, and context-aware mood recommendations driven by the **Google Gemini API** ("Great Sage" Oracle).


---

## 🎧 Spotify-Style Experience (MuZik UI Overhaul)

The app now uses a Spotify-style layout and flow while keeping every original
MuZik/Great Sage feature. Branding stays MuZik — no Spotify logo, catalog, or
account integration.

**New Spotify-style UI & features**
- Dark-first design system (near-black surfaces, green accent, rounded artwork,
  48dp touch targets, accessibility labels). Light / Dark / Midnight themes are
  still selectable in Profile → Theme; Dark is the first-run default.
- Bottom navigation: **Home · Search · Your Library · Create**, with a
  mini-player docked above it (artwork, like, play/pause, next, progress;
  swipe on the song info for next/previous; tap to expand).
- **Home:** greeting + profile, All/Music/Mixes filter chips, recently-played
  2-column grid with Liked Songs pinned, "Made for you" Great Sage (Gemini)
  mood mixes + Discover Weekly / Release Radar, "Jump back in", "Your top
  mixes" per artist, your playlists, and recommended songs.
- **Search:** Spotify-style search field, persisted recent searches, colorful
  "Browse all" category tiles that run real JioSaavn searches, Top result card,
  and All / Songs / Artists / Albums result filters with loading and
  empty states.
- **Your Library:** Playlists / Artists / Albums / Downloaded filter chips,
  in-library search, Recents/Alphabetical sorting, list/grid toggle, pinned
  Liked Songs, and full playlist CRUD (create, rename, delete, add/remove
  songs) persisted on-device — including online tracks, stored as snapshots.
- **Playlist / Liked Songs pages:** gradient header, large artwork,
  download/share/options, shuffle + green play button, add-songs row.
- **Artist & Album pages:** follow/unfollow artists (persisted), Popular
  tracks, album collections. Album metadata now comes from both the device
  library (MediaStore) and JioSaavn results.
- **Now Playing:** large artwork with swipe-to-skip scoped to the artwork
  (seek/volume/buttons are never hijacked), add-to-Liked-Songs, seek bar with
  times, shuffle / previous / play / next / repeat (off · all · one), share,
  sleep timer, equalizer, playback speed (0.5x–2x), volume, download state,
  "About the artist" with Follow, Credits card, and an **Up Next queue**
  (add to queue from any song menu; reorder, remove, clear, tap to play).
  The original vinyl turntable and arc-carousel visuals remain available via
  the album icon in Now Playing.
- **Song context menus everywhere:** Play, Add to queue, Add to playlist,
  Add/Remove Liked Songs, Download/Remove download, Share, Go to artist,
  Go to album, Remove from this playlist.
- **Profile / Settings:** account & Firebase cloud sync, theme, equalizer,
  sleep timer, voice assistant, Great Sage analyzer, listening stats.

**Everything original is preserved:** JioSaavn streaming/search, local device
library, Firebase auth/sync, Gemini Great Sage mood recommendations + analyzer,
voice commands/search, equalizer/DSP, sleep timer, downloads, favorites,
shuffle/repeat/volume, crossfade, dynamic notch pill, habit tracking,
notification service, keyboard shortcuts, `.env` secrets handling, and the
GitHub Actions APK workflow.

**Not included (needs Spotify's own service):** Spotify catalog/account,
podcasts & audiobooks catalog, Spotify Connect, Jam, Wrapped, and synced
lyrics (no lyrics data source in the current backend, so none is faked).

---

## 🚀 Architectural Overview & Engineering Highlights

```mermaid
graph TD
    UI[Jetpack Compose UI Layer] -->|Observes UI State| VM[MusicPlayerViewModel]
    VM -->|Dispatches Commands| RP[Repository / Managers]
    RP -->|Resolves Streams| OS[OnlineMusicService JioSaavn API]
    RP -->|Controls Playback| PM[MusicPlayerManager MediaPlayer]
    RP -->|Tracks Analytics| HT[UserHabitTracker]
    RP -->|Persists State| FB[Firebase Realtime Database]
```

### 1. High-Performance Full-Length Streaming & CDN Bypass
- **JioSaavn API Integration**: Replaced limited third-party backends with a robust JioSaavn integration (`search.getResults` and `song.generateAuthToken`). Resolves 320kbps full-length high-fidelity streams.
- **Smart Query Routing**: Expands search queries dynamically. When searching for a track, the app triggers parallel asynchronous requests (`async-await` coroutines) for:
  - The direct query (`$query`)
  - A `$query remix` variation
  - A `$query reverb` variation
  - A `$query lofi` variation
- **Encrypted Content Resolution**: Employs a custom URI scheme `jiosaavn://[encrypted_media_url]`. Before playback, the player asynchronously decrypts the media URL to acquire a fresh temporary CDN auth token on a background thread (`Dispatchers.IO`).
- **CDN Header Injection**: Injects custom network headers (specifically `Referer: https://www.jiosaavn.com/` and realistic `User-Agent`) to prevent CDN-level `403 Forbidden` access restrictions on the `saavncdn.com` servers.

### 2. UI/UX Virtualization & Performance Tuning
- **LazyColumn Virtualization**: Re-engineered the search results list to use Jetpack Compose `LazyColumn` and key-based items instead of legacy nested vertical containers. This reduces composition overhead, preventing frame drops during scrolling.
- **Dynamic Scroll Animations**: Employs item-level Compose graphics layers to dynamically calculate scaling and transparency offsets relative to the viewport height during active scroll gestures.
- **Active State Highlighting**: Tracks play status globally and highlights active online and local tracks dynamically inside scroll lists.

### 3. Advanced Digital Signal Processing (DSP)
- Implements a hardware-ready DSP control suite, leveraging Android's audio effects framework:
  - **Bass Boost**: High-efficiency low-frequency resonance amplification.
  - **Treble Clarity**: High-frequency band focus.
  - **Vocal Presence**: Mid-range frequency normalization.
  - **Spatial Reverb**: 3D environmental acoustics modeling.

### 4. Enterprise Obfuscation & Security Hardening
- **ProGuard & R8 Compiler Optimization**: Configured `isMinifyEnabled = true` and `isShrinkResources = true` in the Gradle release profile. This completely obfuscates source-code logic, class names, and signatures into unreadable form.
- **Rule Sanitization**: Added precise proguard directives protecting OkHttp networking, `org.json` reflection utilities, and serializable data classes (`Song`) against reflection-based runtime failures.
- **Runtime Secrets Injection**: Separates credentials completely from codebase. The build system pulls configurations directly from local `.env` variables or GitHub Actions Secrets, completely avoiding hardcoded credentials.

---

## 🛠️ Tech Stack & Dependencies

- **Framework**: Modern Android SDK 36 (targetSdk) with Kotlin Compose Compiler.
- **Asynchronous Flow**: Kotlin Coroutines & Flows (StateFlow, SharedFlow) for reactive UI state.
- **Networking**: OkHttp3 for REST requests and content streaming.
- **Database / Cloud Sync**: Firebase Auth & Firebase Realtime Database for cross-device favorites and active state sync.
- **Image Loading**: Coil AsyncImage for responsive album art rendering.

---

## ⚙️ Development Setup & Local Build

### Prerequisites
- Android Studio Jellyfish+ or Koala
- JDK 17 (set as Gradle JDK in Android Studio Settings)
- Android SDK Platform 34+

### Local Run Steps

1. **Clone the Repository**:
   ```bash
   git clone https://github.com/Trnnt/music-player-android.git
   cd music-player-android
   ```

2. **Configure Local Environment**:
   Create a `.env` file in the project root:
   ```env
   GEMINI_API_KEY=your_gemini_key
   FIREBASE_PROJECT_ID=your_firebase_id
   FIREBASE_API_KEY=your_firebase_key
   FIREBASE_APPLICATION_ID=your_firebase_app_id
   FIREBASE_DATABASE_URL=your_firebase_rtdb_url
   ```

3. **Assemble Debug Build**:
   To test compilation and run on local devices:
   ```bash
   ./gradlew assembleDebug
   ```

4. **Obfuscated Release Build**:
   To build the final, secure, production-ready release APK:
   ```bash
   ./gradlew assembleRelease
   ```

---

## 🤖 CI/CD Workflow Automation (GitHub Actions)

The repository implements a secure build-on-push workflow (`.github/workflows/build-apk.yml`) triggered on updates to `main`:
1. Installs JDK 17 and setups Android SDK environment.
2. Resolves dependencies utilizing GitHub Cache to minimize execution duration.
3. Obfuscates the release build using the R8 optimizer and signs it using environment-injected keystores.
4. Generates a signed, production-ready APK and uploads it to GitHub Releases with a unique commit-SHA tag.

## v1.1 — Professional overhaul (2026-12-27)

- **Fixed the messy Now Playing screen**: fully opaque full-screen surface (no Home
  bleed-through), slim professional seek/volume sliders (no tall Material thumb or
  giant green volume bar), clean header showing where playback started from.
- **New ways to play**: swipe artwork for next/previous, double-tap artwork sides
  for -10s/+10s, A-B loop, Play Next + Smart Queue, previous restarts the track
  when you're more than 3s in.
- **Continue Listening** on Home with real resume positions (persisted), plus
  Quick Picks and live Trending Online sections.
- **Online player**: buffering indicator, honest error state with Retry/Skip
  (a failed stream never silently plays a different song), limited auto-skip,
  stream quality selector (96/160/320 kbps) in Profile settings.
- **Smart background player**: MediaSession for lock-screen/headset/Bluetooth
  controls, real artwork in the notification, audio-focus ducking for short
  prompts, pause-and-resume for calls, pause on headphone unplug, keeps playing
  when the app is swiped away.
