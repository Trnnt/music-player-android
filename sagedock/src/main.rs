// SageDock — a wavy floating taskbar for Windows with MuZik built in.
// Native Rust + Win32 + Direct2D/DirectWrite. No WebView, no Electron.
// Event-driven: renders only on state change / hover-wave animation, then
// stops completely. Idle CPU/GPU ~0, target idle RAM < 30 MB.
//
// SAFETY: SageDock is a floating overlay. It never removes, deletes or
// replaces the Windows taskbar and never modifies system files. Windows
// taskbar auto-hide is opt-in (off by default), uses the documented
// SHAppBarMessage setting, and is restored on clean exit if we set it.
// No admin rights, no drivers, no DLL injection. The only registry write
// is the opt-in autostart Run value. Config lives in %APPDATA%\SageDock.
#![windows_subsystem = "windows"]

use std::cell::{Cell, RefCell};
use std::collections::{HashMap, VecDeque};
use std::ffi::c_void;
use std::path::{Path, PathBuf};

use windows::core::{w, BOOL, PCWSTR, PWSTR};
use windows::Win32::Foundation::*;
use windows::Win32::Graphics::Direct2D::Common::*;
use windows::Win32::Graphics::Direct2D::*;
use windows::Win32::Graphics::DirectWrite::*;
use windows::Win32::Graphics::Dxgi::Common::*;
use windows::Win32::Graphics::Gdi::*;
use windows::Win32::Media::Multimedia::mciSendStringW;
use windows::Win32::Storage::FileSystem::FILE_ATTRIBUTE_NORMAL;
use windows::Win32::System::Com::{CoInitializeEx, COINIT_APARTMENTTHREADED};
use windows::Win32::System::LibraryLoader::GetModuleHandleW;
use windows::Win32::System::Registry::*;
use windows::Win32::System::Threading::*;
use windows::Win32::System::SystemInformation::GetLocalTime;
use windows::Win32::UI::Accessibility::{SetWinEventHook, HWINEVENTHOOK};
use windows::Win32::UI::Controls::Dialogs::{GetOpenFileNameW, OPENFILENAMEW, OFN_ALLOWMULTISELECT, OFN_EXPLORER, OFN_FILEMUSTEXIST};
use windows::Win32::UI::HiDpi::{GetDpiForWindow, SetProcessDpiAwarenessContext, DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2};
use windows::Win32::UI::Input::KeyboardAndMouse::*;
use windows::Win32::UI::Shell::*;
use windows::Win32::UI::WindowsAndMessaging::*;

const WM_TRAY: u32 = WM_APP + 1;
const WM_SHOW_DOCK: u32 = WM_APP + 2; // second launch -> unhide + welcome
const WM_MOUSELEAVE: u32 = 0x02A3;
const TIMER_WAVE: usize = 1;
const TIMER_CLOCK: usize = 2;
const TIMER_HIDE: usize = 3;
const TIMER_POPUP: usize = 4;
const TIMER_PLAY: usize = 5;
const HOTKEY_PLAY: i32 = 1;
const HOTKEY_DOCK: i32 = 2;

const EMERALD: (f32, f32, f32) = (0.20, 0.90, 0.70);

fn wide(s: &str) -> Vec<u16> { s.encode_utf16().chain(std::iter::once(0)).collect() }
fn from_wide(v: &[u16]) -> String {
    let end = v.iter().position(|&c| c == 0).unwrap_or(v.len());
    String::from_utf16_lossy(&v[..end])
}
fn color(r: f32, g: f32, b: f32, a: f32) -> D2D1_COLOR_F { D2D1_COLOR_F { r, g, b, a } }
fn rect(x: f32, y: f32, w: f32, h: f32) -> D2D_RECT_F {
    D2D_RECT_F { left: x, top: y, right: x + w, bottom: y + h }
}

// ---------------- Diagnostics log ----------------
// %APPDATA%\SageDock\log.txt — startup milestones + errors, so a silent
// failure can be diagnosed from the user's machine. Never panics.
fn log_path() -> PathBuf {
    let base = std::env::var("APPDATA").unwrap_or_else(|_| ".".into());
    PathBuf::from(base).join("SageDock").join("log.txt")
}
fn log(msg: &str) {
    use std::io::Write;
    let path = log_path();
    if let Some(dir) = path.parent() { let _ = std::fs::create_dir_all(dir); }
    // cap size: start fresh past ~256 KB
    if std::fs::metadata(&path).map(|m| m.len()).unwrap_or(0) > 256 * 1024 {
        let _ = std::fs::remove_file(&path);
    }
    if let Ok(mut f) = std::fs::OpenOptions::new().create(true).append(true).open(&path) {
        let t = unsafe { GetLocalTime() };
        let _ = writeln!(f, "[{:04}-{:02}-{:02} {:02}:{:02}:{:02}] {}",
            t.wYear, t.wMonth, t.wDay, t.wHour, t.wMinute, t.wSecond, msg);
    }
}
fn fatal(msg: &str) -> ! {
    log(&format!("FATAL: {msg}"));
    unsafe {
        let text = wide(&format!("SageDock could not start:\n\n{msg}\n\nDetails were written to:\n{}",
            log_path().display()));
        MessageBoxW(None, PCWSTR(text.as_ptr()), w!("SageDock"), MB_OK | MB_ICONERROR);
    }
    std::process::exit(1);
}

// ---------------- Config ----------------
#[derive(Clone)]
struct Config {
    pinned: Vec<String>,
    auto_hide: bool,
    win_taskbar_autohide: bool,
    autostart: bool,
    scale: f32,
    volume: u32, // 0..1000 MCI
    liked: Vec<String>,
}
impl Default for Config {
    fn default() -> Self {
        Self { pinned: default_pins(), auto_hide: false, win_taskbar_autohide: false,
               autostart: false, scale: 1.0, volume: 800, liked: Vec::new() }
    }
}
fn appdata_dir() -> PathBuf {
    let base = std::env::var("APPDATA").unwrap_or_else(|_| ".".into());
    PathBuf::from(base).join("SageDock")
}
fn config_path() -> PathBuf { appdata_dir().join("config.txt") }
fn default_pins() -> Vec<String> {
    let windir = std::env::var("WINDIR").unwrap_or_else(|_| r"C:\Windows".into());
    let pf = std::env::var("ProgramFiles").unwrap_or_else(|_| r"C:\Program Files".into());
    let pf86 = std::env::var("ProgramFiles(x86)").unwrap_or_else(|_| r"C:\Program Files (x86)".into());
    let local = std::env::var("LOCALAPPDATA").unwrap_or_default();
    let cands = [
        format!(r"{windir}\explorer.exe"),
        format!(r"{pf86}\Microsoft\Edge\Application\msedge.exe"),
        format!(r"{pf}\Google\Chrome\Application\chrome.exe"),
        format!(r"{pf86}\Google\Chrome\Application\chrome.exe"),
        format!(r"{local}\Programs\Microsoft VS Code\Code.exe"),
        format!(r"{windir}\System32\notepad.exe"),
    ];
    let mut out: Vec<String> = Vec::new();
    for c in cands { if Path::new(&c).exists() && !out.contains(&c) { out.push(c); } }
    out
}
impl Config {
    fn load() -> Self {
        let mut cfg = Config::default();
        if let Ok(text) = std::fs::read_to_string(config_path()) {
            let mut pins = Vec::new();
            for line in text.lines() {
                if let Some((k, v)) = line.split_once('=') {
                    match k.trim() {
                        "pin" => pins.push(v.trim().to_string()),
                        "auto_hide" => cfg.auto_hide = v.trim() == "1",
                        "win_taskbar_autohide" => cfg.win_taskbar_autohide = v.trim() == "1",
                        "autostart" => cfg.autostart = v.trim() == "1",
                        "scale" => cfg.scale = v.trim().parse().unwrap_or(1.0),
                        "volume" => cfg.volume = v.trim().parse().unwrap_or(800),
                        "liked" => cfg.liked.push(v.trim().to_string()),
                        _ => {}
                    }
                }
            }
            if !pins.is_empty() { cfg.pinned = pins; }
        }
        cfg
    }
    fn save(&self) {
        let dir = appdata_dir();
        let _ = std::fs::create_dir_all(&dir);
        let mut s = String::new();
        for p in &self.pinned { s += &format!("pin={p}\n"); }
        s += &format!("auto_hide={}\nwin_taskbar_autohide={}\nautostart={}\nscale={}\nvolume={}\n",
            self.auto_hide as u8, self.win_taskbar_autohide as u8, self.autostart as u8, self.scale, self.volume);
        for l in &self.liked { s += &format!("liked={l}\n"); }
        let _ = std::fs::write(config_path(), s);
    }
}

// ---------------- App state ----------------
#[derive(Clone, PartialEq)]
enum Kind { Start, Search, App, Muzik, Prev, PlayPause, Next, Clock }
#[derive(Clone)]
struct Item {
    kind: Kind,
    label: String,
    exe: String,          // for App
    hwnd: Option<isize>,  // running window
    cx: f32, cy: f32, size: f32, // current animated geometry (window coords)
    base_cx: f32,
    scale: f32, vel: f32, // spring state
}
struct RunningApp { exe: String, hwnd: isize, title: String }

struct Player {
    queue: Vec<PathBuf>,
    index: usize,
    playing: bool,
    loaded: bool,
    title: String,
}
impl Player {
    fn new() -> Self { Self { queue: Vec::new(), index: 0, playing: false, loaded: false, title: String::new() } }
}

struct App {
    cfg: Config,
    dock: HWND,
    flyout: HWND,
    popup: HWND,
    items: Vec<Item>,
    running: Vec<RunningApp>,
    icons: HashMap<String, isize>, // exe -> HICON (bounded, freed on exit)
    mouse_x: f32,
    hovering: bool,
    hidden: bool,        // auto-hidden to glow line
    hide_anim: f32,      // 0 shown .. 1 hidden
    flyout_open: bool,
    player: Player,
    d2d: Option<ID2D1Factory>,
    dwrite: Option<IDWriteFactory>,
    win_taskbar_prev_state: Option<isize>,
    eq_phase: u32,
    dock_w: i32,
    dock_h: i32,
    scale: f32, // dpi * cfg.scale
}
thread_local! {
    static APP: RefCell<Option<App>> = const { RefCell::new(None) };
    // SHELLHOOK message id lives outside APP so wnd_proc can check it
    // without borrowing APP (borrowing there was the v0.1.1 crash).
    static SHELL_HOOK_MSG: Cell<u32> = const { Cell::new(0) };
    static PENDING: RefCell<VecDeque<Pending>> = const { RefCell::new(VecDeque::new()) };
    static DRAINING: Cell<bool> = const { Cell::new(false) };
}

