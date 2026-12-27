# SageDock — wavy floating taskbar with MuZik inside

A brand-new, minimalist, modern floating taskbar for Windows, written in
**native Rust** (Win32 + Direct2D/DirectWrite). No Electron, no Tauri, no
WebView. MuZik (Great Sage Audio) lives inside the bar: mini controls in the
dock, an expanding mini-player flyout, and a floating song-change popup.

## Performance design (hard requirement: minimum RAM / CPU / GPU)

- **Event-driven only.** SageDock renders on demand — hover wave animation,
  clock minute change, window/app state change — then stops rendering
  completely. No polling loops, no spinning threads.
- Wave animation runs at 60 fps **only while the mouse moves over the dock**,
  with spring physics, then the timer is killed and the app is fully idle.
- Window changes come from documented shell hooks / WinEvent hooks
  (out-of-context), not polling.
- Audio uses Windows' built-in MCI — no audio engine bundled.
- Release profile: `opt-level=z`, LTO, `panic=abort`, stripped.
- **Budgets:** idle RAM < 30 MB, idle CPU ~0%, GPU ~0 when not animating,
  single portable `.exe` (a few hundred KB to ~1 MB).

## Features (MVP)

- Floating glass pill dock, bottom-center, always-on-top, DPI-aware,
  dark glass + sage emerald accent, soft shadow.
- **Wavy magnification:** icons near the cursor rise and grow with Gaussian
  falloff, neighbors lift less, smooth springs, hover labels.
- Pinned apps (Explorer, Edge/Chrome, VS Code, Notepad when present) +
  running apps with indicator dots and **real app icons**. Click launches or
  focuses; click again minimizes. Right-click: pin/unpin, close window.
- Start button opens Windows Start, Search opens Windows Search, clock opens
  the calendar/notifications flyout.
- Auto-hide to a thin emerald glow line; mouse to the bottom edge reveals it.
- **MuZik module:** icon with equalizer dots while playing, prev/play/next +
  song title in the bar, click expands the mini-player flyout (seek, volume,
  like, open songs). Local audio files with sequential queue (mp3/m4a/aac/
  wav/wma via Windows MCI; flac/ogg depend on installed codecs).
- Floating song-change popup, top-right, ~3 seconds.
- `Ctrl+Alt+P` play/pause from anywhere, `Ctrl+Alt+D` show dock.
- Config in `%APPDATA%\SageDock\config.txt`; tray icon for settings/quit.

Phase 2: online streaming + Bridge pairing with the phone app, window
previews on hover, search launcher, themes/settings panel, drag reorder,
widgets, multi-monitor polish, custom exe icon, code signing.

## Is it safe? How to undo everything

**SageDock never removes, deletes, or replaces your Windows taskbar.**
It is a floating overlay that sits above the desktop. It does not modify
system files, needs **no admin rights**, installs **no drivers**, and does
**no DLL injection or hooking into other apps** (only documented
WinEvent/shell APIs).

- **Windows taskbar auto-hide is OFF by default.** If you turn it on in
  SageDock's right-click menu, it uses the standard Windows auto-hide
  setting, and SageDock **restores your previous setting automatically when
  it quits cleanly**. You can also undo it yourself anytime:
  Settings → Personalization → Taskbar → Taskbar behaviors →
  uncheck "Automatically hide the taskbar".
- The only registry write is the **opt-in** "Start with Windows" Run value,
  removable from the same menu.
- Config lives only in `%APPDATA%\SageDock`. Nothing else is written.
- **Uninstall = quit SageDock, delete `sagedock.exe`, delete the
  `%APPDATA%\SageDock` folder.** Your desktop returns to exactly normal.
- If SageDock crashes or is closed, the desktop returns to normal.
  Single-instance guard prevents duplicates. Quit is always available via
  right-click on the dock or the tray icon.
- The exe is not code-signed yet, so Windows SmartScreen may warn on first
  run: click **More info → Run anyway**. (Code signing is a Phase 2 item.)

## Run it

Download `sagedock.exe` from the GitHub Actions artifact / release and
double-click it. No installer, no setup. Right-click the dock for settings.

Build from source (Windows): `cargo build --release` in this folder.
CI builds it on `windows-latest` via `.github/workflows/build-sagedock.yml`.

## Controls

| Action | Result |
|---|---|
| Hover dock | Wave magnification + labels |
| Click app | Launch / focus / minimize |
| Right-click app | Pin/unpin, close window |
| Click MuZik ♪ | Mini-player flyout |
| Right-click dock / tray | Settings, quit (restores taskbar) |
| Ctrl+Alt+P | Play/pause anywhere |
| Ctrl+Alt+D | Show dock |
| Mouse to bottom edge | Reveal auto-hidden dock |

## If double-clicking does nothing

SageDock writes a diagnostic log to `%APPDATA%\SageDock\log.txt` on every
start (press Win+R, type `%APPDATA%\SageDock`, Enter). If the dock does not
appear, check in this order:

1. **It may already be running.** SageDock is single-instance; launching it
   again now unhides the dock and shows a "SageDock is running" flyout.
   Also check the system tray (bottom-right, ^ arrow).
2. **Mark-of-the-Web:** files downloaded from the internet can be blocked.
   Right-click `sagedock.exe` → Properties → if an **Unblock** checkbox is
   shown at the bottom, tick it → OK. Then double-click again.
3. **SmartScreen / Smart App Control:** unsigned exe. SmartScreen:
   More info → Run anyway. If Windows Security silently blocked it, open
   Windows Security → App & browser control / Protection history and allow
   SageDock there. Smart App Control (some Windows 11 PCs) can block
   unsigned apps with no Run-anyway option; the protection-history entry
   will say so.
4. **Reset settings:** right-click dock → "Reset SageDock settings", or run
   `sagedock.exe --reset`.
5. Still nothing: send the `log.txt` file — it records exactly where
   startup stopped, including any error codes.
