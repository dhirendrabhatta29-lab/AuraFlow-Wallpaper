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
    ANIMATING_ARTWORK("animating_artwork", "Living Art", "Generative art"),
    CENTER_ARTWORK_BLUR("center_blur", "Center Fade", "Liquid glass"),
    AURORA_RIBBONS("aurora", "Aurora", "Northern curtains"),
    EDITORIAL_POSTER("editorial", "Editorial", "Swiss cover"),
    RETRO_CRT("retro_crt", "Retro CRT", "Phosphor glow");

    companion object {
        fun fromId(id: String?): WallpaperStyle =
            entries.firstOrNull { it.id == id } ?: CENTER_ARTWORK_BLUR
    }
}

enum class LivingArtMode(val id: String, val label: String) {
    PIXEL_RIPPLES("pixel_ripples", "Pixel Shift"),
    VORONOI_GLASS("voronoi_glass", "Voronoi Glass"),
    HALFTONE_WAVE("halftone_wave", "Halftone Pulse"),
    CHROMATIC_SILK("chromatic_silk", "Chromatic Silk"),
    FLUID_LAVA("fluid_lava", "Fluid Lava");

    companion object {
        fun fromId(id: String?): LivingArtMode =
            entries.firstOrNull { it.id == id } ?: PIXEL_RIPPLES
    }
}

enum class FallbackWallpaperMode(val id: String, val label: String) {
    TIME_OF_DAY_SKY("sky", "Time-of-Day Sky"),
    EXPRESSIVE_MESH("mesh", "Expressive Mesh"),
    STARFIELD_DRIFT("stars", "Starfield Drift"),
    TOPO_CONTOURS("topo", "Topo Contours");

    companion object {
        fun fromId(id: String?): FallbackWallpaperMode =
            entries.firstOrNull { it.id == id } ?: TIME_OF_DAY_SKY
    }
}

enum class LyricFontWeight(val id: String, val label: String, val weightValue: Int) {
    LIGHT("light", "Light", 300),
    REGULAR("regular", "Regular", 400),
    MEDIUM("medium", "Medium", 500),
    BOLD("bold", "Bold", 700);

    companion object {
        fun fromId(id: String?): LyricFontWeight =
            entries.firstOrNull { it.id == id } ?: BOLD
    }
}

enum class QsTileAction(val id: String, val label: String) {
    CYCLE_STYLE("cycle_style", "Cycle Style"),
    TOGGLE_LYRICS("toggle_lyrics", "Toggle Lyrics"),
    TOGGLE_PAUSE_BLUR("toggle_pause_blur", "Force Calm Blur");

    companion object {
        fun fromId(id: String?): QsTileAction =
            entries.firstOrNull { it.id == id } ?: CYCLE_STYLE
    }
}

enum class DiscStyle(val id: String, val label: String) {
    PLAIN_CIRCLE("plain", "Plain Circle"),
    SQUIGGLE_BORDER("squiggle", "Squiggle Disc"),
    VINYL_RECORD("vinyl", "Vinyl Record"),
    CD_HOLOGRAM("cd_holo", "Hologram CD"),
    GLASS_SQUIRCLE("glass_squircle", "Liquid Squircle"),
    ORBIT_PULSE("orbit_pulse", "Orbit Pulse");

    companion object {
        fun fromId(id: String?): DiscStyle =
            entries.firstOrNull { it.id == id } ?: SQUIGGLE_BORDER
    }
}

enum class DateCalendarMode(val id: String, val label: String) {
    BS_ENGLISH("bs_en", "Bikram Sambat"),
    BS_NEPALI("bs_np", "नेपाली (BS)"),
    GREGORIAN("gregorian", "Gregorian");

    companion object {
        fun fromId(id: String?): DateCalendarMode =
            entries.firstOrNull { it.id == id } ?: BS_ENGLISH
    }
}

enum class CalendarWidgetStyle(val id: String, val label: String) {
    BORDERLESS("borderless", "Borderless"),
    STACKED_GLASS("stacked_glass", "Stacked Glass"),
    COMPACT_PILL("pill", "Frosted Pill"),
    MINIMAL_ACCENT("accent", "Accent Bar");

    companion object {
        fun fromId(id: String?): CalendarWidgetStyle =
            entries.firstOrNull { it.id == id } ?: BORDERLESS
    }
}

enum class ClockCategory(val label: String) {
    MODERN("Modern"),
    EXPRESSIVE("Expressive"),
    ANALOG("Analog")
}

