package dev.dhire.auraflow.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import dev.dhire.auraflow.domain.model.LivingArtMode
import dev.dhire.auraflow.domain.model.PaletteColors
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object LivingArtCanvasFallback {

    private var cachedArtId = 0
    private var gridW = 24
    private var gridH = 36
    private var sampledPixels = IntArray(0)

    private val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tileRect = RectF()

    fun draw(
        canvas: Canvas,
        w: Float,
        h: Float,
        artwork: Bitmap?,
        blurredArt: Bitmap?,
        palette: PaletteColors,
        mode: LivingArtMode,
        density: Float,
        timeSec: Float,
        activity: Float,
        brightness: Float
    ) {
        canvas.drawColor(applyBrightness(palette.background, brightness * 0.65f))
        if (artwork == null || artwork.isRecycled) return

        val cols = (14 + density * 18).toInt().coerceIn(14, 32)
        val rows = ((cols * (h / w.coerceAtLeast(1f))).toInt()).coerceIn(20, 56)
        ensureSampleGrid(artwork, cols, rows)

        val cellW = w / cols.toFloat()
        val cellH = h / rows.toFloat()
        val pad = min(cellW, cellH) * 0.11f
        val corner = min(cellW, cellH) * 0.22f

        when (mode) {
            LivingArtMode.PIXEL_RIPPLES -> {
                // Pure switching pixel cells — no radial waves!
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        val seed = ((r * 73 + c * 137) % 97) / 97f
                        val clock = timeSec * (0.7f + seed * 0.8f) * activity + seed * 10f
                        val step = floor(clock).toInt()
                        val frac = clock - step
                        val dxA = ((step + r * 3 + c) % 3) - 1
                        val dyA = ((step + c * 5 + r) % 3) - 1
                        val dxB = ((step + 1 + r * 3 + c) % 3) - 1
                        val dyB = ((step + 1 + c * 5 + r) % 3) - 1

                        val cA = sampledPixels[(r + dyA).coerceIn(0, rows - 1) * cols + (c + dxA).coerceIn(0, cols - 1)]
                        val cB = sampledPixels[(r + dyB).coerceIn(0, rows - 1) * cols + (c + dxB).coerceIn(0, cols - 1)]
                        val blended = lerpColor(cA, cB, frac)
                        val shimmer = 0.92f + 0.12f * sin(clock * 3.14f)

                        cellPaint.color = applyBrightness(blended, brightness * shimmer)
                        tileRect.set(c * cellW + pad, r * cellH + pad, (c + 1) * cellW - pad, (r + 1) * cellH - pad)
                        canvas.drawRoundRect(tileRect, corner, corner, cellPaint)
                    }
                }
            }

            LivingArtMode.HALFTONE_WAVE -> {
                val maxR = min(cellW, cellH) * 0.48f
                val cxMid = cols * 0.5f; val cyMid = rows * 0.5f
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        val rawColor = sampledPixels[r * cols + c]
                        val luma = (0.299f * Color.red(rawColor) + 0.587f * Color.green(rawColor) + 0.114f * Color.blue(rawColor)) / 255f
                        val dist = hypot((c - cxMid).toDouble(), (r - cyMid).toDouble()).toFloat()
                        val pulse = 0.5f + 0.5f * sin(dist * 0.55f - timeSec * 2.8f * activity)
                        val radius = maxR * (0.28f + 0.72f * (luma * 0.68f + pulse * 0.32f * activity))
                        cellPaint.color = applyBrightness(rawColor, brightness * 1.1f)
                        canvas.drawCircle((c + 0.5f) * cellW, (r + 0.5f) * cellH, radius, cellPaint)
                    }
                }
            }

            LivingArtMode.VORONOI_GLASS -> {
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        val rawColor = sampledPixels[r * cols + c]
                        val jitterX = sin(timeSec * 0.9f * activity + r * 1.3f + c * 0.7f) * cellW * 0.18f
                        val jitterY = cos(timeSec * 0.8f * activity + c * 1.1f + r * 0.9f) * cellH * 0.18f
                        cellPaint.color = applyBrightness(rawColor, brightness)
                        tileRect.set(c * cellW + jitterX - 1f, r * cellH + jitterY - 1f, (c + 1) * cellW + jitterX + 1f, (r + 1) * cellH + jitterY + 1f)
                        canvas.drawRoundRect(tileRect, corner * 1.5f, corner * 1.5f, cellPaint)
                    }
                }
            }

            LivingArtMode.CHROMATIC_SILK, LivingArtMode.FLUID_LAVA -> {
                val orbs = listOf(
                    Triple(palette.primary, 0.3f + 0.25f * sin(timeSec * 0.55f * activity), 0.3f + 0.22f * cos(timeSec * 0.42f * activity)),
                    Triple(palette.tertiary, 0.7f - 0.25f * cos(timeSec * 0.48f * activity), 0.65f - 0.22f * sin(timeSec * 0.51f * activity)),
                    Triple(palette.secondary, 0.5f + 0.22f * sin(timeSec * 0.38f * activity), 0.75f - 0.20f * cos(timeSec * 0.60f * activity))
                )
                for ((col, nx, ny) in orbs) {
                    val cx = w * nx; val cy = h * ny; val rad = max(w, h) * 0.62f
                    val adj = applyBrightness(col, brightness)
                    cellPaint.shader = RadialGradient(cx, cy, rad, intArrayOf(Color.argb(185, Color.red(adj), Color.green(adj), Color.blue(adj)), Color.TRANSPARENT), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
                    canvas.drawCircle(cx, cy, rad, cellPaint)
                    cellPaint.shader = null
                }
            }
        }
    }

    private fun ensureSampleGrid(source: Bitmap, cols: Int, rows: Int) {
        val id = System.identityHashCode(source)
        if (id == cachedArtId && cols == gridW && rows == gridH && sampledPixels.size == cols * rows) return
        cachedArtId = id; gridW = cols; gridH = rows
        val tiny = Bitmap.createScaledBitmap(source, cols, rows, true)
        sampledPixels = IntArray(cols * rows)
        tiny.getPixels(sampledPixels, 0, cols, 0, 0, cols, rows)
    }

    private fun lerpColor(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt()
        )
    }

    private fun applyBrightness(color: Int, factor: Float): Int {
        val f = factor.coerceIn(0.1f, 1.3f)
        return Color.rgb(
            (Color.red(color) * f).toInt().coerceIn(0, 255),
            (Color.green(color) * f).toInt().coerceIn(0, 255),
            (Color.blue(color) * f).toInt().coerceIn(0, 255)
        )
    }
}
