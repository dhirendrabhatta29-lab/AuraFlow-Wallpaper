package dev.dhire.auraflow

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.dhire.auraflow.ui.home.HomeScreen
import dev.dhire.auraflow.ui.settings.SettingsScreen
import dev.dhire.auraflow.ui.settings.SettingsSection
import dev.dhire.auraflow.ui.theme.AuraFlowExpressiveTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = AuraFlowApp.from(this)

        setContent {
            val snapshot by app.mediaStore.playback.collectAsState()
            val lyrics by app.mediaStore.lyrics.collectAsState()
            val lyricsStatus by app.mediaStore.lyricsStatus.collectAsState()
            val settings by app.settingsRepository.settings.collectAsState()
            val nextEvent by app.lockscreenData.nextEvent.collectAsState()
            val healthStats by app.lockscreenData.healthStats.collectAsState()

            LaunchedEffect(Unit) {
                app.lockscreenData.refreshIfNeeded(force = true)
            }

            var activeSettingsSection by remember { mutableStateOf<SettingsSection?>(null) }

            AuraFlowExpressiveTheme(palette = snapshot.palette) {
                AnimatedContent(
                    targetState = activeSettingsSection,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "rootNav"
                ) { targetSection ->
                    if (targetSection != null) {
                        SettingsScreen(
                            snapshot = snapshot,
                            lyrics = lyrics,
                            nextEvent = nextEvent,
                            healthStats = healthStats,
                            settings = settings,
                            lyricsStatus = lyricsStatus,
                            initialSection = targetSection,
                            onUpdateSettings = { app.settingsRepository.update(it) },
                            onBack = { activeSettingsSection = null }
                        )
                    } else {
                        HomeScreen(
                            snapshot = snapshot,
                            lyrics = lyrics,
                            nextEvent = nextEvent,
                            healthStats = healthStats,
                            settings = settings,
                            onUpdateSettings = { app.settingsRepository.update(it) },
                            onTogglePlaybackPreview = { app.mediaStore.toggleDemoPlayback() },
                            onOpenSettings = { activeSettingsSection = it }
                        )
                    }
                }
            }
        }
    }
}