// REENTRANCY (the v0.1.1 startup crash): Win32 calls made while APP is
// borrowed — SetWindowPos/ShowWindow (position_dock), TrackPopupMenu,
// GetOpenFileNameW, SetForegroundWindow — synchronously dispatch messages
// to our own wnd_proc, or pump the message queue in a modal loop. The old
// with_app used borrow_mut() unconditionally, so the nested wnd_proc call
// panicked with "RefCell already borrowed" before the dock ever appeared.
//
// Fix: with_app uses try_borrow_mut and never panics. When wnd_proc (or the
// WinEvent hook) is re-entered while APP is busy, meaningful events are
// queued as Pending and executed by drain_pending() the moment the outer
// borrow is released; purely synchronous window notifications
// (WM_WINDOWPOSCHANGING, WM_SHOWWINDOW, WM_ACTIVATE, mouse, timers —
// timers are periodic and refire) go to DefWindowProc / are dropped.
#[derive(PartialEq)]
enum Pending {
    Command(usize),          // WM_COMMAND (e.g. menu pick during TrackPopupMenu)
    Unhide { welcome: bool },// WM_SHOW_DOCK / tray left-click
    Refresh,                 // SHELLHOOK / foreground-change hook
    Hotkey(i32),
    Quit,                    // WM_DESTROY
}
fn app_busy() -> bool {
    APP.with(|a| a.try_borrow().is_err())
}
fn queue_pending(p: Pending) {
    PENDING.with(|q| {
        let mut q = q.borrow_mut();
        if p == Pending::Refresh && q.contains(&Pending::Refresh) { return; }
        if q.len() < 64 { q.push_back(p); }
    });
}
fn with_app<R>(f: impl FnOnce(&mut App) -> R) -> Option<R> {
    let result = APP.with(|a| match a.try_borrow_mut() {
        Ok(mut guard) => guard.as_mut().map(f),
        Err(_) => {
            static LOGGED: std::sync::atomic::AtomicBool =
                std::sync::atomic::AtomicBool::new(false);
            if !LOGGED.swap(true, std::sync::atomic::Ordering::Relaxed) {
                log("reentrant with_app call skipped (event queued instead)");
            }
            None
        }
    });
    drain_pending();
    result
}
fn drain_pending() {
    if DRAINING.with(|d| d.replace(true)) { return; }
    loop {
        let next = PENDING.with(|q| q.borrow_mut().pop_front());
        let Some(p) = next else { break };
        with_app(|a| match p {
            Pending::Command(cmd) => handle_command(a, cmd),
            Pending::Unhide { welcome } => {
                a.hidden = false; a.hide_anim = 0.0;
                position_dock(a); draw_dock(a);
                if welcome { show_welcome(a); }
            }
            Pending::Refresh => refresh_running(a),
            Pending::Hotkey(id) => match id {
                HOTKEY_PLAY => player_toggle(a),
                HOTKEY_DOCK => { a.hidden = false; a.hide_anim = 0.0; position_dock(a); draw_dock(a); }
                _ => {}
            },
            Pending::Quit => quit(a),
        });
    }
    DRAINING.with(|d| d.set(false));
}

// ---------------- Rendering (Direct2D into layered window) ----------------
struct Canvas {
    dc: HDC,
    bmp: HBITMAP,
    old: HGDIOBJ,
    bits: *mut u32,
    w: i32,
    h: i32,
    rt: ID2D1DCRenderTarget,
}
impl Canvas {
    fn new(app: &App, w: i32, h: i32) -> Option<Canvas> {
        unsafe {
            let screen = GetDC(None);
            let dc = CreateCompatibleDC(Some(screen));
            let mut bmi = BITMAPINFO::default();
            bmi.bmiHeader.biSize = std::mem::size_of::<BITMAPINFOHEADER>() as u32;
            bmi.bmiHeader.biWidth = w;
            bmi.bmiHeader.biHeight = -h;
            bmi.bmiHeader.biPlanes = 1;
            bmi.bmiHeader.biBitCount = 32;
            bmi.bmiHeader.biCompression = BI_RGB.0;
            let mut bits: *mut c_void = std::ptr::null_mut();
            let bmp = CreateDIBSection(Some(dc), &bmi, DIB_RGB_COLORS, &mut bits, None, 0).ok()?;
            let old = SelectObject(dc, bmp.into());
            ReleaseDC(None, screen);
            let props = D2D1_RENDER_TARGET_PROPERTIES {
                r#type: D2D1_RENDER_TARGET_TYPE_DEFAULT,
                pixelFormat: D2D1_PIXEL_FORMAT { format: DXGI_FORMAT_B8G8R8A8_UNORM, alphaMode: D2D1_ALPHA_MODE_PREMULTIPLIED },
                dpiX: 96.0, dpiY: 96.0,
                usage: D2D1_RENDER_TARGET_USAGE_NONE,
                minLevel: D2D1_FEATURE_LEVEL_DEFAULT,
            };
            let rt = app.d2d.as_ref()?.CreateDCRenderTarget(&props).ok()?;
            rt.BindDC(dc, &RECT { left: 0, top: 0, right: w, bottom: h }).ok()?;
            Some(Canvas { dc, bmp, old, bits: bits as *mut u32, w, h, rt })
        }
    }
    fn brush(&self, c: D2D1_COLOR_F) -> ID2D1SolidColorBrush {
        unsafe { self.rt.CreateSolidColorBrush(&c, None).unwrap() }
    }
    fn rrect(&self, r: D2D_RECT_F, rad: f32, c: D2D1_COLOR_F) {
        unsafe { self.rt.FillRoundedRectangle(&D2D1_ROUNDED_RECT { rect: r, radiusX: rad, radiusY: rad }, &self.brush(c)); }
    }
    fn rrect_stroke(&self, r: D2D_RECT_F, rad: f32, c: D2D1_COLOR_F, width: f32) {
        unsafe { self.rt.DrawRoundedRectangle(&D2D1_ROUNDED_RECT { rect: r, radiusX: rad, radiusY: rad }, &self.brush(c), width, None); }
    }
    fn circle(&self, cx: f32, cy: f32, rad: f32, c: D2D1_COLOR_F) {
        unsafe { self.rt.FillEllipse(&D2D1_ELLIPSE { point: windows_numerics::Vector2 { X: cx, Y: cy }, radiusX: rad, radiusY: rad }, &self.brush(c)); }
    }
    fn text(&self, app: &App, s: &str, r: D2D_RECT_F, size: f32, c: D2D1_COLOR_F, bold: bool, center: bool) {
        unsafe {
            let Some(dw) = &app.dwrite else { return };
            let weight = if bold { DWRITE_FONT_WEIGHT_SEMI_BOLD } else { DWRITE_FONT_WEIGHT_NORMAL };
            if let Ok(fmt) = dw.CreateTextFormat(w!("Segoe UI"), None, weight,
                DWRITE_FONT_STYLE_NORMAL, DWRITE_FONT_STRETCH_NORMAL, size, w!("en-us")) {
                let _ = fmt.SetTextAlignment(if center { DWRITE_TEXT_ALIGNMENT_CENTER } else { DWRITE_TEXT_ALIGNMENT_LEADING });
                let _ = fmt.SetParagraphAlignment(DWRITE_PARAGRAPH_ALIGNMENT_CENTER);
                let _ = fmt.SetWordWrapping(DWRITE_WORD_WRAPPING_NO_WRAP);
                let ws: Vec<u16> = s.encode_utf16().collect();
                self.rt.DrawText(&ws, &fmt, &r, &self.brush(c),
                    D2D1_DRAW_TEXT_OPTIONS_CLIP, DWRITE_MEASURING_MODE_NATURAL);
            }
        }
    }
    fn icon(&self, hicon: isize, x: i32, y: i32, size: i32) {
        unsafe {
            let _ = DrawIconEx(self.dc, x, y, HICON(hicon as *mut c_void), size, size, 0, None, DI_NORMAL);
            // Alpha fix: GDI icon drawing can zero alpha; restore where RGB drawn.
            if !self.bits.is_null() {
                for yy in y.max(0)..(y + size).min(self.h) {
                    for xx in x.max(0)..(x + size).min(self.w) {
                        let p = self.bits.add((yy * self.w + xx) as usize);
                        let v = *p;
                        if v & 0x00FF_FFFF != 0 && v & 0xFF00_0000 == 0 { *p = v | 0xFF00_0000; }
                    }
                }
            }
        }
    }
    fn present(&self, hwnd: HWND, x: i32, y: i32) {
        unsafe {
            let blend = BLENDFUNCTION { BlendOp: AC_SRC_OVER as u8, BlendFlags: 0,
                SourceConstantAlpha: 255, AlphaFormat: AC_SRC_ALPHA as u8 };
            let ok = UpdateLayeredWindow(hwnd, None, Some(&POINT { x, y }),
                Some(&SIZE { cx: self.w, cy: self.h }), Some(self.dc),
                Some(&POINT { x: 0, y: 0 }), COLORREF(0), Some(&blend), ULW_ALPHA);
            static LOGGED: std::sync::atomic::AtomicBool = std::sync::atomic::AtomicBool::new(false);
            if !LOGGED.swap(true, std::sync::atomic::Ordering::Relaxed) {
                log(&format!("first UpdateLayeredWindow: ok={} err={:?} at ({x},{y}) {}x{}",
                    ok.is_ok(), GetLastError(), self.w, self.h));
            }
        }
    }
}
impl Drop for Canvas {
    fn drop(&mut self) {
        unsafe { SelectObject(self.dc, self.old); let _ = DeleteObject(self.bmp.into()); let _ = DeleteDC(self.dc); }
    }
}

fn icon_for(app: &mut App, exe: &str) -> isize {
    if let Some(&h) = app.icons.get(exe) { return h; }
    if app.icons.len() > 64 { return 0; } // bounded cache
    unsafe {
        let mut info = SHFILEINFOW::default();
        let path = wide(exe);
        let r = SHGetFileInfoW(PCWSTR(path.as_ptr()), FILE_ATTRIBUTE_NORMAL,
            Some(&mut info), std::mem::size_of::<SHFILEINFOW>() as u32,
            SHGFI_ICON | SHGFI_LARGEICON);
        let h = if r != 0 { info.hIcon.0 as isize } else { 0 };
        app.icons.insert(exe.to_string(), h);
        h
    }
}

