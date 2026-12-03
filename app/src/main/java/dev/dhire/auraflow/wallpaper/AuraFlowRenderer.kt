package dev.dhire.auraflow.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import dev.dhire.auraflow.domain.model.LyricPayload
import dev.dhire.auraflow.domain.model.PaletteColors
import dev.dhire.auraflow.domain.model.PlaybackSnapshot
import dev.dhire.auraflow.domain.model.WallpaperSettings
import dev.dhire.auraflow.domain.model.WallpaperStyle
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class AuraFlowRenderer {

    private var cachedSourceArtworkId: Int = 0
    private var cachedBlurIntensityKey: Int = -1
    private var softBlurredArtwork: Bitmap? = null
    private var heavyBlurredArtwork: Bitmap? = null

    private var phaseSeconds = 0f
    private var playActivityFactor = 0f

    private var rippleX = -1f
    private var rippleY = -1f
    private var rippleProgress = 1f

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val srcRect = Rect()
    private val dstRect = RectF()
    private val clipPath = Path()

    private val lyricsRenderer = LockscreenLyricsRenderer()
    private val discRenderer = RotatingDiscRenderer()

    private val agslSession: Any? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AgslShaderEngine.SessionShaders()
        } else null
    }

    fun triggerTouchRipple(normX: Float, normY: Float) {
        rippleX = normX.coerceIn(0f, 1f)
        rippleY = normY.coerceIn(0f, 1f)
        rippleProgress = 0f
    }

    fun render(
        canvas: Canvas,
        width: Int,
        height: Int,
        snapshot: PlaybackSnapshot,
        lyrics: LyricPayload?,
        settings: WallpaperSettings,
        isLockscreen: Boolean,
        dtSeconds: Float
    ): Boolean {
        if (width <= 0 || height <= 0) return false
        val dt = dtSeconds.coerceIn(0.001f, 0.1f)

        val targetActivity = if (snapshot.isPlaying) 1f else 0f
        val transitionRate = 1f - exp(-3.8f * dt)
        playActivityFactor += (targetActivity - playActivityFactor) * transitionRate
        if (abs(targetActivity - playActivityFactor) < 0.005f) {
            playActivityFactor = targetActivity
        }

        if (rippleProgress < 1f) {
            rippleProgress = (rippleProgress + dt * 1.65f).coerceAtMost(1f)
        }

        phaseSeconds += dt * settings.animationSpeed * (0.08f + 0.92f * playActivityFactor)

        ensureBlurBitmaps(snapshot.artwork, settings.pausedBlurIntensity)

        val w = width.toFloat()
        val h = height.toFloat()
        val b = settings.brightness.coerceIn(0.20f, 1.15f)
        val useAgsl = settings.useAgslShaders && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val activeStyle = settings.effectiveStyle(isLockscreen)

        canvas.drawColor(snapshot.palette.background)

        val cm = ColorMatrix(
            floatArrayOf(
                b, 0f, 0f, 0f, 0f,
                0f, b, 0f, 0f, 0f,
                0f, 0f, b, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        bitmapPaint.colorFilter = ColorMatrixColorFilter(cm)

        if (playActivityFactor > 0.01f) {
            when (activeStyle) {
                WallpaperStyle.BLUR -> drawBlurStyle(canvas, w, h, snapshot.palette, playActivityFactor)
                WallpaperStyle.GRADIENT -> drawGradientStyle(canvas, w, h, snapshot.palette, b, playActivityFactor, useAgsl)
                WallpaperStyle.ANIMATING_ARTWORK -> drawAnimatingArtworkStyle(
                    canvas, w, h, snapshot.artwork, snapshot.palette, b, settings.liquidGlassIntensity, playActivityFactor, useAgsl
                )
                WallpaperStyle.CENTER_ARTWORK_BLUR -> drawCenterArtIntoBlurStyle(
                    canvas, w, h, snapshot.artwork, snapshot.palette, b, settings.liquidGlassIntensity, playActivityFactor, useAgsl
                )
            }
        }

        val pausedWeight = 1f - playActivityFactor
        if (pausedWeight > 0.01f) {
            val pausedBmp = heavyBlurredArtwork ?: softBlurredArtwork
            if (pausedBmp != null && !pausedBmp.isRecycled) {
                bitmapPaint.alpha = (pausedWeight * 255).toInt().coerceIn(0, 255)
                drawCenterCrop(canvas, pausedBmp, w, h, 1.06f, 0f, 0f, bitmapPaint)
                bitmapPaint.alpha = 255
            } else {
                drawGradientStyle(canvas, w, h, snapshot.palette, b * 0.85f, pausedWeight, useAgsl)
            }
        }

        bitmapPaint.colorFilter = null

        if (rippleProgress < 1f && rippleX >= 0f) {
            drawTouchRipple(canvas, w, h, snapshot.palette.primary)
        }

        // Toggleable rotating mini album art disc (Plain Circle / Squiggle / Vinyl Record)
        discRenderer.draw(
            canvas = canvas,
            width = w,
            height = h,
            artwork = snapshot.artwork,
            palette = snapshot.palette,
            settings = settings,
            isLockscreen = isLockscreen,
            playActivityFactor = playActivityFactor,
            dtSeconds = dt
        )

        // Clean Metrolist-style floating lockscreen lyrics
        if (isLockscreen && settings.enableLockscreenLyrics) {
            val posMs = snapshot.estimatedPositionMs()
            lyricsRenderer.draw(
                canvas = canvas,
                width = w,
                height = h,
                blurredArt = heavyBlurredArtwork ?: softBlurredArtwork,
                lyrics = lyrics,
                positionMs = posMs,
                settings = settings,
                dtSeconds = dt,
                alphaMultiplier = 0.55f + 0.45f * playActivityFactor
            )
        }

        return snapshot.isPlaying || playActivityFactor > 0.01f || rippleProgress < 1f
    }

    private fun drawBlurStyle(
        canvas: Canvas,
        w: Float,
        h: Float,
        palette: PaletteColors,
        activity: Float
    ) {
        val soft = softBlurredArtwork
        val heavy = heavyBlurredArtwork
        val driftX = sin(phaseSeconds * 0.55f) * w * 0.045f * activity
        val driftY = cos(phaseSeconds * 0.42f) * h * 0.035f * activity
        val zoom = 1.16f + sin(phaseSeconds * 0.35f) * 0.05f * activity

        if (heavy != null && !heavy.isRecycled) {
            bitmapPaint.alpha = 255
            drawCenterCrop(canvas, heavy, w, h, zoom, driftX, driftY, bitmapPaint)
        }
        if (soft != null && !soft.isRecycled) {
            bitmapPaint.alpha = (120 * activity).toInt().coerceIn(0, 150)
            drawCenterCrop(canvas, soft, w, h, zoom + 0.06f, -driftX * 0.7f, -driftY * 0.7f, bitmapPaint)
            bitmapPaint.alpha = 255
        }
        drawAmbientGlowOrb(canvas, w, h, palette.primary, 0.3f, 0.25f, 0.45f, 0.16f * activity)
    }

    private fun drawGradientStyle(
        canvas: Canvas,
        w: Float,
        h: Float,
        palette: PaletteColors,
        brightness: Float,
        activity: Float,
        useAgsl: Boolean
    ) {
        if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val shaders = agslSession as? AgslShaderEngine.SessionShaders
            if (shaders != null && shaders.drawFluidMesh(canvas, w, h, phaseSeconds, activity, brightness, palette)) {
                return
            }
        }

        val t = phaseSeconds * 0.65f
        val x1 = w * (0.25f + 0.22f * sin(t))
        val y1 = h * (0.22f + 0.18f * cos(t * 0.8f))
        val x2 = w * (0.75f + 0.20f * cos(t * 0.9f))
        val y2 = h * (0.78f + 0.16f * sin(t * 0.7f))

        overlayPaint.shader = LinearGradient(
            x1, y1, x2, y2,
            intArrayOf(palette.background, palette.secondary, palette.primary, palette.tertiary),
            floatArrayOf(0f, 0.35f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        overlayPaint.alpha = (255 * brightness.coerceAtMost(1f)).toInt().coerceIn(60, 255)
        canvas.drawRect(0f, 0f, w, h, overlayPaint)
        overlayPaint.shader = null

        drawAmbientGlowOrb(
            canvas, w, h, palette.primary,
            0.5f + 0.32f * sin(t * 0.85f),
            0.35f + 0.24f * cos(t * 0.65f),
            0.62f, 0.42f * activity
        )
        drawAmbientGlowOrb(
            canvas, w, h, palette.tertiary,
            0.5f + 0.30f * cos(t * 0.72f),
            0.68f + 0.22f * sin(t * 0.92f),
            0.58f, 0.36f * activity
        )
    }

    private fun drawAnimatingArtworkStyle(
        canvas: Canvas,
        w: Float,
        h: Float,
        artwork: Bitmap?,
        palette: PaletteColors,
        brightness: Float,
        glassIntensity: Float,
        activity: Float,
        useAgsl: Boolean
    ) {
        val art = artwork ?: softBlurredArtwork ?: return
        if (art.isRecycled) return

        val t = phaseSeconds
        val scale = 1.14f + 0.065f * sin(t * 0.6f) * activity
        val dx = sin(t * 0.48f) * w * 0.055f * activity
        val dy = cos(t * 0.36f) * h * 0.045f * activity

        if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val shaders = agslSession as? AgslShaderEngine.SessionShaders
            val blur = softBlurredArtwork ?: art
            if (shaders != null && shaders.drawLivingArtwork(
                    canvas, w, h, art, blur, t, activity, brightness, glassIntensity, scale, dx, dy
                )
            ) {
                return
            }
        }

        bitmapPaint.alpha = 255
        drawCenterCrop(canvas, art, w, h, scale, dx, dy, bitmapPaint)

        softBlurredArtwork?.let { blur ->
            if (!blur.isRecycled) {
                bitmapPaint.alpha = (85 + 45 * sin(t * 0.5f)).toInt().coerceIn(40, 140)
                drawCenterCrop(canvas, blur, w, h, scale + 0.10f, -dx * 1.1f, -dy * 1.1f, bitmapPaint)
                bitmapPaint.alpha = 255
            }
        }

        drawAmbientGlowOrb(
            canvas, w, h, palette.primary,
            0.22f + 0.56f * (0.5f + 0.5f * sin(t * 0.52f)),
            0.28f + 0.44f * (0.5f + 0.5f * cos(t * 0.41f)),
            0.48f, 0.24f * activity
        )
    }

    private fun drawCenterArtIntoBlurStyle(
        canvas: Canvas,
        w: Float,
        h: Float,
        artwork: Bitmap?,
        palette: PaletteColors,
        brightness: Float,
        glassIntensity: Float,
        activity: Float,
        useAgsl: Boolean
    ) {
        val heavy = heavyBlurredArtwork ?: softBlurredArtwork
        val t = phaseSeconds
        val bgScale = 1.18f + 0.04f * sin(t * 0.4f) * activity
        val bgDx = sin(t * 0.32f) * w * 0.03f * activity
        val bgDy = cos(t * 0.28f) * h * 0.025f * activity

        val art = artwork
        val breathe = 0.5f + 0.5f * sin(t * 0.55f)
        val cardSize = min(w, h) * (0.64f + 0.04f * breathe * activity)
        val cx = w * 0.5f
        val cy = h * 0.41f
        val half = cardSize * 0.5f
        val corner = cardSize * 0.15f
        dstRect.set(cx - half, cy - half, cx + half, cy + half)

        if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            art != null && !art.isRecycled && heavy != null && !heavy.isRecycled
        ) {
            val shaders = agslSession as? AgslShaderEngine.SessionShaders
            if (shaders != null && shaders.drawLiquidGlassCenterCard(
                    canvas, w, h, heavy, art, dstRect, corner, t, activity,
                    glassIntensity, brightness, bgScale, bgDx, bgDy
                )
            ) {
                return
            }
        }

        if (heavy != null && !heavy.isRecycled) {
            bitmapPaint.alpha = 255
            drawCenterCrop(canvas, heavy, w, h, bgScale, bgDx, bgDy, bitmapPaint)
        }

        overlayPaint.shader = RadialGradient(
            w * 0.5f, h * 0.42f, max(w, h) * 0.72f,
            intArrayOf(Color.TRANSPARENT, Color.argb(120, 0, 0, 0)),
            floatArrayOf(0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, overlayPaint)
        overlayPaint.shader = null

        if (art == null || art.isRecycled) return

        drawAmbientGlowOrb(canvas, w, h, palette.primary, 0.5f, 0.41f, 0.48f, 0.34f * activity)

        canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(dstRect, corner, corner, Path.Direction.CW)
        canvas.clipPath(clipPath)

        val dissolveAlpha = (255 * (0.72f + 0.28f * cos(t * 0.45f)) * activity).toInt().coerceIn(0, 255)
        bitmapPaint.alpha = dissolveAlpha
        srcRect.set(0, 0, art.width, art.height)
        canvas.drawBitmap(art, srcRect, dstRect, bitmapPaint)

        softBlurredArtwork?.let { soft ->
            if (!soft.isRecycled) {
                bitmapPaint.alpha = ((255 - dissolveAlpha) * 0.85f).toInt().coerceIn(0, 220)
                srcRect.set(0, 0, soft.width, soft.height)
                canvas.drawBitmap(soft, srcRect, dstRect, bitmapPaint)
            }
        }

        if (glassIntensity > 0.05f) {
            overlayPaint.style = Paint.Style.STROKE
            overlayPaint.strokeWidth = 3f
            overlayPaint.shader = LinearGradient(
                dstRect.left, dstRect.top, dstRect.right, dstRect.bottom,
                intArrayOf(
                    Color.argb((120 * glassIntensity).toInt(), 255, 255, 255),
                    Color.TRANSPARENT,
                    Color.argb((75 * glassIntensity).toInt(), 255, 255, 255)
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(dstRect, corner, corner, overlayPaint)
            overlayPaint.shader = null
            overlayPaint.style = Paint.Style.FILL
        }

        bitmapPaint.alpha = 255
        canvas.restore()
    }

    private fun drawTouchRipple(canvas: Canvas, w: Float, h: Float, accentColor: Int) {
        val cx = w * rippleX
        val cy = h * rippleY
        val maxR = min(w, h) * 0.45f
        val radius = maxR * (0.12f + 0.88f * rippleProgress)
        val alpha = ((1f - rippleProgress) * 95f).toInt().coerceIn(0, 95)

        overlayPaint.shader = RadialGradient(
            cx, cy, radius.coerceAtLeast(1f),
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(alpha, 255, 255, 255),
                Color.argb((alpha * 0.6f).toInt(), Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.65f, 0.86f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, overlayPaint)
        overlayPaint.shader = null
    }

    private fun drawAmbientGlowOrb(
        canvas: Canvas,
        w: Float,
        h: Float,
        color: Int,
        normX: Float,
        normY: Float,
        normRadius: Float,
        alpha: Float
    ) {
        if (alpha <= 0.01f) return
        val cx = w * normX
        val cy = h * normY
        val r = max(w, h) * normRadius
        overlayPaint.shader = RadialGradient(
            cx, cy, r,
            intArrayOf(
                Color.argb((alpha * 255).toInt().coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color)),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, overlayPaint)
        overlayPaint.shader = null
    }

    private fun drawCenterCrop(
        canvas: Canvas,
        bitmap: Bitmap,
        viewW: Float,
        viewH: Float,
        scale: Float,
        dx: Float,
        dy: Float,
        paint: Paint
    ) {
        val bw = bitmap.width.toFloat().coerceAtLeast(1f)
        val bh = bitmap.height.toFloat().coerceAtLeast(1f)
        val baseScale = max(viewW / bw, viewH / bh) * scale
        val drawW = bw * baseScale
        val drawH = bh * baseScale
        val left = (viewW - drawW) * 0.5f + dx
        val top = (viewH - drawH) * 0.5f + dy

        srcRect.set(0, 0, bitmap.width, bitmap.height)
        dstRect.set(left, top, left + drawW, top + drawH)
        canvas.drawBitmap(bitmap, srcRect, dstRect, paint)
    }

    private fun ensureBlurBitmaps(source: Bitmap?, pausedBlurIntensity: Float) {
        if (source == null || source.isRecycled) return
        val id = System.identityHashCode(source)
        val blurKey = (pausedBlurIntensity * 20).toInt()
        if (id == cachedSourceArtworkId && blurKey == cachedBlurIntensityKey) return

        cachedSourceArtworkId = id
        cachedBlurIntensityKey = blurKey
        softBlurredArtwork = FastBlurUtil.createBlurredCopy(source, targetMaxDim = 136, radius = 9)
        val heavyRadius = (12 + pausedBlurIntensity * 16).toInt().coerceIn(10, 28)
        heavyBlurredArtwork = FastBlurUtil.createBlurredCopy(source, targetMaxDim = 104, radius = heavyRadius)
    }
}
