# MuZik — Product Direction

MuZik (Great Sage Audio) is a personal Android music player. This document is
the product compass: how MuZik differs from the big players, what we build
next, and how reference material gets analysed before it influences the app.
Maintained by Muse as project lead, directed by Nishant.

## The landscape (research, Dec 2026)

Catalog size no longer differentiates music players — every major service has
essentially every song. What actually separates them:

| Player | Real differentiator | Weakness MuZik can exploit |
| --- | --- | --- |
| Spotify | Discovery & personalization (Daylist, Blend, Jam, AI DJ, Connect), Canvas looping videos | Cluttered UI, features gated by region/plan (Canvas unavailable in India, artist-upload only), algorithm feels generic |
| Apple Music | Lossless/spatial audio, clean album-first UI, synced lyrics & karaoke | Closed ecosystem, discovery weaker, little personality |
| YouTube Music | Video catalog — remixes, live versions, covers | Messy library, ads, inconsistent audio quality |

Lesson: **identity, motion, and how the player feels** are the battleground —
not the catalog. A small player wins by being personal and opinionated.

## MuZik's differentiation pillars

1. **Living Canvas background** — Now Playing is alive: a real per-track
   canvas video loops behind the controls when a track has one; when it
   doesn't (the common case today), the artwork itself moves — blurred,
   slow Ken Burns pan/zoom, with a color glow that pulses with the music.
   Unlike Spotify Canvas, it works for every track, in every region, with no
   artist upload required. (v1.2)
