package dev.dhire.auraflow.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.util.Log
import dev.dhire.auraflow.AuraFlowApp
import dev.dhire.auraflow.domain.model.TrackInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class MediaTrackerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaSessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null

    private val sessionListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        bindBestController(controllers.orEmpty())
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            pushCurrentControllerState()
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            pushCurrentControllerState()
        }

        override fun onSessionDestroyed() {
            AuraFlowApp.from(applicationContext).mediaStore.onPlaybackStopped()
            refreshSessions()
        }
    }

    override fun onCreate() {
        super.onCreate()
        attachSessionListener()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        attachSessionListener()
    }

    private fun attachSessionListener() {
        if (mediaSessionManager == null) {
            mediaSessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
        }
        val component = ComponentName(this, MediaTrackerService::class.java)
        runCatching {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionListener)
            mediaSessionManager?.addOnActiveSessionsChangedListener(sessionListener, component)
            refreshSessions()
        }.onFailure {
            Log.w(TAG, "Unable to attach media session listener", it)
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        detachController()
        runCatching {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionListener)
        }
    }

    override fun onDestroy() {
        detachController()
        scope.cancel()
        super.onDestroy()
    }

    private fun refreshSessions() {
        val component = ComponentName(this, MediaTrackerService::class.java)
        val controllers = runCatching {
            mediaSessionManager?.getActiveSessions(component).orEmpty()
        }.getOrDefault(emptyList())
        bindBestController(controllers)
    }

    private fun bindBestController(controllers: List<MediaController>) {
        if (controllers.isEmpty()) {
            detachController()
            AuraFlowApp.from(applicationContext).mediaStore.onPlaybackStopped()
            return
        }

        val chosen = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull {
            it.metadata != null
        } ?: controllers.first()

        if (activeController?.sessionToken != chosen.sessionToken) {
            detachController()
            activeController = chosen
            chosen.registerCallback(controllerCallback)
        }
        pushCurrentControllerState()
    }

    private fun detachController() {
        activeController?.unregisterCallback(controllerCallback)
        activeController = null
    }

    private fun pushCurrentControllerState() {
        val controller = activeController ?: return
        val app = AuraFlowApp.from(applicationContext)
        val meta = controller.metadata
        val state = controller.playbackState

        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty()
        val album = meta?.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty()
        val duration = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val artwork: Bitmap? = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

        val isPlaying = state?.state == PlaybackState.STATE_PLAYING
        val position = state?.position ?: 0L
        val speed = state?.playbackSpeed ?: 1f

        val track = TrackInfo(
            title = title,
            artist = artist,
            album = album,
            durationMs = duration,
            sourcePackage = controller.packageName.orEmpty()
        )

        app.mediaStore.onMediaUpdate(
            track = track,
            isPlaying = isPlaying,
            positionMs = position,
            playbackSpeed = speed,
            artwork = artwork
        )

        if (track.isValid && app.mediaStore.shouldFetchLyrics(track.cacheKey)) {
            scope.launch {
                app.lyricsRepository.fetchAndPublish(track)
            }
        }

        // Automatically fetch crisp 1000px HD album art when thumbnail is low-res or missing
        val needsHd = artwork == null || artwork.width < 450 || artwork.height < 450
        if (needsHd && app.settingsRepository.settings.value.enableHdArtworkLookup &&
            app.mediaStore.shouldAttemptHdArtwork(track)
        ) {
            scope.launch {
                val hd = app.hdArtworkFetcher.fetchHdArtwork(track)
                if (hd != null) {
                    app.mediaStore.upgradeArtworkToHd(track.cacheKey, hd)
                }
            }
        }
    }

    companion object {
        private const val TAG = "MediaTrackerService"
    }
}
