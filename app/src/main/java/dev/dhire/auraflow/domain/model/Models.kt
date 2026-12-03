package dev.dhire.auraflow.domain.model

import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock

enum class WallpaperStyle(
    val id: String,
    val label: String,
    val shortHint: String
) {
    BLUR("blur", "Blur", "Frosted depth"),
    GRADIENT("gradient", "Gradient", "AGSL fluid mesh"),
    ANIMATING_ARTWORK("animating_artwork", "Living Art", "Shader flow"),
    CENTER_ARTWORK_BLUR("center_blur", "Center Fade", "Liquid glass");

    companion object {
        fun fromId(id: String?): WallpaperStyle =
            entries.firstOrNull { it.id == id } ?: CENTER_ARTWORK_BLUR
    }
}

enum class DiscStyle(val id: String, val label: String) {
    PLAIN_CIRCLE("plain", "Plain Circle"),
    SQUIGGLE_RING("squiggle", "Squiggle"),
    VINYL_RECORD("vinyl", "Vinyl Record");

    companion object {
        fun fromId(id: String?): DiscStyle =
            entries.firstOrNull { it.id == id } ?: VINYL_RECORD
    }
}

enum class DiscCorner(val id: String, val label: String) {
    BOTTOM_LEFT("bottom_left", "Bottom Left"),
    BOTTOM_RIGHT("bottom_right", "Bottom Right"),
    TOP_LEFT("top_left", "Top Left"),
    TOP_RIGHT("top_right", "Top Right");

    companion object {
        fun fromId(id: String?): DiscCorner =
            entries.firstOrNull { it.id == id } ?: BOTTOM_LEFT
    }
}

data class PaletteColors(
    val primary: Int = Color.parseColor("#6D5CE7"),
    val secondary: Int = Color.parseColor("#2A1B4E"),
    val tertiary: Int = Color.parseColor("#D977A6"),
    val background: Int = Color.parseColor("#120E1E"),
    val onSurface: Int = Color.WHITE
)

data class TrackInfo(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val sourcePackage: String = ""
) {
    val cacheKey: String
        get() = "${artist.trim().lowercase()}|${title.trim().lowercase()}|${durationMs / 1000L}"

    val isValid: Boolean
        get() = title.isNotBlank() || artist.isNotBlank()
}

data class PlaybackSnapshot(
    val track: TrackInfo = TrackInfo(),
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val playbackSpeed: Float = 1f,
    val positionUpdateElapsedRealtime: Long = SystemClock.elapsedRealtime(),
    val artwork: Bitmap? = null,
    val palette: PaletteColors = PaletteColors(),
    val isDemo: Boolean = false
) {
    fun estimatedPositionMs(nowElapsedRealtime: Long = SystemClock.elapsedRealtime()): Long {
        if (!isPlaying) return positionMs.coerceAtLeast(0L)
        val delta = ((nowElapsedRealtime - positionUpdateElapsedRealtime) * playbackSpeed).toLong()
        val computed = (positionMs + delta).coerceAtLeast(0L)
        return if (track.durationMs > 0L) computed.coerceAtMost(track.durationMs) else computed
    }
}

data class LyricWord(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

data class LyricLine(
    val startMs: Long,
    val endMs: Long = Long.MAX_VALUE,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    val secondaryText: String? = null
) {
    val hasWordSync: Boolean get() = words.isNotEmpty()
}

data class LyricPayload(
    val trackKey: String,
    val providerId: String,
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val hasWordSync: Boolean = lines.any { it.hasWordSync }
)

data class WallpaperSettings(
    val style: WallpaperStyle = WallpaperStyle.GRADIENT,
    val separateLockscreenStyle: Boolean = true,
    val lockscreenStyle: WallpaperStyle = WallpaperStyle.CENTER_ARTWORK_BLUR,
    val brightness: Float = 0.85f,                 // 0.20f .. 1.15f
    val pausedBlurIntensity: Float = 0.78f,        // 0.25f .. 1.0f
    val animationSpeed: Float = 0.85f,             // 0.30f .. 1.6f
    val targetFps: Int = 45,                       // 24 .. 60
    val useAgslShaders: Boolean = true,
    val liquidGlassIntensity: Float = 0.72f,       // 0.0f .. 1.0f
    val enableLockscreenLyrics: Boolean = true,
    val enableOverlayFallback: Boolean = false,
    val lyricsBackdropDarkness: Float = 0.34f,     // 0.0f .. 0.75f (borderless soft gradient band)
    val lyricsBackdropSoftness: Float = 0.75f,     // 0.2f .. 1.0f
    val lyricsVerticalAnchor: Float = 0.72f,       // 0.28f .. 0.86f
    val showWordKaraoke: Boolean = true,
    val showRomanization: Boolean = true,
    // Rotating mini album-art disc (toggleable)
    val enableRotatingDisc: Boolean = true,
    val discStyle: DiscStyle = DiscStyle.VINYL_RECORD,
    val discCorner: DiscCorner = DiscCorner.BOTTOM_LEFT,
    val discSizeScale: Float = 1.0f,               // 0.7f .. 1.4f
    val discShowOnHome: Boolean = true,
    val discShowOnLockscreen: Boolean = false,
    val enabledProviders: List<String> = listOf("better_lyrics", "lrclib", "netease", "kugou", "lyriclib"),
    val betterLyricsEndpoint: String = "https://lyrics-api.boidu.dev/getLyrics",
    val customLyricLibEndpoint: String = "https://api.lyrics.ovh/v1"
) {
    fun effectiveStyle(isLockscreen: Boolean): WallpaperStyle =
        if (isLockscreen && separateLockscreenStyle) lockscreenStyle else style
}
