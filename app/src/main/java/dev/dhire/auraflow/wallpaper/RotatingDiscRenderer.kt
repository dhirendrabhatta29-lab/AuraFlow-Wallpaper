package dev.dhire.auraflow.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import dev.dhire.auraflow.domain.model.DiscCorner
import dev.dhire.auraflow.domain.model.DiscStyle
import dev.dhire.auraflow.domain.model.PaletteColors
import dev.dhire.auraflow.domain.model.WallpaperSettings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class RotatingDiscRenderer {

    private var rotationDeg = 0f
    private var animPhase = 0f

    private val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val srcRect = Rect()
    private val dstRect = RectF()
    private val clipPath = Path()

    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        artwork: Bitmap?,
        palette: PaletteColors,
        settings: WallpaperSettings,
        isLockscreen: Boolean,
        playActivityFactor: Float,
        beatEnergy: Float,
        dtSeconds: Float
    ) {
        if (!settings.enableRotatingDisc) return
        val showHere = if (isLockscreen) settings.discShowOnLockscreen else settings.discShowOnHome
        if (!showHere || artwork == null || artwork.isRecycled) return

        val speedScale = settings.animationSpeed.coerceIn(0.3f, 1.6f)
        rotationDeg = (rotationDeg + dtSeconds * 26f * speedScale * playActivityFactor) % 360f
        animPhase = (animPhase + dtSeconds * (2.2f + beatEnergy * 2.0f) * speedScale * (0.15f + 0.85f * playActivityFactor)) % (2f * PI.toFloat())

        val minDim = min(width, height)
        val beatPulse = 1f + beatEnergy * 0.065f * playActivityFactor
        val radius = (minDim * 0.088f * settings.discSizeScale.coerceIn(0.7f, 1.4f)) * beatPulse
        val marginX = width * 0.085f + radius
        val marginTop = height * 0.13f + radius
        val marginBottom = height * 0.095f + radius

        val cx: Float
        val cy: Float
        when (settings.discCorner) {
            DiscCorner.BOTTOM_LEFT -> { cx = marginX; cy = height - marginBottom }
            DiscCorner.BOTTOM_RIGHT -> { cx = width - marginX; cy = height - marginBottom }
            DiscCorner.TOP_LEFT -> { cx = marginX; cy = marginTop }
            DiscCorner.TOP_RIGHT -> { cx = width - marginX; cy = marginTop }
        }

        shadowPaint.shader = RadialGradient(
            cx, cy + radius * 0.12f, radius * 1.42f,
            intArrayOf(Color.argb(125, 0, 0, 0), Color.TRANSPARENT),
            floatArrayOf(0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy + radius * 0.12f, radius * 1.42f, shadowPaint)
        shadowPaint.shader = null

        when (settings.discStyle) {
            DiscStyle.PLAIN_CIRCLE -> drawPlainCircle(canvas, cx, cy, radius, artwork, palette)
            DiscStyle.SQUIGGLE_BORDER -> drawSquiggleBorderDisc(canvas, cx, cy, radius, artwork, palette, playActivityFactor, beatEnergy)
            DiscStyle.VINYL_RECORD -> drawVinylRecord(canvas, cx, cy, radius, artwork, palette, playActivityFactor)
            DiscStyle.CD_HOLOGRAM -> drawCdHologram(canvas, cx, cy, radius, artwork, palette, playActivityFactor)
            DiscStyle.GLASS_SQUIRCLE -> drawGlassSquircle(canvas, cx, cy, radius, artwork, palette, playActivityFactor, beatEnergy)
            DiscStyle.ORBIT_PULSE -> drawOrbitPulse(canvas, cx, cy, radius, artwork, palette, playActivityFactor, beatEnergy)
        }
    }

    private fun drawPlainCircle(canvas: Canvas, cx: Float, cy: Float, radius: Float, artwork: Bitmap, palette: PaletteColors) {
        drawRotatedCircularArt(canvas, cx, cy, radius, artwork)
        ringPaint.style = Paint.Style.STROKE
        ringPaint.strokeWidth = (radius * 0.045f).coerceAtLeast(2f)
        ringPaint.shader = LinearGradient(
            cx - radius, cy - radius, cx + radius, cy + radius,
            intArrayOf(
                Color.argb(165, 255, 255, 255),
                Color.argb(80, Color.red(palette.primary), Color.green(palette.primary), Color.blue(palette.primary)),
                Color.argb(125, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, ringPaint)
        ringPaint.shader = null
        ringPaint.style = Paint.Style.FILL
    }

    /**
     * Squiggle Disc: the scalloped wavy squiggle IS the actual clipped border of the album artwork!
     */
    private fun drawSquiggleBorderDisc(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        artwork: Bitmap,
        palette: PaletteColors,
        activity: Float,
        beatEnergy: Float
    ) {
        val lobes = 10
        val amp = radius * (0.068f + (0.032f + beatEnergy * 0.03f) * activity)
        val baseR = radius * 0.96f
        val steps = 100

        clipPath.reset()
        val rotRad = Math.toRadians(rotationDeg.toDouble()).toFloat()
        for (i in 0..steps) {
            val theta = (i.toFloat() / steps.toFloat()) * (2f * PI.toFloat())
            val r = baseR + amp * sin(lobes * (theta - rotRad) + animPhase * 0.35f)
            val px = cx + r * cos(theta)
            val py = cy + r * sin(theta)
            if (i == 0) clipPath.moveTo(px, py) else clipPath.lineTo(px, py)
        }
        clipPath.close()

        // Clip album artwork directly to the undulating squiggle silhouette
        canvas.save()
        canvas.clipPath(clipPath)
        canvas.rotate(rotationDeg, cx, cy)
        val drawR = radius * 1.12f
        srcRect.set(0, 0, artwork.width, artwork.height)
        dstRect.set(cx - drawR, cy - drawR, cx + drawR, cy + drawR)
        canvas.drawBitmap(artwork, srcRect, dstRect, artPaint)
        canvas.restore()

        // Crisp luminous rim tracing the exact squiggle border
        ringPaint.style = Paint.Style.STROKE
        ringPaint.strokeWidth = (radius * 0.042f).coerceAtLeast(2.2f)
        ringPaint.shader = LinearGradient(
            cx - radius, cy - radius, cx + radius, cy + radius,
            intArrayOf(
                Color.argb(210, 255, 255, 255),
                Color.argb(175, Color.red(palette.primary), Color.green(palette.primary), Color.blue(palette.primary)),
                Color.argb(170, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(clipPath, ringPaint)
        ringPaint.shader = null
        ringPaint.style = Paint.Style.FILL
    }

    private fun drawVinylRecord(canvas: Canvas, cx: Float, cy: Float, radius: Float, artwork: Bitmap, palette: PaletteColors, activity: Float) {
        val vinylRadius = radius * 1.08f
        ringPaint.style = Paint.Style.FILL
        ringPaint.shader = RadialGradient(
            cx, cy, vinylRadius,
            intArrayOf(Color.rgb(22, 22, 26), Color.rgb(14, 14, 18), Color.rgb(30, 30, 36), Color.rgb(12, 12, 16)),
            floatArrayOf(0f, 0.62f, 0.84f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, vinylRadius, ringPaint)
        ringPaint.shader = null

        ringPaint.style = Paint.Style.STROKE
        ringPaint.strokeWidth = 1.2f
        ringPaint.color = Color.argb(42, 255, 255, 255)
        canvas.drawCircle(cx, cy, vinylRadius * 0.90f, ringPaint)
        canvas.drawCircle(cx, cy, vinylRadius * 0.81f, ringPaint)
        canvas.drawCircle(cx, cy, vinylRadius * 0.72f, ringPaint)

        drawRotatedCircularArt(canvas, cx, cy, vinylRadius * 0.58f, artwork)

        ringPaint.style = Paint.Style.FILL
        ringPaint.color = Color.argb(235, 16, 16, 20)
        canvas.drawCircle(cx, cy, vinylRadius * 0.11f, ringPaint)
        ringPaint.style = Paint.Style.STROKE
        ringPaint.strokeWidth = 2f
        ringPaint.color = Color.argb(150, 255, 255, 255)
        canvas.drawCircle(cx, cy, vinylRadius * 0.11f, ringPaint)

        val pivotX = cx + vinylRadius * 0.92f
        val pivotY = cy - vinylRadius * 0.82f
        val armAngle = 22f + 16f * activity
        canvas.save()
        canvas.translate(pivotX, pivotY)
        canvas.rotate(armAngle)
        ringPaint.style = Paint.Style.STROKE
        ringPaint.strokeWidth = (vinylRadius * 0.055f).coerceAtLeast(3f)
        ringPaint.strokeCap = Paint.Cap.ROUND
        ringPaint.color = Color.argb(220, 235, 238, 248)
        canvas.drawLine(0f, 0f, -vinylRadius * 0.12f, vinylRadius * 0.95f, ringPaint)
        ringPaint.style = Paint.Style.FILL
        canvas.drawCircle(0f, 0f, vinylRadius * 0.11f, ringPaint)
        canvas.restore()
    }

    /**
     * Hologram CD: Rotating compact disc with iridescent rainbow sweep reflection & clear hub.
     */
    private fun drawCdHologram(canvas: Canvas, cx: Float, cy: Float, radius: Float, artwork: Bitmap, palette: PaletteColors, activity: Float) {
        drawRotatedCircularArt(canvas, cx, cy, radius, artwork)

        // Prismatic holographic reflection spinning slowly opposite to the disc
        canvas.save()
        clipPath.reset()
        clipPath.addCircle(cx, cy, radius, Path.Direction.CW)
        canvas.clipPath(clipPath)
        canvas.rotate(-rotationDeg * 0.5f, cx, cy)
        ringPaint.style = Paint.Style.FILL
        ringPaint.shader = SweepGradient(
            cx, cy,
            intArrayOf(
                Color.argb(0, 255, 255, 255),
                Color.argb(72, 120, 230, 255),
                Color.argb(78, 255, 140, 230),
                Color.argb(0, 255, 255, 255),
                Color.argb(65, 255, 235, 130),
                Color.argb(0, 255, 255, 255)
            ),
            null
        )
        canvas.drawCircle(cx, cy, radius, ringPaint)
        ringPaint.shader = null
        canvas.restore()

        // Translucent polycarbonate CD inner hub ring + center hole
        ringPaint.style = Paint.Style.STROKE
        ringPaint.strokeWidth = radius * 0.16f
        ringPaint.color = Color.argb(115, 230, 238, 255)
        canvas.drawCircle(cx, cy, radius * 0.23f, ringPaint)

        ringPaint.style = Paint.Style.FILL
        ringPaint.color = Color.argb(220, 12, 12, 18)
        canvas.drawCircle(cx, cy, radius * 0.14f, ringPaint)

        ringPaint.style = Paint.Style.STROKE
        ringPaint.strokeWidth = 2f
        ringPaint.color = Color.argb(180, 255, 255, 255)
        canvas.drawCircle(cx, cy, radius, ringPaint)
        ringPaint.style = Paint.Style.FILL
    }

    /**
     * Liquid Squircle: Gently rocking rounded squircle artwork with specular glass rim.
     */
    private fun drawGlassSquircle(canvas: Canvas, cx: Float, cy: Float, radius: Float, artwork: Bitmap, palette: PaletteColors, activity: Float, beatEnergy: Float) {
        val tilt = sin(animPhase * 0.7f) * 8f * activity
        val corner = radius * 0.52f
        val half = radius * 0.96f
        dstRect.set(cx - half, cy - half, cx + half, cy + half)

        canvas.save()
        canvas.rotate(tilt, cx, cy)
        clipPath.reset()
        clipPath.addRoundRect(dstRect, corner, corner, Path.Direction.CW)
        canvas.clipPath(clipPath)
        srcRect.set(0, 0, artwork.width, artwork.height)
        canvas.drawBitmap(artwork, srcRect, dstRect, artPaint)

        // Specular bevel highlight
        ringPaint.style = Paint.Style.STROKE
        ringPaint.strokeWidth = (radius * 0.05f).coerceAtLeast(2.5f)
        ringPaint.shader = LinearGradient(
            dstRect.left, dstRect.top, dstRect.right, dstRect.bottom,
            intArrayOf(
                Color.argb(215, 255, 255, 255),
                Color.argb(40, 255, 255, 255),
                Color.argb((130 + beatEnergy * 75).toInt().coerceIn(0, 230), Color.red(palette.primary), Color.green(palette.primary), Color.blue(palette.primary))
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(dstRect, corner, corner, ringPaint)
        ringPaint.shader = null
        ringPaint.style = Paint.Style.FILL
        canvas.restore()
    }

    /**
     * Orbit Pulse: Rotating circular album cover with dual orbiting satellite beads & beat ring.
     */
    private fun drawOrbitPulse(canvas: Canvas, cx: Float, cy: Float, radius: Float, artwork: Bitmap, palette: PaletteColors, activity: Float, beatEnergy: Float) {
        val innerR = radius * 0.84f
        drawRotatedCircularArt(canvas, cx, cy, innerR, artwork)

        val orbitR = radius * (1.06f + beatEnergy * 0.08f * activity)
        ringPaint.style = Paint.Style.STROKE
        ringPaint.strokeWidth = 2f
        ringPaint.color = Color.argb(95, 255, 255, 255)
        canvas.drawCircle(cx, cy, orbitR, ringPaint)

        // Twin orbiting glowing beads
        ringPaint.style = Paint.Style.FILL
        val bead1Angle = animPhase * 1.15f
        val bead2Angle = bead1Angle + PI.toFloat()
        val beadR = (radius * 0.095f).coerceAtLeast(4f)

        ringPaint.color = Color.WHITE
        canvas.drawCircle(cx + orbitR * cos(bead1Angle), cy + orbitR * sin(bead1Angle), beadR, ringPaint)
        ringPaint.color = palette.primary
        canvas.drawCircle(cx + orbitR * cos(bead2Angle), cy + orbitR * sin(bead2Angle), beadR * 0.85f, ringPaint)
    }

    private fun drawRotatedCircularArt(canvas: Canvas, cx: Float, cy: Float, radius: Float, artwork: Bitmap) {
        canvas.save()
        clipPath.reset()
        clipPath.addCircle(cx, cy, radius, Path.Direction.CW)
        canvas.clipPath(clipPath)
        canvas.rotate(rotationDeg, cx, cy)
        srcRect.set(0, 0, artwork.width, artwork.height)
        dstRect.set(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawBitmap(artwork, srcRect, dstRect, artPaint)
        canvas.restore()
    }
}
