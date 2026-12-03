package dev.dhire.auraflow

import android.app.Application
import android.content.Context
import dev.dhire.auraflow.domain.repository.SettingsRepository
import dev.dhire.auraflow.lyrics.LyricsRepository
import dev.dhire.auraflow.media.AudioBeatEngine
import dev.dhire.auraflow.media.HdArtworkFetcher
import dev.dhire.auraflow.media.LockscreenDataProvider
import dev.dhire.auraflow.media.MediaStateStore

class AuraFlowApp : Application() {

    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var mediaStore: MediaStateStore
        private set
    lateinit var lyricsRepository: LyricsRepository
        private set
    lateinit var hdArtworkFetcher: HdArtworkFetcher
        private set
    lateinit var audioBeatEngine: AudioBeatEngine
        private set
    lateinit var lockscreenData: LockscreenDataProvider
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        mediaStore = MediaStateStore(this)
        lyricsRepository = LyricsRepository(this, settingsRepository, mediaStore)
        hdArtworkFetcher = HdArtworkFetcher(this)
        audioBeatEngine = AudioBeatEngine(this)
        lockscreenData = LockscreenDataProvider(this)
    }

    companion object {
        fun from(context: Context): AuraFlowApp = context.applicationContext as AuraFlowApp
    }
}
