package dev.dhire.auraflow.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import dev.dhire.auraflow.domain.model.TrackInfo
import dev.dhire.auraflow.lyrics.LyricsHttp
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Fetches crisp 600px-1000px album covers when third-party players only supply
 * blurry notification thumbnails (< 450px).
 * Priority: Disk Cache -> iTunes Search API -> Deezer Public API -> MusicBrainz Cover Art Archive.
 */
class HdArtworkFetcher(context: Context) {

    private val cacheDir = File(context.cacheDir, "hd_artwork").apply { mkdirs() }

    fun fetchHdArtwork(track: TrackInfo): Bitmap? {
        if (!track.isValid) return null
        val cacheFile = File(cacheDir, "${hashKey(track.cacheKey)}.jpg")
        if (cacheFile.exists()) {
            runCatching { BitmapFactory.decodeFile(cacheFile.absolutePath) }.getOrNull()?.let { return it }
        }

        val url = findItunesArtUrl(track)
            ?: findDeezerArtUrl(track)
            ?: findMusicBrainzArtUrl(track)
            ?: return null

        val downloaded = downloadBitmap(url) ?: return null
        val normalized = ArtworkPaletteExtractor.normalizeArtwork(downloaded, maxDimension = 1000)

        runCatching {
            FileOutputStream(cacheFile).use { out ->
                normalized.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            trimCacheIfNeeded()
        }
        return normalized
    }

    private fun findItunesArtUrl(track: TrackInfo): String? {
        val term = listOf(track.artist, track.title).filter { it.isNotBlank() }.joinToString(" ")
        val url = "https://itunes.apple.com/search".toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("term", term)
            ?.addQueryParameter("media", "music")
            ?.addQueryParameter("entity", "song")
            ?.addQueryParameter("limit", "3")
            ?.build() ?: return null

        val req = Request.Builder().url(url).header("User-Agent", LyricsHttp.userAgent).build()
        return runCatching {
            LyricsHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("results") ?: return@use null
                if (arr.length() == 0) return@use null
                val raw = arr.getJSONObject(0).optString("artworkUrl100", "")
                if (raw.isBlank()) null
                else raw.replace("100x100bb", "1000x1000bb").replace("100x100", "1000x1000")
            }
        }.getOrNull()
    }

    private fun findDeezerArtUrl(track: TrackInfo): String? {
        val query = """artist:"${track.artist}" track:"${track.title}"""".trim()
        val url = "https://api.deezer.com/search".toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("q", query)
            ?.addQueryParameter("limit", "3")
            ?.build() ?: return null

        val req = Request.Builder().url(url).header("User-Agent", LyricsHttp.userAgent).build()
        return runCatching {
            LyricsHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val data = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") ?: return@use null
                if (data.length() == 0) return@use null
                val album = data.getJSONObject(0).optJSONObject("album") ?: return@use null
                album.optString("cover_xl").ifBlank { album.optString("cover_big") }.takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    private fun findMusicBrainzArtUrl(track: TrackInfo): String? {
        val q = """recording:"${track.title}" AND artist:"${track.artist}""""
        val url = "https://musicbrainz.org/ws/2/recording/".toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("query", q)
            ?.addQueryParameter("fmt", "json")
            ?.addQueryParameter("limit", "2")
            ?.build() ?: return null

        val req = Request.Builder().url(url).header("User-Agent", LyricsHttp.userAgent).build()
        return runCatching {
            LyricsHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val recs = JSONObject(resp.body?.string().orEmpty()).optJSONArray("recordings") ?: return@use null
                if (recs.length() == 0) return@use null
                val releases = recs.getJSONObject(0).optJSONArray("releases") ?: return@use null
                if (releases.length() == 0) return@use null
                val releaseId = releases.getJSONObject(0).optString("id", "")
                if (releaseId.isBlank()) null else "https://coverartarchive.org/release/$releaseId/front-500"
            }
        }.getOrNull()
    }

    private fun downloadBitmap(url: String): Bitmap? {
        val req = Request.Builder().url(url).header("User-Agent", LyricsHttp.userAgent).build()
        return runCatching {
            LyricsHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body?.bytes() ?: return@use null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        }.getOrNull()
    }

    private fun trimCacheIfNeeded() {
        val files = cacheDir.listFiles()?.sortedBy { it.lastModified() } ?: return
        if (files.size > 40) {
            files.take(files.size - 30).forEach { runCatching { it.delete() } }
        }
    }

    private fun hashKey(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
