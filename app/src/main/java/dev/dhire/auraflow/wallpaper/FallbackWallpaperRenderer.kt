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
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val shapePath = Path()

    fun draw(
        canvas: Canvas,
        w: Float,
        h: Float,
        mode: FallbackWallpaperMode,
        timeSec: Float,
        brightness: Float
    ) {
        // Always clear hardware swapchain buffer & reset Paint state (prevents uninitialized GPU static)
        canvas.drawColor(Color.BLACK)
        paint.reset()
        paint.isAntiAlias = true
        paint.alpha = 255
        strokePaint.shader = null
        strokePaint.alpha = 255
        when (mode) {
            FallbackWallpaperMode.TIME_OF_DAY_SKY -> drawTimeOfDaySky(canvas, w, h, timeSec, brightness)
            FallbackWallpaperMode.EXPRESSIVE_MESH -> drawExpressiveMesh(canvas, w, h, timeSec, brightness)
            FallbackWallpaperMode.STARFIELD_DRIFT -> drawStarfield(canvas, w, h, timeSec, brightness)
            FallbackWallpaperMode.TOPO_CONTOURS -> drawTopoContours(canvas, w, h, timeSec, brightness)
        }
    }

    private fun drawTimeOfDaySky(canvas: Canvas, w: Float, h: Float, t: Float, b: Float) {
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minuteFrac = cal.get(Calendar.MINUTE) / 60f
        val timeOfDay = hour + minuteFrac

        val isDawn = hour in 5..8
        val isDay = hour in 9..16
        val isDusk = hour in 17..19
        val isNight = !isDawn && !isDay && !isDusk

        // 1. Multi-stop atmospheric sky gradient
        val skyColors = when {
            isDawn -> intArrayOf(
                Color.parseColor("#181C4A"),
                Color.parseColor("#5E3A73"),
                Color.parseColor("#D96B78"),
                Color.parseColor("#F7B267")
            )
            isDay -> intArrayOf(
                Color.parseColor("#0A3D82"),
                Color.parseColor("#1E6BB8"),
                Color.parseColor("#5CA8E6"),
                Color.parseColor("#BCE0F7")
            )
            isDusk -> intArrayOf(
                Color.parseColor("#121336"),
                Color.parseColor("#4B255E"),
                Color.parseColor("#BA3B5E"),
                Color.parseColor("#F29257")
            )
            else -> intArrayOf(
                Color.parseColor("#040714"),
                Color.parseColor("#0A1530"),
                Color.parseColor("#14284B"),
                Color.parseColor("#1E3A5F")
            )
        }

        paint.alpha = 255
        paint.shader = LinearGradient(
            0f, 0f, 0f, h * 0.88f,
            skyColors.map { scaleColor(it, b) }.toIntArray(),
            floatArrayOf(0f, 0.34f, 0.68f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // 2. Twinkling stars + occasional shooting star at night/dusk/dawn
        if (isNight || isDusk || isDawn) {
            val starMaxAlpha = if (isNight) 235f else 130f
            for (i in 0 until 48) {
                val seed = i * 31.7f
                val sx = (sin(seed) * 0.5f + 0.5f) * w
                val sy = (cos(seed * 1.43f) * 0.5f + 0.5f) * h * 0.56f
                val tw = 0.30f + 0.70f * (0.5f + 0.5f * sin(t * (1.2f + (i % 5) * 0.35f) + seed))
                val r = 1.1f + (i % 3) * 0.85f
                paint.color = Color.argb((tw * starMaxAlpha * b.coerceAtMost(1f)).toInt().coerceIn(15, 250), 238, 246, 255)
                canvas.drawCircle(sx, sy, r, paint)
            }

            // Periodic shooting star every ~9 seconds at night
            if (isNight) {
                val cycle = t % 9.5f
                if (cycle < 1.1f) {
                    val p = cycle / 1.1f
                    val startX = w * 0.15f + p * w * 0.55f
                    val startY = h * 0.12f + p * h * 0.16f
                    val tailX = startX - w * 0.14f
                    val tailY = startY - h * 0.04f
                    val alpha = (sin(p * Math.PI).toFloat() * 210f * b.coerceAtMost(1f)).toInt().coerceIn(0, 220)
                    strokePaint.strokeWidth = 2.6f
                    strokePaint.shader = LinearGradient(
                        startX, startY, tailX, tailY,
                        intArrayOf(Color.argb(alpha, 255, 255, 255), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP
                    )
                    canvas.drawLine(startX, startY, tailX, tailY, strokePaint)
                    strokePaint.shader = null
                }
            }
        }

        // 3. Sun or Moon with volumetric multi-ring atmospheric glow
        val arcProgress = if (isNight) {
            ((if (timeOfDay >= 20f) timeOfDay - 20f else timeOfDay + 4f) / 9f).coerceIn(0f, 1f)
        } else {
            ((timeOfDay - 5f) / 14f).coerceIn(0f, 1f)
        }
        val celX = w * (0.22f + arcProgress * 0.56f + 0.015f * sin(t * 0.15f))
        val celY = h * (0.28f - sin(arcProgress * Math.PI).toFloat() * 0.11f + 0.008f * cos(t * 0.12f))
        val celR = min(w, h) * (if (isNight) 0.072f else 0.088f)
        val pulse = 1f + 0.05f * sin(t * 0.8f)

        val haloColor = when {
            isNight -> Color.parseColor("#B8D8FF")
            isDawn -> Color.parseColor("#FFD194")
            isDusk -> Color.parseColor("#FF9E7D")
            else -> Color.parseColor("#FFF4C2")
        }

        // Wide atmospheric bloom
        paint.shader = RadialGradient(
            celX, celY, celR * 4.8f * pulse,
            intArrayOf(
                Color.argb(if (isNight) 95 else 145, Color.red(haloColor), Color.green(haloColor), Color.blue(haloColor)),
                Color.argb(if (isNight) 32 else 52, Color.red(haloColor), Color.green(haloColor), Color.blue(haloColor)),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.42f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(celX, celY, celR * 4.8f * pulse, paint)
        paint.shader = null

        // Celestial body
        paint.color = scaleColor(haloColor, b)
        canvas.drawCircle(celX, celY, celR, paint)
        if (isNight) {
            paint.color = scaleColor(skyColors[1], b)
            canvas.drawCircle(celX + celR * 0.36f, celY - celR * 0.16f, celR * 0.86f, paint)
        }

        // 4. Far parallax soft cloud layer
        val cloudTint = when {
            isDawn -> Color.parseColor("#FFD6BA")
            isDusk -> Color.parseColor("#FFB4A2")
            isDay -> Color.parseColor("#FFFFFF")
            else -> Color.parseColor("#6D8BB0")
        }
        val farAlpha = if (isNight) 26 else 64
        drawPuffyCloud(canvas, w, h, ((0.18f + t * 0.007f) % 1.45f) - 0.22f, 0.34f, 0.24f, cloudTint, farAlpha)
        drawPuffyCloud(canvas, w, h, ((0.76f + t * 0.005f) % 1.45f) - 0.22f, 0.41f, 0.28f, cloudTint, farAlpha)

        // 5. Distant atmospheric horizon mist glow
        val horizonCol = scaleColor(skyColors.last(), b)
        paint.shader = LinearGradient(
            0f, h * 0.48f, 0f, h * 0.78f,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(95, Color.red(horizonCol), Color.green(horizonCol), Color.blue(horizonCol)),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, h * 0.48f, w, h * 0.78f, paint)
        paint.shader = null

        // 6. Distant gliding birds during daytime/dawn/dusk
        if (!isNight) {
            strokePaint.strokeWidth = 2.4f
            strokePaint.color = Color.argb(125, 22, 30, 52)
            for (bird in 0 until 3) {
                val bx = ((0.10f + bird * 0.09f + t * 0.028f) % 1.3f - 0.15f) * w
                val by = h * (0.43f + bird * 0.025f) + sin(t * 2.2f + bird) * 6f
                val wing = sin(t * 5.2f + bird * 1.4f) * 5.5f
                val span = 12f - bird * 1.8f
                canvas.drawLine(bx - span, by - wing, bx, by, strokePaint)
                canvas.drawLine(bx, by, bx + span, by - wing, strokePaint)
            }
        }

        // 7. Layer 1 (far misty peaks)
        val farRidgeColor = when {
            isDay -> Color.parseColor("#4D7EA8")
            isDawn -> Color.parseColor("#6E456B")
            isDusk -> Color.parseColor("#542F59")
            else -> Color.parseColor("#182A46")
        }
        drawMountainRidge(canvas, w, h, 0.65f, 0.085f, 0.9f, scaleColor(farRidgeColor, b * 0.92f))

        // Near parallax cloud drifting between mountain ridges for real depth!
        val nearAlpha = if (isNight) 34 else 82
        drawPuffyCloud(canvas, w, h, ((0.48f + t * 0.012f) % 1.50f) - 0.25f, 0.56f, 0.32f, cloudTint, nearAlpha)

        // 8. Layer 2 (mid-ground peaks)
        val midRidgeColor = when {
            isDay -> Color.parseColor("#2A4C73")
            isDawn -> Color.parseColor("#3B264C")
            isDusk -> Color.parseColor("#2E1D42")
            else -> Color.parseColor("#101D34")
        }
        drawMountainRidge(canvas, w, h, 0.74f, 0.072f, 2.3f, scaleColor(midRidgeColor, b * 0.92f))

        // 9. Layer 3 (foreground dark alpine silhouette)
        val frontRidgeColor = when {
            isDay -> Color.parseColor("#162840")
            isDawn -> Color.parseColor("#1C142B")
            isDusk -> Color.parseColor("#161026")
            else -> Color.parseColor("#080F1E")
        }
        drawMountainRidge(canvas, w, h, 0.83f, 0.055f, 4.1f, scaleColor(frontRidgeColor, b * 0.95f))

        // 10. Subtle warm fireflies drifting above foreground hills at dusk/night
        if (isNight || isDusk) {
            for (f in 0 until 10) {
                val fx = ((sin(f * 13.7f + t * 0.14f) * 0.45f + 0.5f) * w)
                val fy = h * (0.76f + 0.14f * cos(f * 9.3f + t * 0.22f))
                val glow = 0.35f + 0.65f * (0.5f + 0.5f * sin(t * (1.8f + f * 0.25f) + f))
                paint.color = Color.argb((glow * 165f * b.coerceAtMost(1f)).toInt().coerceIn(0, 185), 255, 228, 150)
                canvas.drawCircle(fx, fy, 2.4f + (f % 2), paint)
            }
        }
    }

    private fun drawPuffyCloud(
        canvas: Canvas, w: Float, h: Float,
        normX: Float, normY: Float, normWidth: Float,
        tintColor: Int, alpha: Int
    ) {
        val cx = normX * w
        val cy = normY * h
        val cw = normWidth * w
        val ch = cw * 0.22f
        val r = Color.red(tintColor)
        val g = Color.green(tintColor)
        val bl = Color.blue(tintColor)

        paint.shader = RadialGradient(
            cx, cy, cw * 0.65f,
            intArrayOf(Color.argb(alpha, r, g, bl), Color.argb((alpha * 0.45f).toInt(), r, g, bl), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawOval(cx - cw * 0.62f, cy - ch, cx + cw * 0.62f, cy + ch, paint)
        canvas.drawOval(cx - cw * 0.36f, cy - ch * 1.45f, cx + cw * 0.18f, cy + ch * 0.7f, paint)
        canvas.drawOval(cx - cw * 0.08f, cy - ch * 1.25f, cx + cw * 0.44f, cy + ch * 0.85f, paint)
        paint.shader = null
    }

    private fun drawMountainRidge(canvas: Canvas, w: Float, h: Float, baseFrac: Float, ampFrac: Float, seed: Float, color: Int) {
        shapePath.reset()
        shapePath.moveTo(0f, h)
        val steps = 22
        for (i in 0..steps) {
            val n = i.toFloat() / steps.toFloat()
            val x = n * w
            val ridge = sin(n * 4.8f + seed) * (h * ampFrac) +
                cos(n * 10.6f + seed * 1.9f) * (h * ampFrac * 0.36f) +
                sin(n * 19.0f + seed * 3.1f) * (h * ampFrac * 0.12f)
            shapePath.lineTo(x, h * baseFrac + ridge)
        }
        shapePath.lineTo(w, h)
        shapePath.close()
        paint.color = color
        canvas.drawPath(shapePath, paint)
    }

    private fun drawExpressiveMesh(canvas: Canvas, w: Float, h: Float, t: Float, b: Float) {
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
        strokePaint.strokeWidth = 2.6f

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
            strokePaint.color = Color.argb((75 + 95 * norm).toInt().coerceIn(30, 190), 110, 210, 240)
            canvas.drawPath(shapePath, strokePaint)
        }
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
