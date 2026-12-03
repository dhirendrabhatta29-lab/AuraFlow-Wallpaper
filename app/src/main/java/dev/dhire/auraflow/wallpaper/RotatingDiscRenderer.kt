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
import dev.dhire.auraflow.domain.model.DiscCorner
import dev.dhire.auraflow.domain.model.DiscStyle
import dev.dhire.auraflow.domain.model.PaletteColors
import dev.dhire.auraflow.domain.model.WallpaperSettings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Renders a small, sleek, toggleable rotating album artwork disc on the wallpaper
 * in 3 expressive styles: Plain Circle, Squiggle Ring, and Vinyl Record Player.
 */
class RotatingDiscRenderer {

    private var rotationDeg = 0f
    private var squigglePhase = 0f

    private val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val srcRect = Rect()
    private val dstRect = RectF()
    private val clipPath = Path()
    private val squigglePath = Path()

    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        artwork: Bitmap?,
        palette: PaletteColors,
        settings: WallpaperSettings,
        isLockscreen: Boolean,
        playActivityFactor: Float,
        dtSeconds: Float
    ) {
        if (!settings.enableRotatingDisc) return
        val showHere = if (isLockscreen) settings.discShowOnLockscreen else settings.discShowOnHome
        if (!showHere || artwork == null || artwork.isRecycled) return

        // Smooth angular velocity: ~26 deg/sec while playing, gracefully coasts to stop on pause
        val speedScale = settings.animationSpeed.coerceIn(0.3f, 1.6f)
        rotationDeg = (rotationDeg + dtSeconds * 26f * speedScale * playActivityFactor) % 360f
        squigglePhase = (squigglePhase + dtSeconds * 2.4f * speedScale * (0.15f + 0.85f * playActivityFactor)) % (2f * PI.toFloat())

        val minDim = min(width, height)
        val radius = (minDim * 0.088f * settings.discSizeScale.coerceIn(0.7f, 1.4f))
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

        // Soft ambient drop shadow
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
            DiscStyle.SQUIGGLE_RING -> drawSquiggleRing(canvas, cx, cy, radius, artwork, palette, playActivityFactor)
            DiscStyle.VINYL_RECORD -> drawVinylRecord(canvas, cx, cy, radius, artwork, palette, playActivityFactor)
        }
    }

    private fun drawPlainCircle(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        artwork: Bitmap,
        palette: PaletteColors
    ) {
        drawRotatedCircularArt(canvas, cx, cy, radius, artwork)

        // Clean crisp glass rim
        ringPaint.style = Paint.Style.STROKE
        ringPaint.strokeWidth = (radius * 0.045f).coerceAtLeast(2f)
        ringPaint.shader = LinearGradient(
            cx - radius, cy - radius, cx + radius, cy + radius,
            intArrayOf(
                Color.argb(150, 255, 255, 255),
                Color.argb(65, Color.red(palette.primary), Color.green(palette.primary), Color.blue(palette.primary)),
                Color.argb(110, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, ringPaint)
        ringPaint.shader = null
        ringPaint.style = Paint.Style.FILL
    }

    private fun drawSquiggleRing(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        artwork: Bitmap,
        palette: PaletteColors,
        activity: Float
    ) {
        val artRadius = radius * 0.86f
        drawRotatedCircularArt(canvas, cx, cy, artRadius, artwork)

        // Material 3 Expressive animated wavy squiggle ring orbiting the artwork
        val waves = 12
        val baseR = radius * 1.02f
        val amp = radius * (0.045f + 0.055f * activity)
        val steps = 96

        squigglePath.reset()
        for (i in 0..steps) {
            val theta = (i.toFloat() / steps.toFloat()) * (2f * PI.toFloat())
            val r = baseR + amp * sin(waves * theta + squigglePhase)
            val px = cx + r * cos(theta)
            val py = cy + r * sin(theta)
            if (i == 0) squigglePath.moveTo(px, py) else squigglePath.lineTo(px, py)
        }
        squigglePath.close()

        ringPaint.style = Paint.Style.STROKE
        ringPaint.strokeWidth = (radius * 0.055f).coerceAtLeast(3f)
        ringPaint.strokeCap = Paint.Cap.ROUND
        ringPaint.shader = LinearGradient(
            cx - radius, cy - radius, cx + radius, cy + radius,
            intArrayOf(
                Color.argb(230, 255, 255, 255),
                Color.argb(235, Color.red(palette.primary), Color.green(palette.primary), Color.blue(palette.primary)),
                Color.argb(220, Color.red(palette.tertiary), Color.green(palette.tertiary), Color.blue(palette.tertiary))
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(squigglePath, ringPaint)
        ringPaint.shader = null
        ringPaint.style = Paint.Style.FILL
    }

    private fun drawVinylRecord(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        artwork: Bitmap,
        palette: PaletteColors,
        activity: Float
    ) {
        val vinylRadius = radius * 1.08f

        // 1. Dark satin vinyl platter
        ringPaint.style = Paint.Style.FILL
        ringPaint.shader = RadialGradient(
            cx, cy, vinylRadius,
            intArrayOf(
                Color.rgb(22, 22, 26),
                Color.rgb(14, 14, 18),
                Color.rgb(30, 30, 36),
                Color.rgb(12, 12, 16)
            ),
            floatArrayOf(0f, 0.62f, 0.84f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, vinylRadius, ringPaint)
        ringPaint.shader = null

        // 2. Subtle concentric vinyl grooves
        ringPaint.style = Paint.Style.STROKE
        ringPaint.strokeWidth = 1.2f
        ringPaint.color = Color.argb(42, 255, 255, 255)
        canvas.drawCircle(cx, cy, vinylRadius * 0.90f, ringPaint)
        canvas.drawCircle(cx, cy, vinylRadius * 0.81f, ringPaint)
        canvas.drawCircle(cx, cy, vinylRadius * 0.72f, ringPaint)

        // 3. Soft diagonal vinyl light reflection (stationary sheen as disc spins underneath)
        ringPaint.style = Paint.Style.FILL
        ringPaint.shader = LinearGradient(
            cx - vinylRadius, cy - vinylRadius, cx + vinylRadius, cy + vinylRadius,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(45, 255, 255, 255),
                Color.TRANSPARENT,
                Color.argb(32, 255, 255, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.28f, 0.5f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, vinylRadius, ringPaint)
        ringPaint.shader = null

        // 4. Rotating center album artwork label
        val labelRadius = vinylRadius * 0.58f
        drawRotatedCircularArt(canvas, cx, cy, labelRadius, artwork)

        // 5. Center spindle ring & hole
        ringPaint.style = Paint.Style.FILL
        ringPaint.color = Color.argb(235, 16, 16, 20)
        canvas.drawCircle(cx, cy, vinylRadius * 0.11f, ringPaint)
        ringPaint.style = Paint.Style.STROKE
        ringPaint.strokeWidth = 2f
        ringPaint.color = Color.argb(150, 255, 255, 255)
        canvas.drawCircle(cx, cy, vinylRadius * 0.11f, ringPaint)

        // 6. Outer metallic rim
        ringPaint.strokeWidth = 2.2f
        ringPaint.color = Color.argb(75, Color.red(palette.primary), Color.green(palette.primary), Color.blue(palette.primary))
        canvas.drawCircle(cx, cy, vinylRadius, ringPaint)

        // 7. Minimal sleek tonearm that gently engages when playing and swings out on pause
        val pivotX = cx + vinylRadius * 0.92f
        val pivotY = cy - vinylRadius * 0.82f
        val armAngle = 22f + 16f * activity // swings inward onto record when playing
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

    private fun drawRotatedCircularArt(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        artwork: Bitmap
    ) {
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
