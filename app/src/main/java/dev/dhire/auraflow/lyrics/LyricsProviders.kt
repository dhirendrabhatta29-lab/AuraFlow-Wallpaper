package dev.dhire.auraflow.lyrics

import android.util.Base64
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
        return queryExact(track) ?: querySearch(track)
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
                parseLrclibObject(track, JSONObject(resp.body?.string().orEmpty()))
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
            if (lines.isNotEmpty()) return LyricPayload(track.cacheKey, id, lines, isSynced = true)
        }
        val plain = obj.optString("plainLyrics", "").takeIf { it.isNotBlank() && it != "null" }
        if (plain != null) {
            val lines = LyricsParser.parsePlainText(plain, track.durationMs)
            if (lines.isNotEmpty()) return LyricPayload(track.cacheKey, id, lines, isSynced = false)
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
                val lines = LyricsParser.parseBetterLyricsPayload(raw)
                if (lines.isEmpty()) null else LyricPayload(track.cacheKey, id, lines, isSynced = true)
            }
        }.getOrNull()
    }
}

/**
 * NetEase Cloud Music public search + lyric adapter (includes synced LRC + romalrc/tlyric).
 */
class NetEaseProvider : LyricsProvider {
    override val id = "netease"
    override val displayName = "NetEase"
    override val supportsWordSync = false

    override fun fetch(track: TrackInfo, settings: WallpaperSettings): LyricPayload? {
        val query = "${track.artist} ${track.title}".trim()
        val searchUrl = "https://music.163.com/api/search/get/web".toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("s", query)
            ?.addQueryParameter("type", "1")
            ?.addQueryParameter("limit", "3")
            ?.build() ?: return null

        val searchReq = Request.Builder()
            .url(searchUrl)
            .header("User-Agent", LyricsHttp.userAgent)
            .header("Referer", "https://music.163.com/")
            .build()

        val songId = runCatching {
            LyricsHttp.client.newCall(searchReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use -1L
                val root = JSONObject(resp.body?.string().orEmpty())
                val songs = root.optJSONObject("result")?.optJSONArray("songs") ?: return@use -1L
                if (songs.length() > 0) songs.getJSONObject(0).optLong("id", -1L) else -1L
            }
        }.getOrDefault(-1L)

        if (songId <= 0L) return null

        val lyricUrl = "https://music.163.com/api/song/lyric?id=$songId&lv=1&kv=1&tv=-1&rv=1"
        val lyricReq = Request.Builder()
            .url(lyricUrl)
            .header("User-Agent", LyricsHttp.userAgent)
            .header("Referer", "https://music.163.com/")
            .build()

        return runCatching {
            LyricsHttp.client.newCall(lyricReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val root = JSONObject(resp.body?.string().orEmpty())
                val lrc = root.optJSONObject("lrc")?.optString("lyric", "").orEmpty()
                if (!lrc.contains("[")) return@use null
                var lines = LyricsParser.parseLrc(lrc)
                if (lines.isEmpty()) return@use null

                val roma = root.optJSONObject("romalrc")?.optString("lyric", "").orEmpty()
                val trans = root.optJSONObject("tlyric")?.optString("lyric", "").orEmpty()
                val secondary = roma.ifBlank { trans }
                if (secondary.contains("[")) {
                    lines = LyricsParser.mergeSecondaryLrc(lines, secondary)
                }
                LyricPayload(track.cacheKey, id, lines, isSynced = true)
            }
        }.getOrNull()
    }
}

/**
 * Kugou Music candidate search + Base64 LRC fallback adapter.
 */
class KugouProvider : LyricsProvider {
    override val id = "kugou"
    override val displayName = "Kugou"
    override val supportsWordSync = false

    override fun fetch(track: TrackInfo, settings: WallpaperSettings): LyricPayload? {
        val keyword = "${track.artist} - ${track.title}".trim()
        val searchUrl = "https://krcs.kugou.com/search".toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("ver", "1")
            ?.addQueryParameter("man", "yes")
            ?.addQueryParameter("client", "mobi")
            ?.addQueryParameter("keyword", keyword)
            ?.apply {
                if (track.durationMs > 0L) addQueryParameter("duration", track.durationMs.toString())
            }
            ?.build() ?: return null

        val searchReq = Request.Builder()
            .url(searchUrl)
            .header("User-Agent", LyricsHttp.userAgent)
            .build()

        val candidate = runCatching {
            LyricsHttp.client.newCall(searchReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val root = JSONObject(resp.body?.string().orEmpty())
                val list = root.optJSONArray("candidates") ?: return@use null
                if (list.length() == 0) return@use null
                val first = list.getJSONObject(0)
                Pair(first.optString("id"), first.optString("accesskey"))
            }
        }.getOrNull() ?: return null

        if (candidate.first.isBlank() || candidate.second.isBlank()) return null

        val downloadUrl = "https://lyrics.kugou.com/download".toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("ver", "1")
            ?.addQueryParameter("client", "pc")
            ?.addQueryParameter("id", candidate.first)
            ?.addQueryParameter("accesskey", candidate.second)
            ?.addQueryParameter("fmt", "lrc")
            ?.addQueryParameter("charset", "utf8")
            ?.build() ?: return null

        val dlReq = Request.Builder()
            .url(downloadUrl)
            .header("User-Agent", LyricsHttp.userAgent)
            .build()

        return runCatching {
            LyricsHttp.client.newCall(dlReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val root = JSONObject(resp.body?.string().orEmpty())
                val b64 = root.optString("content", "")
                if (b64.isBlank()) return@use null
                val decoded = String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8)
                val lines = LyricsParser.parseLrc(decoded)
                if (lines.isEmpty()) null else LyricPayload(track.cacheKey, id, lines, isSynced = true)
            }
        }.getOrNull()
    }
}

class LyricLibProvider : LyricsProvider {
    override val id = "lyriclib"
    override val displayName = "LyricLib Custom"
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
                if (raw.trimStart().startsWith("<")) {
                    val ttml = LyricsParser.parseTtml(raw)
                    if (ttml.isNotEmpty()) return@use LyricPayload(track.cacheKey, id, ttml, isSynced = true)
                }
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
