package dev.dhire.auraflow.lyrics

import dev.dhire.auraflow.domain.model.LyricLine
import dev.dhire.auraflow.domain.model.LyricWord
import org.json.JSONArray
import org.json.JSONObject

object LyricsParser {

    private val lineTimestampRegex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?]""")
    private val wordTimestampRegex = Regex("""<(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?>""")

    /**
     * Parses both standard LRC ([mm:ss.xx]) and enhanced word-synced LRC (<mm:ss.xx>).
     */
    fun parseLrc(raw: String): List<LyricLine> {
        val result = mutableListOf<LyricLine>()
        raw.lineSequence().forEach { line ->
            val matches = lineTimestampRegex.findAll(line).toList()
            if (matches.isEmpty()) return@forEach

            val body = line.replace(lineTimestampRegex, "").trim()
            if (body.isBlank()) return@forEach

            val wordMatches = wordTimestampRegex.findAll(body).toList()
            val cleanText = body.replace(wordTimestampRegex, "").replace(Regex("\\s+"), " ").trim()

            for (m in matches) {
                val startMs = parseTime(m.groupValues[1], m.groupValues[2], m.groupValues.getOrNull(3))
                val words = if (wordMatches.isNotEmpty()) {
                    extractEnhancedWords(body)
                } else emptyList()
                result.add(LyricLine(startMs = startMs, text = cleanText, words = words))
            }
        }

        val sorted = result.sortedBy { it.startMs }
        return sorted.mapIndexed { idx, line ->
            val nextStart = sorted.getOrNull(idx + 1)?.startMs ?: (line.startMs + 6000L)
            line.copy(endMs = nextStart)
        }
    }

    fun parsePlainText(raw: String, durationMs: Long): List<LyricLine> {
        val rawLines = raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (rawLines.isEmpty()) return emptyList()
        val total = if (durationMs > 10_000L) durationMs else rawLines.size * 3500L
        val step = (total / rawLines.size).coerceAtLeast(1500L)
        return rawLines.mapIndexed { idx, text ->
            val start = idx * step
            LyricLine(startMs = start, endMs = start + step, text = text)
        }
    }

    /**
     * Parses Better Lyrics JSON payloads (supports syllable/word arrays and line arrays).
     */
    fun parseBetterLyricsJson(jsonStr: String): List<LyricLine> {
        val root = runCatching { JSONObject(jsonStr) }.getOrNull() ?: return emptyList()

        val syncedLrc = root.optString("syncedLyrics", root.optString("lrc", ""))
        if (syncedLrc.contains("[")) {
            val parsed = parseLrc(syncedLrc)
            if (parsed.isNotEmpty()) return parsed
        }

        val arr: JSONArray = root.optJSONArray("lyrics")
            ?: root.optJSONArray("lines")
            ?: return emptyList()

        val lines = mutableListOf<LyricLine>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val start = obj.optLong("startTimeMs", obj.optLong("startMs", -1L))
            val duration = obj.optLong("durationMs", 0L)
            val end = obj.optLong("endTimeMs", if (duration > 0L) start + duration else start + 4000L)
            val text = obj.optString("words", obj.optString("text", "")).trim()
            if (start < 0L || text.isBlank()) continue

            val wordList = mutableListOf<LyricWord>()
            val parts = obj.optJSONArray("parts") ?: obj.optJSONArray("syllables")
            if (parts != null) {
                for (j in 0 until parts.length()) {
                    val p = parts.optJSONObject(j) ?: continue
                    val wStart = p.optLong("startTimeMs", start)
                    val wDur = p.optLong("durationMs", 400L)
                    val wEnd = p.optLong("endTimeMs", wStart + wDur)
                    val wText = p.optString("words", p.optString("text", "")).trim()
                    if (wText.isNotEmpty()) {
                        wordList.add(LyricWord(wStart, wEnd, wText))
                    }
                }
            }
            lines.add(LyricLine(startMs = start, endMs = end, text = text, words = wordList))
        }
        return lines.sortedBy { it.startMs }
    }

    private fun extractEnhancedWords(body: String): List<LyricWord> {
        val matches = wordTimestampRegex.findAll(body).toList()
        if (matches.isEmpty()) return emptyList()
        val words = mutableListOf<LyricWord>()
        for (i in matches.indices) {
            val cur = matches[i]
            val start = parseTime(cur.groupValues[1], cur.groupValues[2], cur.groupValues.getOrNull(3))
            val nextRangeStart = matches.getOrNull(i + 1)?.range?.first ?: body.length
            val nextStart = matches.getOrNull(i + 1)?.let {
                parseTime(it.groupValues[1], it.groupValues[2], it.groupValues.getOrNull(3))
            } ?: (start + 600L)
            val token = body.substring(cur.range.last + 1, nextRangeStart).trim()
            if (token.isNotEmpty()) {
                words.add(LyricWord(startMs = start, endMs = nextStart, text = token))
            }
        }
        return words
    }

    private fun parseTime(minStr: String, secStr: String, fracStr: String?): Long {
        val min = minStr.toLongOrNull() ?: 0L
        val sec = secStr.toLongOrNull() ?: 0L
        val ms = when (fracStr?.length ?: 0) {
            0 -> 0L
            1 -> (fracStr!!.toLongOrNull() ?: 0L) * 100L
            2 -> (fracStr!!.toLongOrNull() ?: 0L) * 10L
            else -> fracStr!!.take(3).toLongOrNull() ?: 0L
        }
        return (min * 60_000L) + (sec * 1_000L) + ms
    }
}
