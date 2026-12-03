package dev.dhire.auraflow.domain.repository

import android.content.Context
import dev.dhire.auraflow.domain.model.WallpaperSettings
import dev.dhire.auraflow.domain.model.WallpaperStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsRepository(context: Context) {

    private val prefs = context.getSharedPreferences("auraflow_settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<WallpaperSettings> = _settings.asStateFlow()

    private fun load(): WallpaperSettings {
        val defaultCsv = "better_lyrics,lrclib,netease,kugou,lyriclib"
        val providerCsv = prefs.getString("enabled_providers", defaultCsv) ?: defaultCsv
        val providers = providerCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        return WallpaperSettings(
            style = WallpaperStyle.fromId(prefs.getString("style", WallpaperStyle.GRADIENT.id)),
            separateLockscreenStyle = prefs.getBoolean("separate_lock_style", true),
            lockscreenStyle = WallpaperStyle.fromId(prefs.getString("lock_style", WallpaperStyle.CENTER_ARTWORK_BLUR.id)),
            brightness = prefs.getFloat("brightness", 0.85f).coerceIn(0.20f, 1.15f),
            pausedBlurIntensity = prefs.getFloat("paused_blur", 0.78f).coerceIn(0.25f, 1.0f),
            animationSpeed = prefs.getFloat("anim_speed", 0.85f).coerceIn(0.30f, 1.6f),
            targetFps = prefs.getInt("target_fps", 45).coerceIn(24, 60),
            useAgslShaders = prefs.getBoolean("use_agsl", true),
            liquidGlassIntensity = prefs.getFloat("liquid_glass", 0.72f).coerceIn(0f, 1.0f),
            enableLockscreenLyrics = prefs.getBoolean("lockscreen_lyrics", true),
            enableOverlayFallback = prefs.getBoolean("overlay_fallback", false),
            lyricsBackdropDarkness = prefs.getFloat("lyrics_backdrop_darkness", 0.56f).coerceIn(0f, 0.85f),
            lyricsBackdropSoftness = prefs.getFloat("lyrics_backdrop_softness", 0.75f).coerceIn(0.2f, 1.0f),
            lyricsVerticalAnchor = prefs.getFloat("lyrics_vertical_anchor", 0.68f).coerceIn(0.28f, 0.84f),
            showWordKaraoke = prefs.getBoolean("word_karaoke", true),
            showRomanization = prefs.getBoolean("show_romanization", true),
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
            .putBoolean("separate_lock_style", next.separateLockscreenStyle)
            .putString("lock_style", next.lockscreenStyle.id)
            .putFloat("brightness", next.brightness)
            .putFloat("paused_blur", next.pausedBlurIntensity)
            .putFloat("anim_speed", next.animationSpeed)
            .putInt("target_fps", next.targetFps)
            .putBoolean("use_agsl", next.useAgslShaders)
            .putFloat("liquid_glass", next.liquidGlassIntensity)
            .putBoolean("lockscreen_lyrics", next.enableLockscreenLyrics)
            .putBoolean("overlay_fallback", next.enableOverlayFallback)
            .putFloat("lyrics_backdrop_darkness", next.lyricsBackdropDarkness)
            .putFloat("lyrics_backdrop_softness", next.lyricsBackdropSoftness)
            .putFloat("lyrics_vertical_anchor", next.lyricsVerticalAnchor)
            .putBoolean("word_karaoke", next.showWordKaraoke)
            .putBoolean("show_romanization", next.showRomanization)
            .putString("enabled_providers", next.enabledProviders.joinToString(","))
            .putString("better_lyrics_url", next.betterLyricsEndpoint)
            .putString("lyriclib_url", next.customLyricLibEndpoint)
            .apply()
    }
}
