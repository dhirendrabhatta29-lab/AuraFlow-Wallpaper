# Changelog

All notable changes to **AuraFlow Wallpaper** are documented in this file.

## [v1.0.4] — Wallpaper output and date rendering
### Fixed
- Keep the in-app offline fallback preview from replacing the real live wallpaper.
- Cache the formatted lock-screen date until the date or calendar settings change.

## [v1.0.3] — Wallpaper reliability
### Fixed
- Draw the lock-screen clock on the first wallpaper frame before synchronously generating blurred artwork copies.
- Keep the system-bound live wallpaper service running when its app task is removed from Recents.

---

## [v1.0.0] — Stable Release
### Added
- **100×100 Precision Grid Editor:** Tap any element (Clock, Calendar Event, Lyrics, Rotating Disc, or Stats) on the live preview to select it, view a subtle 100×100 coordinate grid with center crosshairs, and drag smoothly with magnetic center snap and haptic feedback.
- **Atmospheric Time-of-Day Sky:** Multi-stop sky transitions (dawn, day, dusk, night), volumetric sun/moon glow, twinkling stars with periodic shooting stars, parallax puffy clouds, 3-layer alpine mountain ridges with mist, daytime gliding birds, and dusk fireflies.
- **Full Documentation & Release Pipeline:** Comprehensive `README.md`, `CHANGELOG.md`, and dual signed Release + Debug GitHub Actions builds.

### Changed & Fixed
- **Clean Calendar Event Display:** Removed redundant `"All day"` / duration suffixes so events show cleanly as `Title · Today`, `Title · Tomorrow`, or `Title · 20 Mangsir`.
- **Decluttered Settings UI:** Converted wrapped multi-row chip groups in Engine & Styles, Disc, Lyrics, and Permissions into sleek single-row carousels and fixed `"Gregorian"` label truncation.

---

## [v0.9.1] — Battery Optimization & iOS 26 Clocks
### Added
- **iOS 26 Clock Suite:** Added `iOS 26 Glass` (tall condensed liquid-glass numerals with depth layering behind foreground artwork), `iOS 26 Tall`, `Devanagari` (`२०:५२`), and `iOS Rails` (`10:52`).
- **Smart Relative Calendar Dates:** Events display `Today`, `Tomorrow`, or the upcoming Bikram Sambat / Gregorian due date.
- **Decluttered Clock Customizer:** Organized clocks into `Modern`, `Expressive`, and `Analog` tabs with a compact horizontal selector.

### Performance & Battery
- **0 FPS Idle Lockscreen:** Digital lockscreen clocks now stop rendering completely while paused and wake once at the exact next-minute boundary; analog second-hand clocks throttle to 10 FPS when paused.
- **Throttled IPC & Sensor Lifecycle:** Eliminated per-frame `ACTION_BATTERY_CHANGED` broadcasts (throttled to 30s), unregistered `TYPE_STEP_COUNTER` and `Visualizer` immediately when the screen turns off, pre-allocated `ColorMatrix` and `Path` objects, and added automatic `PowerManager.isPowerSaveMode` throttling (20 FPS cap).

---

## [v0.9.0] — 20 Lockscreen Clocks, Bikram Sambat & 120Hz UI
### Added
- **20 Lockscreen Clocks:** Added ColorOS Bold, Word Clock, Bubble Pop, Binary Matrix, Neon Outline, Vertical Split, Retro Flip, Dot Matrix, Glass Capsule, Editorial Serif, Swiss Rail, and Orbit Solar alongside Pixel, XOS3, and Analog dials.
- **Accurate Bikram Sambat (BS) Calendar:** Locked to `Asia/Kathmandu` (`+05:45`) with verified BS 2080–2090 month tables, Devanagari/English script switcher, and `±1 day` calibration.
- **4 Calendar Event Widget Styles:** `Borderless`, `Stacked Glass`, `Frosted Pill`, and `Accent Bar`.
- **Universal Adaptive Launcher Icon:** Rebuilt on a 108×108 Android adaptive grid with a 66×66 safe zone and matching monochrome themed icon.
- **Pure Pixel Shift Mode:** Replaced wave distortion in Pixel Shift with independent, smoothly switching pixel tiles.

