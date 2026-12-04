package dev.dhire.auraflow.domain.repository

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import dev.dhire.auraflow.domain.model.CalendarWidgetStyle
import dev.dhire.auraflow.domain.model.DateCalendarMode
import dev.dhire.auraflow.domain.model.DiscStyle
import dev.dhire.auraflow.domain.model.FallbackWallpaperMode
import dev.dhire.auraflow.domain.model.LivingArtMode
import dev.dhire.auraflow.domain.model.LockscreenClockStyle
import dev.dhire.auraflow.domain.model.LyricFontWeight
import dev.dhire.auraflow.domain.model.QsTileAction
import dev.dhire.auraflow.domain.model.WallpaperSettings
import dev.dhire.auraflow.domain.model.WallpaperStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("auraflow_settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<WallpaperSettings> = _settings.asStateFlow()

    init {
        val filter = IntentFilter(ACTION_SETTINGS_SYNC)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                _settings.value = load()
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            appContext.registerReceiver(receiver, filter)
        }
    }

    private fun load(): WallpaperSettings {
        val defaultCsv = "better_lyrics,lrclib,netease,kugou,lyriclib"
        val providerCsv = prefs.getString("enabled_providers", defaultCsv) ?: defaultCsv
        val providers = providerCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        return WallpaperSettings(
            style = WallpaperStyle.fromId(prefs.getString("style", WallpaperStyle.ANIMATING_ARTWORK.id)),
            livingArtMode = LivingArtMode.fromId(prefs.getString("living_art_mode", LivingArtMode.PIXEL_RIPPLES.id)),
            livingArtDensity = prefs.getFloat("living_art_density", 0.55f).coerceIn(0.20f, 1.0f),
            separateLockscreenStyle = prefs.getBoolean("separate_lock_style", true),
            lockscreenStyle = WallpaperStyle.fromId(prefs.getString("lock_style", WallpaperStyle.CENTER_ARTWORK_BLUR.id)),
            brightness = prefs.getFloat("brightness", 0.85f).coerceIn(0.20f, 1.15f),
            pausedBlurIntensity = prefs.getFloat("paused_blur", 0.78f).coerceIn(0.25f, 1.0f),
            forceCalmBlur = prefs.getBoolean("force_calm_blur", false),
            animationSpeed = prefs.getFloat("anim_speed", 0.85f).coerceIn(0.30f, 1.6f),
            targetFps = prefs.getInt("target_fps", 36).coerceIn(24, 60),
            useAgslShaders = prefs.getBoolean("use_agsl", true),
            liquidGlassIntensity = prefs.getFloat("liquid_glass", 0.72f).coerceIn(0f, 1.0f),
            enableHdArtworkLookup = prefs.getBoolean("hd_art_lookup", true),
            enableAudioReactive = prefs.getBoolean("audio_reactive", true),
            audioBeatSensitivity = prefs.getFloat("audio_beat_sens", 0.75f).coerceIn(0.2f, 1.5f),
            fallbackMode = FallbackWallpaperMode.fromId(prefs.getString("fallback_mode", FallbackWallpaperMode.TIME_OF_DAY_SKY.id)),
            forceFallbackPreview = prefs.getBoolean("force_fallback_preview", false),
            qsTileAction = QsTileAction.fromId(prefs.getString("qs_tile_action", QsTileAction.CYCLE_STYLE.id)),
            enableLockscreenLyrics = prefs.getBoolean("lockscreen_lyrics", true),
            enableOverlayFallback = prefs.getBoolean("overlay_fallback", false),
            lyricsBackdropDarkness = prefs.getFloat("lyrics_backdrop_darkness", 0.34f).coerceIn(0f, 0.75f),
            lyricsBackdropSoftness = prefs.getFloat("lyrics_backdrop_softness", 0.75f).coerceIn(0.2f, 1.0f),
            lyricsAnchorX = prefs.getFloat("lyrics_anchor_x", 0.50f).coerceIn(0.18f, 0.82f),
            lyricsVerticalAnchor = prefs.getFloat("lyrics_vertical_anchor", 0.74f).coerceIn(0.22f, 0.88f),
            lyricsFontSizeScale = prefs.getFloat("lyrics_font_scale", 1.0f).coerceIn(0.70f, 1.45f),
            lyricsFontWeight = LyricFontWeight.fromId(prefs.getString("lyrics_font_weight", LyricFontWeight.BOLD.id)),
            customLyricFontPath = prefs.getString("custom_lyric_font_path", "") ?: "",
            customLyricFontName = prefs.getString("custom_lyric_font_name", "") ?: "",
            lyricsOffsetMs = prefs.getInt("lyrics_offset_ms", 0).coerceIn(-1500, 1500),
            showWordKaraoke = prefs.getBoolean("word_karaoke", true),
            showRomanization = prefs.getBoolean("show_romanization", true),
            lockscreenClockStyle = LockscreenClockStyle.fromId(prefs.getString("clock_style", LockscreenClockStyle.IOS_26_GLASS.id)),
            showClockDate = prefs.getBoolean("show_clock_date", true),
            dateCalendarMode = DateCalendarMode.fromId(prefs.getString("date_cal_mode", DateCalendarMode.BS_ENGLISH.id)),
            bsDayOffset = prefs.getInt("bs_day_offset", 0).coerceIn(-1, 1),
            clockScale = prefs.getFloat("clock_scale", 1.0f).coerceIn(0.65f, 1.45f),
            clockAnchorX = prefs.getFloat("clock_anchor_x", 0.50f).coerceIn(0.18f, 0.82f),
            clockAnchorY = prefs.getFloat("clock_anchor_y", 0.28f).coerceIn(0.12f, 0.82f),
            enableCalendarWidget = prefs.getBoolean("enable_calendar_widget", true),
            calendarWidgetStyle = CalendarWidgetStyle.fromId(prefs.getString("cal_widget_style", CalendarWidgetStyle.BORDERLESS.id)),
            calendarAnchorX = prefs.getFloat("calendar_anchor_x", 0.50f).coerceIn(0.18f, 0.82f),
            calendarAnchorY = prefs.getFloat("calendar_anchor_y", 0.45f).coerceIn(0.14f, 0.88f),
            enableWatchStats = prefs.getBoolean("enable_watch_stats", false),
            statsAnchorX = prefs.getFloat("stats_anchor_x", 0.50f).coerceIn(0.18f, 0.82f),
            statsAnchorY = prefs.getFloat("stats_anchor_y", 0.52f).coerceIn(0.14f, 0.88f),
            enableRotatingDisc = prefs.getBoolean("enable_rotating_disc", true),
            discStyle = DiscStyle.fromId(prefs.getString("disc_style", DiscStyle.SQUIGGLE_BORDER.id)),
            discAnchorX = prefs.getFloat("disc_anchor_x", 0.17f).coerceIn(0.10f, 0.90f),
            discAnchorY = prefs.getFloat("disc_anchor_y", 0.84f).coerceIn(0.12f, 0.90f),
            discSizeScale = prefs.getFloat("disc_size_scale", 1.0f).coerceIn(0.7f, 1.4f),
            discShadowAlpha = prefs.getFloat("disc_shadow_alpha", 0.0f).coerceIn(0f, 1f),
            discShowOnHome = prefs.getBoolean("disc_show_home", true),
            discShowOnLockscreen = prefs.getBoolean("disc_show_lock", false),
            enableHaptics = prefs.getBoolean("enable_haptics", true),
            enabledProviders = providers.ifEmpty { listOf("better_lyrics", "lrclib", "netease", "kugou", "lyriclib") },
            betterLyricsEndpoint = prefs.getString("better_lyrics_url", "https://lyrics-api.boidu.dev/getLyrics")
                ?: "https://lyrics-api.boidu.dev/getLyrics",
            customLyricLibEndpoint = prefs.getString("lyriclib_url", "https://api.lyrics.ovh/v1")
                ?: "https://api.lyrics.ovh/v1"
        )
    }

    fun update(transform: (WallpaperSettings) -> WallpaperSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putString("style", next.style.id)
            .putString("living_art_mode", next.livingArtMode.id)
            .putFloat("living_art_density", next.livingArtDensity)
            .putBoolean("separate_lock_style", next.separateLockscreenStyle)
            .putString("lock_style", next.lockscreenStyle.id)
            .putFloat("brightness", next.brightness)
            .putFloat("paused_blur", next.pausedBlurIntensity)
            .putBoolean("force_calm_blur", next.forceCalmBlur)
            .putFloat("anim_speed", next.animationSpeed)
            .putInt("target_fps", next.targetFps)
            .putBoolean("use_agsl", next.useAgslShaders)
            .putFloat("liquid_glass", next.liquidGlassIntensity)
            .putBoolean("hd_art_lookup", next.enableHdArtworkLookup)
            .putBoolean("audio_reactive", next.enableAudioReactive)
            .putFloat("audio_beat_sens", next.audioBeatSensitivity)
            .putString("fallback_mode", next.fallbackMode.id)
            .putBoolean("force_fallback_preview", next.forceFallbackPreview)
            .putString("qs_tile_action", next.qsTileAction.id)
            .putBoolean("lockscreen_lyrics", next.enableLockscreenLyrics)
            .putBoolean("overlay_fallback", next.enableOverlayFallback)
            .putFloat("lyrics_backdrop_darkness", next.lyricsBackdropDarkness)
            .putFloat("lyrics_backdrop_softness", next.lyricsBackdropSoftness)
            .putFloat("lyrics_anchor_x", next.lyricsAnchorX)
            .putFloat("lyrics_vertical_anchor", next.lyricsVerticalAnchor)
            .putFloat("lyrics_font_scale", next.lyricsFontSizeScale)
            .putString("lyrics_font_weight", next.lyricsFontWeight.id)
            .putString("custom_lyric_font_path", next.customLyricFontPath)
            .putString("custom_lyric_font_name", next.customLyricFontName)
            .putInt("lyrics_offset_ms", next.lyricsOffsetMs)
            .putBoolean("word_karaoke", next.showWordKaraoke)
            .putBoolean("show_romanization", next.showRomanization)
            .putString("clock_style", next.lockscreenClockStyle.id)
            .putBoolean("show_clock_date", next.showClockDate)
            .putString("date_cal_mode", next.dateCalendarMode.id)
            .putInt("bs_day_offset", next.bsDayOffset)
            .putFloat("clock_scale", next.clockScale)
            .putFloat("clock_anchor_x", next.clockAnchorX)
            .putFloat("clock_anchor_y", next.clockAnchorY)
            .putBoolean("enable_calendar_widget", next.enableCalendarWidget)
            .putString("cal_widget_style", next.calendarWidgetStyle.id)
            .putFloat("calendar_anchor_x", next.calendarAnchorX)
            .putFloat("calendar_anchor_y", next.calendarAnchorY)
            .putBoolean("enable_watch_stats", next.enableWatchStats)
            .putFloat("stats_anchor_x", next.statsAnchorX)
            .putFloat("stats_anchor_y", next.statsAnchorY)
            .putBoolean("enable_rotating_disc", next.enableRotatingDisc)
            .putString("disc_style", next.discStyle.id)
            .putFloat("disc_anchor_x", next.discAnchorX)
            .putFloat("disc_anchor_y", next.discAnchorY)
            .putFloat("disc_size_scale", next.discSizeScale)
            .putFloat("disc_shadow_alpha", next.discShadowAlpha)
            .putBoolean("disc_show_home", next.discShowOnHome)
            .putBoolean("disc_show_lock", next.discShowOnLockscreen)
            .putBoolean("enable_haptics", next.enableHaptics)
            .putString("enabled_providers", next.enabledProviders.joinToString(","))
            .putString("better_lyrics_url", next.betterLyricsEndpoint)
            .putString("lyriclib_url", next.customLyricLibEndpoint)
            .commit()
        appContext.sendBroadcast(Intent(ACTION_SETTINGS_SYNC).setPackage(appContext.packageName))
    }

    companion object {
        const val ACTION_SETTINGS_SYNC = "dev.dhire.auraflow.ACTION_SETTINGS_SYNC"
    }
}
