package dev.dhire.auraflow.lyrics

import dev.dhire.auraflow.domain.model.LyricLine
import dev.dhire.auraflow.domain.model.LyricWord
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import kotlin.math.abs

object LyricsParser {

    private val lineTimestampRegex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?]""")
    private val wordTimestampRegex = Regex("""<(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?>""")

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
                val words = if (wordMatches.isNotEmpty()) extractEnhancedWords(body) else emptyList()
                result.add(LyricLine(startMs = startMs, text = cleanText, words = words))
            }
        }

        val sorted = result.sortedBy { it.startMs }
        return sorted.mapIndexed { idx, line ->
            val nextStart = sorted.getOrNull(idx + 1)?.startMs ?: (line.startMs + 6000L)
            line.copy(endMs = nextStart)
        }
    }

    /**
     * Merges a secondary LRC track (e.g. NetEase romalrc / tlyric) onto primary synced lines.
     */
    fun mergeSecondaryLrc(primary: List<LyricLine>, secondaryRaw: String?): List<LyricLine> {
        if (secondaryRaw.isNullOrBlank() || primary.isEmpty()) return primary
        val secondary = parseLrc(secondaryRaw)
        if (secondary.isEmpty()) return primary

        return primary.map { line ->
            val match = secondary.minByOrNull { abs(it.startMs - line.startMs) }
            if (match != null && abs(match.startMs - line.startMs) <= 1200L &&
                !match.text.equals(line.text, ignoreCase = true)
            ) {
                line.copy(secondaryText = match.text)
            } else {
                line
            }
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
     * Parses Apple Music / Better Lyrics TTML XML (<p begin="..." end="..."><span begin="...">word</span></p>).
     */
    fun parseTtml(xmlStr: String): List<LyricLine> {
        if (!xmlStr.contains("<p", ignoreCase = true)) return emptyList()
        return runCatching {
            val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
            val parser = factory.newPullParser().apply { setInput(StringReader(xmlStr)) }

            val lines = mutableListOf<LyricLine>()
            var inP = false
            var pStart = -1L
            var pEnd = -1L
            val pTextBuilder = StringBuilder()
            val pWords = mutableListOf<LyricWord>()

            var inSpan = false
            var spanStart = -1L
            var spanEnd = -1L
            var spanRole = ""
            val spanTextBuilder = StringBuilder()
            var pSecondary = ""

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.lowercase()
                        if (tag == "p") {
                            inP = true
                            pStart = parseTtmlTimestamp(parser.getAttributeValue(null, "begin"))
                            pEnd = parseTtmlTimestamp(parser.getAttributeValue(null, "end"))
                            pTextBuilder.clear()
                            pWords.clear()
                            pSecondary = ""
                        } else if (tag == "span" && inP) {
                            inSpan = true
                            spanStart = parseTtmlTimestamp(parser.getAttributeValue(null, "begin"))
                            spanEnd = parseTtmlTimestamp(parser.getAttributeValue(null, "end"))
                            spanRole = (
                                parser.getAttributeValue("http://www.w3.org/ns/ttml#metadata", "role")
                                    ?: parser.getAttributeValue(null, "ttm:role")
                                    ?: ""
                                ).lowercase()
                            spanTextBuilder.clear()
                        }
                    }

                    XmlPullParser.TEXT -> {
                        val txt = parser.text.orEmpty()
                        if (inSpan) {
                            spanTextBuilder.append(txt)
                        } else if (inP) {
                            pTextBuilder.append(txt)
                        }
                    }

                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.lowercase()
                        if (tag == "span" && inSpan) {
                            val token = spanTextBuilder.toString().trim()
                            if (token.isNotEmpty()) {
                                if (spanRole.contains("roman") || spanRole.contains("translit") || spanRole.contains("translation")) {
                                    pSecondary = if (pSecondary.isEmpty()) token else "$pSecondary $token"
                                } else {
                                    if (pTextBuilder.isNotEmpty() && !pTextBuilder.endsWith(" ")) {
                                        pTextBuilder.append(" ")
                                    }
                                    pTextBuilder.append(token)
                                    if (spanStart >= 0L) {
                                        val wEnd = if (spanEnd > spanStart) spanEnd else spanStart + 350L
                                        pWords.add(LyricWord(spanStart, wEnd, token))
                                    }
                                }
                            }
                            inSpan = false
                        } else if (tag == "p" && inP) {
                            val fullText = pTextBuilder.toString().replace(Regex("\\s+"), " ").trim()
                            if (pStart >= 0L && fullText.isNotEmpty()) {
                                val resolvedEnd = if (pEnd > pStart) pEnd else (pWords.lastOrNull()?.endMs ?: (pStart + 4500L))
                                lines.add(
                                    LyricLine(
                                        startMs = pStart,
                                        endMs = resolvedEnd,
                                        text = fullText,
                                        words = pWords.toList(),
                                        secondaryText = pSecondary.takeIf { it.isNotBlank() }
                                    )
                                )
                            }
                            inP = false
                        }
                    }
                }
                event = parser.next()
            }
            lines.sortedBy { it.startMs }
        }.getOrDefault(emptyList())
    }

    /**
     * Parses Better Lyrics payloads (supports TTML XML, embedded LRC, or structured JSON).
     */
    fun parseBetterLyricsPayload(raw: String): List<LyricLine> {
        val trimmed = raw.trim()
        if (trimmed.startsWith("<")) {
            val ttml = parseTtml(trimmed)
            if (ttml.isNotEmpty()) return ttml
        }
        val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()

        val ttmlField = root.optString("ttml", root.optString("xml", ""))
        if (ttmlField.contains("<p")) {
            val ttml = parseTtml(ttmlField)
            if (ttml.isNotEmpty()) return ttml
        }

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
            val sub = obj.optString("romanized", obj.optString("translation", "")).trim().takeIf { it.isNotEmpty() }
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
            lines.add(LyricLine(startMs = start, endMs = end, text = text, words = wordList, secondaryText = sub))
        }
        return lines.sortedBy { it.startMs }
    }

    private fun parseTtmlTimestamp(raw: String?): Long {
        if (raw.isNullOrBlank()) return -1L
        val clean = raw.trim().removeSuffix("s")
        if (!clean.contains(":")) {
            val secs = clean.toDoubleOrNull() ?: return -1L
            return (secs * 1000.0).toLong()
        }
        val parts = clean.split(":")
        return when (parts.size) {
            2 -> {
                val m = parts[0].toLongOrNull() ?: 0L
                val s = parts[1].toDoubleOrNull() ?: 0.0
                (m * 60_000L) + (s * 1000.0).toLong()
            }
            3 -> {
                val h = parts[0].toLongOrNull() ?: 0L
                val m = parts[1].toLongOrNull() ?: 0L
                val s = parts[2].toDoubleOrNull() ?: 0.0
                (h * 3_600_000L) + (m * 60_000L) + (s * 1000.0).toLong()
            }
            else -> -1L
        }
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