### Performance
- **120Hz Smooth Scrolling:** Removed real-time `Modifier.blur` during scroll (using pre-blurred bitmaps) and isolated preview animation inside `Canvas` `graphicsLayer`.

---

## [v0.8.0] — Expressive Live-Blur UI, Clocks & Widgets
### Added
- **Live-Blur Material 3 Expressive Redesign:** Full-bleed blurred album-art backdrop, spring-press Bento tiles, structured Settings sub-menus, and tactile haptics on buttons, chips, and sliders.
- **Lockscreen Clock & Widget Engine:** Pixel Stacked, Pixel Minimal, native 60fps recreation of `Homescreen_clock_IMG_xos3.kwgt`, Nothing Analog, Endurance Dial, Field Watch, Upcoming Calendar Event (`READ_CALENDAR`), and Steps & Battery stats (`ACTIVITY_RECOGNITION`).
- **Custom `.ttf` / `.otf` Lyric Fonts:** Pick any local font file for lockscreen lyrics.
- **Upgraded Rotating Mini Discs:** Rebuilt `Squiggle Disc` so the undulating squiggle forms the clipped border of the artwork; added `Hologram CD`, `Liquid Squircle`, and `Orbit Pulse`.

---

## [v0.7.0] — HD Artwork, Beat Pulse, QS Tile & Offline Fallbacks
### Added
- **Auto HD Album Cover Lookup:** Fetches crisp 600px–1000px artwork via iTunes → Deezer → MusicBrainz Cover Art Archive whenever third-party players supply blurry thumbnails.
- **Audio-Reactive Beat Pulse:** Android `Visualizer` FFT bass detection with organic rhythm fallback.
- **Quick Settings Tile (`TileService`):** Tap from the notification shade to cycle styles, toggle lockscreen lyrics, or force calm blur.
- **3 New Live Styles:** `Aurora`, `Editorial`, and `Retro CRT`.
- **Offline / Blank Artwork Fallbacks:** Built-in procedural live wallpapers (`Time-of-Day Sky`, `Expressive Mesh`, `Starfield Drift`, `Topo Contours`).
- **Lyrics Typography & Sync:** Font size, weight, and `±1500ms` timing offset controls.

---

## [v0.6.0] — Generative Living Art Engine
### Added
- **5 Procedural Living Art Shaders:** `Pixel Shift`, `Voronoi Glass`, `Halftone Pulse`, `Chromatic Silk`, and `Fluid Lava` (both Android 13+ AGSL GPU shaders and fast software Canvas fallbacks).

---

## [v0.5.0] — Metrolist-Style Floating Lyrics & Rotating Disc
### Added
- **Borderless Metrolist Word-by-Word Lyrics:** Replaced the boxed lyrics container with clean floating typography, per-word feathered horizontal sweep, and seamless vertical gradient scrim.
- **Toggleable Rotating Mini Album Art Disc:** Plain Circle, Squiggle, and Vinyl Record (with engaging tonearm).

---

## [v0.4.0] — Expressive Polish & CI/CD
### Added
- **Independent Home vs. Lockscreen Style Profiles.**
- **Material 3 Expressive Morphing Geometry** (`androidx.graphics:graphics-shapes` burst/octagon play-pause morph).
- **GitHub Actions CI Workflow** for automated APK builds and tagged releases.

---

## [v0.3.0] — Lyrics Pro
### Added
- **TTML XML Word/Syllable Parser** alongside LRC and JSON.
- **Multi-Provider Chain:** Better Lyrics, LRCLIB, NetEase (with `romalrc`/`tlyric` Romanization), Kugou, and custom LyricLib REST endpoints.
- **SQLite Lyrics Cache** and vertical lockscreen positioning.

---

## [v0.2.0] — AGSL Runtime Shaders & Liquid Glass
### Added
- **Android 13+ AGSL `RuntimeShader` Engine:** Domain-warped 4-color fluid mesh with OLED anti-banding grain, living artwork flow, and liquid-glass refractive squircle lens with chromatic dispersion.
- **Interactive Touch Ripples** on the live preview canvas.

---

## [v0.1.0] — Foundation
### Added
- Core Android `WallpaperService` engine, `NotificationListenerService` MediaSession tracker, `Palette` color extraction, StackBlur fallback, and initial Jetpack Compose UI.