// ---------------- Dock layout & draw ----------------
const BASE_ICON: f32 = 46.0;
const GAP: f32 = 10.0;
const PAD: f32 = 14.0;
const PILL_H: f32 = 68.0;
const HEADROOM: f32 = 54.0; // wave rise + label

fn rebuild_items(app: &mut App) {
    let mut items = vec![
        Item { kind: Kind::Start, label: "Start".into(), exe: String::new(), hwnd: None, cx: 0.0, cy: 0.0, size: BASE_ICON, base_cx: 0.0, scale: 1.0, vel: 0.0 },
        Item { kind: Kind::Search, label: "Search".into(), exe: String::new(), hwnd: None, cx: 0.0, cy: 0.0, size: BASE_ICON, base_cx: 0.0, scale: 1.0, vel: 0.0 },
    ];
    let mut seen: Vec<String> = Vec::new();
    for pin in app.cfg.pinned.clone() {
        let run = app.running.iter().find(|r| r.exe.eq_ignore_ascii_case(&pin));
        items.push(Item { kind: Kind::App, label: app_label(&pin), exe: pin.clone(),
            hwnd: run.map(|r| r.hwnd), cx: 0.0, cy: 0.0, size: BASE_ICON, base_cx: 0.0, scale: 1.0, vel: 0.0 });
        seen.push(pin.to_lowercase());
    }
    for r in &app.running {
        if seen.contains(&r.exe.to_lowercase()) { continue; }
        seen.push(r.exe.to_lowercase());
        items.push(Item { kind: Kind::App, label: app_label(&r.exe), exe: r.exe.clone(),
            hwnd: Some(r.hwnd), cx: 0.0, cy: 0.0, size: BASE_ICON, base_cx: 0.0, scale: 1.0, vel: 0.0 });
        if items.len() > 16 { break; }
    }
    items.push(Item { kind: Kind::Muzik, label: "MuZik".into(), exe: String::new(), hwnd: None, cx: 0.0, cy: 0.0, size: BASE_ICON, base_cx: 0.0, scale: 1.0, vel: 0.0 });
    if app.player.loaded {
        for (k, l) in [(Kind::Prev, "Previous"), (Kind::PlayPause, "Play/Pause"), (Kind::Next, "Next")] {
            items.push(Item { kind: k, label: l.into(), exe: String::new(), hwnd: None, cx: 0.0, cy: 0.0, size: 34.0, base_cx: 0.0, scale: 1.0, vel: 0.0 });
        }
    }
    items.push(Item { kind: Kind::Clock, label: "Calendar".into(), exe: String::new(), hwnd: None, cx: 0.0, cy: 0.0, size: 64.0, base_cx: 0.0, scale: 1.0, vel: 0.0 });
    // preserve spring state by index where possible
    for (i, it) in items.iter_mut().enumerate() {
        if let Some(old) = app.items.get(i) { it.scale = old.scale; it.vel = old.vel; }
    }
    app.items = items;
    layout(app);
}
fn app_label(exe: &str) -> String {
    let stem = Path::new(exe).file_stem().map(|s| s.to_string_lossy().to_string()).unwrap_or_else(|| exe.into());
    match stem.to_lowercase().as_str() {
        "explorer" => "File Explorer".into(),
        "msedge" => "Edge".into(),
        "chrome" => "Chrome".into(),
        "code" => "VS Code".into(),
        _ => stem,
    }
}
fn layout(app: &mut App) {
    let s = app.scale;
    let mut x = PAD * s;
    for it in app.items.iter_mut() {
        let w = it.size * s;
        it.base_cx = x + w / 2.0;
        x += w + GAP * s;
    }
    app.dock_w = (x - GAP * s + PAD * s) as i32;
    app.dock_h = ((HEADROOM + PILL_H + 10.0) * s) as i32;
    position_dock(app);
}
fn monitor_rect(hwnd: HWND) -> (RECT, RECT) {
    unsafe {
        let mon = MonitorFromWindow(hwnd, MONITOR_DEFAULTTOPRIMARY);
        let mut mi = MONITORINFO { cbSize: std::mem::size_of::<MONITORINFO>() as u32, ..Default::default() };
        let _ = GetMonitorInfoW(mon, &mut mi);
        (mi.rcMonitor, mi.rcWork)
    }
}
fn dock_origin(app: &App) -> (i32, i32) {
    let (mon, work) = monitor_rect(app.dock);
    let x = mon.left + (mon.right - mon.left - app.dock_w) / 2;
    // Sit above the Windows taskbar (work area) unless user opted into
    // Windows-taskbar auto-hide, in which case hug the screen bottom.
    let bottom = if app.cfg.win_taskbar_autohide { mon.bottom } else { work.bottom };
    // Keep the top ~14px of the pill (with the emerald glow line) visible
    // above the taskbar so the reveal strip can actually be hovered.
    // (Previously the whole pill slid below the work area = invisible dock.)
    let max_offset = (app.dock_h as f32 - (HEADROOM + 6.0) * app.scale).max(0.0);
    let hidden_offset = (app.hide_anim * max_offset) as i32;
    (x, bottom - app.dock_h - (8.0 * app.scale) as i32 + hidden_offset)
}
fn position_dock(app: &App) {
    let (x, y) = dock_origin(app);
    unsafe {
        let _ = SetWindowPos(app.dock, Some(HWND_TOPMOST), x, y, app.dock_w, app.dock_h,
            SWP_NOACTIVATE | SWP_SHOWWINDOW);
        let _ = ShowWindow(app.dock, SW_SHOWNOACTIVATE);
    }
}

fn draw_dock_fallback(app: &mut App) {
    // Direct2D unavailable: draw a plainly visible pill with raw pixels so
    // the dock is never a silent transparent window.
    let (ox, oy) = dock_origin(app);
    unsafe {
        let screen = GetDC(None);
        let dc = CreateCompatibleDC(Some(screen));
        let mut bmi = BITMAPINFO::default();
        bmi.bmiHeader.biSize = std::mem::size_of::<BITMAPINFOHEADER>() as u32;
        bmi.bmiHeader.biWidth = app.dock_w;
        bmi.bmiHeader.biHeight = -app.dock_h;
        bmi.bmiHeader.biPlanes = 1;
        bmi.bmiHeader.biBitCount = 32;
        bmi.bmiHeader.biCompression = BI_RGB.0;
        let mut bits: *mut c_void = std::ptr::null_mut();
        if let Ok(bmp) = CreateDIBSection(Some(dc), &bmi, DIB_RGB_COLORS, &mut bits, None, 0) {
            let old = SelectObject(dc, bmp.into());
            let px = bits as *mut u32;
            let s = app.scale;
            let top = (HEADROOM * s) as i32;
            for yy in 0..app.dock_h {
                for xx in 0..app.dock_w {
                    let in_pill = yy >= top && yy < app.dock_h - (10.0 * s) as i32
                        && xx > 4 && xx < app.dock_w - 4;
                    *px.add((yy * app.dock_w + xx) as usize) = if in_pill {
                        0xE61A2233 // opaque dark navy (BGRA premultiplied-ish)
                    } else { 0 };
                }
            }
            let blend = BLENDFUNCTION { BlendOp: AC_SRC_OVER as u8, BlendFlags: 0,
                SourceConstantAlpha: 255, AlphaFormat: AC_SRC_ALPHA as u8 };
            let _ = UpdateLayeredWindow(app.dock, None, Some(&POINT { x: ox, y: oy }),
                Some(&SIZE { cx: app.dock_w, cy: app.dock_h }), Some(dc),
                Some(&POINT { x: 0, y: 0 }), COLORREF(0), Some(&blend), ULW_ALPHA);
            SelectObject(dc, old);
            let _ = DeleteObject(bmp.into());
        }
        let _ = DeleteDC(dc);
        ReleaseDC(None, screen);
    }
}

