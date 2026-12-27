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
podcasts & audiobooks catalog, Jam, Wrapped, and synced
lyrics (no lyrics data source in the current backend, so none is faked).
Cross-device playback is covered by MuZik's own Bridge below.

---

## 🌉 MuZik Bridge — Cross-Play to Laptop & Other Devices (v1.3)

MuZik Bridge lets a laptop, tablet or TV browser **control** playback on
your phone and **take over** playback ("Play on this device"), with zero
infrastructure: no server to pay for, no account, and nothing to install
on the other device. The phone hosts a small web player on your Wi-Fi.

### How to use it

1. Connect phone and laptop to the **same Wi-Fi** (or turn on the phone's
   hotspot and join it from the laptop).
2. In MuZik, open **Profile → MuZik Bridge** (or Sage Tools → MuZik
   Bridge in Now Playing) and turn **Bridge on**.
3. On the laptop, scan the **QR code** with the camera, or open the shown
   address (e.g. `http://192.168.1.5:8765`) and type the **6-digit PIN**.
   It is **http, not https** — type it exactly as shown. If the Bridge
   screen lists alternate addresses, try those too.
4. Compare the **verification code** on both screens and tap **Approve**
   on the phone. The web player opens — artwork, seek, transport, shuffle,
   repeat, volume, like, speed and Up Next queue, live from your phone.
5. Tap **Play on this device** in the browser to hand playback to the
   laptop at the exact position; the phone becomes the remote. **Bring
   back to phone** (browser, Now Playing banner, Bridge screen) returns
   it. Only one device ever plays at a time.
6. Turn Bridge **off** when you are done. Disconnect any device instantly
   from the Bridge screen.

### Security model (read this)

Bridge was designed against a real threat: someone else on the same Wi-Fi
sniffing traffic, replaying requests, or reusing a screenshot of your QR.

- **One-time QR/PIN.** Each code contains a single-use secret, expires in
  **60 seconds**, is invalidated by one pairing attempt, and auto-rotates
  with a countdown. A screenshot of an old QR is useless. PIN attempts are
  rate-limited with lockout. Never share a screenshot of a live code.
- **Phone approval + verification code.** Pairing completes only when you
  approve on the phone after comparing the code on both screens. The code
  is derived from the encrypted key exchange, so a man-in-the-middle
  produces mismatched codes — if they differ, deny it.
- **Encrypted session.** Phone and browser run an ephemeral ECDH (P-256)
  key exchange and derive an AES-256-GCM session key. Every API payload —
  state, commands, queue, likes, heartbeats — is encrypted with
  replay-proof counters; plaintext API calls are rejected. Keys live only
  in memory, sessions expire after 12 hours or when Bridge turns off, and
  each device can be revoked from the phone.
  - Why not WebCrypto/HTTPS? `crypto.subtle` requires a secure context and
    `http://<LAN-IP>` is not one in Chrome, and a self-signed certificate
    means scary browser warnings on every device. The served page instead
    embeds a small, test-vector-verified pure-JS implementation of the
    same primitives. No external scripts are loaded.
- **Audio bytes — the honest exception.** A browser `<audio>` element
  cannot decrypt, so when the laptop plays, the audio stream itself
  travels as plain HTTP on your Wi-Fi, gated by a short-lived (5-minute),
  single-track, session-and-IP-bound token issued over the encrypted
  channel. A LAN sniffer could capture that one track's audio; they cannot
  control playback or see your library. Your Wi-Fi password is part of
  the lock — Bridge is for networks you trust.
- **Hardening.** Private-LAN addresses only, Bridge off by default, no
  filesystem exposure (audio is served by song id from the queue/library
  only, with Range support), strict input validation, security headers,
  and secrets are never logged or left in URLs after pairing.

### Troubleshooting

- **Page won't load:** both devices must be on the same Wi-Fi network
  name (SSID). Guest networks and "AP/client isolation" in router settings
  block device-to-device traffic — disable isolation or use the phone
  hotspot. No laptop firewall change is needed: the laptop is the client.
  Quick check from the laptop: `ping <phone-address>` — if ping times out,
  the network is blocking device-to-device traffic, not the app.
- **v1.4.1 connectivity fix:** Bridge now only ever shows Wi-Fi/hotspot
  addresses (never a mobile-data/carrier address, which no laptop can
  reach), listens on all local addresses, lists alternates plus a
  listening diagnostic on the Bridge screen, and says plainly when only
  mobile data is available.
- **Code expired:** codes live 60 seconds by design. Scan the fresh QR or
  type the current PIN.
- **Browser asks for a tap before audio:** autoplay policy. Press play
  once in the web player after handing off.
- **Wi-Fi changed mid-session:** the Bridge address changes with it.
  Re-scan the new QR code shown on the phone.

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

## v1.4 — Sequential playback + production cleanup (2026-12-27)

- **Songs play in sequence.** Shuffle is off by default everywhere; tapping
  track 3 of a list plays track 4 next, then 5, in visible order. Shuffle
  only turns on from an explicit shuffle button (icon shows the state), and
  repeat is off by default so playback stops at the end of the list.
- **Cleaner player.** Sage Insight no longer sits on the Now Playing screen;
  it's inside Sage Tools.
- **Watch official video** (Sage Tools): opens the song's official video in
  YouTube and pauses MuZik. Background video stays Living Canvas / supplied
  canvas loops — MuZik never hides third-party video.
- **Real product cleanup.** Demo songs, fake artists, stock artwork and mock
  recommendations are gone. Mixes are built from your real listening
  (Heavy Rotation, Recently Played, Liked Songs). Empty library shows an
  honest empty state. App label is MuZik; Profile shows developer credit.
- **Store-safe build flag** for a future Play launch without unlicensed
  catalog streaming: `./gradlew bundleRelease -PmuzikStoreSafe=true`.
  See `docs/LAUNCH.md` for the full checklist and launch paths.
