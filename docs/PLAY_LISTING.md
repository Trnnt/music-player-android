# MuZik — Google Play Listing Draft (Phase 4)

Developer: Nishant Kumar. Package: `com.nishantkumar.muzik` (from v1.8).
Privacy policy URL (after push):
`https://rawcdn.githack.com/Trnnt/music-player-android/main/bridge-web/privacy.html`
(prefer GitHub Pages later for a stable pretty URL).

## Honest launch path (read first)
- **Closed testing** with the full build: invited testers only, small known
  list. This removes install warnings for testers (Play-distributed) but is
  NOT a licence for the unlicensed online catalog.
- **Public production**: only the store-safe build
  (`./gradlew bundleRelease -PmuzikStoreSafe=true`) — local library player +
  Bridge, no third-party catalog streaming/downloads.
- Never submit the full-catalog build to public production.

## Listing copy (no fake claims)
**Title:** MuZik — Great Sage Audio
**Short description (80 chars):**
`Local music player with phone-to-laptop cross-play, gestures & smart queue.`

**Full description:**
MuZik is a fast, lightweight music player built by an independent developer.

• Your library, in sequence — songs play in order; shuffle only when you ask.
• MuZik Bridge — control playback from your laptop browser and hand the music
  over to it, on the same Wi-Fi or from any network, with one-time-code pairing,
  phone approval, and end-to-end encryption. No account, no extra install.
• Gesture player — swipe artwork for next/previous, double-tap to seek ±10s,
  A-B loop for practice, playback speed, sleep timer, equalizer.
• Sage Tools — queue, quality, Living Canvas background, and player tools in
  one labelled sheet, not cluttering the player.
• Continue Listening — pick up exactly where you left off.
• Optional floating song popup, off by default.
• Tiny install (~3 MB), no ads.

## Play Console steps (user, one time)
1. Create developer account: play.google.com/console — **$25 one-time**,
   identity verification with government ID.
2. Create app "MuZik — Great Sage Audio", package `com.nishantkumar.muzik`.
3. Upload the **AAB** from CI (`bundleRelease` output) to **Closed testing**
   track; add tester emails / Google Group; share the opt-in link.
4. Complete: privacy policy URL (above), data safety form (below), content
   rating questionnaire, target audience, app category Music & Audio.
5. Store-safe build only for any production/public track.

## Data safety answers (truthful)
- Data collected: none by the developer's own servers. No accounts, no ads,
  no analytics SDK.
- Data shared: only when user uses online features — search/playback requests
  to the catalog provider; optional Gemini mood summary; optional Firebase
  sync if configured. Bridge Anywhere relay sees encrypted messages + metadata.
- Data encrypted in transit: yes (HTTPS/WSS; Bridge additionally E2E encrypted).
- Users can request deletion: uninstall deletes local data; no server account.

## Permission justifications (review notes)
- `SYSTEM_ALERT_WINDOW`: optional floating song-change popup, off by default,
  user enables in Profile and grants via system settings; dismissible, ~3s.
  If Play rejects, ship store-safe build with popup removed/disabled.
- `READ_MEDIA_AUDIO`: core function — play the user's on-device music library.
- `FOREGROUND_SERVICE_MEDIA_PLAYBACK`: background playback + notification.
- `RECORD_AUDIO`: **removed in v1.8** (voice uses system recognizer).

## Client API key exposure (Gemini/Firebase)
Keys baked into an APK can be extracted — treat them as public identifiers:
- Gemini key: restrict in Google Cloud Console (Android app restriction with
  package `com.nishantkumar.muzik` + signing SHA-256, API restriction to
  Generative Language only, quota caps + budget alert). Long term: proxy via a
  small server; app already falls back to on-device mixes with no key.
- Firebase API key is an identifier, not a secret; security must come from
  Firebase rules + auth. Verify rules are not public read/write before launch.
