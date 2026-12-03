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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Software Canvas fallback for the 5 generative Living Art engines.
 * Downsamples the album artwork into a tiny 28x28 color grid so low-resolution
 * third-party MediaSession thumbnails look crisp, intentional, and run at 60fps.
 */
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
        val pad = min(cellW, cellH) * 0.12f
        val corner = min(cellW, cellH) * 0.24f

        when (mode) {
            LivingArtMode.PIXEL_RIPPLES -> {
                val c1x = cols * (0.35f + 0.18f * sin(timeSec * 0.45f))
                val c1y = rows * (0.38f + 0.15f * cos(timeSec * 0.38f))
                val c2x = cols * (0.68f + 0.18f * cos(timeSec * 0.35f))
                val c2y = rows * (0.65f + 0.15f * sin(timeSec * 0.42f))

                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        val d1 = hypot((c - c1x).toDouble(), (r - c1y).toDouble()).toFloat()
                        val d2 = hypot((c - c2x).toDouble(), (r - c2y).toDouble()).toFloat()
                        val wave = ((sin(d1 * 0.68f - timeSec * 3.1f) + cos(d2 * 0.58f - timeSec * 2.5f)) * 0.5f) * activity

                        val srcC = (c + (wave * 1.4f)).toInt().coerceIn(0, cols - 1)
                        val srcR = (r + (wave * 1.4f)).toInt().coerceIn(0, rows - 1)
                        val rawColor = sampledPixels[srcR * cols + srcC]

                        cellPaint.color = applyBrightness(rawColor, brightness * (0.88f + 0.22f * wave))
                        val shrink = pad + max(0f, -wave) * pad * 0.6f
                        tileRect.set(
                            c * cellW + shrink,
                            r * cellH + shrink,
                            (c + 1) * cellW - shrink,
                            (r + 1) * cellH - shrink
                        )
                        canvas.drawRoundRect(tileRect, corner, corner, cellPaint)
                    }
                }
            }

            LivingArtMode.HALFTONE_WAVE -> {
                val maxR = min(cellW, cellH) * 0.48f
                val cxMid = cols * 0.5f
                val cyMid = rows * 0.5f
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
                        tileRect.set(
                            c * cellW + jitterX - 1f,
                            r * cellH + jitterY - 1f,
                            (c + 1) * cellW + jitterX + 1f,
                            (r + 1) * cellH + jitterY + 1f
                        )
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
                    val cx = w * nx
                    val cy = h * ny
                    val rad = max(w, h) * 0.62f
                    val adj = applyBrightness(col, brightness)
                    cellPaint.shader = RadialGradient(
                        cx, cy, rad,
                        intArrayOf(Color.argb(185, Color.red(adj), Color.green(adj), Color.blue(adj)), Color.TRANSPARENT),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawCircle(cx, cy, rad, cellPaint)
                    cellPaint.shader = null
                }
            }
        }
    }

    private fun ensureSampleGrid(source: Bitmap, cols: Int, rows: Int) {
        val id = System.identityHashCode(source)
        if (id == cachedArtId && cols == gridW && rows == gridH && sampledPixels.size == cols * rows) return
        cachedArtId = id
        gridW = cols
        gridH = rows
        val tiny = Bitmap.createScaledBitmap(source, cols, rows, true)
        sampledPixels = IntArray(cols * rows)
        tiny.getPixels(sampledPixels, 0, cols, 0, 0, cols, rows)
    }

    private fun applyBrightness(color: Int, factor: Float): Int {
        val f = factor.coerceIn(0.1f, 1.3f)
        val r = (Color.red(color) * f).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * f).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * f).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}