fn draw_dock(app: &mut App) {
    let (ox, oy) = dock_origin(app);
    let Some(cv) = Canvas::new(app, app.dock_w, app.dock_h) else {
        static LOGGED: std::sync::atomic::AtomicBool = std::sync::atomic::AtomicBool::new(false);
        if !LOGGED.swap(true, std::sync::atomic::Ordering::Relaxed) {
            log(&format!("Canvas::new FAILED (d2d={} dwrite={}) - using GDI fallback pill",
                app.d2d.is_some(), app.dwrite.is_some()));
        }
        draw_dock_fallback(app);
        return;
    };
    let s = app.scale;
    unsafe {
        cv.rt.BeginDraw();
        cv.rt.Clear(Some(&color(0.0, 0.0, 0.0, 0.0)));
    }
    let pill_y = HEADROOM * s;
    let pill = rect(2.0 * s, pill_y, app.dock_w as f32 - 4.0 * s, PILL_H * s);
    // shadow + glass
    cv.rrect(rect(pill.left, pill.top + 6.0 * s, pill.right - pill.left, pill.bottom - pill.top), 24.0 * s, color(0.0, 0.0, 0.0, 0.35));
    cv.rrect(pill, 24.0 * s, color(0.07, 0.09, 0.14, 0.88));
    cv.rrect_stroke(pill, 24.0 * s, color(1.0, 1.0, 1.0, 0.14), 1.0);
    // emerald glow line (visible when auto-hidden)
    cv.rrect(rect(app.dock_w as f32 / 2.0 - 40.0 * s, pill.bottom - 3.0 * s, 80.0 * s, 3.0 * s),
        1.5 * s, color(EMERALD.0, EMERALD.1, EMERALD.2, 0.9));

    let base_cy = pill_y + PILL_H * s / 2.0;
    let mut hovered: Option<(String, f32, f32)> = None;
    // compute animated geometry (wave)
    let mouse = app.mouse_x;
    for it in app.items.iter_mut() {
        let target = if app.hovering && !app.hidden {
            let d = (mouse - it.base_cx) / (95.0 * s);
            1.0 + 0.55 * (-d * d).exp()
        } else { 1.0 };
        // spring toward target
        let k = 0.35; let damp = 0.72;
        it.vel = (it.vel + (target - it.scale) * k) * damp;
        it.scale += it.vel;
        if (target - it.scale).abs() < 0.001 && it.vel.abs() < 0.001 { it.scale = target; it.vel = 0.0; }
        it.cx = it.base_cx;
        it.cy = base_cy - (it.scale - 1.0) * 26.0 * s;
        if app.hovering && (mouse - it.base_cx).abs() < it.size * s / 2.0 {
            hovered = Some((it.label.clone(), it.cx, it.cy - it.size * it.scale * s / 2.0));
        }
    }
    let items = app.items.clone();
    for it in &items {
        let size = it.size * it.scale * s;
        let x = it.cx - size / 2.0;
        let y = it.cy - size / 2.0;
        match it.kind {
            Kind::Start => {
                cv.rrect(rect(x, y, size, size), 12.0 * s, color(0.16, 0.35, 0.75, 0.95));
                cv.text(app, "⊞", rect(x, y, size, size), size * 0.55, color(1.0, 1.0, 1.0, 1.0), true, true);
            }
            Kind::Search => {
                cv.rrect(rect(x, y, size, size), 12.0 * s, color(1.0, 1.0, 1.0, 0.10));
                cv.text(app, "⌕", rect(x, y, size, size), size * 0.6, color(0.9, 0.94, 1.0, 1.0), false, true);
            }
            Kind::App => {
                cv.rrect(rect(x, y, size, size), 12.0 * s, color(1.0, 1.0, 1.0, 0.07));
            }
            Kind::Muzik => {
                cv.rrect(rect(x, y, size, size), 12.0 * s, color(0.05, 0.22, 0.18, 0.98));
                cv.rrect_stroke(rect(x, y, size, size), 12.0 * s, color(EMERALD.0, EMERALD.1, EMERALD.2, 0.95), 1.6);
                cv.text(app, "♪", rect(x, y, size, size), size * 0.58, color(EMERALD.0, EMERALD.1, EMERALD.2, 1.0), true, true);
                if app.player.playing {
                    // equalizer dots
                    for i in 0..3 {
                        let h = 4.0 + ((app.eq_phase as usize + i * 2) % 5) as f32 * 2.2;
                        cv.rrect(rect(it.cx - 10.0 * s + i as f32 * 8.0 * s, y + size - 4.0 * s - h * s, 4.0 * s, h * s),
                            2.0 * s, color(EMERALD.0, EMERALD.1, EMERALD.2, 0.95));
                    }
                }
            }
            Kind::Prev => cv.text(app, "◀◀", rect(x, y, size, size), size * 0.42, color(0.92, 0.96, 1.0, 1.0), true, true),
            Kind::Next => cv.text(app, "▶▶", rect(x, y, size, size), size * 0.42, color(0.92, 0.96, 1.0, 1.0), true, true),
            Kind::PlayPause => {
                cv.circle(it.cx, it.cy, size / 2.0, color(EMERALD.0, EMERALD.1, EMERALD.2, 0.95));
                cv.text(app, if app.player.playing { "❚❚" } else { "▶" }, rect(x, y, size, size),
                    size * 0.4, color(0.03, 0.10, 0.08, 1.0), true, true);
            }
            Kind::Clock => {
                let (time, _date) = clock_strings();
                cv.text(app, &time, rect(x - 6.0 * s, it.cy - 22.0 * s, size + 12.0 * s, 26.0 * s),
                    17.0 * s, color(1.0, 1.0, 1.0, 1.0), true, true);
                cv.text(app, &date_short(), rect(x - 6.0 * s, it.cy + 2.0 * s, size + 12.0 * s, 20.0 * s),
                    11.5 * s, color(0.65, 0.72, 0.82, 1.0), false, true);
            }
        }
        if it.hwnd.is_some() {
            cv.circle(it.cx, pill.bottom - 7.0 * s, 2.6 * s, color(EMERALD.0, EMERALD.1, EMERALD.2, 1.0));
        }
    }
    // song title above pill when playing and not hovering
    if app.player.loaded && !app.hovering {
        let t = truncate(&app.player.title, 42);
        cv.text(app, &t, rect(0.0, pill_y - 26.0 * s, app.dock_w as f32, 22.0 * s),
            13.5 * s, color(0.85, 0.95, 0.92, 0.95), false, true);
    }
    if let Some((label, cx, top)) = hovered {
        let w = (label.len() as f32 * 8.5 + 22.0) * s;
        let lx = (cx - w / 2.0).clamp(2.0, app.dock_w as f32 - w - 2.0);
        cv.rrect(rect(lx, top - 34.0 * s, w, 26.0 * s), 8.0 * s, color(0.05, 0.07, 0.11, 0.95));
        cv.text(app, &label, rect(lx, top - 34.0 * s, w, 26.0 * s), 13.5 * s, color(1.0, 1.0, 1.0, 1.0), false, true);
    }
    unsafe { let _ = cv.rt.EndDraw(None, None); }
    // real app icons on top
    for it in &items {
        if it.kind == Kind::App {
            let size = (it.size * it.scale * s * 0.82) as i32;
            let h = icon_for(app, &it.exe);
            if h != 0 { cv.icon(h, it.cx as i32 - size / 2, it.cy as i32 - size / 2, size); }
        }
    }
    cv.present(app.dock, ox, oy);
}
fn truncate(s: &str, n: usize) -> String {
    if s.chars().count() <= n { s.to_string() } else { s.chars().take(n - 1).collect::<String>() + "…" }
}
fn clock_strings() -> (String, String) {
    unsafe {
        let st = GetLocalTime();
        let (h12, ampm) = match st.wHour { 0 => (12, "AM"), 1..=11 => (st.wHour, "AM"), 12 => (12, "PM"), h => (h - 12, "PM") };
        (format!("{}:{:02} {}", h12, st.wMinute, ampm),
         format!("{:04}-{:02}-{:02}", st.wYear, st.wMonth, st.wDay))
    }
}
fn date_short() -> String {
    unsafe {
        let st = GetLocalTime();
        let days = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"];
        format!("{} {:02}/{:02}", days[(st.wDayOfWeek % 7) as usize], st.wDay, st.wMonth)
    }
}

// ---------------- Running windows (documented APIs only) ----------------
unsafe extern "system" fn enum_proc(hwnd: HWND, lparam: LPARAM) -> BOOL {
    unsafe {
        if !IsWindowVisible(hwnd).as_bool() { return BOOL(1); }
        let ex = GetWindowLongPtrW(hwnd, GWL_EXSTYLE) as u32;
        if ex & WS_EX_TOOLWINDOW.0 != 0 { return BOOL(1); }
        if GetWindow(hwnd, GW_OWNER).map(|h| !h.is_invalid()).unwrap_or(false) { return BOOL(1); }
        let mut title = [0u16; 256];
        let n = GetWindowTextW(hwnd, &mut title);
        if n == 0 { return BOOL(1); }
        let mut pid = 0u32;
        GetWindowThreadProcessId(hwnd, Some(&mut pid));
        if pid == GetCurrentProcessId() { return BOOL(1); }
        let Ok(proc) = OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, false, pid) else { return BOOL(1) };
        let mut buf = [0u16; 1024];
        let mut len = buf.len() as u32;
        let ok = QueryFullProcessImageNameW(proc, PROCESS_NAME_WIN32, PWSTR(buf.as_mut_ptr()), &mut len);
        let _ = CloseHandle(proc);
        if ok.is_err() { return BOOL(1); }
        let exe = from_wide(&buf[..len as usize]);
        let list = &mut *(lparam.0 as *mut Vec<RunningApp>);
        if !list.iter().any(|r: &RunningApp| r.exe.eq_ignore_ascii_case(&exe)) {
            list.push(RunningApp { exe, hwnd: hwnd.0 as isize, title: from_wide(&title[..n as usize]) });
        }
        BOOL(1)
    }
}
fn refresh_running(app: &mut App) {
    let mut list: Vec<RunningApp> = Vec::new();
    unsafe { let _ = EnumWindows(Some(enum_proc), LPARAM(&mut list as *mut _ as isize)); }
    app.running = list;
    rebuild_items(app);
    draw_dock(app);
}

fn launch(path: &str) {
    unsafe {
        let p = wide(path);
        let _ = ShellExecuteW(None, w!("open"), PCWSTR(p.as_ptr()), None, None, SW_SHOWNORMAL);
    }
}
fn focus_window(hwnd: isize) {
    unsafe {
        let h = HWND(hwnd as *mut c_void);
        if IsIconic(h).as_bool() { let _ = ShowWindow(h, SW_RESTORE); }
        let _ = SetForegroundWindow(h);
    }
}
fn send_keys(keys: &[u16]) {
    unsafe {
        let mut inputs: Vec<INPUT> = Vec::new();
        for &k in keys {
            inputs.push(INPUT { r#type: INPUT_KEYBOARD, Anonymous: INPUT_0 {
                ki: KEYBDINPUT { wVk: VIRTUAL_KEY(k), wScan: 0, dwFlags: KEYBD_EVENT_FLAGS(0), time: 0, dwExtraInfo: 0 } } });
        }
        for &k in keys.iter().rev() {
            inputs.push(INPUT { r#type: INPUT_KEYBOARD, Anonymous: INPUT_0 {
                ki: KEYBDINPUT { wVk: VIRTUAL_KEY(k), wScan: 0, dwFlags: KEYEVENTF_KEYUP, time: 0, dwExtraInfo: 0 } } });
        }
        SendInput(&inputs, std::mem::size_of::<INPUT>() as i32);
    }
}

