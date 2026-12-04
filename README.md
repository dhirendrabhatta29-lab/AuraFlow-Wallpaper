<div align="center">

# AuraFlow Wallpaper

**Music-reactive live wallpaper, generative AGSL shader canvas, Metrolist-style synced lockscreen lyrics, and customizable lockscreen clocks for Android.**

[![Release](https://img.shields.io/github/v/release/dhirendrabhatta29-lab/AuraFlow-Wallpaper?style=for-the-badge&color=8B5CF6)](https://github.com/dhirendrabhatta29-lab/AuraFlow-Wallpaper/releases)
[![Android](https://img.shields.io/badge/Android-10%2B%20(AGSL%20on%2013%2B)-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-Compose%20%2B%20AGSL-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/)

</div>

---

## Screenshots

<p align="center">
  <img src="docs/screenshots/lockscreen_live.jpg" width="19%" alt="Live Lockscreen" />
  <img src="docs/screenshots/settings_hub.jpg" width="19%" alt="Settings Hub" />
  <img src="docs/screenshots/engine_styles.jpg" width="19%" alt="Engine & Styles" />
  <img src="docs/screenshots/lockscreen_clock.jpg" width="19%" alt="Lockscreen Clock" />
  <img src="docs/screenshots/permissions.jpg" width="19%" alt="Permissions" />
</p>

---

## Highlights

### Live Wallpaper & Generative Shaders
* **7 Core Wallpaper Styles:** `Blur`, `Gradient` (AGSL 4-color fluid mesh), `Living Art`, `Center Fade` (liquid-glass refractive lens), `Aurora`, `Editorial` (Swiss-grid poster), and `Retro CRT`.
* **5 Procedural Living Art Modes:** Transforms even low-resolution notification thumbnails into crisp native-resolution visuals — `Pixel Shift`, `Voronoi Glass`, `Halftone Pulse`, `Chromatic Silk`, and `Fluid Lava` (GPU-accelerated via Android 13+ AGSL `RuntimeShader` with automatic Canvas fallback).
* **Independent Home & Lockscreen Profiles:** Run different styles on your Home screen and Lockscreen, with smooth crossfade into calm frosted blur whenever playback pauses.
* **Offline / Blank Artwork Fallbacks:** Never shows a black screen — includes `Time-of-Day Sky` (dynamic sun/moon, stars, shooting stars, parallax clouds & 3-layer alpine peaks), `Expressive Mesh`, `Starfield Drift`, and `Topo Contours`.
* **Automatic HD Cover Lookup:** Automatically upgrades blurry third-party `MediaSession` thumbnails (`< 450px`) via **iTunes → Deezer → MusicBrainz Cover Art Archive** with local disk caching.

### Lockscreen Clocks, Bikram Sambat & Widgets
* **22 Lockscreen Clock Styles** organized into **Modern** (`iOS 26 Glass` with depth effect, `iOS 26 Tall`, `Devanagari`, `iOS Rails`, `ColorOS Bold`, `Pixel Stacked`, `Pixel Minimal`), **Expressive** (`XOS3 Bitmap`, `Word Clock`, `Bubble Pop`, `Binary Matrix`, `Neon Outline`, `Vertical Split`, `Retro Flip`, `Dot Matrix`, `Glass Capsule`, `Editorial Serif`), and **Analog** (`Nothing Analog`, `Endurance Dial`, `Field Watch`, `Swiss Rail`, `Orbit Solar`).
* **Accurate Bikram Sambat (BS) Calendar:** Locked to `Asia/Kathmandu` (`+05:45`) with verified BS 2080–2090 tables, Devanagari (`नेपाली`) / Romanized BS / Gregorian switching, and `±1 day` calibration.
* **Upcoming Calendar Events:** Displays your next event with smart relative dates (`Today`, `Tomorrow`, or upcoming BS/Gregorian date) in 4 styles: `Borderless`, `Stacked Glass`, `Frosted Pill`, and `Accent Bar`.
* **Rotating Mini Album Disc:** 6 animated disc styles (`Plain Circle`, `Squiggle Disc`, `Vinyl Record`, `Hologram CD`, `Liquid Squircle`, `Orbit Pulse`), freely positionable on Home or Lockscreen.
* **100×100 Precision Grid Editor:** Tap any widget on the live preview to select it and drag smoothly across a 100×100 coordinate grid with magnetic center snap and haptic feedback.

### Synced Lockscreen Lyrics
* **Metrolist-Inspired Floating Display:** Borderless active-line focus with per-word feathered horizontal sweep, subtle drop shadow, and optional Romanization/translation subtitle.
* **Multi-Provider Pipeline + Offline SQLite Cache:** Supports **Better Lyrics (TTML word-sync)**, **LRCLIB**, **NetEase (LRC + Romanization)**, **Kugou**, and custom REST endpoints.
* **Custom Typography & Sync:** Import any local `.ttf` / `.otf` font, adjust size/weight, and fine-tune sync with a `±1500ms` timing offset slider.

### Battery-First Architecture
* **0 FPS Idle Lockscreen:** Digital clocks wake strictly at the next-minute boundary while music is paused; Home screen sleeps completely when paused.
* **Zero Background Sensor Leaks:** `Visualizer` FFT audio capture and `TYPE_STEP_COUNTER` unregister immediately when the screen turns off or the surface is hidden.
* **Battery Saver Aware:** Automatically disables audio FFT capture and caps frame rate to 20 FPS when Android Power Save Mode is active.

---

## Permissions

| Permission | Purpose | Required? |
| :--- | :--- | :---: |
| **Notification Listener** | Reads active media playback state, track info, and album artwork | Yes |
| **Read Calendar** | Displays your next upcoming calendar event on the lockscreen | Optional |
| **Record Audio** | Real-time bass FFT beat pulse via Android `Visualizer` (falls back to rhythm groove if denied) | Optional |
| **Activity Recognition** | Live step counter for the optional watch-face stats pill | Optional |
| **Display Over Other Apps** | Optional OEM lockscreen overlay fallback | Optional |

---

## Building from Source

AuraFlow compiles both in **Android Studio** and natively on-device in **Termux** (OpenJDK 17 + Gradle 8.x + local `aapt2`).

### Termux (On-Device)
```bash
git clone https://github.com/dhirendrabhatta29-lab/AuraFlow-Wallpaper.git
cd AuraFlow-Wallpaper
gradle assembleRelease --no-daemon -Pandroid.aapt2FromMavenOverride=$(which aapt2)
```

### Android Studio / Desktop
```bash
./gradlew assembleDebug assembleRelease
```

---

## Changelog

See [CHANGELOG.md](CHANGELOG.md) for the complete version history from `v0.1.0` to `v1.0.0`.
