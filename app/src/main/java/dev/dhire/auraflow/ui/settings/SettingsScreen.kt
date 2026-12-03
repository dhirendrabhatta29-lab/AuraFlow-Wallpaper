package dev.dhire.auraflow.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import dev.dhire.auraflow.AuraFlowApp
import dev.dhire.auraflow.domain.model.DiscCorner
import dev.dhire.auraflow.domain.model.DiscStyle
import dev.dhire.auraflow.domain.model.FallbackWallpaperMode
import dev.dhire.auraflow.domain.model.LivingArtMode
import dev.dhire.auraflow.domain.model.LockscreenClockStyle
import dev.dhire.auraflow.domain.model.LyricFontWeight
import dev.dhire.auraflow.domain.model.PlaybackSnapshot
import dev.dhire.auraflow.domain.model.QsTileAction
import dev.dhire.auraflow.domain.model.WallpaperSettings
import dev.dhire.auraflow.ui.components.AuraHaptics
import dev.dhire.auraflow.ui.components.ExpressiveGlassTile
import dev.dhire.auraflow.ui.components.LiveBlurredAppBackdrop
import dev.dhire.auraflow.ui.components.TactileExpressiveSlider
import dev.dhire.auraflow.wallpaper.AgslShaderEngine
import dev.dhire.auraflow.wallpaper.LockscreenLyricsOverlayService
import java.io.File
import java.io.FileOutputStream

enum class SettingsSection(val title: String) {
    HUB("Settings"),
    APPEARANCE("Engine & Styles"),
    DISC("Rotating Disc"),
    LYRICS("Lyrics & Fonts"),
    CLOCK_WIDGETS("Lockscreen Clock"),
    PERMISSIONS("Permissions & System")
}