// ---------------- MuZik player (Windows MCI — built-in, zero extra deps) ----------------
fn mci(cmd: &str) -> String {
    unsafe {
        let c = wide(cmd);
        let mut buf = [0u16; 256];
        mciSendStringW(PCWSTR(c.as_ptr()), Some(&mut buf), None);
        from_wide(&buf)
    }
}
fn player_load(app: &mut App, autoplay: bool) {
    if app.player.queue.is_empty() { return; }
    let path = app.player.queue[app.player.index].clone();
    mci("close muzik");
    let p = path.to_string_lossy().replace('"', "");
    mci(&format!("open \"{p}\" type mpegvideo alias muzik"));
    mci(&format!("setaudio muzik volume to {}", app.cfg.volume));
    app.player.loaded = true;
    app.player.title = path.file_stem().map(|s| s.to_string_lossy().to_string()).unwrap_or_default();
    if autoplay { player_play(app); } else { app.player.playing = false; }
    rebuild_items(app);
    draw_dock(app);
    if app.flyout_open { draw_flyout(app); }
}
fn player_play(app: &mut App) {
    if !app.player.loaded { player_load(app, true); return; }
    mci("play muzik notify");
    app.player.playing = true;
    unsafe { let _ = SetTimer(Some(app.dock), TIMER_PLAY, 500, None); }
    show_popup(app);
    draw_dock(app);
    if app.flyout_open { draw_flyout(app); }
}
fn player_pause(app: &mut App) {
    mci("pause muzik");
    app.player.playing = false;
    unsafe { let _ = KillTimer(Some(app.dock), TIMER_PLAY); }
    draw_dock(app);
    if app.flyout_open { draw_flyout(app); }
}
fn player_toggle(app: &mut App) {
    if app.player.playing { player_pause(app); }
    else if app.player.loaded { mci("resume muzik notify"); app.player.playing = true;
        unsafe { let _ = SetTimer(Some(app.dock), TIMER_PLAY, 500, None); }
        draw_dock(app); if app.flyout_open { draw_flyout(app); } }
    else { open_music_files(app); }
}
fn player_next(app: &mut App, dir: i32) {
    if app.player.queue.is_empty() { return; }
    let n = app.player.queue.len() as i32;
    app.player.index = ((app.player.index as i32 + dir).rem_euclid(n)) as usize;
    player_load(app, true);
}
fn player_pos_len() -> (u64, u64) {
    (mci("status muzik position").trim().parse().unwrap_or(0),
     mci("status muzik length").trim().parse().unwrap_or(0))
}
fn open_music_files(app: &mut App) {
    unsafe {
        let mut buf = vec![0u16; 8192];
        let filter = wide("Audio files\0*.mp3;*.m4a;*.aac;*.wav;*.flac;*.ogg;*.wma\0All files\0*.*\0");
        let title = wide("MuZik — choose songs");
        let mut ofn = OPENFILENAMEW {
            lStructSize: std::mem::size_of::<OPENFILENAMEW>() as u32,
            hwndOwner: app.dock,
            lpstrFilter: PCWSTR(filter.as_ptr()),
            lpstrFile: PWSTR(buf.as_mut_ptr()),
            nMaxFile: buf.len() as u32,
            lpstrTitle: PCWSTR(title.as_ptr()),
            Flags: OFN_EXPLORER | OFN_FILEMUSTEXIST | OFN_ALLOWMULTISELECT,
            ..Default::default()
        };
        if GetOpenFileNameW(&mut ofn).as_bool() {
            // Multi-select: dir\0file1\0file2\0\0  |  Single: fullpath\0\0
            let mut parts: Vec<String> = Vec::new();
            let mut start = 0;
            for i in 0..buf.len() {
                if buf[i] == 0 {
                    if i == start { break; }
                    parts.push(from_wide(&buf[start..i]));
                    start = i + 1;
                }
            }
            let files: Vec<PathBuf> = if parts.len() > 1 {
                parts[1..].iter().map(|f| PathBuf::from(&parts[0]).join(f)).collect()
            } else { parts.into_iter().map(PathBuf::from).collect() };
            if !files.is_empty() {
                app.player.queue = files;
                app.player.index = 0;
                player_load(app, true);
            }
        }
    }
}

// ---------------- Flyout mini-player + floating popup ----------------
fn draw_flyout(app: &mut App) {
    let s = app.scale;
    let (w, h) = ((380.0 * s) as i32, (220.0 * s) as i32);
    let (mon, _work) = monitor_rect(app.dock);
    let (dx, dy) = dock_origin(app);
    let x = (dx + app.dock_w - w).clamp(mon.left + 8, mon.right - w - 8);
    let y = dy - h + (HEADROOM * s) as i32 - (10.0 * s) as i32;
    unsafe { let _ = SetWindowPos(app.flyout, Some(HWND_TOPMOST), x, y, w, h, SWP_NOACTIVATE | SWP_SHOWWINDOW); }
    let Some(cv) = Canvas::new(app, w, h) else { return };
    unsafe { cv.rt.BeginDraw(); cv.rt.Clear(Some(&color(0.0, 0.0, 0.0, 0.0))); }
    cv.rrect(rect(2.0, 8.0 * s, w as f32 - 4.0, h as f32 - 10.0 * s), 22.0 * s, color(0.06, 0.08, 0.13, 0.96));
    cv.rrect_stroke(rect(2.0, 8.0 * s, w as f32 - 4.0, h as f32 - 10.0 * s), 22.0 * s, color(1.0, 1.0, 1.0, 0.14), 1.0);
    // cover placeholder (Living Canvas gradient)
    let cs = 104.0 * s;
    cv.rrect(rect(22.0 * s, 30.0 * s, cs, cs), 16.0 * s, color(0.10, 0.42, 0.48, 1.0));
    cv.text(app, "♪", rect(22.0 * s, 30.0 * s, cs, cs), 52.0 * s, color(1.0, 1.0, 1.0, 0.95), true, true);
    let title = if app.player.loaded { truncate(&app.player.title, 26) } else { "MuZik".into() };
    let sub = if app.player.loaded {
        format!("{} / {} in queue", app.player.index + 1, app.player.queue.len())
    } else { "Open songs to start".into() };
    cv.text(app, &title, rect(142.0 * s, 34.0 * s, 220.0 * s, 34.0 * s), 21.0 * s, color(1.0, 1.0, 1.0, 1.0), true, false);
    cv.text(app, &sub, rect(142.0 * s, 70.0 * s, 220.0 * s, 24.0 * s), 13.5 * s, color(0.65, 0.72, 0.82, 1.0), false, false);
    let liked = app.cfg.liked.contains(&app.player.title);
    cv.text(app, if liked { "♥ Liked" } else { "♡ Like" }, rect(142.0 * s, 100.0 * s, 110.0 * s, 24.0 * s),
        14.0 * s, color(EMERALD.0, EMERALD.1, EMERALD.2, 1.0), false, false);
    cv.text(app, "Open songs", rect(252.0 * s, 100.0 * s, 110.0 * s, 24.0 * s),
        14.0 * s, color(0.85, 0.90, 0.97, 1.0), false, false);
    // seek
    let (pos, len) = if app.player.loaded { player_pos_len() } else { (0, 0) };
    let frac = if len > 0 { pos as f32 / len as f32 } else { 0.0 };
    cv.rrect(rect(22.0 * s, 152.0 * s, w as f32 - 44.0 * s, 5.0 * s), 2.5 * s, color(1.0, 1.0, 1.0, 0.18));
    cv.rrect(rect(22.0 * s, 152.0 * s, (w as f32 - 44.0 * s) * frac, 5.0 * s), 2.5 * s, color(EMERALD.0, EMERALD.1, EMERALD.2, 1.0));
    cv.text(app, &format!("{} / {}", fmt_time(pos), fmt_time(len)), rect(22.0 * s, 160.0 * s, 140.0 * s, 20.0 * s),
        12.0 * s, color(0.65, 0.72, 0.82, 1.0), false, false);
    // controls
    cv.text(app, "◀◀", rect(120.0 * s, 178.0 * s, 56.0 * s, 34.0 * s), 19.0 * s, color(1.0, 1.0, 1.0, 1.0), true, true);
    cv.circle(190.0 * s, 195.0 * s, 19.0 * s, color(EMERALD.0, EMERALD.1, EMERALD.2, 1.0));
    cv.text(app, if app.player.playing { "❚❚" } else { "▶" }, rect(168.0 * s, 178.0 * s, 44.0 * s, 34.0 * s),
        16.0 * s, color(0.03, 0.10, 0.08, 1.0), true, true);
    cv.text(app, "▶▶", rect(216.0 * s, 178.0 * s, 56.0 * s, 34.0 * s), 19.0 * s, color(1.0, 1.0, 1.0, 1.0), true, true);
    // volume
    cv.text(app, "Vol", rect(288.0 * s, 182.0 * s, 34.0 * s, 26.0 * s), 13.0 * s, color(0.75, 0.82, 0.92, 1.0), false, false);
    cv.rrect(rect(322.0 * s, 193.0 * s, 40.0 * s, 4.0 * s), 2.0 * s, color(1.0, 1.0, 1.0, 0.18));
    cv.rrect(rect(322.0 * s, 193.0 * s, 40.0 * s * (app.cfg.volume as f32 / 1000.0), 4.0 * s), 2.0 * s,
        color(EMERALD.0, EMERALD.1, EMERALD.2, 1.0));
    unsafe { let _ = cv.rt.EndDraw(None, None); }
    cv.present(app.flyout, x, y);
}
fn fmt_time(ms: u64) -> String { format!("{}:{:02}", ms / 60000, (ms / 1000) % 60) }

fn show_popup(app: &mut App) {
    if !app.player.loaded { return; }
    let s = app.scale;
    let (w, h) = ((350.0 * s) as i32, (86.0 * s) as i32);
    let (mon, _work) = monitor_rect(app.dock);
    let x = mon.right - w - (18.0 * s) as i32;
    let y = mon.top + (18.0 * s) as i32;
    unsafe { let _ = SetWindowPos(app.popup, Some(HWND_TOPMOST), x, y, w, h, SWP_NOACTIVATE | SWP_SHOWWINDOW); }
    if let Some(cv) = Canvas::new(app, w, h) {
        unsafe { cv.rt.BeginDraw(); cv.rt.Clear(Some(&color(0.0, 0.0, 0.0, 0.0))); }
        cv.rrect(rect(2.0, 2.0, w as f32 - 4.0, h as f32 - 4.0), 18.0 * s, color(0.06, 0.08, 0.13, 0.96));
        cv.rrect_stroke(rect(2.0, 2.0, w as f32 - 4.0, h as f32 - 4.0), 18.0 * s,
            color(EMERALD.0, EMERALD.1, EMERALD.2, 0.55), 1.0);
        cv.rrect(rect(16.0 * s, 16.0 * s, 54.0 * s, 54.0 * s), 12.0 * s, color(0.10, 0.42, 0.48, 1.0));
        cv.text(app, "♪", rect(16.0 * s, 16.0 * s, 54.0 * s, 54.0 * s), 28.0 * s, color(1.0, 1.0, 1.0, 1.0), true, true);
        cv.text(app, "Now playing", rect(84.0 * s, 14.0 * s, 240.0 * s, 20.0 * s), 12.5 * s,
            color(EMERALD.0, EMERALD.1, EMERALD.2, 1.0), true, false);
        cv.text(app, &truncate(&app.player.title, 30), rect(84.0 * s, 36.0 * s, 250.0 * s, 28.0 * s),
            17.0 * s, color(1.0, 1.0, 1.0, 1.0), true, false);
        unsafe { let _ = cv.rt.EndDraw(None, None); }
        cv.present(app.popup, x, y);
    }
    unsafe { let _ = SetTimer(Some(app.popup), TIMER_POPUP, 3200, None); }
}

