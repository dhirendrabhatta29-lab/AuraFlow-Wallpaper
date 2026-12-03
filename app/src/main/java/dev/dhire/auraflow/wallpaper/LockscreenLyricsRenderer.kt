package dev.dhire.auraflow.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import dev.dhire.auraflow.domain.model.LyricLine
import dev.dhire.auraflow.domain.model.LyricPayload
import dev.dhire.auraflow.domain.model.WallpaperSettings
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min

class LockscreenLyricsRenderer {

    private var smoothedIndex = 0f

    private val activeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    private val inactiveTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(155, 240, 240, 248)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }

    private val secondaryTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(190, 210, 220, 255)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
    }

    private val backdropPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blurDrawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val clipPath = Path()
    private val cardRect = RectF()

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

        val lines = lyrics.lines
        val activeIdx = findActiveLineIndex(lines, positionMs)

        val lerpRate = (1f - exp(-7.5f * dtSeconds.coerceIn(0.001f, 0.1f)))
        smoothedIndex += (activeIdx.toFloat() - smoothedIndex) * lerpRate
        if (abs(activeIdx - smoothedIndex) < 0.004f) smoothedIndex = activeIdx.toFloat()

        val marginX = width * 0.075f
        val boxHeight = height * 0.25f
        val anchorCenterY = height * settings.lyricsVerticalAnchor.coerceIn(0.28f, 0.84f)
        val boxTop = (anchorCenterY - boxHeight * 0.5f).coerceIn(height * 0.14f, height - boxHeight - height * 0.06f)
        val boxBottom = boxTop + boxHeight
        cardRect.set(marginX, boxTop, width - marginX, boxBottom)
        val cornerRadius = min(width, height) * (0.048f + settings.lyricsBackdropSoftness * 0.036f)

        drawLiquidGlassBackdrop(canvas, width, height, blurredArt, cardRect, cornerRadius, settings, alphaMultiplier)

        canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(cardRect, cornerRadius, cornerRadius, Path.Direction.CW)
        canvas.clipPath(clipPath)

        val textAreaWidth = (cardRect.width() - width * 0.10f).toInt().coerceAtLeast(100)
        val baseSize = (min(width, height) * 0.045f).coerceIn(22f, 56f)
        val centerY = cardRect.centerY()
        val lineSpacing = baseSize * 2.05f

        val startRange = (activeIdx - 2).coerceAtLeast(0)
        val endRange = (activeIdx + 2).coerceAtMost(lines.lastIndex)

        for (i in startRange..endRange) {
            val line = lines[i]
            val offsetLines = i - smoothedIndex
            val distance = abs(offsetLines)
            val yPos = centerY + offsetLines * lineSpacing
            val lineAlpha = ((1f - distance * 0.45f).coerceIn(0.18f, 1f) * alphaMultiplier)
            val scale = (1.07f - distance * 0.13f).coerceIn(0.84f, 1.07f)

            val isCurrent = (i == activeIdx)
            val paint = if (isCurrent) activeTextPaint else inactiveTextPaint
            paint.textSize = baseSize * scale
            paint.alpha = (lineAlpha * 255).toInt().coerceIn(0, 255)

            val layout = StaticLayout.Builder
                .obtain(line.text, 0, line.text.length, paint, textAreaWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(2)
                .build()

            val subText = if (isCurrent && settings.showRomanization) line.secondaryText else null
            val subLayout = if (!subText.isNullOrBlank()) {
                secondaryTextPaint.textSize = baseSize * 0.62f
                secondaryTextPaint.alpha = (lineAlpha * 205).toInt().coerceIn(0, 220)
                StaticLayout.Builder
                    .obtain(subText, 0, subText.length, secondaryTextPaint, textAreaWidth)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setMaxLines(1)
                    .build()
            } else null

            val totalBlockHeight = layout.height + (subLayout?.height?.plus(4) ?: 0)
            canvas.save()
            val drawX = cardRect.centerX() - textAreaWidth / 2f
            val drawY = yPos - totalBlockHeight / 2f
            canvas.translate(drawX, drawY)

            if (isCurrent && settings.showWordKaraoke && line.hasWordSync) {
                drawKaraokeLine(canvas, line, positionMs, textAreaWidth, paint, lineAlpha)
            } else {
                layout.draw(canvas)
            }

            if (subLayout != null) {
                canvas.translate(0f, layout.height + 4f)
                subLayout.draw(canvas)
            }
            canvas.restore()
        }

        canvas.restore()
    }

    private fun drawKaraokeLine(
        canvas: Canvas,
        line: LyricLine,
        positionMs: Long,
        maxWidth: Int,
        paint: TextPaint,
        lineAlpha: Float
    ) {
        val total = line.text
        val layout = StaticLayout.Builder
            .obtain(total, 0, total.length, paint, maxWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(2)
            .build()

        paint.alpha = (lineAlpha * 140).toInt().coerceIn(0, 255)
        layout.draw(canvas)

        val firstWordStart = line.words.first().startMs
        val lastWordEnd = line.words.last().endMs.coerceAtLeast(firstWordStart + 300L)
        val progress = ((positionMs - firstWordStart).toFloat() / (lastWordEnd - firstWordStart).toFloat())
            .coerceIn(0f, 1f)

        canvas.save()
        canvas.clipRect(0f, 0f, maxWidth * progress, layout.height.toFloat() + 12f)
        paint.alpha = (lineAlpha * 255).toInt().coerceIn(0, 255)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawLiquidGlassBackdrop(
        canvas: Canvas,
        screenW: Float,
        screenH: Float,
        blurredArt: Bitmap?,
        rect: RectF,
        cornerRadius: Float,
        settings: WallpaperSettings,
        alphaMultiplier: Float
    ) {
        val softness = settings.lyricsBackdropSoftness.coerceIn(0.2f, 1f)
        val darkness = settings.lyricsBackdropDarkness.coerceIn(0f, 0.85f) * alphaMultiplier
        val glass = settings.liquidGlassIntensity.coerceIn(0f, 1f) * alphaMultiplier

        val haloRadius = maxOf(rect.width(), rect.height()) * (0.64f + softness * 0.26f)
        backdropPaint.shader = RadialGradient(
            rect.centerX(),
            rect.centerY(),
            haloRadius,
            intArrayOf(
                Color.argb((darkness * 220).toInt().coerceIn(0, 235), 7, 7, 15),
                Color.argb((darkness * 145).toInt().coerceIn(0, 185), 7, 7, 15),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawOval(
            rect.left - rect.width() * 0.15f,
            rect.top - rect.height() * 0.24f,
            rect.right + rect.width() * 0.15f,
            rect.bottom + rect.height() * 0.24f,
            backdropPaint
        )
        backdropPaint.shader = null

        canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW)
        canvas.clipPath(clipPath)

        if (blurredArt != null && !blurredArt.isRecycled) {
            blurDrawPaint.alpha = (215 * alphaMultiplier).toInt().coerceIn(0, 255)
            val expand = 18f * glass
            val dst = RectF(-expand, -expand, screenW + expand, screenH + expand)
            canvas.drawBitmap(blurredArt, null, dst, blurDrawPaint)
        }

        backdropPaint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            intArrayOf(
                Color.argb((darkness * 140).toInt(), 6, 6, 12),
                Color.argb((darkness * 200).toInt(), 6, 6, 12),
                Color.argb((darkness * 150).toInt(), 6, 6, 12)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(rect, backdropPaint)
        backdropPaint.shader = null

        if (glass > 0.05f) {
            backdropPaint.shader = LinearGradient(
                rect.left, rect.top, rect.left, rect.top + rect.height() * 0.38f,
                intArrayOf(
                    Color.argb((42 * glass).toInt(), 255, 255, 255),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(rect.left, rect.top, rect.right, rect.top + rect.height() * 0.38f, backdropPaint)
            backdropPaint.shader = null
        }

        backdropPaint.style = Paint.Style.STROKE
        backdropPaint.strokeWidth = 2.4f
        backdropPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(
                Color.argb(((34 + 78 * glass)).toInt().coerceIn(0, 140), 255, 255, 255),
                Color.argb((18 * alphaMultiplier).toInt().coerceIn(0, 40), 255, 255, 255),
                Color.argb(((24 + 54 * glass)).toInt().coerceIn(0, 110), 220, 230, 255)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, backdropPaint)
        backdropPaint.shader = null
        backdropPaint.style = Paint.Style.FILL

        canvas.restore()
    }

    private fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        var lo = 0
        var hi = lines.lastIndex
        var ans = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].startMs <= positionMs) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }
}
