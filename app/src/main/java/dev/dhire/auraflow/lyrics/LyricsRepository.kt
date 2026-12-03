package dev.dhire.auraflow.lyrics

import android.content.Context
import dev.dhire.auraflow.domain.model.LyricPayload
import dev.dhire.auraflow.domain.model.TrackInfo
import dev.dhire.auraflow.domain.repository.SettingsRepository
import dev.dhire.auraflow.media.MediaStateStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LyricsRepository(
    context: Context,
    private val settingsRepo: SettingsRepository,
    private val mediaStore: MediaStateStore
) {
    private val cacheDb = LyricsCacheDb(context)

    val allProviders: List<LyricsProvider> = listOf(
        BetterLyricsProvider(),
        LrclibProvider(),
        NetEaseProvider(),
        KugouProvider(),
        LyricLibProvider()
    )

    suspend fun fetchAndPublish(track: TrackInfo, forceRefresh: Boolean = false) = withContext(Dispatchers.IO) {
        if (!track.isValid) return@withContext
        val key = track.cacheKey

        if (!forceRefresh) {
            cacheDb.get(key)?.let { cached ->
                mediaStore.publishLyrics(key, cached, "Cached (${cached.providerId})")
                return@withContext
            }
        }

        val settings = settingsRepo.settings.value
        val activeChain = settings.enabledProviders.mapNotNull { id ->
            allProviders.firstOrNull { it.id == id }
        }

        mediaStore.publishLyrics(key, null, "Searching lyrics...")

        var bestPlainFallback: LyricPayload? = null
        for (provider in activeChain) {
            val result = provider.fetch(track, settings) ?: continue
            if (result.isSynced) {
                cacheDb.put(result)
                val syncTag = if (result.hasWordSync) "word-synced" else "synced"
                mediaStore.publishLyrics(key, result, "${provider.displayName} ($syncTag)")
                return@withContext
            } else if (bestPlainFallback == null) {
                bestPlainFallback = result
            }
        }

        if (bestPlainFallback != null) {
            cacheDb.put(bestPlainFallback)
            mediaStore.publishLyrics(key, bestPlainFallback, "${bestPlainFallback.providerId} (plain)")
        } else {
            mediaStore.publishLyrics(key, null, "No lyrics found")
        }
    }

    fun clearCache() = cacheDb.clearAll()

    fun cachedCount(): Int = cacheDb.count()
}