@Composable
fun SettingsScreen(
    snapshot: PlaybackSnapshot,
    settings: WallpaperSettings,
    lyricsStatus: String,
    initialSection: SettingsSection = SettingsSection.HUB,
    onUpdateSettings: ((WallpaperSettings) -> WallpaperSettings) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val app = remember { AuraFlowApp.from(context) }

    var section by remember(initialSection) { mutableStateOf(initialSection) }
    var cachedCount by remember { mutableIntStateOf(app.lyricsRepository.cachedCount()) }
    var hasAudioPerm by remember { mutableStateOf(app.audioBeatEngine.hasAudioPermission()) }
    var hasCalPerm by remember { mutableStateOf(app.lockscreenData.hasCalendarPermission()) }
    var hasActPerm by remember { mutableStateOf(app.lockscreenData.hasActivityPermission()) }

    val audioPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasAudioPerm = it }
    val calPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasCalPerm = it
        if (it) app.lockscreenData.refreshIfNeeded(force = true)
    }
    val actPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasActPerm = it
        if (it) app.lockscreenData.refreshIfNeeded(force = true)
    }

    // Custom .ttf / .otf Font Picker
    val fontPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                var displayName = "Custom Font"
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) displayName = c.getString(0) ?: displayName
                }
                val dest = File(context.filesDir, "custom_lyric_font.ttf")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                }
                onUpdateSettings { it.copy(customLyricFontPath = dest.absolutePath, customLyricFontName = displayName) }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LiveBlurredAppBackdrop(artwork = snapshot.artwork, palette = snapshot.palette)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FilledTonalIconButton(
                    onClick = {
                        AuraHaptics.click(view, settings.enableHaptics)
                        if (section == SettingsSection.HUB) onBack() else section = SettingsSection.HUB
                    },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.White.copy(alpha = 0.12f),
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(section.title, style = MaterialTheme.typography.headlineMedium, color = Color.White)
            }

            AnimatedContent(
                targetState = section,
                transitionSpec = {
                    (fadeIn() + slideInHorizontally { it / 6 }) togetherWith (fadeOut() + slideOutHorizontally { -it / 6 })
                },
                label = "settingsSubMenu"
            ) { activeSec ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (activeSec) {
                        SettingsSection.HUB -> {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ExpressiveGlassTile(
                                    icon = Icons.Rounded.Tune,
                                    title = "Engine & Styles",
                                    subtitle = "AGSL, Living Art, Fallback",
                                    hapticsEnabled = settings.enableHaptics,
                                    onClick = { section = SettingsSection.APPEARANCE },
                                    modifier = Modifier.weight(1f)
                                )
                                ExpressiveGlassTile(
                                    icon = Icons.Rounded.Album,
                                    title = "Rotating Disc",
                                    subtitle = settings.discStyle.label,
                                    hapticsEnabled = settings.enableHaptics,
                                    highlighted = settings.enableRotatingDisc,
                                    onClick = { section = SettingsSection.DISC },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ExpressiveGlassTile(
                                    icon = Icons.Rounded.Subtitles,
                                    title = "Lyrics & Fonts",
                                    subtitle = lyricsStatus,
                                    hapticsEnabled = settings.enableHaptics,
                                    highlighted = settings.enableLockscreenLyrics,
                                    onClick = { section = SettingsSection.LYRICS },
                                    modifier = Modifier.weight(1f)
                                )
                                ExpressiveGlassTile(
                                    icon = Icons.Rounded.Schedule,
                                    title = "Lock Clock",
                                    subtitle = settings.lockscreenClockStyle.label,
                                    hapticsEnabled = settings.enableHaptics,
                                    highlighted = settings.lockscreenClockStyle != LockscreenClockStyle.NONE,
                                    onClick = { section = SettingsSection.CLOCK_WIDGETS },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            ExpressiveGlassTile(
                                icon = Icons.Rounded.Security,
                                title = "Permissions, QS Tile & Haptics",
                                subtitle = "Media, Calendar, Audio, Tile Action",
                                hapticsEnabled = settings.enableHaptics,
                                onClick = { section = SettingsSection.PERMISSIONS },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        SettingsSection.APPEARANCE -> {
                            GlassPanel(title = "Living Art & Offline Fallback") {
                                Text("Living Art Generator", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(0.7f))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(LivingArtMode.entries) { mode ->
                                        FilterChip(
                                            selected = settings.livingArtMode == mode,
                                            onClick = { AuraHaptics.click(view, settings.enableHaptics); onUpdateSettings { it.copy(livingArtMode = mode) } },
                                            label = { Text(mode.label) }
                                        )
                                    }
                                }
                                TactileExpressiveSlider("Pattern Density", settings.livingArtDensity, 0.2f..1.0f, "${(settings.livingArtDensity * 100).toInt()}%", settings.enableHaptics, { v -> onUpdateSettings { it.copy(livingArtDensity = v) } })

                                Text("Offline / Blank Cover Fallback", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(0.7f))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(FallbackWallpaperMode.entries) { fb ->
                                        FilterChip(
                                            selected = settings.fallbackMode == fb,
                                            onClick = { AuraHaptics.click(view, settings.enableHaptics); onUpdateSettings { it.copy(fallbackMode = fb) } },
                                            label = { Text(fb.label) }
                                        )
                                    }
                                }
                                ToggleRow("Preview Offline Fallback", settings.forceFallbackPreview, settings.enableHaptics) { v -> onUpdateSettings { it.copy(forceFallbackPreview = v) } }
                            }

                            GlassPanel(title = "Shaders, HD Covers & Audio Beat") {
                                ToggleRow("Independent Lockscreen Style", settings.separateLockscreenStyle, settings.enableHaptics) { v -> onUpdateSettings { it.copy(separateLockscreenStyle = v) } }
                                ToggleRow("Auto HD Cover Lookup", settings.enableHdArtworkLookup, settings.enableHaptics) { v -> onUpdateSettings { it.copy(enableHdArtworkLookup = v) } }
                                ToggleRow("Audio-Reactive Beat Pulse", settings.enableAudioReactive, settings.enableHaptics) { v -> onUpdateSettings { it.copy(enableAudioReactive = v) } }
                                if (settings.enableAudioReactive) {
                                    TactileExpressiveSlider("Beat Sensitivity", settings.audioBeatSensitivity, 0.2f..1.5f, "${(settings.audioBeatSensitivity * 100).toInt()}%", settings.enableHaptics, { v -> onUpdateSettings { it.copy(audioBeatSensitivity = v) } })
                                }
                                if (AgslShaderEngine.isSupported) {
                                    ToggleRow("AGSL GPU Shaders (Android 13+)", settings.useAgslShaders, settings.enableHaptics) { v -> onUpdateSettings { it.copy(useAgslShaders = v) } }
                                }
                                TactileExpressiveSlider("Liquid Glass Refraction", settings.liquidGlassIntensity, 0f..1f, "${(settings.liquidGlassIntensity * 100).toInt()}%", settings.enableHaptics, { v -> onUpdateSettings { it.copy(liquidGlassIntensity = v) } })
                                TactileExpressiveSlider("Paused Blur Intensity", settings.pausedBlurIntensity, 0.25f..1f, "${(settings.pausedBlurIntensity * 100).toInt()}%", settings.enableHaptics, { v -> onUpdateSettings { it.copy(pausedBlurIntensity = v) } })
                                TactileExpressiveSlider("Animation Tempo", settings.animationSpeed, 0.3f..1.6f, String.format("%.2fx", settings.animationSpeed), settings.enableHaptics, { v -> onUpdateSettings { it.copy(animationSpeed = v) } })
                                TactileExpressiveSlider("Frame Rate Cap", settings.targetFps.toFloat(), 24f..60f, "${settings.targetFps} FPS", settings.enableHaptics, { v -> onUpdateSettings { it.copy(targetFps = v.toInt()) } }, steps = 2)
                            }
                        }

                        SettingsSection.DISC -> {
                            GlassPanel(title = "Rotating Mini Artwork") {
                                ToggleRow("Enable Rotating Disc", settings.enableRotatingDisc, settings.enableHaptics) { v -> onUpdateSettings { it.copy(enableRotatingDisc = v) } }
                                if (settings.enableRotatingDisc) {
                                    Text("Disc Animation Style", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(0.7f))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(DiscStyle.entries) { st ->
                                            FilterChip(
                                                selected = settings.discStyle == st,
                                                onClick = { AuraHaptics.click(view, settings.enableHaptics); onUpdateSettings { it.copy(discStyle = st) } },
                                                label = { Text(st.label) }
                                            )
                                        }
                                    }
                                    Text("Corner Anchor", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(0.7f))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(DiscCorner.entries) { c ->
                                            FilterChip(
                                                selected = settings.discCorner == c,
                                                onClick = { AuraHaptics.click(view, settings.enableHaptics); onUpdateSettings { it.copy(discCorner = c) } },
                                                label = { Text(c.label) }
                                            )
                                        }
                                    }
                                    TactileExpressiveSlider("Disc Size", settings.discSizeScale, 0.7f..1.4f, "${(settings.discSizeScale * 100).toInt()}%", settings.enableHaptics, { v -> onUpdateSettings { it.copy(discSizeScale = v) } })
                                    ToggleRow("Show on Home Screen", settings.discShowOnHome, settings.enableHaptics) { v -> onUpdateSettings { it.copy(discShowOnHome = v) } }
                                    ToggleRow("Show on Lockscreen", settings.discShowOnLockscreen, settings.enableHaptics) { v -> onUpdateSettings { it.copy(discShowOnLockscreen = v) } }
                                }
                            }
                        }

                        SettingsSection.LYRICS -> {
                            GlassPanel(title = "Typography & Placement ($lyricsStatus)") {
                                ToggleRow("Lockscreen Lyrics", settings.enableLockscreenLyrics, settings.enableHaptics) { v -> onUpdateSettings { it.copy(enableLockscreenLyrics = v) } }
                                ToggleRow("Metrolist Word Sweep", settings.showWordKaraoke, settings.enableHaptics) { v -> onUpdateSettings { it.copy(showWordKaraoke = v) } }
                                ToggleRow("Romanization Line", settings.showRomanization, settings.enableHaptics) { v -> onUpdateSettings { it.copy(showRomanization = v) } }

                                // Custom .ttf / .otf font picker
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Custom Lyric Font (.ttf)", style = MaterialTheme.typography.titleMedium, color = Color.White)
                                        Text(
                                            settings.customLyricFontName.ifBlank { "System Sans-Serif" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(0.7f)
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (settings.customLyricFontPath.isNotBlank()) {
                                            FilledTonalIconButton(onClick = {
                                                AuraHaptics.click(view, settings.enableHaptics)
                                                onUpdateSettings { it.copy(customLyricFontPath = "", customLyricFontName = "") }
                                            }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Reset Font")
                                            }
                                        }
                                        FilledTonalButton(onClick = {
                                            AuraHaptics.click(view, settings.enableHaptics)
                                            fontPickerLauncher.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "*/*"))
                                        }) {
                                            Icon(Icons.Rounded.FontDownload, contentDescription = "Pick TTF")
                                        }
                                    }
                                }

                                TactileExpressiveSlider("Font Size", settings.lyricsFontSizeScale, 0.70f..1.45f, "${(settings.lyricsFontSizeScale * 100).toInt()}%", settings.enableHaptics, { v -> onUpdateSettings { it.copy(lyricsFontSizeScale = v) } })

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(LyricFontWeight.entries) { w ->
                                        FilterChip(
                                            selected = settings.lyricsFontWeight == w,
                                            onClick = { AuraHaptics.click(view, settings.enableHaptics); onUpdateSettings { it.copy(lyricsFontWeight = w) } },
                                            label = { Text(w.label) }
                                        )
                                    }
                                }

                                val sign = if (settings.lyricsOffsetMs > 0) "+" else ""
                                TactileExpressiveSlider("Sync Offset", settings.lyricsOffsetMs.toFloat(), -1500f..1500f, "$sign${settings.lyricsOffsetMs} ms", settings.enableHaptics, { v -> onUpdateSettings { it.copy(lyricsOffsetMs = (v.toInt() / 50) * 50) } })
                                TactileExpressiveSlider("Horizontal Position (X)", settings.lyricsAnchorX, 0.18f..0.82f, "${(settings.lyricsAnchorX * 100).toInt()}%", settings.enableHaptics, { v -> onUpdateSettings { it.copy(lyricsAnchorX = v) } })
                                TactileExpressiveSlider("Vertical Position (Y)", settings.lyricsVerticalAnchor, 0.22f..0.88f, "${(settings.lyricsVerticalAnchor * 100).toInt()}%", settings.enableHaptics, { v -> onUpdateSettings { it.copy(lyricsVerticalAnchor = v) } })
                                TactileExpressiveSlider("Soft Scrim Feather", settings.lyricsBackdropSoftness, 0.2f..1f, "${(settings.lyricsBackdropSoftness * 100).toInt()}%", settings.enableHaptics, { v -> onUpdateSettings { it.copy(lyricsBackdropSoftness = v) } })
                            }

                            GlassPanel(title = "Providers & Cache") {
                                ProviderToggle("better_lyrics", "Better Lyrics (TTML)", settings.enabledProviders, settings.enableHaptics) { u -> onUpdateSettings { it.copy(enabledProviders = u) } }
                                ProviderToggle("lrclib", "LRCLIB (Synced LRC)", settings.enabledProviders, settings.enableHaptics) { u -> onUpdateSettings { it.copy(enabledProviders = u) } }
                                ProviderToggle("netease", "NetEase (LRC + Roma)", settings.enabledProviders, settings.enableHaptics) { u -> onUpdateSettings { it.copy(enabledProviders = u) } }
                                ProviderToggle("kugou", "Kugou (Fallback LRC)", settings.enabledProviders, settings.enableHaptics) { u -> onUpdateSettings { it.copy(enabledProviders = u) } }
                                ProviderToggle("lyriclib", "LyricLib Custom REST", settings.enabledProviders, settings.enableHaptics) { u -> onUpdateSettings { it.copy(enabledProviders = u) } }
                                OutlinedTextField(value = settings.betterLyricsEndpoint, onValueChange = { url -> onUpdateSettings { it.copy(betterLyricsEndpoint = url) } }, label = { Text("Better Lyrics URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = settings.customLyricLibEndpoint, onValueChange = { url -> onUpdateSettings { it.copy(customLyricLibEndpoint = url) } }, label = { Text("LyricLib URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.Layers, contentDescription = null, tint = Color.White)
                                        Text("Cached Tracks: $cachedCount", color = Color.White)
                                    }
                                    FilledTonalButton(onClick = { AuraHaptics.click(view, settings.enableHaptics); app.lyricsRepository.clearCache(); cachedCount = 0 }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear Cache")
                                    }
                                }
                            }
                        }

                        SettingsSection.CLOCK_WIDGETS -> {
                            GlassPanel(title = "Lockscreen Clock (Drag directly on preview)") {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(LockscreenClockStyle.entries) { cs ->
                                        FilterChip(
                                            selected = settings.lockscreenClockStyle == cs,
                                            onClick = { AuraHaptics.click(view, settings.enableHaptics); onUpdateSettings { it.copy(lockscreenClockStyle = cs) } },
                                            label = { Text(cs.label) }
                                        )
                                    }
                                }
                                ToggleRow("Show Date & Day", settings.showClockDate, settings.enableHaptics) { v -> onUpdateSettings { it.copy(showClockDate = v) } }
                                TactileExpressiveSlider("Clock Size", settings.clockScale, 0.65f..1.45f, "${(settings.clockScale * 100).toInt()}%", settings.enableHaptics, { v -> onUpdateSettings { it.copy(clockScale = v) } })
                            }

                            GlassPanel(title = "Calendar Event & Watch-Face Stats") {
                                ToggleRow("Upcoming Calendar Event", settings.enableCalendarWidget, settings.enableHaptics) { v ->
                                    if (v && !hasCalPerm) calPermLauncher.launch(Manifest.permission.READ_CALENDAR)
                                    onUpdateSettings { it.copy(enableCalendarWidget = v) }
                                }
                                ToggleRow("Steps & Battery Pill", settings.enableWatchStats, settings.enableHaptics) { v ->
                                    if (v && !hasActPerm) actPermLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                                    onUpdateSettings { it.copy(enableWatchStats = v) }
                                }
                                FilledTonalButton(
                                    onClick = {
                                        AuraHaptics.click(view, settings.enableHaptics)
                                        onUpdateSettings {
                                            it.copy(
                                                clockAnchorX = 0.50f, clockAnchorY = 0.24f,
                                                calendarAnchorX = 0.50f, calendarAnchorY = 0.39f,
                                                statsAnchorX = 0.50f, statsAnchorY = 0.46f,
                                                lyricsAnchorX = 0.50f, lyricsVerticalAnchor = 0.74f
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Reset Widget Positions")
                                }
                            }
                        }

                        SettingsSection.PERMISSIONS -> {
                            GlassPanel(title = "Permissions") {
                                PermRow("Media Session Access", "Album art, playback & lyrics sync", Icons.Rounded.NotificationsActive) {
                                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                }
                                PermRow("Calendar Access", if (hasCalPerm) "Granted — showing next event" else "Tap to grant READ_CALENDAR", Icons.Rounded.CalendarMonth) {
                                    calPermLauncher.launch(Manifest.permission.READ_CALENDAR)
                                }
                                PermRow("Activity / Step Sensor", if (hasActPerm) "Granted — step counter active" else "Tap to grant ACTIVITY_RECOGNITION", Icons.Rounded.DirectionsWalk) {
                                    actPermLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                                }
                                PermRow("Audio Visualizer", if (hasAudioPerm) "Granted — live bass beat sync" else "Optional — uses groove fallback", Icons.Rounded.GraphicEq) {
                                    audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }

                            GlassPanel(title = "System & Tactile Feel") {
                                ToggleRow("Tactile Haptic Feedback", settings.enableHaptics, settings.enableHaptics) { v -> onUpdateSettings { it.copy(enableHaptics = v) } }
                                Text("Quick Settings Tile Tap Action", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(0.7f))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(QsTileAction.entries) { action ->
                                        FilterChip(
                                            selected = settings.qsTileAction == action,
                                            onClick = { AuraHaptics.click(view, settings.enableHaptics); onUpdateSettings { it.copy(qsTileAction = action) } },
                                            label = { Text(action.label) }
                                        )
                                    }
                                }
                                ToggleRow("OEM Lockscreen Overlay", settings.enableOverlayFallback, settings.enableHaptics) { enabled ->
                                    if (enabled && !Settings.canDrawOverlays(context)) {
                                        context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                                    } else {
                                        onUpdateSettings { it.copy(enableOverlayFallback = enabled) }
                                        val svc = Intent(context, LockscreenLyricsOverlayService::class.java)
                                        if (enabled) context.startForegroundService(svc) else context.stopService(svc)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassPanel(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(26.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(text = title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        content()
    }
}

@Composable
private fun PermRow(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(0.68f))
        }
        FilledTonalButton(onClick = onClick) { Icon(icon, contentDescription = null) }
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, haptics: Boolean, onChecked: (Boolean) -> Unit) {
    val view = LocalView.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
        Switch(checked = checked, onCheckedChange = { AuraHaptics.click(view, haptics); onChecked(it) })
    }
}

@Composable
private fun ProviderToggle(id: String, label: String, enabledList: List<String>, haptics: Boolean, onToggle: (List<String>) -> Unit) {
    ToggleRow(label, enabledList.contains(id), haptics) { checked ->
        val next = enabledList.toMutableList()
        if (checked && !next.contains(id)) next.add(id) else if (!checked) next.remove(id)
        onToggle(next)
    }
}
