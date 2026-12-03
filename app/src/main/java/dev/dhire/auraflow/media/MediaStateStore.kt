package dev.dhire.auraflow.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import dev.dhire.auraflow.domain.model.LyricLine
import dev.dhire.auraflow.domain.model.LyricPayload
import dev.dhire.auraflow.domain.model.LyricWord
import dev.dhire.auraflow.domain.model.PlaybackSnapshot
import dev.dhire.auraflow.domain.model.TrackInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

class MediaStateStore(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val artworkFile = File(appContext.filesDir, "last_artwork.png")
    private val metadataFile = File(appContext.filesDir, "last_track.json")

    private val _playback = MutableStateFlow(loadPersistedOrDemo())
    val playback: StateFlow<PlaybackSnapshot> = _playback.asStateFlow()

    private val _lyrics = MutableStateFlow<LyricPayload?>(createDemoLyrics())
    val lyrics: StateFlow<LyricPayload?> = _lyrics.asStateFlow()

    private val _lyricsStatus = MutableStateFlow("Ready")
    val lyricsStatus: StateFlow<String> = _lyricsStatus.asStateFlow()

    private var lastFetchedKey: String = ""
    private var lastHdAttemptKey: String = ""

    fun onMediaUpdate(
        track: TrackInfo,
        isPlaying: Boolean,
        positionMs: Long,
        playbackSpeed: Float,
        artwork: Bitmap?
    ) {
        val current = _playback.value
        val sameTrack = track.isValid && track.cacheKey == current.track.cacheKey

        // Keep already-upgraded HD cover if same track is merely updating play/pause state
        val normalizedArt = when {
            sameTrack && current.isHdArtwork && current.artwork != null -> current.artwork
            artwork != null -> ArtworkPaletteExtractor.normalizeArtwork(artwork, maxDimension = 1000)
            sameTrack -> current.artwork
            else -> null
        }

        val isAlreadyHd = (sameTrack && current.isHdArtwork) ||
            (normalizedArt != null && normalizedArt.width >= 500 && normalizedArt.height >= 500)

        val palette = if (normalizedArt != null && normalizedArt !== current.artwork) {
            ArtworkPaletteExtractor.extract(normalizedArt)
        } else {
            current.palette
        }

        val updated = PlaybackSnapshot(
            track = if (track.isValid) track else current.track,
            isPlaying = isPlaying,
            positionMs = positionMs.coerceAtLeast(0L),
            playbackSpeed = if (playbackSpeed > 0f) playbackSpeed else 1f,
            positionUpdateElapsedRealtime = SystemClock.elapsedRealtime(),
            artwork = normalizedArt,
            palette = palette,
            isDemo = false,
            isHdArtwork = isAlreadyHd
        )
        _playback.value = updated

        if (track.isValid) {
            persistAsync(updated)
        }
    }

    fun upgradeArtworkToHd(trackKey: String, hdBitmap: Bitmap) {
        val current = _playback.value
        if (current.track.cacheKey != trackKey) return
        val palette = ArtworkPaletteExtractor.extract(hdBitmap)
        val updated = current.copy(
            artwork = hdBitmap,
            palette = palette,
            isHdArtwork = true
        )
        _playback.value = updated
        persistAsync(updated)
    }

    fun shouldAttemptHdArtwork(track: TrackInfo): Boolean {
        val cur = _playback.value
        if (!track.isValid) return false
        if (cur.track.cacheKey == track.cacheKey && cur.isHdArtwork) return false
        if (track.cacheKey == lastHdAttemptKey) return false
        lastHdAttemptKey = track.cacheKey
        return true
    }

    fun onPlaybackStopped() {
        val current = _playback.value
        if (current.isPlaying) {
            _playback.value = current.copy(
                isPlaying = false,
                positionMs = current.estimatedPositionMs(),
                positionUpdateElapsedRealtime = SystemClock.elapsedRealtime()
            )
        }
    }

    fun toggleDemoPlayback() {
        val current = _playback.value
        val now = SystemClock.elapsedRealtime()
        if (!current.isDemo && current.track.isValid) {
            _playback.value = current.copy(
                isPlaying = !current.isPlaying,
                positionMs = current.estimatedPositionMs(now),
                positionUpdateElapsedRealtime = now
            )
            return
        }
        val demoArt = current.artwork ?: ArtworkPaletteExtractor.createDemoArtwork()
        val demoTrack = TrackInfo(
            title = "Midnight Echoes",
            artist = "AuraFlow Preview",
            album = "Live Wallpaper Engine",
            durationMs = 180_000L,
            sourcePackage = appContext.packageName
        )
        val nextPlaying = !current.isPlaying
        _playback.value = PlaybackSnapshot(
            track = demoTrack,
            isPlaying = nextPlaying,
            positionMs = if (nextPlaying && current.positionMs > 45_000L) 0L else current.estimatedPositionMs(now),
            playbackSpeed = 1f,
            positionUpdateElapsedRealtime = now,
            artwork = demoArt,
            palette = ArtworkPaletteExtractor.extract(demoArt),
            isDemo = true
        )
        if (_lyrics.value == null) {
            _lyrics.value = createDemoLyrics()
        }
    }

    fun publishLyrics(trackKey: String, payload: LyricPayload?, status: String) {
        lastFetchedKey = trackKey
        _lyrics.value = payload
        _lyricsStatus.value = status
    }

    fun shouldFetchLyrics(trackKey: String): Boolean = trackKey.isNotBlank() && trackKey != lastFetchedKey

    private fun persistAsync(snapshot: PlaybackSnapshot) {
        scope.launch {
            runCatching {
                val json = JSONObject().apply {
                    put("title", snapshot.track.title)
                    put("artist", snapshot.track.artist)
                    put("album", snapshot.track.album)
                    put("durationMs", snapshot.track.durationMs)
                    put("sourcePackage", snapshot.track.sourcePackage)
                }
                metadataFile.writeText(json.toString())
                snapshot.artwork?.let { bmp ->
                    FileOutputStream(artworkFile).use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 92, out)
                    }
                }
            }
        }
    }

    private fun loadPersistedOrDemo(): PlaybackSnapshot {
        val art = if (artworkFile.exists()) {
            runCatching { BitmapFactory.decodeFile(artworkFile.absolutePath) }.getOrNull()
        } else null

        val track = if (metadataFile.exists()) {
            runCatching {
                val obj = JSONObject(metadataFile.readText())
                TrackInfo(
                    title = obj.optString("title", ""),
                    artist = obj.optString("artist", ""),
                    album = obj.optString("album", ""),
                    durationMs = obj.optLong("durationMs", 0L),
                    sourcePackage = obj.optString("sourcePackage", "")
                )
            }.getOrNull()
        } else null

        if (track != null && track.isValid && art != null) {
            return PlaybackSnapshot(
                track = track,
                isPlaying = false,
                artwork = art,
                palette = ArtworkPaletteExtractor.extract(art),
                isDemo = false,
                isHdArtwork = art.width >= 500
            )
        }

        val demoArt = ArtworkPaletteExtractor.createDemoArtwork()
        return PlaybackSnapshot(
            track = TrackInfo(
                title = "Midnight Echoes",
                artist = "AuraFlow Preview",
                album = "Live Wallpaper Engine",
                durationMs = 180_000L,
                sourcePackage = appContext.packageName
            ),
            isPlaying = true,
            positionMs = 2_000L,
            artwork = demoArt,
            palette = ArtworkPaletteExtractor.extract(demoArt),
            isDemo = true
        )
    }

    companion object {
        fun createDemoLyrics(): LyricPayload {
            val lines = listOf(
                LyricLine(
                    startMs = 0L, endMs = 4500L,
                    text = "Colors drift across the glass",
                    words = listOf(
                        LyricWord(0, 1100, "Colors"),
                        LyricWord(1100, 2100, "drift"),
                        LyricWord(2100, 3200, "across"),
                        LyricWord(3200, 3800, "the"),
                        LyricWord(3800, 4500, "glass")
                    )
                ),
                LyricLine(
                    startMs = 4500L, endMs = 9500L,
                    text = "Every beat wakes up the dark",
                    words = listOf(
                        LyricWord(4500, 5600, "Every"),
                        LyricWord(5600, 6500, "beat"),
                        LyricWord(6500, 7500, "wakes"),
                        LyricWord(7500, 8300, "up"),
                        LyricWord(8300, 8800, "the"),
                        LyricWord(8800, 9500, "dark")
                    )
                ),
                LyricLine(
                    startMs = 9500L, endMs = 15000L,
                    text = "Pause the sound and let it blur",
                    words = listOf(
                        LyricWord(9500, 10600, "Pause"),
                        LyricWord(10600, 11300, "the"),
                        LyricWord(11300, 12300, "sound"),
                        LyricWord(12300, 13100, "and"),
                        LyricWord(13100, 13800, "let"),
                        LyricWord(13800, 14300, "it"),
                        LyricWord(14300, 15000, "blur")
                    )
                ),
                LyricLine(
                    startMs = 15000L, endMs = 22000L,
                    text = "Softly glowing through the night"
                ),
                LyricLine(
                    startMs = 22000L, endMs = 30000L,
                    text = "Synced in motion, calm and bright"
                )
            )
            return LyricPayload(
                trackKey = "demo",
                providerId = "demo",
                lines = lines,
                isSynced = true,
                hasWordSync = true
            )
        }
    }
}
