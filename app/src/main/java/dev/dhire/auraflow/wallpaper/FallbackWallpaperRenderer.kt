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

class FallbackWallpaperRenderer {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shapePath = Path()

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

    /**
     * Distinct atmospheric Time-of-Day Sky:
     * Real celestial disc (sun or crescent moon), drifting soft cloud strata,
     * twinkling night stars, and layered alpine horizon silhouettes.
     */
    private fun drawTimeOfDaySky(canvas: Canvas, w: Float, h: Float, t: Float, b: Float) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val isNight = hour < 5 || hour >= 20
        val skyColors = when (hour) {
            in 5..8 -> intArrayOf(Color.parseColor("#1D2659"), Color.parseColor("#D16BA5"), Color.parseColor("#F5B041"))
            in 9..16 -> intArrayOf(Color.parseColor("#0B4F9C"), Color.parseColor("#3A86C8"), Color.parseColor("#A7D8F5"))
            in 17..19 -> intArrayOf(Color.parseColor("#19173D"), Color.parseColor("#B83B5E"), Color.parseColor("#F08A5D"))
            else -> intArrayOf(Color.parseColor("#040814"), Color.parseColor("#0E1D3A"), Color.parseColor("#1D3557"))
        }

        // 1. Sky zenith -> horizon gradient
        paint.shader = LinearGradient(
            0f, 0f, 0f, h,
            skyColors.map { scaleColor(it, b) }.toIntArray(),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // 2. Twinkling stars at night/dusk
        if (isNight || hour in 18..19) {
            for (i in 0 until 36) {
                val seed = i * 29.1f
                val sx = (sin(seed) * 0.5f + 0.5f) * w
                val sy = (cos(seed * 1.4f) * 0.5f + 0.5f) * h * 0.52f
                val tw = 0.35f + 0.65f * sin(t * (1.1f + (i % 4) * 0.4f) + seed)
                paint.color = Color.argb((tw * 210 * b.coerceAtMost(1f)).toInt().coerceIn(20, 240), 240, 246, 255)
                canvas.drawCircle(sx, sy, 1.4f + (i % 3) * 0.8f, paint)
            }
        }

        // 3. Crisp Sun or Moon celestial disc + atmospheric halo
        val celX = w * (0.72f + 0.04f * sin(t * 0.12f))
        val celY = h * (if (isNight) 0.22f else 0.26f)
        val celR = min(w, h) * 0.095f
        val glowCol = if (isNight) Color.parseColor("#C7E0FF") else Color.parseColor("#FFE8A3")

        paint.shader = RadialGradient(
            celX, celY, celR * 3.4f,
            intArrayOf(Color.argb(120, Color.red(glowCol), Color.green(glowCol), Color.blue(glowCol)), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(celX, celY, celR * 3.4f, paint)
        paint.shader = null

        paint.color = scaleColor(glowCol, b)
        canvas.drawCircle(celX, celY, celR, paint)
        if (isNight) {
            // Crescent moon cutout
            paint.color = scaleColor(skyColors[0], b)
            canvas.drawCircle(celX + celR * 0.38f, celY - celR * 0.14f, celR * 0.88f, paint)
        }

        // 4. Slow drifting translucent cloud bands
        for (c in 0 until 4) {
            val cx = ((c * 0.34f + t * (0.012f + c * 0.004f)) % 1.4f - 0.2f) * w
            val cy = h * (0.36f + c * 0.075f)
            val cw = w * (0.32f + (c % 2) * 0.14f)
            val ch = h * 0.042f
            paint.color = Color.argb(if (isNight) 28 else 52, 255, 255, 255)
            canvas.drawOval(cx - cw, cy - ch, cx + cw, cy + ch, paint)
        }

        // 5. Layered alpine mountain ridge silhouettes along the bottom
        drawMountainRidge(canvas, w, h, 0.72f, 0.08f, 1.3f, scaleColor(Color.parseColor("#182038"), b * 0.85f))
        drawMountainRidge(canvas, w, h, 0.80f, 0.06f, 2.7f, scaleColor(Color.parseColor("#0D1324"), b * 0.90f))
    }

    private fun drawMountainRidge(canvas: Canvas, w: Float, h: Float, baseFrac: Float, ampFrac: Float, seed: Float, color: Int) {
        shapePath.reset()
        shapePath.moveTo(0f, h)
        val steps = 18
        for (i in 0..steps) {
            val x = (i.toFloat() / steps.toFloat()) * w
            val n = i.toFloat() / steps.toFloat()
            val ridge = sin(n * 5.2f + seed) * (h * ampFrac) + cos(n * 11.4f + seed * 2f) * (h * ampFrac * 0.38f)
            shapePath.lineTo(x, h * baseFrac + ridge)
        }
        shapePath.lineTo(w, h)
        shapePath.close()
        paint.color = color
        canvas.drawPath(shapePath, paint)
    }

    /**
     * Distinct Material 3 Expressive Mesh:
     * Vivid saturated diagonal liquid color ribbons + bright organic pastel blooms.
     */
    private fun drawExpressiveMesh(canvas: Canvas, w: Float, h: Float, t: Float, b: Float) {
        // Warm vibrant dark-violet canvas
        paint.shader = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(
                scaleColor(Color.parseColor("#2A114B"), b),
                scaleColor(Color.parseColor("#141937"), b),
                scaleColor(Color.parseColor("#3B1033"), b)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        val blobs = listOf(
            Triple(Color.parseColor("#FF5C8A"), 0.20f + 0.25f * sin(t * 0.60f), 0.22f + 0.16f * cos(t * 0.45f)),
            Triple(Color.parseColor("#8B5CF6"), 0.78f - 0.22f * cos(t * 0.52f), 0.44f + 0.20f * sin(t * 0.55f)),
            Triple(Color.parseColor("#00D4B4"), 0.32f + 0.28f * sin(t * 0.44f), 0.76f - 0.16f * cos(t * 0.48f)),
            Triple(Color.parseColor("#FFB703"), 0.75f - 0.18f * sin(t * 0.38f), 0.82f - 0.14f * sin(t * 0.62f))
        )
        val r = max(w, h) * 0.52f
        for ((col, nx, ny) in blobs) {
            val c = scaleColor(col, b)
            paint.shader = RadialGradient(
                w * nx, h * ny, r,
                intArrayOf(
                    Color.argb(215, Color.red(c), Color.green(c), Color.blue(c)),
                    Color.argb(85, Color.red(c), Color.green(c), Color.blue(c)),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(w * nx, h * ny, r, paint)
            paint.shader = null
        }
    }

    private fun drawStarfield(canvas: Canvas, w: Float, h: Float, t: Float, b: Float) {
        paint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(scaleColor(Color.parseColor("#050712"), b), scaleColor(Color.parseColor("#131B36"), b)),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        for (i in 0 until 78) {
            val seed = i * 19.37f
            val x = ((sin(seed) * 0.5f + 0.5f) * w + t * (4f + (i % 5) * 3f)) % w
            val y = ((cos(seed * 1.3f) * 0.5f + 0.5f) * h)
            val twinkle = (0.45f + 0.55f * sin(t * (1.2f + (i % 4) * 0.4f) + seed))
            val radius = (1.4f + (i % 3) * 1.1f)
            paint.color = Color.argb((twinkle * 225 * b.coerceAtMost(1f)).toInt().coerceIn(20, 255), 235, 242, 255)
            canvas.drawCircle(x, y, radius, paint)
        }
    }

    private fun drawTopoContours(canvas: Canvas, w: Float, h: Float, t: Float, b: Float) {
        canvas.drawColor(scaleColor(Color.parseColor("#0B1218"), b))
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.6f

        val lines = 15
        for (i in 0 until lines) {
            val norm = i.toFloat() / lines.toFloat()
            val baseY = h * (0.06f + norm * 0.88f)
            shapePath.reset()
            val steps = 28
            for (s in 0..steps) {
                val x = (s.toFloat() / steps.toFloat()) * w
                val wave = sin(x * 0.008f + t * 0.55f + i * 0.65f) * 28f +
                    cos(x * 0.015f - t * 0.35f + i * 0.3f) * 14f
                val y = baseY + wave
                if (s == 0) shapePath.moveTo(x, y) else shapePath.lineTo(x, y)
            }
            paint.color = Color.argb((75 + 95 * norm).toInt().coerceIn(30, 190), 110, 210, 240)
            canvas.drawPath(shapePath, paint)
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