fn show_welcome(app: &mut App) {
    // Brief welcome flyout so the user knows SageDock started (first run
    // and when a second launch unhides the dock).
    let s = app.scale;
    let (w, h) = ((380.0 * s) as i32, (96.0 * s) as i32);
    let (mon, _work) = monitor_rect(app.dock);
    let x = mon.right - w - (18.0 * s) as i32;
    let y = mon.top + (18.0 * s) as i32;
    unsafe { let _ = SetWindowPos(app.popup, Some(HWND_TOPMOST), x, y, w, h, SWP_NOACTIVATE | SWP_SHOWWINDOW); }
    if let Some(cv) = Canvas::new(app, w, h) {
        unsafe { cv.rt.BeginDraw(); cv.rt.Clear(Some(&color(0.0, 0.0, 0.0, 0.0))); }
        cv.rrect(rect(2.0, 2.0, w as f32 - 4.0, h as f32 - 4.0), 18.0 * s, color(0.06, 0.08, 0.13, 0.96));
        cv.rrect_stroke(rect(2.0, 2.0, w as f32 - 4.0, h as f32 - 4.0), 18.0 * s,
            color(EMERALD.0, EMERALD.1, EMERALD.2, 0.55), 1.0);
        cv.rrect(rect(16.0 * s, 20.0 * s, 54.0 * s, 54.0 * s), 12.0 * s, color(0.05, 0.22, 0.18, 1.0));
        cv.text(app, "♪", rect(16.0 * s, 20.0 * s, 54.0 * s, 54.0 * s), 28.0 * s,
            color(EMERALD.0, EMERALD.1, EMERALD.2, 1.0), true, true);
        cv.text(app, "SageDock is running", rect(84.0 * s, 16.0 * s, 280.0 * s, 26.0 * s), 17.0 * s,
            color(1.0, 1.0, 1.0, 1.0), true, false);
        cv.text(app, "Your dock is at the bottom. Right-click it for settings / quit.",
            rect(84.0 * s, 44.0 * s, 285.0 * s, 40.0 * s), 12.5 * s, color(0.72, 0.80, 0.90, 1.0), false, false);
        unsafe { let _ = cv.rt.EndDraw(None, None); }
        cv.present(app.popup, x, y);
    }
    unsafe { let _ = SetTimer(Some(app.popup), TIMER_POPUP, 6000, None); }
    log("welcome flyout shown");
}

// ---------------- Safety: Windows taskbar auto-hide (opt-in, reversible) ----------------
fn set_win_taskbar_autohide(app: &mut App, enable: bool) {
    unsafe {
        let mut data = APPBARDATA { cbSize: std::mem::size_of::<APPBARDATA>() as u32, ..Default::default() };
        let state = SHAppBarMessage(ABM_GETSTATE, &mut data) as isize;
        if enable {
            if app.win_taskbar_prev_state.is_none() { app.win_taskbar_prev_state = Some(state); }
            data.lParam = LPARAM(state | 1); // ABS_AUTOHIDE
        } else {
            data.lParam = LPARAM(app.win_taskbar_prev_state.unwrap_or(state & !1));
            app.win_taskbar_prev_state = None;
        }
        SHAppBarMessage(ABM_SETSTATE, &mut data);
    }
}
fn set_autostart(enable: bool) {
    unsafe {
        let mut key = HKEY::default();
        if RegOpenKeyExW(HKEY_CURRENT_USER, w!(r"Software\Microsoft\Windows\CurrentVersion\Run"),
            Some(0), KEY_SET_VALUE, &mut key).is_ok() {
            if enable {
                if let Ok(exe) = std::env::current_exe() {
                    let v = wide(&format!("\"{}\"", exe.display()));
                    let bytes = std::slice::from_raw_parts(v.as_ptr() as *const u8, v.len() * 2);
                    let _ = RegSetValueExW(key, w!("SageDock"), Some(0), REG_SZ, Some(bytes));
                }
            } else {
                let _ = RegDeleteValueW(key, w!("SageDock"));
            }
            let _ = RegCloseKey(key);
        }
    }
}

// ---------------- Menus & actions ----------------
const CMD_QUIT: usize = 100;
const CMD_AUTOHIDE: usize = 101;
const CMD_WIN_AUTOHIDE: usize = 102;
const CMD_AUTOSTART: usize = 103;
const CMD_OPEN_SONGS: usize = 104;
const CMD_PIN_TOGGLE: usize = 105;
const CMD_CLOSE_WINDOW: usize = 106;
const CMD_SIZE_UP: usize = 107;
const CMD_SIZE_DOWN: usize = 108;
const CMD_OPEN_CONFIG: usize = 109;
const CMD_RESET: usize = 110;

fn show_menu(app: &mut App, x: i32, y: i32, item: Option<Item>) {
    unsafe {
        let Ok(menu) = CreatePopupMenu() else { return };
        let flags = |on: bool| if on { MF_STRING | MF_CHECKED } else { MF_STRING };
        if let Some(it) = &item {
            if it.kind == Kind::App {
                let pinned = app.cfg.pinned.iter().any(|p| p.eq_ignore_ascii_case(&it.exe));
                let _ = AppendMenuW(menu, MF_STRING, CMD_PIN_TOGGLE,
                    PCWSTR(wide(if pinned { "Unpin from SageDock" } else { "Pin to SageDock" }).as_ptr()));
                if it.hwnd.is_some() {
                    let _ = AppendMenuW(menu, MF_STRING, CMD_CLOSE_WINDOW, w!("Close window"));
                }
                let _ = AppendMenuW(menu, MF_SEPARATOR, 0, PCWSTR::null());
            }
        }
        let _ = AppendMenuW(menu, MF_STRING, CMD_OPEN_SONGS, w!("MuZik: open songs…"));
        let _ = AppendMenuW(menu, flags(app.cfg.auto_hide), CMD_AUTOHIDE, w!("Auto-hide SageDock"));
        let _ = AppendMenuW(menu, flags(app.cfg.win_taskbar_autohide), CMD_WIN_AUTOHIDE,
            w!("Auto-hide Windows taskbar (reversible)"));
        let _ = AppendMenuW(menu, flags(app.cfg.autostart), CMD_AUTOSTART, w!("Start with Windows"));
        let _ = AppendMenuW(menu, MF_STRING, CMD_SIZE_UP, w!("Dock size +"));
        let _ = AppendMenuW(menu, MF_STRING, CMD_SIZE_DOWN, w!("Dock size −"));
        let _ = AppendMenuW(menu, MF_STRING, CMD_OPEN_CONFIG, w!("Open config folder"));
        let _ = AppendMenuW(menu, MF_STRING, CMD_RESET, w!("Reset SageDock settings"));
        let _ = AppendMenuW(menu, MF_SEPARATOR, 0, PCWSTR::null());
        let _ = AppendMenuW(menu, MF_STRING, CMD_QUIT, w!("Quit SageDock (restores taskbar)"));
        let _ = SetForegroundWindow(app.dock);
        // store context item exe/hwnd in thread-local via APP items is complex;
        // encode in static through menu command handling below using LAST_MENU_ITEM
        LAST_MENU_ITEM.with(|c| *c.borrow_mut() = item);
        let _ = TrackPopupMenu(menu, TPM_LEFTALIGN | TPM_BOTTOMALIGN, x, y, None, app.dock, None);
        let _ = DestroyMenu(menu);
    }
}
thread_local! {
    static LAST_MENU_ITEM: RefCell<Option<Item>> = const { RefCell::new(None) };
}
fn handle_command(app: &mut App, cmd: usize) {
    match cmd {
        CMD_QUIT => quit(app),
        CMD_AUTOHIDE => { app.cfg.auto_hide = !app.cfg.auto_hide; app.cfg.save();
            if !app.cfg.auto_hide { app.hidden = false; app.hide_anim = 0.0; position_dock(app); draw_dock(app); } }
        CMD_WIN_AUTOHIDE => { app.cfg.win_taskbar_autohide = !app.cfg.win_taskbar_autohide; app.cfg.save();
            set_win_taskbar_autohide(app, app.cfg.win_taskbar_autohide);
            layout(app); draw_dock(app); }
        CMD_AUTOSTART => { app.cfg.autostart = !app.cfg.autostart; app.cfg.save(); set_autostart(app.cfg.autostart); }
        CMD_OPEN_SONGS => open_music_files(app),
        CMD_SIZE_UP => { app.cfg.scale = (app.cfg.scale + 0.1).min(1.6); app.cfg.save();
            app.scale = dpi_scale(app.dock) * app.cfg.scale; layout(app); draw_dock(app); }
        CMD_SIZE_DOWN => { app.cfg.scale = (app.cfg.scale - 0.1).max(0.7); app.cfg.save();
            app.scale = dpi_scale(app.dock) * app.cfg.scale; layout(app); draw_dock(app); }
        CMD_OPEN_CONFIG => { let _ = std::fs::create_dir_all(appdata_dir());
            launch(&appdata_dir().to_string_lossy()); }
        CMD_RESET => {
            log("config reset from menu");
            let _ = std::fs::remove_file(config_path());
            if app.win_taskbar_prev_state.is_some() { set_win_taskbar_autohide(app, false); }
            app.cfg = Config::default();
            app.cfg.save();
            app.hidden = false; app.hide_anim = 0.0;
            app.scale = dpi_scale(app.dock) * app.cfg.scale;
            refresh_running(app);
            show_welcome(app);
        }
        CMD_PIN_TOGGLE => {
            if let Some(it) = LAST_MENU_ITEM.with(|c| c.borrow().clone()) {
                if let Some(pos) = app.cfg.pinned.iter().position(|p| p.eq_ignore_ascii_case(&it.exe)) {
                    app.cfg.pinned.remove(pos);
                } else { app.cfg.pinned.push(it.exe.clone()); }
                app.cfg.save(); rebuild_items(app); draw_dock(app);
            }
        }
        CMD_CLOSE_WINDOW => {
            if let Some(it) = LAST_MENU_ITEM.with(|c| c.borrow().clone()) {
                if let Some(h) = it.hwnd {
                    unsafe { let _ = PostMessageW(Some(HWND(h as *mut c_void)), WM_CLOSE, WPARAM(0), LPARAM(0)); }
                }
            }
        }
        _ => {}
    }
}
fn quit(app: &mut App) {
    // Restore Windows taskbar if we changed it. Desktop returns to normal.
    if app.win_taskbar_prev_state.is_some() { set_win_taskbar_autohide(app, false); }
    mci("close muzik");
    unsafe {
        let mut nid = NOTIFYICONDATAW { cbSize: std::mem::size_of::<NOTIFYICONDATAW>() as u32,
            hWnd: app.dock, uID: 1, ..Default::default() };
        let _ = Shell_NotifyIconW(NIM_DELETE, &nid);
        nid.uID = 1;
        PostQuitMessage(0);
    }
}
fn dpi_scale(hwnd: HWND) -> f32 {
    unsafe { (GetDpiForWindow(hwnd) as f32 / 96.0).max(0.5) }
}

