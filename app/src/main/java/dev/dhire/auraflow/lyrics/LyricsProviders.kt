package dev.dhire.auraflow.lyrics

import dev.dhire.auraflow.BuildConfig
import dev.dhire.auraflow.domain.model.LyricPayload
import dev.dhire.auraflow.domain.model.TrackInfo
import dev.dhire.auraflow.domain.model.WallpaperSettings
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

interface LyricsProvider {
    val id: String
    val displayName: String
    val supportsWordSync: Boolean
    fun fetch(track: TrackInfo, settings: WallpaperSettings): LyricPayload?
}

object LyricsHttp {
    val userAgent = "AuraFlow-Wallpaper/${BuildConfig.VERSION_NAME} (https://github.com/dhirendrabhatta29-lab/AuraFlow-Wallpaper)"

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .build()
}

class LrclibProvider : LyricsProvider {
    override val id = "lrclib"
    override val displayName = "LRCLIB"
    override val supportsWordSync = false

    override fun fetch(track: TrackInfo, settings: WallpaperSettings): LyricPayload? {
        val exact = queryExact(track)
        if (exact != null) return exact
        return querySearch(track)
    }

    private fun queryExact(track: TrackInfo): LyricPayload? {
        val urlBuilder = "https://lrclib.net/api/get".toHttpUrlOrNull()?.newBuilder() ?: return null
        urlBuilder.addQueryParameter("track_name", track.title)
        urlBuilder.addQueryParameter("artist_name", track.artist)
        if (track.album.isNotBlank()) urlBuilder.addQueryParameter("album_name", track.album)
        if (track.durationMs > 0L) urlBuilder.addQueryParameter("duration", (track.durationMs / 1000L).toString())

        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", LyricsHttp.userAgent)
            .build()

        return runCatching {
            LyricsHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                parseLrclibObject(track, JSONObject(body))
            }
        }.getOrNull()
    }

    private fun querySearch(track: TrackInfo): LyricPayload? {
        val urlBuilder = "https://lrclib.net/api/search".toHttpUrlOrNull()?.newBuilder() ?: return null
        urlBuilder.addQueryParameter("q", "${track.artist} ${track.title}".trim())

        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", LyricsHttp.userAgent)
            .build()

        return runCatching {
            LyricsHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val arr = JSONArray(resp.body?.string().orEmpty())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    if (obj.optString("syncedLyrics").isNotBlank()) {
                        return@use parseLrclibObject(track, obj)
                    }
                }
                if (arr.length() > 0) parseLrclibObject(track, arr.getJSONObject(0)) else null
            }
        }.getOrNull()
    }

    private fun parseLrclibObject(track: TrackInfo, obj: JSONObject): LyricPayload? {
        val synced = obj.optString("syncedLyrics", "").takeIf { it.isNotBlank() && it != "null" }
        if (synced != null) {
            val lines = LyricsParser.parseLrc(synced)
            if (lines.isNotEmpty()) {
                return LyricPayload(track.cacheKey, id, lines, isSynced = true)
            }
        }
        val plain = obj.optString("plainLyrics", "").takeIf { it.isNotBlank() && it != "null" }
        if (plain != null) {
            val lines = LyricsParser.parsePlainText(plain, track.durationMs)
            if (lines.isNotEmpty()) {
                return LyricPayload(track.cacheKey, id, lines, isSynced = false)
            }
        }
        return null
    }
}

class BetterLyricsProvider : LyricsProvider {
    override val id = "better_lyrics"
    override val displayName = "Better Lyrics"
    override val supportsWordSync = true

    override fun fetch(track: TrackInfo, settings: WallpaperSettings): LyricPayload? {
        val base = settings.betterLyricsEndpoint.trim().ifBlank { return null }
        val urlBuilder = base.toHttpUrlOrNull()?.newBuilder() ?: return null
        urlBuilder.addQueryParameter("s", track.title)
        urlBuilder.addQueryParameter("a", track.artist)
        if (track.album.isNotBlank()) urlBuilder.addQueryParameter("al", track.album)
        if (track.durationMs > 0L) urlBuilder.addQueryParameter("d", (track.durationMs / 1000L).toString())

        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", LyricsHttp.userAgent)
            .build()

        return runCatching {
            LyricsHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string().orEmpty()
                val lines = LyricsParser.parseBetterLyricsJson(raw)
                if (lines.isEmpty()) null
                else LyricPayload(track.cacheKey, id, lines, isSynced = true)
            }
        }.getOrNull()
    }
}

class LyricLibProvider : LyricsProvider {
    override val id = "lyriclib"
    override val displayName = "LyricLib Fallback"
    override val supportsWordSync = false

    override fun fetch(track: TrackInfo, settings: WallpaperSettings): LyricPayload? {
        val base = settings.customLyricLibEndpoint.trim().trimEnd('/').ifBlank { return null }
        val encArtist = URLEncoder.encode(track.artist, "UTF-8").replace("+", "%20")
        val encTitle = URLEncoder.encode(track.title, "UTF-8").replace("+", "%20")
        val url = "$base/$encArtist/$encTitle"

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", LyricsHttp.userAgent)
            .build()

        return runCatching {
            LyricsHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string().orEmpty()
                val obj = JSONObject(raw)
                val synced = obj.optString("syncedLyrics", obj.optString("lrc", ""))
                if (synced.contains("[")) {
                    val lines = LyricsParser.parseLrc(synced)
                    if (lines.isNotEmpty()) return@use LyricPayload(track.cacheKey, id, lines, isSynced = true)
                }
                val plain = obj.optString("lyrics", obj.optString("plainLyrics", ""))
                if (plain.isNotBlank()) {
                    val lines = LyricsParser.parsePlainText(plain, track.durationMs)
                    if (lines.isNotEmpty()) return@use LyricPayload(track.cacheKey, id, lines, isSynced = false)
                }
                null
            }
        }.getOrNull()
    }
}
