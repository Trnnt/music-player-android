# MuZik — Launch Readiness

Developer: **Nishant Kumar**. App: MuZik (Great Sage Audio).

## The honest blocker first

MuZik's online mode streams a third-party catalog (via JioSaavn endpoints)
and can download those tracks. MuZik has **no licence** for that catalog.
Publishing that build publicly on Google Play risks:

- rejection under Play's intellectual-property / deceptive-behaviour policies,
- takedown complaints from rights holders,
- legal exposure for unlicensed distribution/streaming.

No amount of UI polish changes this. The launch paths below are ordered by
what is actually safe.

## Launch paths

### 1. Now: personal + closed testing (safe today)
- Keep shipping signed APKs from GitHub Actions (current flow).
- Google Play **closed testing** track with invited testers is the lowest-risk
  way to get real-device feedback through Play infrastructure. Even there,
  keep the tester list small and known; closed testing is not a licence.
- Direct APK sharing with friends is fine.

### 2. Public launch: store-safe mode (built into v1.4)
A compile-time flag removes the unlicensed parts:

```
./gradlew bundleRelease -PmuzikStoreSafe=true
```

With `STORE_SAFE_MODE` on:
- online catalog search returns nothing (no third-party streaming),
- downloads of online tracks are disabled,
- everything else stays: local library player, playlists, Liked Songs,
  equalizer/DSP, Living Canvas, Sage Tools, MuZik Bridge cross-play,
  habit mixes, voice commands.

That is a legitimate, launchable product: a local music player with
phone-to-laptop cross-play nobody else ships for free. Online features can
return publicly only with a licensed catalog deal.

### 3. Public launch with streaming (needs a licence)
Requires a licensing agreement with labels/catalog aggregators, reporting,
and DRM/territory rules. That is a business project, not a code change.

## Required before any Play submission

1. **applicationId change.** Current id `com.aistudio.greatsageaudio.knqzwp`
   contains a third-party tool's name and a random suffix. Change to e.g.
   `com.nishantkumar.muzik` **before** first Play upload (it can never change
   after). Trade-off: existing installs won't update in place; users reinstall
   once. Firebase config (`google-services.json`) must be regenerated for the
   new id if Firebase stays.
2. **Upload keystore.** Generate once, back it up offline, never commit it:
   ```
   keytool -genkeypair -v -keystore muzik-upload.jks -alias upload \
     -keyalg RSA -keysize 2048 -validity 10000
   ```
   CI already reads `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`,
   `KEY_ALIAS` from environment/secrets. Store those as GitHub Actions
   secrets; keep the `.jks` file out of the repo (`.gitignore` it).
   Enrol in Play App Signing so Google holds the app signing key.
3. **AAB, not APK.** Play requires an Android App Bundle:
   `./gradlew bundleRelease -PmuzikStoreSafe=true`
   → `app/build/outputs/bundle/release/app-release.aab`.
   The GitHub workflow currently builds/releases the APK; add a
   `bundleRelease` step (workflow file edit) when ready — the APK flow stays
   for direct installs.
4. **Play Console account** ($25 one-time), developer name shown publicly.
5. **Privacy policy URL** (required): what data is collected (account email if
   Firebase auth is used, listening habits stored on-device, Bridge LAN
   sessions), what is not sold/shared, contact email.
6. **Data safety form**: declare Firebase auth/database data, on-device habit
   data (not collected if it never leaves the device), no ads, no tracking.
7. **Permissions rationale**: audio/media library (local songs), notifications
   (playback controls), microphone (voice commands, only on tap), network +
   Wi-Fi state (Bridge + online mode), foreground service (playback/Bridge).
   Remove any permission the store build doesn't use.
8. **Store listing**: icon (512×512), feature graphic, phone screenshots
   (Home, Now Playing, Bridge QR + laptop player, artist page), short/full
   description with no other product's name or claims, content rating
   questionnaire, target-audience declaration.
9. **Pre-launch checks**: fresh-install test on a real device, empty-library
   first run, Bridge pairing phone+laptop, offline behaviour, R8 release
   build smoke test (minify is on — test the exact AAB via internal track).

## What v1.4 already did for launch readiness

- Removed all demo/fake content: sample songs, fake artists, stock artwork,
  mock "AI" recommendations (now real habit-based mixes), borrowed product
  names in UI and code (`ui/spotify` → `ui/player`).
- App label is "MuZik"; profile credits the developer and shows the version.
- Sequential playback by default (shuffle only when explicitly toggled).
- Sage Insight removed from the player surface (kept inside Sage Tools).
- "Watch official video" opens the official video visibly in YouTube;
  no hidden/background third-party video.
- Store-safe build flag (above).

## Video background — what a real source requires

MuZik supports per-track looping background video (`Song.canvasVideoUrl`)
for videos the user or artist supplies. A licensed per-song video catalog
(like the big players' canvas programs) requires label deals and an
artist-upload pipeline; there is no free legal API for it. Scraping or
hiding YouTube video would break YouTube's terms and Play policy, so MuZik
does the compliant maximum: Living Canvas artwork motion for every track,
real canvas video when supplied, and the official-video action.

## Floating song popup — overlay permission note

The optional "Floating song popup" (Profile settings, off by default) uses
`SYSTEM_ALERT_WINDOW` ("Display over other apps") to show a brief song-change
pill over other apps. This permission is Play-sensitive: before a public
submission, declare the use case in Play Console (user-enabled now-playing
indicator), keep it optional and off by default, and be ready to show the
toggle + permission flow in review. If review risk is a concern, the
store-safe build can drop the permission and feature; the song-change
notification remains as the fallback.