fn item_at(app: &App, x: f32, y: f32) -> Option<Item> {
    app.items.iter().find(|it| {
        let half = it.size * it.scale * app.scale / 2.0 + 4.0;
        (x - it.cx).abs() <= half && (y - it.cy).abs() <= half + 10.0 * app.scale
    }).cloned()
}
fn click_item(app: &mut App, it: &Item) {
    match it.kind {
        Kind::Start => send_keys(&[VK_LWIN.0]),
        Kind::Search => send_keys(&[VK_LWIN.0, b'S' as u16]),
        Kind::Clock => send_keys(&[VK_LWIN.0, b'N' as u16]), // calendar/notifications flyout
        Kind::App => {
            if let Some(h) = it.hwnd {
                unsafe {
                    let hwnd = HWND(h as *mut c_void);
                    let fg = GetForegroundWindow();
                    if fg == hwnd && !IsIconic(hwnd).as_bool() {
                        let _ = ShowWindow(hwnd, SW_MINIMIZE);
                    } else { focus_window(h); }
                }
            } else { launch(&it.exe); }
        }
        Kind::Muzik => {
            app.flyout_open = !app.flyout_open;
            if app.flyout_open { draw_flyout(app); }
            else { unsafe { let _ = ShowWindow(app.flyout, SW_HIDE); } }
        }
        Kind::Prev => player_next(app, -1),
        Kind::Next => player_next(app, 1),
        Kind::PlayPause => player_toggle(app),
    }
}
fn flyout_click(app: &mut App, x: f32, y: f32) {
    let s = app.scale;
    let (w, _h) = (380.0 * s, 220.0 * s);
    if (178.0 * s..212.0 * s).contains(&y) {
        if (120.0 * s..176.0 * s).contains(&x) { player_next(app, -1); return; }
        if (168.0 * s..212.0 * s).contains(&x) { player_toggle(app); return; }
        if (216.0 * s..272.0 * s).contains(&x) { player_next(app, 1); return; }
        if x >= 318.0 * s { // volume slider
            let frac = ((x - 322.0 * s) / (40.0 * s)).clamp(0.0, 1.0);
            app.cfg.volume = (frac * 1000.0) as u32;
            mci(&format!("setaudio muzik volume to {}", app.cfg.volume));
            app.cfg.save(); draw_flyout(app); return;
        }
    }
    if (148.0 * s..164.0 * s).contains(&y) && app.player.loaded {
        let frac = ((x - 22.0 * s) / (w - 44.0 * s)).clamp(0.0, 1.0);
        let (_pos, len) = player_pos_len();
        if len > 0 {
            mci(&format!("seek muzik to {}", (frac * len as f32) as u64));
            if app.player.playing { mci("play muzik notify"); }
            draw_flyout(app);
        }
        return;
    }
    if (96.0 * s..128.0 * s).contains(&y) {
        if (142.0 * s..250.0 * s).contains(&x) && app.player.loaded {
            if let Some(p) = app.cfg.liked.iter().position(|l| l == &app.player.title) {
                app.cfg.liked.remove(p);
            } else { app.cfg.liked.push(app.player.title.clone()); }
            app.cfg.save(); draw_flyout(app); return;
        }
        if x >= 250.0 * s { open_music_files(app); }
    }
}

// ---------------- Window procedure ----------------
unsafe extern "system" fn wnd_proc(hwnd: HWND, msg: u32, wparam: WPARAM, lparam: LPARAM) -> LRESULT {
    unsafe {
        let shell_msg = SHELL_HOOK_MSG.with(|c| c.get());
        if app_busy() {
            // Re-entered synchronously from a Win32 call made while APP is
            // borrowed (SetWindowPos, ShowWindow, TrackPopupMenu, modal
            // file dialog, ...). Queue meaningful events for drain_pending;
            // let Windows handle the rest. NEVER borrow APP here.
            match msg {
                WM_COMMAND => queue_pending(Pending::Command(wparam.0 & 0xFFFF)),
                WM_SHOW_DOCK => queue_pending(Pending::Unhide { welcome: true }),
                WM_HOTKEY => queue_pending(Pending::Hotkey(wparam.0 as i32)),
                WM_DESTROY => queue_pending(Pending::Quit),
                WM_TRAY if (lparam.0 & 0xFFFF) as u32 == WM_LBUTTONUP =>
                    queue_pending(Pending::Unhide { welcome: false }),
                m if shell_msg != 0 && m == shell_msg =>
                    queue_pending(Pending::Refresh),
                _ => return DefWindowProcW(hwnd, msg, wparam, lparam),
            }
            return LRESULT(0);
        }
        if shell_msg != 0 && msg == shell_msg {
            // HSHELL_WINDOWCREATED/DESTROYED/ACTIVATED etc.
            with_app(|a| refresh_running(a));
            return LRESULT(0);
        }
        match msg {
            WM_MOUSEMOVE => {
                let x = (lparam.0 & 0xFFFF) as i16 as f32;
                with_app(|a| {
                    if hwnd == a.dock {
                        a.mouse_x = x;
                        if !a.hovering {
                            a.hovering = true;
                            let mut tme = TRACKMOUSEEVENT { cbSize: std::mem::size_of::<TRACKMOUSEEVENT>() as u32,
                                dwFlags: TME_LEAVE, hwndTrack: a.dock, dwHoverTime: 0 };
                            let _ = TrackMouseEvent(&mut tme);
                        }
                        if a.hidden { a.hidden = false; }
                        let _ = KillTimer(Some(a.dock), TIMER_HIDE);
                        let _ = SetTimer(Some(a.dock), TIMER_WAVE, 16, None);
                    }
                });
                LRESULT(0)
            }
            WM_MOUSELEAVE => {
                with_app(|a| {
                    a.hovering = false;
                    let _ = SetTimer(Some(a.dock), TIMER_WAVE, 16, None);
                    if a.cfg.auto_hide && !a.flyout_open {
                        let _ = SetTimer(Some(a.dock), TIMER_HIDE, 900, None);
                    }
                });
                LRESULT(0)
            }
            WM_LBUTTONUP => {
                let x = (lparam.0 & 0xFFFF) as i16 as f32;
                let y = ((lparam.0 >> 16) & 0xFFFF) as i16 as f32;
                with_app(|a| {
                    if hwnd == a.dock {
                        if let Some(it) = item_at(a, x, y) { click_item(a, &it); }
                    } else if hwnd == a.flyout {
                        flyout_click(a, x, y);
                    } else if hwnd == a.popup {
                        let _ = ShowWindow(a.popup, SW_HIDE);
                        a.flyout_open = true; draw_flyout(a);
                    }
                });
                LRESULT(0)
            }
            WM_RBUTTONUP => {
                let x = (lparam.0 & 0xFFFF) as i16 as f32;
                let y = ((lparam.0 >> 16) & 0xFFFF) as i16 as f32;
                with_app(|a| {
                    if hwnd == a.dock {
                        let it = item_at(a, x, y);
                        let (ox, oy) = dock_origin(a);
                        show_menu(a, ox + x as i32, oy + y as i32, it);
                    }
                });
                LRESULT(0)
            }
            WM_SHOW_DOCK => {
                log("second launch: unhiding dock + welcome");
                with_app(|a| { a.hidden = false; a.hide_anim = 0.0; position_dock(a); draw_dock(a); show_welcome(a); });
                LRESULT(0)
            }
            WM_COMMAND => { with_app(|a| handle_command(a, wparam.0 & 0xFFFF)); LRESULT(0) }
            WM_HOTKEY => {
                with_app(|a| match wparam.0 as i32 {
                    HOTKEY_PLAY => player_toggle(a),
                    HOTKEY_DOCK => { a.hidden = false; a.hide_anim = 0.0; position_dock(a); draw_dock(a); }
                    _ => {}
                });
                LRESULT(0)
            }
            WM_TIMER => {
                with_app(|a| match wparam.0 {
                    TIMER_WAVE => {
                        // animate wave springs + hide slide; stop when settled (idle = 0 CPU)
                        let mut moving = false;
                        if a.cfg.auto_hide && a.hidden && a.hide_anim < 1.0 {
                            a.hide_anim = (a.hide_anim + 0.12).min(1.0); moving = true;
                        } else if !a.hidden && a.hide_anim > 0.0 {
                            a.hide_anim = (a.hide_anim - 0.16).max(0.0); moving = true;
                        }
                        draw_dock(a);
                        if a.items.iter().any(|i| i.vel.abs() > 0.0005) { moving = true; }
                        if !moving { let _ = KillTimer(Some(a.dock), TIMER_WAVE); }
                    }
                    TIMER_CLOCK => draw_dock(a),
                    TIMER_HIDE => {
                        let _ = KillTimer(Some(a.dock), TIMER_HIDE);
                        if a.cfg.auto_hide && !a.hovering && !a.flyout_open {
                            a.hidden = true;
                            let _ = SetTimer(Some(a.dock), TIMER_WAVE, 16, None);
                        }
                    }
                    TIMER_POPUP => { let _ = KillTimer(Some(a.popup), TIMER_POPUP);
                        let _ = ShowWindow(a.popup, SW_HIDE); }
                    TIMER_PLAY => {
                        a.eq_phase = a.eq_phase.wrapping_add(1);
                        if a.player.playing {
                            let mode = mci("status muzik mode");
                            if mode.trim() == "stopped" {
                                // track ended -> next in sequence (or stop at end)
                                if a.player.index + 1 < a.player.queue.len() {
                                    a.player.index += 1;
                                    player_load(a, true);
                                } else {
                                    a.player.playing = false;
                                    let _ = KillTimer(Some(a.dock), TIMER_PLAY);
                                    draw_dock(a);
                                }
                            } else {
                                draw_dock(a);
                                if a.flyout_open { draw_flyout(a); }
                            }
                        }
                    }
                    _ => {}
                });
                LRESULT(0)
            }
            WM_TRAY => {
                let ev = (lparam.0 & 0xFFFF) as u32;
                if ev == WM_RBUTTONUP || ev == WM_CONTEXTMENU {
                    let mut pt = POINT::default();
                    let _ = GetCursorPos(&mut pt);
                    with_app(|a| show_menu(a, pt.x, pt.y, None));
                } else if ev == WM_LBUTTONUP {
                    with_app(|a| { a.hidden = false; a.hide_anim = 0.0; position_dock(a); draw_dock(a); });
                }
                LRESULT(0)
            }
            WM_ACTIVATE => {
                if (wparam.0 & 0xFFFF) == WA_INACTIVE as usize {
                    with_app(|a| {
                        if hwnd == a.flyout && a.flyout_open {
                            a.flyout_open = false;
                            let _ = ShowWindow(a.flyout, SW_HIDE);
                        }
                    });
                }
                LRESULT(0)
            }
            WM_DISPLAYCHANGE | WM_DPICHANGED => {
                with_app(|a| { a.scale = dpi_scale(a.dock) * a.cfg.scale; layout(a); draw_dock(a); });
                LRESULT(0)
            }
            WM_DESTROY => { with_app(|a| quit(a)); LRESULT(0) }
            _ => DefWindowProcW(hwnd, msg, wparam, lparam),
        }
    }
}
unsafe extern "system" fn win_event_proc(
    _hook: HWINEVENTHOOK, _event: u32, _hwnd: HWND, _id_object: i32, _id_child: i32,
    _thread: u32, _time: u32,
) {
    // Foreground changed (out-of-context hook; no injection into other apps).
    // Can fire while APP is borrowed (or before it exists): queue, don't borrow.
    if app_busy() { queue_pending(Pending::Refresh); }
    else { with_app(|a| refresh_running(a)); }
}

