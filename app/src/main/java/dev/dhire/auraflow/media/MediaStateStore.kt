package dev.dhire.auraflow.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

class MediaStateStore(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val artworkFile = File(appContext.filesDir, "last_artwork.png")
    private val metadataFile = File(appContext.filesDir, "last_track.json")
    private val lyricsFile = File(appContext.filesDir, "last_lyrics.json")

    private val _playback = MutableStateFlow(loadPersistedOrDemo())
    val playback: StateFlow<PlaybackSnapshot> = _playback.asStateFlow()

    private val _lyrics = MutableStateFlow<LyricPayload?>(loadPersistedLyrics() ?: createDemoLyrics())
    val lyrics: StateFlow<LyricPayload?> = _lyrics.asStateFlow()

    private val _lyricsStatus = MutableStateFlow("Ready")
    val lyricsStatus: StateFlow<String> = _lyricsStatus.asStateFlow()

    private var lastFetchedKey: String = ""
    private var lastHdAttemptKey: String = ""
    private var lastLoadedArtLastModified: Long = if (artworkFile.exists()) artworkFile.lastModified() else 0L
    private var lastLoadedArtSize: Long = if (artworkFile.exists()) artworkFile.length() else 0L

    init {
        val filter = IntentFilter(ACTION_MEDIA_SYNC)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val kind = intent?.getStringExtra(EXTRA_SYNC_KIND) ?: "all"
                if (kind == "lyrics") {
                    loadPersistedLyrics()?.let { _lyrics.value = it }
                } else {
                    reloadPlaybackFromDisk()
                    loadPersistedLyrics()?.let { _lyrics.value = it }
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            appContext.registerReceiver(receiver, filter)
        }
    }

    fun onMediaUpdate(
        track: TrackInfo,
        isPlaying: Boolean,
        positionMs: Long,
        playbackSpeed: Float,
        artwork: Bitmap?
    ) {
        val current = _playback.value
        val sameTrack = track.isValid && track.cacheKey == current.track.cacheKey

        val normalizedArt = when {
            sameTrack && current.isHdArtwork && current.artwork != null -> current.artwork
            artwork != null -> ArtworkPaletteExtractor.normalizeArtwork(artwork, maxDimension = 1000)
            sameTrack -> current.artwork
            else -> null
        }

        val isAlreadyHd = (sameTrack && current.isHdArtwork) ||
            (normalizedArt != null && normalizedArt.width >= 500 && normalizedArt.height >= 500)

        val artChanged = normalizedArt !== current.artwork
        val palette = if (normalizedArt != null && artChanged) {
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
            persistAndBroadcastAsync(updated, writeArtwork = artChanged)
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
        persistAndBroadcastAsync(updated, writeArtwork = true)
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
            val stopped = current.copy(
                isPlaying = false,
                positionMs = current.estimatedPositionMs(),
                positionUpdateElapsedRealtime = SystemClock.elapsedRealtime()
            )
            _playback.value = stopped
            if (!stopped.isDemo && stopped.track.isValid) {
                persistAndBroadcastAsync(stopped, writeArtwork = false)
            }
        }
    }

    fun toggleDemoPlayback() {
        val current = _playback.value
        val now = SystemClock.elapsedRealtime()
        if (!current.isDemo && current.track.isValid) {
            val toggled = current.copy(
                isPlaying = !current.isPlaying,
                positionMs = current.estimatedPositionMs(now),
                positionUpdateElapsedRealtime = now
            )
            _playback.value = toggled
            persistAndBroadcastAsync(toggled, writeArtwork = false)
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
        val demoSnap = PlaybackSnapshot(
            track = demoTrack,
            isPlaying = nextPlaying,
            positionMs = if (nextPlaying && current.positionMs > 45_000L) 0L else current.estimatedPositionMs(now),
            playbackSpeed = 1f,
            positionUpdateElapsedRealtime = now,
            artwork = demoArt,
            palette = ArtworkPaletteExtractor.extract(demoArt),
            isDemo = true
        )
        _playback.value = demoSnap
        if (_lyrics.value == null) {
            _lyrics.value = createDemoLyrics()
        }
        persistAndBroadcastAsync(demoSnap, writeArtwork = current.artwork == null)
    }

    fun publishLyrics(trackKey: String, payload: LyricPayload?, status: String) {
        lastFetchedKey = trackKey
        _lyrics.value = payload
        _lyricsStatus.value = status
        scope.launch {
            runCatching {
                if (payload == null) {
                    if (lyricsFile.exists()) lyricsFile.delete()
                } else {
                    lyricsFile.writeText(serializeLyrics(payload).toString())
                }
                notifyWallpaperProcess("lyrics")
            }
        }
    }

    fun shouldFetchLyrics(trackKey: String): Boolean = trackKey.isNotBlank() && trackKey != lastFetchedKey

    private fun persistAndBroadcastAsync(snapshot: PlaybackSnapshot, writeArtwork: Boolean) {
        scope.launch {
            runCatching {
                val json = JSONObject().apply {
                    put("title", snapshot.track.title)
                    put("artist", snapshot.track.artist)
                    put("album", snapshot.track.album)
                    put("durationMs", snapshot.track.durationMs)
                    put("sourcePackage", snapshot.track.sourcePackage)
                    put("isPlaying", snapshot.isPlaying)
                    put("positionMs", snapshot.positionMs)
                    put("playbackSpeed", snapshot.playbackSpeed.toDouble())
                    put("positionElapsedRealtime", snapshot.positionUpdateElapsedRealtime)
                    put("isDemo", snapshot.isDemo)
                    put("isHdArtwork", snapshot.isHdArtwork)
                }
                metadataFile.writeText(json.toString())
                if (writeArtwork) {
                    snapshot.artwork?.let { bmp ->
                        FileOutputStream(artworkFile).use { out ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 92, out)
                        }
                        lastLoadedArtLastModified = artworkFile.lastModified()
                    }
                }
                notifyWallpaperProcess("playback")
            }
        }
    }

    private fun notifyWallpaperProcess(kind: String) {
        val intent = Intent(ACTION_MEDIA_SYNC)
            .setPackage(appContext.packageName)
            .putExtra(EXTRA_SYNC_KIND, kind)
        appContext.sendBroadcast(intent)
    }

    private fun reloadPlaybackFromDisk() {
        val current = _playback.value
        val artMod = if (artworkFile.exists()) artworkFile.lastModified() else 0L
        val artSize = if (artworkFile.exists()) artworkFile.length() else 0L
        val needsArtReload = artMod > 0L && (
            artMod != lastLoadedArtLastModified ||
                artSize != lastLoadedArtSize ||
                current.artwork == null ||
                current.artwork.isRecycled
            )
        val art = if (needsArtReload) {
            lastLoadedArtLastModified = artMod
            lastLoadedArtSize = artSize
            runCatching { BitmapFactory.decodeFile(artworkFile.absolutePath) }.getOrNull() ?: current.artwork
        } else {
            current.artwork
        }

        if (!metadataFile.exists()) return
        val obj = runCatching { JSONObject(metadataFile.readText()) }.getOrNull() ?: return
        val track = TrackInfo(
            title = obj.optString("title", ""),
            artist = obj.optString("artist", ""),
            album = obj.optString("album", ""),
            durationMs = obj.optLong("durationMs", 0L),
            sourcePackage = obj.optString("sourcePackage", "")
        )
        val palette = if (art != null && art !== current.artwork) {
            ArtworkPaletteExtractor.extract(art)
        } else {
            current.palette
        }
        _playback.value = PlaybackSnapshot(
            track = if (track.isValid) track else current.track,
            isPlaying = obj.optBoolean("isPlaying", false),
            positionMs = obj.optLong("positionMs", 0L),
            playbackSpeed = obj.optDouble("playbackSpeed", 1.0).toFloat(),
            positionUpdateElapsedRealtime = obj.optLong("positionElapsedRealtime", SystemClock.elapsedRealtime()),
            artwork = art,
            palette = palette,
            isDemo = obj.optBoolean("isDemo", false),
            isHdArtwork = obj.optBoolean("isHdArtwork", art != null && art.width >= 500)
        )
    }

    private fun loadPersistedOrDemo(): PlaybackSnapshot {
        val art = if (artworkFile.exists()) {
            lastLoadedArtLastModified = artworkFile.lastModified()
            runCatching { BitmapFactory.decodeFile(artworkFile.absolutePath) }.getOrNull()
        } else null

        val obj = if (metadataFile.exists()) {
            runCatching { JSONObject(metadataFile.readText()) }.getOrNull()
        } else null

        val track = obj?.let {
            TrackInfo(
                title = it.optString("title", ""),
                artist = it.optString("artist", ""),
                album = it.optString("album", ""),
                durationMs = it.optLong("durationMs", 0L),
                sourcePackage = it.optString("sourcePackage", "")
            )
        }

        if (track != null && track.isValid && art != null) {
            return PlaybackSnapshot(
                track = track,
                isPlaying = false,
                positionMs = obj.optLong("positionMs", 0L),
                playbackSpeed = obj.optDouble("playbackSpeed", 1.0).toFloat(),
                artwork = art,
                palette = ArtworkPaletteExtractor.extract(art),
                isDemo = obj.optBoolean("isDemo", false),
                isHdArtwork = obj.optBoolean("isHdArtwork", art.width >= 500)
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

    private fun serializeLyrics(payload: LyricPayload): JSONObject {
        val linesArr = JSONArray()
        for (line in payload.lines) {
            val wordsArr = JSONArray()
            for (w in line.words) {
                wordsArr.put(JSONObject().apply {
                    put("s", w.startMs)
                    put("e", w.endMs)
                    put("t", w.text)
                })
            }
            linesArr.put(JSONObject().apply {
                put("s", line.startMs)
                put("e", line.endMs)
                put("t", line.text)
                put("sec", line.secondaryText ?: "")
                put("w", wordsArr)
            })
        }
        return JSONObject().apply {
            put("trackKey", payload.trackKey)
            put("providerId", payload.providerId)
            put("isSynced", payload.isSynced)
            put("hasWordSync", payload.hasWordSync)
            put("lines", linesArr)
        }
    }

    private fun loadPersistedLyrics(): LyricPayload? {
        if (!lyricsFile.exists()) return null
        return runCatching {
            val obj = JSONObject(lyricsFile.readText())
            val linesArr = obj.getJSONArray("lines")
            val lines = ArrayList<LyricLine>(linesArr.length())
            for (i in 0 until linesArr.length()) {
                val lo = linesArr.getJSONObject(i)
                val wArr = lo.optJSONArray("w")
                val words = if (wArr != null) {
                    ArrayList<LyricWord>(wArr.length()).apply {
                        for (j in 0 until wArr.length()) {
                            val wo = wArr.getJSONObject(j)
                            add(LyricWord(wo.getLong("s"), wo.getLong("e"), wo.getString("t")))
                        }
                    }
                } else emptyList()
                val sec = lo.optString("sec", "").takeIf { it.isNotBlank() }
                lines.add(LyricLine(lo.getLong("s"), lo.getLong("e"), lo.getString("t"), words, sec))
            }
            LyricPayload(
                trackKey = obj.getString("trackKey"),
                providerId = obj.getString("providerId"),
                lines = lines,
                isSynced = obj.getBoolean("isSynced"),
                hasWordSync = obj.optBoolean("hasWordSync", lines.any { it.hasWordSync })
            )
        }.getOrNull()
    }

    companion object {
        const val ACTION_MEDIA_SYNC = "dev.dhire.auraflow.ACTION_MEDIA_SYNC"
        const val EXTRA_SYNC_KIND = "sync_kind"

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
