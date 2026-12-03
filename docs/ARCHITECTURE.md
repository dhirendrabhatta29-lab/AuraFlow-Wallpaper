# AuraFlow Architecture

## 1. Design Principles
- **Zero-KSP / Termux-First Compilation:** Uses Kotlin 2.0.21 + Compose Compiler plugin, `org.json`, and Android `SQLiteOpenHelper` so ARM64 Termux builds cleanly without x86_64 native annotation processor crashes.
- **Single Shared Renderer:** `AuraFlowRenderer` draws both the `WallpaperService` surface and the in-app Compose live preview Canvas—ensuring 1:1 visual fidelity when tweaking brightness, blur, or lyrics scrim softness.
- **Battery-Conscious State Machine:** `playActivityFactor` glides `1f -> 0f` when music pauses/stops, smoothly transitioning any active mode into a calm blurred album artwork frame before halting the draw loop completely.

## 2. Wallpaper Styles
| Style | Active (`STATE_PLAYING`) | Stopped / Paused |
|---|---|---|
| **Blur** | Layered soft + heavy StackBlur with gentle breathing parallax & accent orb | Calm full-screen album blur |
| **Gradient** | 4-swatch Palette mesh gradient + drifting organic blobs | Smooth crossfade to blurred album art |
| **Living Art** | Harmonic Ken Burns drift, breathing zoom, aura veil & floating light waves | Smooth crossfade to blurred album art |
| **Center Fade** | Centered rounded album art pulsing and dissolving radially into full-screen blur | Full-screen calm blur |

## 3. Modular Lyrics Pipeline
1. **Local SQLite Cache (`LyricsCacheDb`)** — instant repeat playback lookup.
2. **LRCLIB (`LrclibProvider`)** — exact `/api/get` lookup with `/api/search` fuzzy fallback.
3. **Better Lyrics (`BetterLyricsProvider`)** — word/syllable-synced JSON + LRC adapter with configurable endpoint.
4. **LyricLib Fallback (`LyricLibProvider`)** — pluggable REST adapter for community/custom lyric endpoints.

## 4. Lockscreen Lyrics & Soft Dark Blur Backdrop
- Rendered inside `LockscreenLyricsRenderer` using `KeyguardManager.isKeyguardLocked`.
- Draws a **radial soft dark feather + frosted blurred inner card** behind the lyric block so white text and karaoke sweeps remain crisp over bright album covers.
- Includes optional `LockscreenLyricsOverlayService` (`SYSTEM_ALERT_WINDOW`) for OEM lockscreens (e.g., Samsung One UI) that cover or dim the wallpaper layer.