enum class LockscreenClockStyle(
    val id: String,
    val label: String,
    val category: ClockCategory,
    val hasContinuousSeconds: Boolean = false
) {
    NONE("none", "Off", ClockCategory.MODERN),
    IOS_26_GLASS("ios_26_glass", "iOS 26 Glass", ClockCategory.MODERN),
    IOS_26_TALL("ios_26_tall", "iOS 26 Tall", ClockCategory.MODERN),
    IOS_DEVANAGARI("ios_devanagari", "Devanagari", ClockCategory.MODERN),
    IOS_RAILS("ios_rails", "iOS Rails", ClockCategory.MODERN),
    COLOROS_BOLD("coloros_bold", "ColorOS Bold", ClockCategory.MODERN),
    PIXEL_STACKED("pixel_stacked", "Pixel Stacked", ClockCategory.MODERN),
    PIXEL_PILL("pixel_pill", "Pixel Minimal", ClockCategory.MODERN),
    KWGT_XOS3("kwgt_xos3", "XOS3 Bitmap", ClockCategory.EXPRESSIVE),
    WORD_CLOCK("word_clock", "Word Clock", ClockCategory.EXPRESSIVE),
    BUBBLE_POP("bubble_pop", "Bubble Pop", ClockCategory.EXPRESSIVE),
    BINARY_MATRIX("binary_matrix", "Binary Matrix", ClockCategory.EXPRESSIVE),
    NEON_OUTLINE("neon_outline", "Neon Outline", ClockCategory.EXPRESSIVE),
    VERTICAL_SPLIT("vertical_split", "Vertical Split", ClockCategory.EXPRESSIVE),
    RETRO_FLIP("retro_flip", "Retro Flip", ClockCategory.EXPRESSIVE),
    DOT_MATRIX("dot_matrix", "Dot Matrix", ClockCategory.EXPRESSIVE),
    GLASS_CAPSULE("glass_capsule", "Glass Capsule", ClockCategory.EXPRESSIVE),
    EDITORIAL_SERIF("editorial_serif", "Editorial Serif", ClockCategory.EXPRESSIVE),
    NOTHING_ANALOG("nothing_analog", "Nothing Analog", ClockCategory.ANALOG, true),
    ENDURANCE_RING("endurance_ring", "Endurance Dial", ClockCategory.ANALOG, true),
    FIELD_WATCH("field_watch", "Field Watch", ClockCategory.ANALOG, true),
    SWISS_RAIL("swiss_rail", "Swiss Rail", ClockCategory.ANALOG, true),
    ORBIT_SOLAR("orbit_solar", "Orbit Solar", ClockCategory.ANALOG, true);

    companion object {
        fun fromId(id: String?): LockscreenClockStyle =
            entries.firstOrNull { it.id == id } ?: IOS_26_GLASS
    }
}

data class CalendarEventInfo(
    val title: String,
    val startTimeMs: Long,
    val isAllDay: Boolean = false
)

data class HealthStatsInfo(
    val stepsToday: Int = 0,
    val batteryPercent: Int = 100
)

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
    val isDemo: Boolean = false,
    val isHdArtwork: Boolean = false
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
    val style: WallpaperStyle = WallpaperStyle.ANIMATING_ARTWORK,
    val livingArtMode: LivingArtMode = LivingArtMode.PIXEL_RIPPLES,
    val livingArtDensity: Float = 0.55f,
    val separateLockscreenStyle: Boolean = true,
    val lockscreenStyle: WallpaperStyle = WallpaperStyle.CENTER_ARTWORK_BLUR,
    val brightness: Float = 0.85f,
    val pausedBlurIntensity: Float = 0.78f,
    val forceCalmBlur: Boolean = false,
    val animationSpeed: Float = 0.85f,
    val targetFps: Int = 36,                       // Battery-smart default (24..60)
    val useAgslShaders: Boolean = true,
    val liquidGlassIntensity: Float = 0.72f,
    val enableHdArtworkLookup: Boolean = true,
    val enableAudioReactive: Boolean = true,
    val audioBeatSensitivity: Float = 0.75f,
    val fallbackMode: FallbackWallpaperMode = FallbackWallpaperMode.TIME_OF_DAY_SKY,
    val forceFallbackPreview: Boolean = false,
    val qsTileAction: QsTileAction = QsTileAction.CYCLE_STYLE,
    // Lockscreen Lyrics
    val enableLockscreenLyrics: Boolean = true,
    val enableOverlayFallback: Boolean = false,
    val lyricsBackdropDarkness: Float = 0.34f,
    val lyricsBackdropSoftness: Float = 0.75f,
    val lyricsAnchorX: Float = 0.50f,
    val lyricsVerticalAnchor: Float = 0.74f,
    val lyricsFontSizeScale: Float = 1.0f,
    val lyricsFontWeight: LyricFontWeight = LyricFontWeight.BOLD,
    val customLyricFontPath: String = "",
    val customLyricFontName: String = "",
    val lyricsOffsetMs: Int = 0,
    val showWordKaraoke: Boolean = true,
    val showRomanization: Boolean = true,
    // Lockscreen Clock, Bikram Sambat Date, Calendar Event Styles & Stats
    val lockscreenClockStyle: LockscreenClockStyle = LockscreenClockStyle.IOS_26_GLASS,
    val showClockDate: Boolean = true,
    val dateCalendarMode: DateCalendarMode = DateCalendarMode.BS_ENGLISH,
    val bsDayOffset: Int = 0,
    val clockScale: Float = 1.0f,
    val clockAnchorX: Float = 0.50f,
    val clockAnchorY: Float = 0.28f,
    val enableCalendarWidget: Boolean = true,
    val calendarWidgetStyle: CalendarWidgetStyle = CalendarWidgetStyle.BORDERLESS,
    val calendarAnchorX: Float = 0.50f,
    val calendarAnchorY: Float = 0.45f,
    val enableWatchStats: Boolean = false,
    val statsAnchorX: Float = 0.50f,
    val statsAnchorY: Float = 0.52f,
    // Rotating Mini Disc
    val enableRotatingDisc: Boolean = true,
    val discStyle: DiscStyle = DiscStyle.SQUIGGLE_BORDER,
    val discAnchorX: Float = 0.17f,
    val discAnchorY: Float = 0.84f,
    val discSizeScale: Float = 1.0f,
    val discShadowAlpha: Float = 0.0f,
    val discShowOnHome: Boolean = true,
    val discShowOnLockscreen: Boolean = false,
    // Haptics & Providers
    val enableHaptics: Boolean = true,
    val enabledProviders: List<String> = listOf("better_lyrics", "lrclib", "netease", "kugou", "lyriclib"),
    val betterLyricsEndpoint: String = "https://lyrics-api.boidu.dev/getLyrics",
    val customLyricLibEndpoint: String = "https://api.lyrics.ovh/v1"
) {
    fun effectiveStyle(isLockscreen: Boolean): WallpaperStyle =
        if (isLockscreen && separateLockscreenStyle) lockscreenStyle else style
}
