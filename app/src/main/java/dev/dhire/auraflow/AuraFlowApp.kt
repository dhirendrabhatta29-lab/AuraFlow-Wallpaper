package dev.dhire.auraflow

import android.app.Application
import android.content.Context
import dev.dhire.auraflow.domain.repository.SettingsRepository
import dev.dhire.auraflow.lyrics.LyricsRepository
import dev.dhire.auraflow.media.MediaStateStore

class AuraFlowApp : Application() {

    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var mediaStore: MediaStateStore
        private set
    lateinit var lyricsRepository: LyricsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        mediaStore = MediaStateStore(this)
        lyricsRepository = LyricsRepository(this, settingsRepository, mediaStore)
    }

    companion object {
        fun from(context: Context): AuraFlowApp = context.applicationContext as AuraFlowApp
    }
}
