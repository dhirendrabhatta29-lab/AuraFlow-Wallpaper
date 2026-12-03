package dev.dhire.auraflow.ui.home

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.dhire.auraflow.AuraFlowApp
import dev.dhire.auraflow.domain.model.CalendarEventInfo
import dev.dhire.auraflow.domain.model.HealthStatsInfo
import dev.dhire.auraflow.domain.model.LivingArtMode
import dev.dhire.auraflow.domain.model.LyricPayload
import dev.dhire.auraflow.domain.model.PlaybackSnapshot
import dev.dhire.auraflow.domain.model.WallpaperSettings
import dev.dhire.auraflow.domain.model.WallpaperStyle
import dev.dhire.auraflow.ui.components.AuraHaptics
import dev.dhire.auraflow.ui.components.ExpressiveGlassTile
import dev.dhire.auraflow.ui.components.LiveBlurredAppBackdrop
import dev.dhire.auraflow.ui.components.TactileExpressiveSlider
import dev.dhire.auraflow.ui.settings.SettingsSection
import dev.dhire.auraflow.ui.theme.ExpressiveBurstMorphShape
import dev.dhire.auraflow.wallpaper.AuraFlowWallpaperService
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    snapshot: PlaybackSnapshot,
    lyrics: LyricPayload?,
    nextEvent: CalendarEventInfo?,
    healthStats: HealthStatsInfo,
    settings: WallpaperSettings,
    onUpdateSettings: ((WallpaperSettings) -> WallpaperSettings) -> Unit,
    onTogglePlaybackPreview: () -> Unit,
    onOpenSettings: (SettingsSection) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val app = remember { AuraFlowApp.from(context) }
    val scope = rememberCoroutineScope()
    var previewLockscreen by remember { mutableStateOf(true) }

    val displayedStyle = settings.effectiveStyle(previewLockscreen)
    val morphProgress by animateFloatAsState(
        targetValue = if (snapshot.isPlaying) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.60f, stiffness = Spring.StiffnessMediumLow),
        label = "playBurstMorph"
    )

    fun applyStyleSelection(nextStyle: WallpaperStyle) {
        AuraHaptics.click(view, settings.enableHaptics)
        onUpdateSettings { cur ->
            if (previewLockscreen && cur.separateLockscreenStyle) cur.copy(lockscreenStyle = nextStyle)
            else cur.copy(style = nextStyle)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LiveBlurredAppBackdrop(artwork = snapshot.artwork, palette = snapshot.palette)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Minimal Glass Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AuraFlow",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = if (snapshot.track.isValid) {
                            val hdTag = if (snapshot.isHdArtwork) " · HD" else ""
                            "${snapshot.track.title} · ${snapshot.track.artist}$hdTag"
                        } else "Waiting for music",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (snapshot.track.isValid && !snapshot.isDemo) {
                        FilledTonalIconButton(
                            onClick = {
                                AuraHaptics.click(view, settings.enableHaptics)
                                scope.launch { app.lyricsRepository.fetchAndPublish(snapshot.track, forceRefresh = true) }
                            },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color.White.copy(alpha = 0.12f),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Lyrics")
                        }
                    }

                    FilledTonalIconButton(
                        onClick = {
                            AuraHaptics.click(view, settings.enableHaptics)
                            previewLockscreen = !previewLockscreen
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (previewLockscreen)
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
                            else Color.White.copy(alpha = 0.12f),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = if (previewLockscreen) Icons.Rounded.Lock else Icons.Rounded.Home,
                            contentDescription = "Switch Lockscreen / Home Preview"
                        )
                    }

                    FilledTonalIconButton(
                        onClick = {
                            AuraHaptics.click(view, settings.enableHaptics)
                            onOpenSettings(SettingsSection.HUB)
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color.White.copy(alpha = 0.12f),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                    }
                }
            }

            // Live Interactive Preview (Swipe sides for styles, drag Clock/Calendar/Lyrics directly!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.62f)
                    .clip(RoundedCornerShape(34.dp))
                    .border(
                        1.2.dp,
                        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.06f))),
                        RoundedCornerShape(34.dp)
                    )
            ) {
                LiveWallpaperPreview(
                    snapshot = snapshot,
                    lyrics = lyrics,
                    settings = settings,
                    nextEvent = nextEvent,
                    healthStats = healthStats,
                    previewLockscreen = previewLockscreen,
                    onSwipeStyle = { dir ->
                        val list = WallpaperStyle.entries
                        val cur = list.indexOf(displayedStyle)
                        applyStyleSelection(list[(cur + dir + list.size) % list.size])
                    },
                    onUpdateSettings = onUpdateSettings
                )

                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.42f),
                    modifier = Modifier.align(Alignment.TopStart).padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (previewLockscreen) Icons.Rounded.Lock else Icons.Rounded.Home,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (previewLockscreen) "Lock · Drag items" else "Home",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(14.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(ExpressiveBurstMorphShape(morphProgress))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable {
                                AuraHaptics.click(view, settings.enableHaptics)
                                onTogglePlaybackPreview()
                            }
                    ) {
                        Icon(
                            imageVector = if (snapshot.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Test Play/Pause Blur Transition",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Button(
                        onClick = {
                            AuraHaptics.click(view, settings.enableHaptics)
                            val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                                putExtra(
                                    WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                                    ComponentName(context, AuraFlowWallpaperService::class.java)
                                )
                            }
                            runCatching { context.startActivity(intent) }
                                .onFailure { context.startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) }
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Rounded.Wallpaper, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Set Live", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Style Pills Row
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(WallpaperStyle.entries) { style ->
                    StyleChip(
                        style = style,
                        selected = displayedStyle == style,
                        onClick = { applyStyleSelection(style) }
                    )
                }
            }

            AnimatedVisibility(visible = displayedStyle == WallpaperStyle.ANIMATING_ARTWORK) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    items(LivingArtMode.entries) { mode ->
                        FilterChip(
                            selected = settings.livingArtMode == mode,
                            onClick = {
                                AuraHaptics.click(view, settings.enableHaptics)
                                onUpdateSettings { it.copy(livingArtMode = mode) }
                            },
                            label = { Text(mode.label) }
                        )
                    }
                }
            }

            // Expressive 2x2 Bento Quick-Access Sub-Menu Tiles
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ExpressiveGlassTile(
                    icon = Icons.Rounded.Schedule,
                    title = "Lock Clock",
                    subtitle = settings.lockscreenClockStyle.label,
                    hapticsEnabled = settings.enableHaptics,
                    highlighted = settings.lockscreenClockStyle.id != "none",
                    onClick = { onOpenSettings(SettingsSection.CLOCK_WIDGETS) },
                    modifier = Modifier.weight(1f)
                )
                ExpressiveGlassTile(
                    icon = Icons.Rounded.Subtitles,
                    title = "Lyrics & Font",
                    subtitle = settings.customLyricFontName.ifBlank { settings.lyricsFontWeight.label },
                    hapticsEnabled = settings.enableHaptics,
                    highlighted = settings.enableLockscreenLyrics,
                    onClick = { onOpenSettings(SettingsSection.LYRICS) },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ExpressiveGlassTile(
                    icon = Icons.Rounded.Album,
                    title = "Mini Disc",
                    subtitle = if (settings.enableRotatingDisc) settings.discStyle.label else "Hidden",
                    hapticsEnabled = settings.enableHaptics,
                    highlighted = settings.enableRotatingDisc,
                    onClick = { onOpenSettings(SettingsSection.DISC) },
                    modifier = Modifier.weight(1f)
                )
                ExpressiveGlassTile(
                    icon = Icons.Rounded.Tune,
                    title = "Engine",
                    subtitle = if (settings.useAgslShaders) "AGSL · ${settings.targetFps}fps" else "${settings.targetFps}fps",
                    hapticsEnabled = settings.enableHaptics,
                    onClick = { onOpenSettings(SettingsSection.APPEARANCE) },
                    modifier = Modifier.weight(1f)
                )
            }

            // Frosted Glass Quick Sliders Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.White.copy(alpha = 0.075f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(28.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TactileExpressiveSlider(
                    icon = Icons.Rounded.Brightness6,
                    label = "Wallpaper Brightness",
                    value = settings.brightness,
                    range = 0.20f..1.15f,
                    valueText = "${(settings.brightness * 100).toInt()}%",
                    hapticsEnabled = settings.enableHaptics,
                    onValueChange = { v -> onUpdateSettings { it.copy(brightness = v) } }
                )

                TactileExpressiveSlider(
                    icon = Icons.Rounded.Subtitles,
                    label = "Lyrics Soft Shadow",
                    value = settings.lyricsBackdropDarkness,
                    range = 0.0f..0.75f,
                    valueText = "${(settings.lyricsBackdropDarkness * 100).toInt()}%",
                    hapticsEnabled = settings.enableHaptics,
                    onValueChange = { v -> onUpdateSettings { it.copy(lyricsBackdropDarkness = v) } }
                )
            }
        }
    }
}

@Composable
private fun StyleChip(style: WallpaperStyle, selected: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
        else Color.White.copy(alpha = 0.09f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "chipBg"
    )
    val radius by animateDpAsState(
        targetValue = if (selected) 24.dp else 16.dp,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "chipRadius"
    )
    val icon: ImageVector = when (style) {
        WallpaperStyle.BLUR -> Icons.Rounded.BlurOn
        WallpaperStyle.GRADIENT -> Icons.Rounded.Gradient
        WallpaperStyle.ANIMATING_ARTWORK -> Icons.Rounded.AutoAwesome
        WallpaperStyle.CENTER_ARTWORK_BLUR -> Icons.Rounded.CenterFocusStrong
        WallpaperStyle.AURORA_RIBBONS -> Icons.Rounded.Waves
        WallpaperStyle.EDITORIAL_POSTER -> Icons.Rounded.Newspaper
        WallpaperStyle.RETRO_CRT -> Icons.Rounded.Tv
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(radius))
            .background(bg)
            .border(1.dp, Color.White.copy(alpha = if (selected) 0.34f else 0.12f), RoundedCornerShape(radius))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.78f),
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = style.label,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White
        )
    }
}
