# AuraFlow Wallpaper

Live album-art reactive Android wallpaper & lockscreen synced lyrics engine built with **Material 3 Expressive** design.

## Features (v0.1 Foundation)
- **Media-Driven Live Wallpaper:** Reacts to currently playing media sessions and remembers the last played song's album artwork across pauses and restarts.
- **Live Animation <-> Paused Blur:** Animates fluidly while playing and smoothly settles into a battery-saving blurred artwork frame when paused/stopped.
- **4 Wallpaper Styles:** `Blur`, `Gradient`, `Living Art` (lightweight animation engine), and `Center Fade` (album artwork in center dissolving into blur).
- **Multi-Provider Synced Lyrics:** Modular chain supporting **LRCLIB**, **Better Lyrics** (word-level karaoke), **LyricLib/REST fallback**, and local SQLite caching.
- **Lockscreen Soft Dark Blur Scrim:** Dedicated radial feather + frosted blur behind animated lockscreen lyrics, plus an optional OEM overlay fallback.
- **Visual Controls:** Real-time wallpaper brightness, paused blur intensity, animation tempo, FPS cap, and lyrics backdrop darkness/softness.

## Quick Build on Termux
```bash
unzip AuraFlow-Wallpaper-v1.zip
cd AuraFlow-Wallpaper
echo "sdk.dir=$ANDROID_HOME" > local.properties
chmod +x scripts/termux-build.sh
./scripts/termux-build.sh --install
```

## Recommended GitHub Overhaul Roadmap
1. **`v0.1-foundation` (Initial Push):** Core wallpaper engine, 4 styles, MediaSession tracking, LRCLIB/Better Lyrics/LyricLib providers, Material 3 Expressive UI.
2. **`v0.2-agsl-shaders`:** Add Android 13+ AGSL (`RuntimeShader`) fluid mesh & liquid-glass refraction for Living Art and Gradient modes.
3. **`v0.3-lyrics-pro`:** Add TTML XML parser, NetEase/Kugou/Musixmatch plugin adapters, drag-to-reposition lockscreen lyrics anchor, and Romanization toggle.
4. **`v0.4-polish`:** Add adaptive Material 3 Expressive morphing shapes (`graphics-shapes`), Home vs Lockscreen independent style profiles, and GitHub Actions CI APK releases.
