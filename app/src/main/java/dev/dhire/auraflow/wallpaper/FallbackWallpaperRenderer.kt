package dev.dhire.auraflow.wallpaper

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import dev.dhire.auraflow.domain.model.FallbackWallpaperMode
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Built-in procedural live wallpaper fallback rendered whenever album artwork is
 * unavailable/offline (instead of showing a plain black screen).
 */
class FallbackWallpaperRenderer {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePath = Path()

    fun draw(
        canvas: Canvas,
        w: Float,
        h: Float,
        mode: FallbackWallpaperMode,
        timeSec: Float,
        brightness: Float
    ) {
        when (mode) {
            FallbackWallpaperMode.TIME_OF_DAY_SKY -> drawTimeOfDaySky(canvas, w, h, timeSec, brightness)
            FallbackWallpaperMode.EXPRESSIVE_MESH -> drawExpressiveMesh(canvas, w, h, timeSec, brightness)
            FallbackWallpaperMode.STARFIELD_DRIFT -> drawStarfield(canvas, w, h, timeSec, brightness)
            FallbackWallpaperMode.TOPO_CONTOURS -> drawTopoContours(canvas, w, h, timeSec, brightness)
        }
    }

    private fun drawTimeOfDaySky(canvas: Canvas, w: Float, h: Float, t: Float, b: Float) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val colors = when (hour) {
            in 5..8 -> intArrayOf(Color.parseColor("#1E1B4B"), Color.parseColor("#9D4EDD"), Color.parseColor("#F77F00"))
            in 9..16 -> intArrayOf(Color.parseColor("#0F2C59"), Color.parseColor("#1D5B9B"), Color.parseColor("#64B5F6"))
            in 17..19 -> intArrayOf(Color.parseColor("#1A1333"), Color.parseColor("#9B2242"), Color.parseColor("#F4A261"))
            else -> intArrayOf(Color.parseColor("#080B18"), Color.parseColor("#141E38"), Color.parseColor("#243B55"))
        }
        paint.shader = LinearGradient(
            0f, 0f, w * 0.2f * sin(t * 0.25f), h,
            colors.map { scaleColor(it, b) }.toIntArray(),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // Soft drifting celestial glow
        val orbX = w * (0.5f + 0.16f * sin(t * 0.22f))
        val orbY = h * (0.28f + 0.05f * cos(t * 0.18f))
        val orbR = min(w, h) * 0.42f
        val orbCol = scaleColor(colors.last(), b)
        paint.shader = RadialGradient(
            orbX, orbY, orbR,
            intArrayOf(Color.argb(120, Color.red(orbCol), Color.green(orbCol), Color.blue(orbCol)), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(orbX, orbY, orbR, paint)
        paint.shader = null
    }

    private fun drawExpressiveMesh(canvas: Canvas, w: Float, h: Float, t: Float, b: Float) {
        canvas.drawColor(scaleColor(Color.parseColor("#110E1B"), b))
        val blobs = listOf(
            Triple(Color.parseColor("#7B5CFA"), 0.28f + 0.22f * sin(t * 0.45f), 0.30f + 0.18f * cos(t * 0.35f)),
            Triple(Color.parseColor("#F06595"), 0.72f - 0.20f * cos(t * 0.40f), 0.62f + 0.16f * sin(t * 0.48f)),
            Triple(Color.parseColor("#2EC4B6"), 0.48f + 0.24f * sin(t * 0.32f), 0.78f - 0.18f * cos(t * 0.38f))
        )
        val r = max(w, h) * 0.58f
        for ((col, nx, ny) in blobs) {
            val c = scaleColor(col, b)
            paint.shader = RadialGradient(
                w * nx, h * ny, r,
                intArrayOf(Color.argb(180, Color.red(c), Color.green(c), Color.blue(c)), Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(w * nx, h * ny, r, paint)
            paint.shader = null
        }
    }

    private fun drawStarfield(canvas: Canvas, w: Float, h: Float, t: Float, b: Float) {
        paint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(scaleColor(Color.parseColor("#060814"), b), scaleColor(Color.parseColor("#151C36"), b)),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        for (i in 0 until 72) {
            val seed = i * 19.37f
            val x = ((sin(seed) * 0.5f + 0.5f) * w + t * (4f + (i % 5) * 3f)) % w
            val y = ((cos(seed * 1.3f) * 0.5f + 0.5f) * h)
            val twinkle = (0.45f + 0.55f * sin(t * (1.2f + (i % 4) * 0.4f) + seed))
            val radius = (1.4f + (i % 3) * 1.1f)
            paint.color = Color.argb((twinkle * 220 * b.coerceAtMost(1f)).toInt().coerceIn(20, 255), 235, 242, 255)
            canvas.drawCircle(x, y, radius, paint)
        }
    }

    private fun drawTopoContours(canvas: Canvas, w: Float, h: Float, t: Float, b: Float) {
        canvas.drawColor(scaleColor(Color.parseColor("#0D131A"), b))
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f

        val lines = 14
        for (i in 0 until lines) {
            val norm = i.toFloat() / lines.toFloat()
            val baseY = h * (0.08f + norm * 0.88f)
            linePath.reset()
            val steps = 28
            for (s in 0..steps) {
                val x = (s.toFloat() / steps.toFloat()) * w
                val wave = sin(x * 0.008f + t * 0.55f + i * 0.65f) * 28f +
                    cos(x * 0.015f - t * 0.35f + i * 0.3f) * 14f
                val y = baseY + wave
                if (s == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
            }
            paint.color = Color.argb((75 + 85 * norm).toInt().coerceIn(30, 180), 120, 195, 235)
            canvas.drawPath(linePath, paint)
        }
        paint.style = Paint.Style.FILL
    }

    private fun scaleColor(color: Int, factor: Float): Int {
        val f = factor.coerceIn(0.2f, 1.2f)
        return Color.rgb(
            (Color.red(color) * f).toInt().coerceIn(0, 255),
            (Color.green(color) * f).toInt().coerceIn(0, 255),
            (Color.blue(color) * f).toInt().coerceIn(0, 255)
        )
    }
}
