package dev.dhire.auraflow

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.dhire.auraflow.ui.home.HomeScreen
import dev.dhire.auraflow.ui.settings.SettingsScreen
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

            var showSettings by remember { mutableStateOf(false) }

            AuraFlowExpressiveTheme(palette = snapshot.palette) {
                AnimatedContent(
                    targetState = showSettings,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "rootNav"
                ) { inSettings ->
                    if (inSettings) {
                        SettingsScreen(
                            settings = settings,
                            lyricsStatus = lyricsStatus,
                            onUpdateSettings = { app.settingsRepository.update(it) },
                            onBack = { showSettings = false }
                        )
                    } else {
                        HomeScreen(
                            snapshot = snapshot,
                            lyrics = lyrics,
                            settings = settings,
                            onUpdateSettings = { app.settingsRepository.update(it) },
                            onTogglePlaybackPreview = { app.mediaStore.toggleDemoPlayback() },
                            onOpenSettings = { showSettings = true }
                        )
                    }
                }
            }
        }
    }
}
