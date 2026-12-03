package dev.dhire.auraflow.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.dhire.auraflow.AuraFlowApp
import dev.dhire.auraflow.domain.model.DiscCorner
import dev.dhire.auraflow.domain.model.DiscStyle
import dev.dhire.auraflow.domain.model.WallpaperSettings
import dev.dhire.auraflow.wallpaper.AgslShaderEngine
import dev.dhire.auraflow.wallpaper.LockscreenLyricsOverlayService

@Composable
fun SettingsScreen(
    settings: WallpaperSettings,
    lyricsStatus: String,
    onUpdateSettings: ((WallpaperSettings) -> WallpaperSettings) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val app = remember { AuraFlowApp.from(context) }
    var cachedCount by remember { mutableIntStateOf(app.lyricsRepository.cachedCount()) }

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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FilledTonalIconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text("Settings", style = MaterialTheme.typography.headlineMedium)
        }

        SettingsCard(title = "Permissions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Media Session Access", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Reads album art, play state & lyrics sync",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                ) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("OEM Lockscreen Overlay", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Optional floating lyrics layer if lockscreen covers wallpaper",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.enableOverlayFallback,
                    onCheckedChange = { enabled ->
                        if (enabled && !Settings.canDrawOverlays(context)) {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                            context.startActivity(intent)
                        } else {
                            onUpdateSettings { it.copy(enableOverlayFallback = enabled) }
                            val svc = Intent(context, LockscreenLyricsOverlayService::class.java)
                            if (enabled) context.startForegroundService(svc) else context.stopService(svc)
                        }
                    }
                )
            }
        }

        // NEW: Toggleable Rotating Mini Album Art Disc
        SettingsCard(title = "Rotating Mini Artwork") {
            ToggleRow(
                title = "Enable Rotating Disc",
                checked = settings.enableRotatingDisc,
                onChecked = { v -> onUpdateSettings { it.copy(enableRotatingDisc = v) } }
            )

            if (settings.enableRotatingDisc) {
                Text("Disc Style", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DiscStyle.entries) { style ->
                        FilterChip(
                            selected = settings.discStyle == style,
                            onClick = { onUpdateSettings { it.copy(discStyle = style) } },
                            label = { Text(style.label) }
                        )
                    }
                }

                Text("Corner Position", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DiscCorner.entries) { corner ->
                        FilterChip(
                            selected = settings.discCorner == corner,
                            onClick = { onUpdateSettings { it.copy(discCorner = corner) } },
                            label = { Text(corner.label) }
                        )
                    }
                }

                Text("Disc Size (${(settings.discSizeScale * 100).toInt()}%)")
                Slider(
                    value = settings.discSizeScale,
                    onValueChange = { v -> onUpdateSettings { it.copy(discSizeScale = v) } },
                    valueRange = 0.7f..1.4f
                )

                ToggleRow(
                    title = "Show on Home Screen",
                    checked = settings.discShowOnHome,
                    onChecked = { v -> onUpdateSettings { it.copy(discShowOnHome = v) } }
                )
                ToggleRow(
                    title = "Show on Lockscreen",
                    checked = settings.discShowOnLockscreen,
                    onChecked = { v -> onUpdateSettings { it.copy(discShowOnLockscreen = v) } }
                )
            }
        }

        SettingsCard(title = "AGSL Shaders & Liquid Glass") {
            ToggleRow(
                title = "Independent Lockscreen Style",
                checked = settings.separateLockscreenStyle,
                onChecked = { v -> onUpdateSettings { it.copy(separateLockscreenStyle = v) } }
            )

            if (AgslShaderEngine.isSupported) {
                ToggleRow(
                    title = "AGSL GPU Shaders (Android 13+)",
                    checked = settings.useAgslShaders,
                    onChecked = { v -> onUpdateSettings { it.copy(useAgslShaders = v) } }
                )
            }

            Text("Liquid Glass Refraction (${(settings.liquidGlassIntensity * 100).toInt()}%)")
            Slider(
                value = settings.liquidGlassIntensity,
                onValueChange = { v -> onUpdateSettings { it.copy(liquidGlassIntensity = v) } },
                valueRange = 0.0f..1.0f
            )

            Text("Paused Artwork Blur (${(settings.pausedBlurIntensity * 100).toInt()}%)")
            Slider(
                value = settings.pausedBlurIntensity,
                onValueChange = { v -> onUpdateSettings { it.copy(pausedBlurIntensity = v) } },
                valueRange = 0.25f..1.0f
            )

            Text("Animation Tempo (${String.format("%.2fx", settings.animationSpeed)})")
            Slider(
                value = settings.animationSpeed,
                onValueChange = { v -> onUpdateSettings { it.copy(animationSpeed = v) } },
                valueRange = 0.30f..1.60f
            )

            Text("Frame Rate Cap (${settings.targetFps} FPS)")
            Slider(
                value = settings.targetFps.toFloat(),
                onValueChange = { v -> onUpdateSettings { it.copy(targetFps = v.toInt()) } },
                valueRange = 24f..60f,
                steps = 2
            )
        }

        SettingsCard(title = "Lockscreen Lyrics ($lyricsStatus)") {
            ToggleRow(
                title = "Lockscreen Lyrics Layer",
                checked = settings.enableLockscreenLyrics,
                onChecked = { v -> onUpdateSettings { it.copy(enableLockscreenLyrics = v) } }
            )
            ToggleRow(
                title = "Word-by-Word Sweep (Metrolist)",
                checked = settings.showWordKaraoke,
                onChecked = { v -> onUpdateSettings { it.copy(showWordKaraoke = v) } }
            )
            ToggleRow(
                title = "Romanization / Translation Line",
                checked = settings.showRomanization,
                onChecked = { v -> onUpdateSettings { it.copy(showRomanization = v) } }
            )

            Text("Soft Scrim Feather (${(settings.lyricsBackdropSoftness * 100).toInt()}%)")
            Slider(
                value = settings.lyricsBackdropSoftness,
                onValueChange = { v -> onUpdateSettings { it.copy(lyricsBackdropSoftness = v) } },
                valueRange = 0.20f..1.0f
            )

            Text("Vertical Position (${(settings.lyricsVerticalAnchor * 100).toInt()}% height)")
            Slider(
                value = settings.lyricsVerticalAnchor,
                onValueChange = { v -> onUpdateSettings { it.copy(lyricsVerticalAnchor = v) } },
                valueRange = 0.28f..0.86f
            )

            ProviderToggle(
                id = "better_lyrics",
                label = "Better Lyrics (TTML / Word Sync)",
                enabledList = settings.enabledProviders,
                onToggle = { updated -> onUpdateSettings { it.copy(enabledProviders = updated) } }
            )
            ProviderToggle(
                id = "lrclib",
                label = "LRCLIB (Synced LRC)",
                enabledList = settings.enabledProviders,
                onToggle = { updated -> onUpdateSettings { it.copy(enabledProviders = updated) } }
            )
            ProviderToggle(
                id = "netease",
                label = "NetEase (LRC + Romanization)",
                enabledList = settings.enabledProviders,
                onToggle = { updated -> onUpdateSettings { it.copy(enabledProviders = updated) } }
            )
            ProviderToggle(
                id = "kugou",
                label = "Kugou (Fallback LRC)",
                enabledList = settings.enabledProviders,
                onToggle = { updated -> onUpdateSettings { it.copy(enabledProviders = updated) } }
            )
            ProviderToggle(
                id = "lyriclib",
                label = "LyricLib / Custom REST",
                enabledList = settings.enabledProviders,
                onToggle = { updated -> onUpdateSettings { it.copy(enabledProviders = updated) } }
            )

            OutlinedTextField(
                value = settings.betterLyricsEndpoint,
                onValueChange = { url -> onUpdateSettings { it.copy(betterLyricsEndpoint = url) } },
                label = { Text("Better Lyrics API URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = settings.customLyricLibEndpoint,
                onValueChange = { url -> onUpdateSettings { it.copy(customLyricLibEndpoint = url) } },
                label = { Text("LyricLib Base URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Layers, contentDescription = null)
                    Text("Cached Tracks: $cachedCount")
                }
                FilledTonalButton(
                    onClick = {
                        app.lyricsRepository.clearCache()
                        cachedCount = 0
                    }
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear Cache")
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}

@Composable
private fun ProviderToggle(
    id: String,
    label: String,
    enabledList: List<String>,
    onToggle: (List<String>) -> Unit
) {
    val isEnabled = enabledList.contains(id)
    ToggleRow(
        title = label,
        checked = isEnabled,
        onChecked = { checked ->
            val next = enabledList.toMutableList()
            if (checked && !next.contains(id)) next.add(id)
            else if (!checked) next.remove(id)
            onToggle(next)
        }
    )
}
