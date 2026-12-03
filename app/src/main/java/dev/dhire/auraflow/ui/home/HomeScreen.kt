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
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.dhire.auraflow.AuraFlowApp
import dev.dhire.auraflow.domain.model.LivingArtMode
import dev.dhire.auraflow.domain.model.LyricPayload
import dev.dhire.auraflow.domain.model.PlaybackSnapshot
import dev.dhire.auraflow.domain.model.WallpaperSettings
import dev.dhire.auraflow.domain.model.WallpaperStyle
import dev.dhire.auraflow.ui.theme.ExpressiveBurstMorphShape
import dev.dhire.auraflow.wallpaper.AuraFlowWallpaperService
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    snapshot: PlaybackSnapshot,
    lyrics: LyricPayload?,
    settings: WallpaperSettings,
    onUpdateSettings: ((WallpaperSettings) -> WallpaperSettings) -> Unit,
    onTogglePlaybackPreview: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val app = remember { AuraFlowApp.from(context) }
    val scope = rememberCoroutineScope()
    var previewLockscreen by remember { mutableStateOf(true) }

    val displayedStyle = settings.effectiveStyle(previewLockscreen)
    val morphProgress by animateFloatAsState(
        targetValue = if (snapshot.isPlaying) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "playBurstMorph"
    )

    fun applyStyleSelection(nextStyle: WallpaperStyle) {
        onUpdateSettings { cur ->
            if (previewLockscreen && cur.separateLockscreenStyle) {
                cur.copy(lockscreenStyle = nextStyle)
            } else {
                cur.copy(style = nextStyle)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AuraFlow",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (snapshot.track.isValid) {
                        val hdTag = if (snapshot.isHdArtwork) " · HD" else ""
                        "${snapshot.track.title} · ${snapshot.track.artist}$hdTag"
                    } else "Waiting for music",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (snapshot.track.isValid && !snapshot.isDemo) {
                    FilledTonalIconButton(
                        onClick = {
                            scope.launch {
                                app.lyricsRepository.fetchAndPublish(snapshot.track, forceRefresh = true)
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Lyrics")
                    }
                }

                FilledTonalIconButton(
                    onClick = { previewLockscreen = !previewLockscreen },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (previewLockscreen)
                            MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Icon(
                        imageVector = if (previewLockscreen) Icons.Rounded.Lock else Icons.Rounded.Home,
                        contentDescription = "Switch Lockscreen / Home Preview"
                    )
                }

                FilledTonalIconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.64f)
                .clip(MaterialTheme.shapes.extraLarge)
                .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.extraLarge)
        ) {
            LiveWallpaperPreview(
                snapshot = snapshot,
                lyrics = lyrics,
                settings = settings,
                previewLockscreen = previewLockscreen,
                onSwipeStyle = { dir ->
                    val list = WallpaperStyle.entries
                    val cur = list.indexOf(displayedStyle)
                    val next = list[(cur + dir + list.size) % list.size]
                    applyStyleSelection(next)
                },
                onUpdateLyricsAnchor = { nextAnchor ->
                    onUpdateSettings { it.copy(lyricsVerticalAnchor = nextAnchor) }
                }
            )

            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.42f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(14.dp)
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
                        text = if (previewLockscreen) "Lock" else "Home",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                }
            }

            if (previewLockscreen) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "09:41",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White.copy(alpha = 0.92f)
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
                        .background(Color.Black.copy(alpha = 0.52f))
                        .clickable(onClick = onTogglePlaybackPreview)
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
                        val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                            putExtra(
                                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                                ComponentName(context, AuraFlowWallpaperService::class.java)
                            )
                        }
                        runCatching { context.startActivity(intent) }
                            .onFailure {
                                context.startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
                            }
                    },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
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
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(LivingArtMode.entries) { mode ->
                    FilterChip(
                        selected = settings.livingArtMode == mode,
                        onClick = { onUpdateSettings { it.copy(livingArtMode = mode) } },
                        label = { Text(mode.label) }
                    )
                }
            }
        }

        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExpressiveSliderRow(
                    icon = Icons.Rounded.Brightness6,
                    label = "Wallpaper Brightness",
                    value = settings.brightness,
                    range = 0.20f..1.15f,
                    valueText = "${(settings.brightness * 100).toInt()}%",
                    onValueChange = { v -> onUpdateSettings { it.copy(brightness = v) } }
                )

                ExpressiveSliderRow(
                    icon = Icons.Rounded.Subtitles,
                    label = "Lyrics Soft Shadow",
                    value = settings.lyricsBackdropDarkness,
                    range = 0.0f..0.75f,
                    valueText = "${(settings.lyricsBackdropDarkness * 100).toInt()}%",
                    onValueChange = { v -> onUpdateSettings { it.copy(lyricsBackdropDarkness = v) } }
                )
            }
        }
    }
}

@Composable
private fun StyleChip(
    style: WallpaperStyle,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant,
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
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = style.label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ExpressiveSliderRow(
    icon: ImageVector,
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(label, style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}
