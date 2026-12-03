package dev.dhire.auraflow.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import dev.dhire.auraflow.domain.model.LyricFontWeight
import dev.dhire.auraflow.domain.model.LyricLine
import dev.dhire.auraflow.domain.model.LyricPayload
import dev.dhire.auraflow.domain.model.LyricWord
import dev.dhire.auraflow.domain.model.WallpaperSettings
import java.io.File
import kotlin.math.exp
import kotlin.math.min

class LockscreenLyricsRenderer {

    private var lastActiveIdx = -1
    private var lineEnterProgress = 1f
    private var cachedWeight: LyricFontWeight? = null
    private var cachedCustomFontPath: String = ""

    private val wordPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val secondaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(185, 225, 232, 255)
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
    }
    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private data class WordToken(val text: String, val startMs: Long, val endMs: Long, val width: Float)

    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        blurredArt: Bitmap?,
        lyrics: LyricPayload?,
        positionMs: Long,
        settings: WallpaperSettings,
        dtSeconds: Float,
        alphaMultiplier: Float = 1f
    ) {
        if (!settings.enableLockscreenLyrics || lyrics == null || lyrics.lines.isEmpty()) return
        if (alphaMultiplier <= 0.01f) return

        val adjustedPosMs = (positionMs + settings.lyricsOffsetMs).coerceAtLeast(0L)
        val lines = lyrics.lines
        val activeIdx = findActiveLineIndex(lines, adjustedPosMs)
        val line = lines[activeIdx]
        if (line.text.isBlank()) return

        if (activeIdx != lastActiveIdx) {
            lastActiveIdx = activeIdx
            lineEnterProgress = 0f
        } else if (lineEnterProgress < 1f) {
            val rate = 1f - exp(-9.5f * dtSeconds.coerceIn(0.001f, 0.1f))
            lineEnterProgress = (lineEnterProgress + (1f - lineEnterProgress) * rate).coerceAtMost(1f)
            if (lineEnterProgress > 0.992f) lineEnterProgress = 1f
        }

        // Load custom .ttf / .otf font if selected, otherwise apply system font weight
        if (cachedCustomFontPath != settings.customLyricFontPath || cachedWeight != settings.lyricsFontWeight) {
            cachedCustomFontPath = settings.customLyricFontPath
            cachedWeight = settings.lyricsFontWeight
            val customFile = if (cachedCustomFontPath.isNotBlank()) File(cachedCustomFontPath) else null
            val customTf = if (customFile != null && customFile.exists()) {
                runCatching { Typeface.createFromFile(customFile) }.getOrNull()
            } else null

            wordPaint.typeface = customTf ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                Typeface.create(Typeface.SANS_SERIF, settings.lyricsFontWeight.weightValue, false)
            } else {
                val style = if (settings.lyricsFontWeight == LyricFontWeight.BOLD) Typeface.BOLD else Typeface.NORMAL
                Typeface.create(Typeface.SANS_SERIF, style)
            }
        }

        val anchorX = width * settings.lyricsAnchorX.coerceIn(0.18f, 0.82f)
        val anchorY = height * settings.lyricsVerticalAnchor.coerceIn(0.22f, 0.88f)
        val fontSize = (min(width, height) * 0.047f * settings.lyricsFontSizeScale.coerceIn(0.70f, 1.45f))
            .coerceIn(20f, 76f)
        wordPaint.textSize = fontSize
        val spaceW = wordPaint.measureText(" ")
        val maxLineW = width * 0.82f

        val darkness = settings.lyricsBackdropDarkness.coerceIn(0f, 0.75f) * alphaMultiplier
        if (darkness > 0.01f) {
            val bandHalfH = height * (0.10f + settings.lyricsBackdropSoftness * 0.08f)
            val top = anchorY - bandHalfH
            val bottom = anchorY + bandHalfH
            val peakAlpha = (darkness * 190f).toInt().coerceIn(0, 195)
            val midAlpha = (darkness * 115f).toInt().coerceIn(0, 125)
            scrimPaint.shader = LinearGradient(
                0f, top, 0f, bottom,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb(midAlpha, 5, 6, 12),
                    Color.argb(peakAlpha, 5, 6, 12),
                    Color.argb(midAlpha, 5, 6, 12),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.25f, 0.50f, 0.75f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, top, width, bottom, scrimPaint)
            scrimPaint.shader = null
        }

        val timedWords = buildTimedWords(line)
        val tokens = timedWords.map { w -> WordToken(w.text, w.startMs, w.endMs, wordPaint.measureText(w.text)) }

        val rows = mutableListOf<MutableList<WordToken>>()
        var currentRow = mutableListOf<WordToken>()
        var currentRowW = 0f

        for (tok in tokens) {
            val needed = if (currentRow.isEmpty()) tok.width else spaceW + tok.width
            if (currentRow.isNotEmpty() && currentRowW + needed > maxLineW) {
                rows.add(currentRow)
                currentRow = mutableListOf(tok)
                currentRowW = tok.width
            } else {
                currentRow.add(tok)
                currentRowW += needed
            }
        }
        if (currentRow.isNotEmpty()) rows.add(currentRow)

        val fm = wordPaint.fontMetrics
        val rowHeight = (fm.descent - fm.ascent) * 1.24f
        val totalTextH = rows.size * rowHeight

        val enterAlpha = (lineEnterProgress * alphaMultiplier).coerceIn(0f, 1f)
        val floatOffsetY = (1f - lineEnterProgress) * (fontSize * 0.42f)
        val startBaselineY = anchorY - (totalTextH * 0.5f) - fm.ascent + floatOffsetY

        val shadowAlpha = (enterAlpha * 145f).toInt().coerceIn(0, 160)
        wordPaint.setShadowLayer(fontSize * 0.24f, 0f, 2f, Color.argb(shadowAlpha, 0, 0, 0))

        val dimAlpha = (enterAlpha * 108f).toInt().coerceIn(0, 120)
        val brightAlpha = (enterAlpha * 255f).toInt().coerceIn(0, 255)
        val dimColor = Color.argb(dimAlpha, 235, 238, 248)
        val brightColor = Color.argb(brightAlpha, 255, 255, 255)

        for ((rowIdx, row) in rows.withIndex()) {
            val rowWidth = row.sumOf { it.width.toDouble() }.toFloat() + spaceW * (row.size - 1).coerceAtLeast(0)
            var cursorX = (anchorX - rowWidth * 0.5f).coerceIn(width * 0.06f, (width - rowWidth - width * 0.06f).coerceAtLeast(width * 0.06f))
            val baselineY = startBaselineY + rowIdx * rowHeight

            for (tok in row) {
                val wordProgress = if (!settings.showWordKaraoke) 1f else {
                    val dur = (tok.endMs - tok.startMs).coerceAtLeast(120L)
                    ((adjustedPosMs - tok.startMs).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                }

                when {
                    wordProgress >= 0.99f -> {
                        wordPaint.shader = null
                        wordPaint.color = brightColor
                        canvas.drawText(tok.text, cursorX, baselineY, wordPaint)
                    }
                    wordProgress <= 0.01f -> {
                        wordPaint.shader = null
                        wordPaint.color = dimColor
                        canvas.drawText(tok.text, cursorX, baselineY, wordPaint)
                    }
                    else -> {
                        val feather = (tok.width * 0.24f).coerceAtLeast(10f)
                        val sweepX = cursorX + tok.width * wordProgress
                        val x0 = (sweepX - feather * 0.5f).coerceAtLeast(cursorX)
                        val x1 = (sweepX + feather * 0.5f).coerceAtLeast(x0 + 1f)
                        wordPaint.shader = LinearGradient(x0, baselineY, x1, baselineY, brightColor, dimColor, Shader.TileMode.CLAMP)
                        val liftY = -2.5f * kotlin.math.sin(wordProgress * Math.PI).toFloat()
                        canvas.drawText(tok.text, cursorX, baselineY + liftY, wordPaint)
                        wordPaint.shader = null
                    }
                }
                cursorX += tok.width + spaceW
            }
        }

        wordPaint.clearShadowLayer()

        val sub = if (settings.showRomanization) line.secondaryText else null
        if (!sub.isNullOrBlank()) {
            secondaryPaint.textSize = fontSize * 0.58f
            secondaryPaint.alpha = (enterAlpha * 185f).toInt().coerceIn(0, 195)
            secondaryPaint.setShadowLayer(8f, 0f, 2f, Color.argb(shadowAlpha, 0, 0, 0))
            val subY = startBaselineY + rows.size * rowHeight + fontSize * 0.15f
            canvas.drawText(sub, anchorX, subY, secondaryPaint)
            secondaryPaint.clearShadowLayer()
        }
    }

    private fun buildTimedWords(line: LyricLine): List<LyricWord> {
        if (line.hasWordSync) return line.words
        val rawWords = line.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (rawWords.isEmpty()) return emptyList()
        val lineStart = line.startMs
        val lineEnd = if (line.endMs in (lineStart + 400L)..(lineStart + 12_000L)) line.endMs
        else lineStart + (rawWords.size * 380L).coerceIn(1800L, 6000L)
        val activeSpan = ((lineEnd - lineStart) * 0.88f).toLong().coerceAtLeast(400L)
        val totalChars = rawWords.sumOf { it.length.coerceAtLeast(2) }.coerceAtLeast(1)

        var accumMs = lineStart
        return rawWords.map { w ->
            val weight = w.length.coerceAtLeast(2).toFloat() / totalChars.toFloat()
            val dur = (activeSpan * weight).toLong().coerceAtLeast(90L)
            val word = LyricWord(accumMs, accumMs + dur, w)
            accumMs += dur
            word
        }
    }

    private fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        var lo = 0
        var hi = lines.lastIndex
        var ans = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].startMs <= positionMs) { ans = mid; lo = mid + 1 } else { hi = mid - 1 }
        }
        return ans
    }
}