2. **Great Sage intelligence** — the mood engine (Gemini + habit tracking),
   voice commands, and **Sage Insight**: honest notes computed from your real
   listening history ("you usually play this in the evening", "Chill is your
   most-played mood"). No fake AI text — if there's no data, it says so. (v1.2)
3. **Pro playback controls** — gesture playback (swipe tracks, double-tap
   ±10s), A-B loop, speed control, smart queue with Play Next, Continue
   Listening with resume positions, stream-quality choice, equalizer/DSP.
   Things the big players bury or don't offer at all.
4. **Clean, hidden-tools UI** — the player shows only artwork, title, seek,
   transport, and one **Sage Tools** button. Everything else lives in a
   labelled bottom sheet. Professional first, powerful second. (v1.2)
5. **MuZik visual identity** — vinyl and arc-carousel player visuals, themes,
   dynamic notch pill. Ours, not a clone: Spotify-style layout familiarity
   without Spotify branding or assets.
6. **MuZik Bridge cross-play** — the phone is the hub, every screen is a
   player. LAN-first web player hosted by the phone itself: one-time
   expiring QR/PIN pairing, phone approval with verification code,
   ECDH + AES-256-GCM encrypted session, remote control and full playback
   handoff to any browser. No server, no account, no install — and unlike
   Spotify Connect it works with the catalog/sources MuZik already has.
   Audio bytes are the documented exception (browser players cannot
   decrypt; short-lived single-track tokens gate the stream). (v1.3)

## Roadmap

**Now (shipped)**
- v1.1: opaque professional Now Playing, gesture playback, A-B loop, Play
  Next, Continue Listening, online buffering/error handling + quality
  setting, MediaSession/lock-screen controls, smart audio focus.
- v1.2: Sage Tools sheet (secondary controls hidden), Living Canvas
  background (video-ready + living artwork), Sage Insight, this document.
  Artist/album pages rebuilt after the first user reference: full-bleed
  Living hero, Popular ranked list, Albums collection, All songs, full
  online collection fetch per artist, Artists section pinned in search.
- v1.3: MuZik Bridge Phase 1 + handoff — secure LAN cross-play (pillar 6).
  Security was a user requirement, not an afterthought: one-time 60s
  QR/PIN, approval + verification code, encrypted API session, revocable
  devices. Phase 2 candidates: multi-device queue-sync polish, attach-
  your-own canvas. Phase 3: anywhere bridge via existing Firebase sync
  (different networks), LAN-first remaining the default.

**Next (candidates, in rough priority order)**
- Per-track canvas sources: let the user attach a short video/GIF to any
  track (gallery picker), stored locally — "your Canvas, your rules".
- Synced lyrics view (Apple-style) where a lyrics source is available.
- Sage DJ: a one-tap session that sequences the queue by mood + day-part
  habits and explains each pick with Sage Insight lines.
- Home that changes by time of day (Daylist-style, but computed on-device
  from habits, no account needed).
- Listening stats page (top tracks/moods/day-parts) from habit data.

**Later / explore**
- Blend-style shared playlists, listening together (needs backend).
- Lossless/local-file focus: folder library, gapless local playback.
- Wear OS / Android Auto surfaces.

## Reference analysis

Nishant sends references (screenshots, videos, apps, links). Each one gets
analysed here before anything is built from it — we adopt ideas, never copy
assets, branding, or exact layouts.

### Template (copy per reference)

```
### Reference: <name / source / date>
- What it is: <app/screen/feature, link or screenshot description>
- Layout: <structure, hierarchy, spacing, what's above the fold>
- Motion: <animations, transitions, gestures, timing feel>
- Feature: <what it does for the listener>
- Why it works: <the underlying principle, not the surface>
- Adopt: <what MuZik should take, adapted to our identity>
- Adapt: <what needs changing to fit MuZik / our data / our stack>
- Reject: <what we deliberately won't do, and why>
- Effort / risk: <S/M/L, dependencies, performance or licensing concerns>
- Decision: <build now / roadmap / skip — and resulting version>
```

### References analysed

### Reference: Apple Music / Spotify / YouTube Music artist pages (ZAYN comparison, 2026-12-27)
- What it is: Side-by-side artist pages — full-bleed hero artist photo with
  gradient, big artist name, follow/subscribe + shuffle/play, "Popular/Top
  songs" ranked list, latest-release card (Apple), tabs (YouTube Music).
  Nishant: selecting a singer/album should show that artist's full
  collection; searching an artist's name should show all their songs; an
  artist list should exist.
- Layout: Hero photo dominates the top third; name overlaid bottom-left;
  actions directly under; ranked songs; albums as cards; everything else
  below the fold.
- Motion: Static hero in all three; Spotify adds Canvas only in the player.
- Feature: One page = the artist's whole world: play, follow, top tracks,
  discography.
- Why it works: The artist feels like a place, not a filter result; the
  ranked list answers "where do I start?" instantly.
- Adopt: Full-bleed hero + gradient, big name, Follow + shuffle + big play,
  Popular ranked list, Albums collection row, All songs list, album page
  with the same hero treatment, Artists section at the top of search with
  exact-name match pinned first.
- Adapt: Hero gets MuZik's slow Living motion instead of a static photo;
  subtitle shows real counts only (songs/albums in MuZik) plus a Sage mood
  tag when habit data actually knows the tracks; full collection is fetched
  online per artist (featuring/collab credits included) and cached for the
  session, merged with local library songs.
- Reject: Monthly-listener/follower counts and play counts (we have no real
  source — no fake numbers), Concerts/Shop/Merch tabs (can't fulfil),
  subscribe/bell mechanics.
- Effort / risk: M. Online fetch depends on catalog search quality; matching
  is ranked exact → collaborator → partial to avoid wrong-artist pollution.
- Decision: Build now — shipped in v1.2.

## Working agreements

- Every release: push to `main`, GitHub Actions builds the APK, APK delivered
  in chat. No Android Studio needed.
- No fake functionality: every button works, every insight line is computed
  from real data, empty states are honest.
- Visual bar: no overlapping text, no bleed-through, slim professional
  controls, readable at a glance. On-device screenshot from Nishant is the
  final visual proof for each release.
- Existing features are preserved unless Nishant says otherwise.

## v1.4 — Sequential playback, clean player, production cleanup (2026-12-27)

From Nishant's on-device v1.2 screenshot feedback:
- Sage Insight removed from the Now Playing surface; it lives only inside
  Sage Tools. Player ends cleanly.
- Sequential playback fixed. Root causes: context queue wrapped around
  (last track -> earlier tracks), a stale Up Next queue from a previous list
  hijacked "next" after direct plays, and repeat-all was the default.
  Now: shuffle OFF by default everywhere, next/prev/auto-advance follow the
  visible list order exactly (track 3 -> track 4), shuffle only via explicit
  shuffle controls with obvious icon state, repeat off by default, direct
  play clears stale queue.
- Singer video background: no licensed per-song video source exists and
  hidden/background YouTube video breaks YouTube rules, so MuZik ships the
  compliant maximum — Living Canvas + supplied canvasVideoUrl loops, plus
  "Watch official video" in Sage Tools (opens YouTube visibly, pauses MuZik).
  A real licensed canvas catalog needs label deals + artist pipeline;
  see docs/LAUNCH.md.
- Production cleanup: demo songs/fake artists/stock artwork removed, mock
  recommendations replaced with real habit-based mixes, borrowed product
  names removed from UI and code (ui/player), app label "MuZik", developer
  credit + version in Profile, store-safe build flag, docs/LAUNCH.md with
  the honest public-launch blocker (unlicensed catalog) and safe paths.

## v1.6 — Bridge Anywhere (2026-12-31)

Bridge gains a second mode next to Same Wi-Fi (LAN): **Anywhere**. The
phone and the laptop browser meet on a public MQTT relay (secure
WebSocket, QoS 1, no retained messages; EMQX public broker first, HiveMQ
as fallback), so cross-play works on different networks — the original
home-Wi-Fi failure that LAN mode could not fix. One Bridge mode runs at a
time; both are off by default.

Same security model as LAN, adapted to a relay the user does not control:
one-time QR/link or 6-digit code (5-minute life, single use, auto-rotates),
ephemeral ECDH P-256, phone approval after comparing the verification
code on both screens, then every command/state payload is AES-256-GCM
encrypted with counter nonces and replay protection. The relay only ever
carries ciphertext for the session; keys live only in memory, sessions
expire after 12 hours, and the phone can revoke instantly. Pairing-only
messages (hello/approval and the short-lived code locator) are plaintext
by necessity — anyone who learns the 6-digit code inside its 5 minutes
can *ask* to pair, which is exactly why approval is the lock.

Honest limits:
- Play-on-this-device works for **online songs only**: the phone resolves
  the direct stream URL and sends it inside the encrypted state.
  Downloaded/local songs stay on the phone (the laptop is told
  `local_only`, and if playback auto-advances to a local track while the
  laptop owns it, playback comes back to the phone instead of going
  silent). LAN mode remains the way to play local files on the laptop.
- A public relay is best-effort infrastructure: if both brokers are down
  or a network blocks WebSockets, Anywhere reconnects with backoff but
  cannot pair until one is reachable. The relay can see connection
  timing/size metadata, never content.
- The web player is a static page served from the repo
  (`bridge-web/index.html` via CDN); the pairing secrets ride in the URL
  fragment and are never sent to that host.

## Phase 3 — Identity + polish (v1.7, no redesign)

Current UI/layout/colors kept by owner decision. Polish within it:
- Artist hero: explicit 46sp line height for the 2-line name (was
  overlapping), taller hero, Follow/play row clears the hero bottom.
- Floating song popup sits below the real status-bar height + 16dp
  (was a fixed 48dp that overlapped tall status bars/cutouts).
- First-run onboarding: 4 skippable pages shown once (what MuZik is,
  Bridge Anywhere, gestures/Sage Tools, opt-in permissions).
- Differentiators surfaced: Bridge Anywhere card on Home with live
  status, "Bridge Anywhere & LAN" in Profile, Living Canvas mode
  picker in Profile (also still in Sage Tools), Sage Tools tile
  relabelled "Bridge Anywhere". No Sage Insight card on the player
  surface (it stays inside Sage Tools only).
- Trending online now shows an empty state with Retry instead of
  silently disappearing when the fetch fails.
- Feature audit: removed 5 unreachable duplicate/demo component
  files (~1,800 lines: old BottomNav/MiniPlayer/NowPlaying/SongList
  and the SkiperThemeToggles playground). All working features kept.

## Phase 4 — Launch pack (v1.8, 2026-12-31)
Package/applicationId renamed to com.nishantkumar.muzik (installs as
new app). Permanent upload keystore generated (CN=Nishant Kumar), secrets in
GitHub Actions only, never in repo. RECORD_AUDIO removed; READ_EXTERNAL_STORAGE
capped at API 32. Privacy policy bridge-web/privacy.html; Play listing +
data-safety + key-exposure mitigation in docs/PLAY_LISTING.md; CI workflow
with signing + unit tests in docs/WORKFLOW-build-apk.yml (user paste).