fn make_window(class: PCWSTR, hinst: HINSTANCE) -> HWND {
    unsafe {
        CreateWindowExW(
            WS_EX_LAYERED | WS_EX_TOPMOST | WS_EX_TOOLWINDOW | WS_EX_NOACTIVATE,
            class, w!("SageDock"), WS_POPUP,
            0, 0, 10, 10, None, None, Some(hinst), None,
        ).unwrap_or_default()
    }
}

fn main() {
    // Panic hook: log + visible message instead of silent abort.
    // Borrow-free by design: touches no APP/RefCell state, so it works even
    // when the panic happened while APP was borrowed. TOPMOST+SETFOREGROUND
    // so the dialog can't hide behind other windows.
    std::panic::set_hook(Box::new(|info| {
        let msg = format!("PANIC: {info}");
        log(&msg);
        unsafe {
            let text = wide(&format!("SageDock hit an error and must close:\n\n{msg}\n\nDetails: {}",
                log_path().display()));
            MessageBoxW(None, PCWSTR(text.as_ptr()), w!("SageDock"),
                MB_OK | MB_ICONERROR | MB_TOPMOST | MB_SETFOREGROUND);
        }
        log("panic dialog dismissed; exiting");
    }));
    let args: Vec<String> = std::env::args().collect();
    if args.iter().any(|a| a == "--reset") {
        let _ = std::fs::remove_file(config_path());
        log("--reset: config cleared");
    }
    log(&format!("SageDock v{} starting, args={:?}", env!("CARGO_PKG_VERSION"), &args[1..]));
    unsafe {
        // Single instance: a second launch unhides the running dock
        // instead of silently exiting (that looked like "nothing happens").
        let _mutex = CreateMutexW(None, false, w!("SageDockSingleInstance"));
        if GetLastError() == ERROR_ALREADY_EXISTS {
            log("another instance is running; asking it to show the dock");
            let existing = FindWindowW(w!("SageDockClass"), None).unwrap_or_default();
            if !existing.is_invalid() {
                let _ = PostMessageW(Some(existing), WM_SHOW_DOCK, WPARAM(0), LPARAM(0));
            } else {
                MessageBoxW(None,
                    w!("SageDock is already running. Look for its dock at the bottom of the screen, or its icon in the system tray (bottom-right, ^ arrow)."),
                    w!("SageDock"), MB_OK | MB_ICONINFORMATION);
            }
            return;
        }
        let _ = SetProcessDpiAwarenessContext(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2);
        let _ = CoInitializeEx(None, COINIT_APARTMENTTHREADED);
        let hinst: HINSTANCE = GetModuleHandleW(None).unwrap_or_default().into();
        let class = w!("SageDockClass");
        let wc = WNDCLASSW {
            style: CS_HREDRAW | CS_VREDRAW,
            lpfnWndProc: Some(wnd_proc),
            hInstance: hinst,
            lpszClassName: class,
            hCursor: LoadCursorW(None, IDC_ARROW).unwrap_or_default(),
            ..Default::default()
        };
        RegisterClassW(&wc);

        let first_run = !config_path().exists();
        let cfg = Config::load();
        log(&format!("config loaded: first_run={first_run} auto_hide={} scale={} pins={}",
            cfg.auto_hide, cfg.scale, cfg.pinned.len()));
        let dock = make_window(class, hinst);
        let flyout = make_window(class, hinst);
        let popup = make_window(class, hinst);
        if dock.is_invalid() || flyout.is_invalid() || popup.is_invalid() {
            fatal(&format!("Could not create SageDock windows (error {:?}).", GetLastError()));
        }
        log("windows created");
        let d2d = D2D1CreateFactory::<ID2D1Factory>(D2D1_FACTORY_TYPE_SINGLE_THREADED, None)
            .map_err(|e| log(&format!("Direct2D factory FAILED: {e}"))).ok();
        let dwrite = DWriteCreateFactory::<IDWriteFactory>(DWRITE_FACTORY_TYPE_SHARED)
            .map_err(|e| log(&format!("DirectWrite factory FAILED: {e}"))).ok();
        log(&format!("Direct2D={} DirectWrite={}", d2d.is_some(), dwrite.is_some()));
        if d2d.is_none() {
            log("WARNING: Direct2D unavailable; dock will use the plain fallback pill");
        }
        let shell_hook_msg = RegisterWindowMessageW(w!("SHELLHOOK"));
        SHELL_HOOK_MSG.with(|c| c.set(shell_hook_msg));
        let _ = RegisterShellHookWindow(dock);
        let _hook = SetWinEventHook(0x0003, 0x0003, None, Some(win_event_proc), 0, 0,
            0x0000 /* WINEVENT_OUTOFCONTEXT */ | 0x0002 /* SKIPOWNPROCESS */);
        let _ = RegisterHotKey(Some(dock), HOTKEY_PLAY, MOD_CONTROL | MOD_ALT, b'P' as u32);
        let _ = RegisterHotKey(Some(dock), HOTKEY_DOCK, MOD_CONTROL | MOD_ALT, b'D' as u32);

        let scale = dpi_scale(dock) * cfg.scale;
        let win_autohide = cfg.win_taskbar_autohide;
        APP.with(|a| *a.borrow_mut() = Some(App {
            cfg, dock, flyout, popup, items: Vec::new(), running: Vec::new(),
            icons: HashMap::new(), mouse_x: -9999.0, hovering: false, hidden: false,
            hide_anim: 0.0, flyout_open: false, player: Player::new(),
            d2d, dwrite, win_taskbar_prev_state: None,
            eq_phase: 0, dock_w: 600, dock_h: 132, scale,
        }));

        // Tray icon (always-available quit/settings)
        let hicon = LoadIconW(None, IDI_APPLICATION).unwrap_or_default();
        let mut nid = NOTIFYICONDATAW {
            cbSize: std::mem::size_of::<NOTIFYICONDATAW>() as u32,
            hWnd: dock, uID: 1,
            uFlags: NIF_ICON | NIF_MESSAGE | NIF_TIP,
            uCallbackMessage: WM_TRAY, hIcon: hicon, ..Default::default()
        };
        let tip = wide("SageDock — right-click for settings / quit");
        nid.szTip[..tip.len().min(127)].copy_from_slice(&tip[..tip.len().min(127)]);
        let tray_ok = Shell_NotifyIconW(NIM_ADD, &nid);
        log(&format!("tray icon added: {}", tray_ok.as_bool()));

        log("startup: showing dock (first render)");
        with_app(|a| {
            if win_autohide { set_win_taskbar_autohide(a, true); }
            // Always start VISIBLE, centered above the taskbar.
            a.hidden = false;
            a.hide_anim = 0.0;
            log("startup: refreshing running apps");
            refresh_running(a);
            log("startup: first render done");
            let (ox, oy) = dock_origin(a);
            log(&format!("dock visible at ({ox},{oy}) size {}x{} scale={:.2} running_apps={}",
                a.dock_w, a.dock_h, a.scale, a.running.len()));
            show_welcome(a);
            log("startup: welcome shown, setting timers");
            let _ = SetTimer(Some(a.dock), TIMER_CLOCK, 20_000, None); // clock minute refresh
            // If auto-hide is on, give the user a full 30s before first hide.
            if a.cfg.auto_hide { let _ = SetTimer(Some(a.dock), TIMER_HIDE, 30_000, None); }
        });
        log("startup complete; entering message loop");

        let mut msg = MSG::default();
        while GetMessageW(&mut msg, None, 0, 0).as_bool() {
            let _ = TranslateMessage(&msg);
            DispatchMessageW(&msg);
        }
        // Clean exit: restore taskbar if we changed it
        with_app(|a| {
            if a.win_taskbar_prev_state.is_some() { set_win_taskbar_autohide(a, false); }
            for (_, h) in a.icons.drain() {
                if h != 0 { let _ = DestroyIcon(HICON(h as *mut c_void)); }
            }
        });
    }
}
