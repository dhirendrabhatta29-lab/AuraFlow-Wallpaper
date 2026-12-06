package dev.dhire.auraflow.wallpaper

import android.content.Context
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
import android.graphics.Typeface
import android.os.Build
import dev.dhire.auraflow.domain.model.CalendarEventInfo
import dev.dhire.auraflow.domain.model.HealthStatsInfo
import dev.dhire.auraflow.domain.model.LockscreenClockStyle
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

class AuraFlowRenderer(context: Context? = null) {

    private var cachedSourceArtworkId: Int = 0
    private var cachedBlurIntensityKey: Int = -1
    private var softBlurredArtwork: Bitmap? = null
    private var heavyBlurredArtwork: Bitmap? = null

    private var phaseSeconds = 0f
    private var playActivityFactor = 0f
    private var rippleX = -1f
    private var rippleY = -1f
    private var rippleProgress = 1f

    // Pre-allocated objects to avoid per-frame GC pressure
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val srcRect = Rect()
    private val dstRect = RectF()
    private val clipPath = Path()
    private val ribbonPath = Path()
    private val brightnessMatrix = ColorMatrix()
    private var lastAppliedBrightness = -1f

    private val lyricsRenderer = LockscreenLyricsRenderer()
    private val discRenderer = RotatingDiscRenderer()
    private val fallbackRenderer = FallbackWallpaperRenderer()
    private val widgetsRenderer = context?.let { LockscreenWidgetsRenderer(it) }

    private val agslSession: Any? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) AgslShaderEngine.SessionShaders() else null
    }

    fun triggerTouchRipple(normX: Float, normY: Float) {
        rippleX = normX.coerceIn(0f, 1f); rippleY = normY.coerceIn(0f, 1f); rippleProgress = 0f
    }

    /**
     * Returns true ONLY when continuous high-FPS animation is genuinely needed
     * (active playback, play/pause blur crossfade, or active touch ripple).
     */
    fun render(
        canvas: Canvas,
        width: Int,
        height: Int,
        snapshot: PlaybackSnapshot,
        lyrics: LyricPayload?,
        settings: WallpaperSettings,
        isLockscreen: Boolean,
        dtSeconds: Float,
        beatEnergy: Float = 0f,
        nextEvent: CalendarEventInfo? = null,
        healthStats: HealthStatsInfo = HealthStatsInfo()
    ): Boolean {
        if (width <= 0 || height <= 0) return false
        val dt = dtSeconds.coerceIn(0.001f, 0.1f)
        val w = width.toFloat(); val h = height.toFloat()
        val b = settings.brightness.coerceIn(0.20f, 1.15f)

        val effectivePlaying = snapshot.isPlaying && !settings.forceCalmBlur
        val targetActivity = if (effectivePlaying) 1f else 0f
        playActivityFactor += (targetActivity - playActivityFactor) * (1f - exp(-3.8f * dt))
        if (abs(targetActivity - playActivityFactor) < 0.005f) playActivityFactor = targetActivity
        if (rippleProgress < 1f) rippleProgress = (rippleProgress + dt * 1.65f).coerceAtMost(1f)
        phaseSeconds += dt * settings.animationSpeed * (0.08f + 0.92f * playActivityFactor)

        // Clear recycled lockHardwareCanvas() buffer with opaque pixels before drawing any layer
        canvas.drawColor(Color.BLACK)

        val useFallback = settings.forceFallbackPreview || snapshot.artwork == null || snapshot.artwork.isRecycled
        if (useFallback) {
            fallbackRenderer.draw(canvas, w, h, settings.fallbackMode, phaseSeconds, b)
            if (isLockscreen) {
                widgetsRenderer?.drawClockOnly(canvas, w, h, snapshot.palette, settings)
                widgetsRenderer?.drawOverlaysOnly(canvas, w, h, snapshot.palette, settings, nextEvent, healthStats)
                if (settings.enableLockscreenLyrics) {
                    lyricsRenderer.draw(canvas, w, h, null, lyrics, snapshot.estimatedPositionMs(), settings, dt, 0.65f + 0.35f * playActivityFactor)
                }
            }
            return effectivePlaying || rippleProgress < 1f
        }

        // Show the first lock-screen frame before creating the reduced blur copies.
        // Blur generation is synchronous and can otherwise delay the clock on a cold
        // wallpaper process. The normal frame loop prepares them immediately after.
        val blurDeferred = isLockscreen && softBlurredArtwork == null
        if (!blurDeferred) ensureBlurBitmaps(snapshot.artwork, settings.pausedBlurIntensity)

        val useAgsl = settings.useAgslShaders && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val activeStyle = settings.effectiveStyle(isLockscreen)
        val beatBoost = (beatEnergy * 0.25f * playActivityFactor).coerceIn(0f, 0.3f)
        val isDepthClock = isLockscreen && settings.lockscreenClockStyle == LockscreenClockStyle.IOS_26_GLASS
        val depthHandledByForegroundCard = isDepthClock && playActivityFactor > 0.01f &&
            (activeStyle == WallpaperStyle.CENTER_ARTWORK_BLUR || activeStyle == WallpaperStyle.EDITORIAL_POSTER)

        canvas.drawColor(snapshot.palette.background)

        val effB = (b + beatBoost * 0.18f).coerceIn(0.20f, 1.25f)
        if (abs(effB - lastAppliedBrightness) > 0.004f) {
            lastAppliedBrightness = effB
            brightnessMatrix.setScale(effB, effB, effB, 1f)
            bitmapPaint.colorFilter = ColorMatrixColorFilter(brightnessMatrix)
        }

        if (playActivityFactor > 0.01f) {
            when (activeStyle) {
                WallpaperStyle.BLUR -> drawBlurStyle(canvas, w, h, snapshot.palette, playActivityFactor, beatEnergy)
                WallpaperStyle.GRADIENT -> drawGradientStyle(canvas, w, h, snapshot.palette, effB, playActivityFactor, useAgsl)
                WallpaperStyle.ANIMATING_ARTWORK -> drawGenerativeLivingArt(canvas, w, h, snapshot.artwork, snapshot.palette, effB, settings, (playActivityFactor + beatBoost).coerceIn(0f, 1.2f), useAgsl)
                WallpaperStyle.CENTER_ARTWORK_BLUR -> drawCenterArtIntoBlurStyle(
                    canvas, w, h, snapshot.artwork, snapshot.palette, effB, settings, playActivityFactor, beatEnergy, useAgsl, drawDepthClockBehind = depthHandledByForegroundCard
                )
                WallpaperStyle.AURORA_RIBBONS -> drawAuroraRibbonsStyle(canvas, w, h, snapshot.palette, effB, playActivityFactor, beatEnergy)
                WallpaperStyle.EDITORIAL_POSTER -> drawEditorialPosterStyle(canvas, w, h, snapshot, settings, playActivityFactor, drawDepthClockBehind = depthHandledByForegroundCard)
                WallpaperStyle.RETRO_CRT -> drawRetroCrtStyle(canvas, w, h, snapshot.artwork, snapshot.palette, playActivityFactor, beatEnergy)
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

        if (rippleProgress < 1f && rippleX >= 0f) drawTouchRipple(canvas, w, h, snapshot.palette.primary)

        if (isLockscreen && !depthHandledByForegroundCard) {
            widgetsRenderer?.drawClockOnly(canvas, w, h, snapshot.palette, settings)
        }

        discRenderer.draw(canvas, w, h, snapshot.artwork, snapshot.palette, settings, isLockscreen, playActivityFactor, beatEnergy, dt)

        if (isLockscreen) {
            widgetsRenderer?.drawOverlaysOnly(canvas, w, h, snapshot.palette, settings, nextEvent, healthStats)
            if (settings.enableLockscreenLyrics) {
                lyricsRenderer.draw(canvas, w, h, heavyBlurredArtwork ?: softBlurredArtwork, lyrics, snapshot.estimatedPositionMs(), settings, dt, 0.55f + 0.45f * playActivityFactor)
            }
        }

        return effectivePlaying || playActivityFactor > 0.01f || rippleProgress < 1f || blurDeferred
    }

    private fun drawCenterArtIntoBlurStyle(
        canvas: Canvas, w: Float, h: Float, artwork: Bitmap?, palette: PaletteColors,
        brightness: Float, settings: WallpaperSettings, activity: Float, beatEnergy: Float,
        useAgsl: Boolean, drawDepthClockBehind: Boolean
    ) {
        val heavy = heavyBlurredArtwork ?: softBlurredArtwork
        val t = phaseSeconds
        val bgScale = 1.18f + 0.04f * sin(t * 0.4f) * activity
        val bgDx = sin(t * 0.32f) * w * 0.03f * activity
        val bgDy = cos(t * 0.28f) * h * 0.025f * activity

        val art = artwork
        val cardSize = min(w, h) * (0.64f + (0.04f * (0.5f + 0.5f * sin(t * 0.55f)) + beatEnergy * 0.03f) * activity)
        val cx = w * 0.5f; val cy = h * 0.48f; val half = cardSize * 0.5f; val corner = cardSize * 0.15f
        dstRect.set(cx - half, cy - half, cx + half, cy + half)

        if (drawDepthClockBehind) {
            if (heavy != null && !heavy.isRecycled) {
                bitmapPaint.alpha = 255
                drawCenterCrop(canvas, heavy, w, h, bgScale, bgDx, bgDy, bitmapPaint)
            }
            widgetsRenderer?.drawClockOnly(canvas, w, h, palette, settings)
            if (art != null && !art.isRecycled) {
                canvas.save()
                clipPath.reset(); clipPath.addRoundRect(dstRect, corner, corner, Path.Direction.CW); canvas.clipPath(clipPath)
                srcRect.set(0, 0, art.width, art.height); canvas.drawBitmap(art, srcRect, dstRect, bitmapPaint)
                canvas.restore()
            }
            return
        }

        if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && art != null && !art.isRecycled && heavy != null && !heavy.isRecycled) {
            val shaders = agslSession as? AgslShaderEngine.SessionShaders
            if (shaders != null && shaders.drawLiquidGlassCenterCard(canvas, w, h, heavy, art, dstRect, corner, t, activity, settings.liquidGlassIntensity, brightness, bgScale, bgDx, bgDy)) return
        }
        if (heavy != null && !heavy.isRecycled) { bitmapPaint.alpha = 255; drawCenterCrop(canvas, heavy, w, h, bgScale, bgDx, bgDy, bitmapPaint) }
        if (art == null || art.isRecycled) return
        canvas.save(); clipPath.reset(); clipPath.addRoundRect(dstRect, corner, corner, Path.Direction.CW); canvas.clipPath(clipPath)
        srcRect.set(0, 0, art.width, art.height); canvas.drawBitmap(art, srcRect, dstRect, bitmapPaint); canvas.restore()
    }

    private fun drawEditorialPosterStyle(canvas: Canvas, w: Float, h: Float, snapshot: PlaybackSnapshot, settings: WallpaperSettings, activity: Float, drawDepthClockBehind: Boolean) {
        val heavy = heavyBlurredArtwork ?: softBlurredArtwork
        if (heavy != null && !heavy.isRecycled) { bitmapPaint.alpha = 185; drawCenterCrop(canvas, heavy, w, h, 1.15f, 0f, 0f, bitmapPaint); bitmapPaint.alpha = 255 }
        canvas.drawColor(Color.argb(120, 8, 8, 14))
        if (drawDepthClockBehind) {
            widgetsRenderer?.drawClockOnly(canvas, w, h, snapshot.palette, settings)
        }
        val art = snapshot.artwork
        val cardW = w * 0.78f; val left = (w - cardW) * 0.5f; val top = h * 0.30f
        dstRect.set(left, top, left + cardW, top + cardW)
        if (art != null && !art.isRecycled) {
            canvas.save(); clipPath.reset(); clipPath.addRoundRect(dstRect, 32f, 32f, Path.Direction.CW); canvas.clipPath(clipPath)
            srcRect.set(0, 0, art.width, art.height); canvas.drawBitmap(art, srcRect, dstRect, bitmapPaint); canvas.restore()
        }
        textPaint.color = Color.argb((235 * activity).toInt().coerceIn(80, 255), 255, 255, 255)
        textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textPaint.textSize = (w * 0.056f).coerceIn(32f, 64f); textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(snapshot.track.title.ifBlank { "AuraFlow" }.take(26), left, dstRect.bottom + textPaint.textSize * 1.45f, textPaint)
        textPaint.color = Color.argb((170 * activity).toInt().coerceIn(60, 190), 230, 235, 248)
        textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        textPaint.textSize = (w * 0.036f).coerceIn(22f, 40f)
        canvas.drawText(snapshot.track.artist.ifBlank { "Now Playing" }.take(34), left, dstRect.bottom + textPaint.textSize * 3.25f, textPaint)
    }

    private fun drawAuroraRibbonsStyle(canvas: Canvas, w: Float, h: Float, palette: PaletteColors, brightness: Float, activity: Float, beatEnergy: Float) {
        overlayPaint.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(Color.rgb(6, 10, 22), palette.background, Color.rgb(8, 12, 24)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, overlayPaint); overlayPaint.shader = null
        val ribbons = intArrayOf(palette.primary, palette.tertiary, palette.secondary)
        for (idx in ribbons.indices) {
            val col = ribbons[idx]
            val t = phaseSeconds * (0.45f + idx * 0.14f); val baseY = h * (0.24f + idx * 0.19f); val ribbonH = h * (0.26f + beatEnergy * 0.08f)
            ribbonPath.reset(); ribbonPath.moveTo(0f, baseY + ribbonH)
            for (s in 0..20) {
                val x = (s / 20f) * w
                ribbonPath.lineTo(x, baseY + sin(x * 0.006f + t + idx * 1.4f) * (58f * activity) + cos(x * 0.011f - t * 0.7f) * (28f * activity))
            }
            ribbonPath.lineTo(w, baseY + ribbonH * 1.4f); ribbonPath.close()
            val alpha = ((125 + beatEnergy * 55) * brightness.coerceAtMost(1f)).toInt().coerceIn(40, 200)
            overlayPaint.shader = LinearGradient(0f, baseY - 60f, 0f, baseY + ribbonH * 1.2f, intArrayOf(Color.argb(alpha, Color.red(col), Color.green(col), Color.blue(col)), Color.TRANSPARENT), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            canvas.drawPath(ribbonPath, overlayPaint); overlayPaint.shader = null
        }
    }

    private fun drawRetroCrtStyle(canvas: Canvas, w: Float, h: Float, artwork: Bitmap?, palette: PaletteColors, activity: Float, beatEnergy: Float) {
        val art = artwork ?: softBlurredArtwork ?: return
        if (art.isRecycled) return
        bitmapPaint.alpha = 235
        drawCenterCrop(canvas, art, w, h, 1.10f + beatEnergy * 0.03f, sin(phaseSeconds * 0.35f) * w * 0.025f * activity, cos(phaseSeconds * 0.28f) * h * 0.02f * activity, bitmapPaint)
        overlayPaint.color = Color.argb(46, 0, 0, 0); overlayPaint.strokeWidth = 2.2f
        var y = 0f; while (y < h) { canvas.drawLine(0f, y, w, y, overlayPaint); y += 7f }
        overlayPaint.shader = RadialGradient(w * 0.5f, h * 0.5f, max(w, h) * 0.68f, intArrayOf(Color.argb((28 + beatEnergy * 25).toInt(), Color.red(palette.primary), Color.green(palette.primary), Color.blue(palette.primary)), Color.argb(165, 4, 4, 8)), floatArrayOf(0.45f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, overlayPaint); overlayPaint.shader = null
    }

    private fun drawBlurStyle(canvas: Canvas, w: Float, h: Float, palette: PaletteColors, activity: Float, beatEnergy: Float) {
        val soft = softBlurredArtwork; val heavy = heavyBlurredArtwork
        val driftX = sin(phaseSeconds * 0.55f) * w * 0.045f * activity; val driftY = cos(phaseSeconds * 0.42f) * h * 0.035f * activity
        val zoom = 1.16f + (sin(phaseSeconds * 0.35f) * 0.05f + beatEnergy * 0.035f) * activity
        if (heavy != null && !heavy.isRecycled) { bitmapPaint.alpha = 255; drawCenterCrop(canvas, heavy, w, h, zoom, driftX, driftY, bitmapPaint) }
        if (soft != null && !soft.isRecycled) { bitmapPaint.alpha = (120 * activity).toInt().coerceIn(0, 150); drawCenterCrop(canvas, soft, w, h, zoom + 0.06f, -driftX * 0.7f, -driftY * 0.7f, bitmapPaint); bitmapPaint.alpha = 255 }
        drawAmbientGlowOrb(canvas, w, h, palette.primary, 0.3f, 0.25f, 0.45f, (0.16f + beatEnergy * 0.14f) * activity)
    }

    private fun drawGradientStyle(canvas: Canvas, w: Float, h: Float, palette: PaletteColors, brightness: Float, activity: Float, useAgsl: Boolean) {
        if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val shaders = agslSession as? AgslShaderEngine.SessionShaders
            if (shaders != null && shaders.drawFluidMesh(canvas, w, h, phaseSeconds, activity, brightness, palette)) return
        }
        val t = phaseSeconds * 0.65f
        overlayPaint.shader = LinearGradient(w * (0.25f + 0.22f * sin(t)), h * (0.22f + 0.18f * cos(t * 0.8f)), w * (0.75f + 0.20f * cos(t * 0.9f)), h * (0.78f + 0.16f * sin(t * 0.7f)), intArrayOf(palette.background, palette.secondary, palette.primary, palette.tertiary), floatArrayOf(0f, 0.35f, 0.72f, 1f), Shader.TileMode.CLAMP)
        overlayPaint.alpha = (255 * brightness.coerceAtMost(1f)).toInt().coerceIn(60, 255)
        canvas.drawRect(0f, 0f, w, h, overlayPaint); overlayPaint.shader = null
    }

    private fun drawGenerativeLivingArt(canvas: Canvas, w: Float, h: Float, artwork: Bitmap?, palette: PaletteColors, brightness: Float, settings: WallpaperSettings, activity: Float, useAgsl: Boolean) {
        val art = artwork ?: softBlurredArtwork; val blur = softBlurredArtwork ?: art
        if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && art != null && !art.isRecycled && blur != null && !blur.isRecycled) {
            val shaders = agslSession as? AgslShaderEngine.SessionShaders
            if (shaders != null && shaders.drawLivingArtMode(canvas, w, h, art, blur, palette, settings.livingArtMode, settings.livingArtDensity, phaseSeconds, activity, brightness)) return
        }
        LivingArtCanvasFallback.draw(canvas, w, h, art, blur, palette, settings.livingArtMode, settings.livingArtDensity, phaseSeconds, activity, brightness)
    }

    private fun drawTouchRipple(canvas: Canvas, w: Float, h: Float, accentColor: Int) {
        val cx = w * rippleX; val cy = h * rippleY; val radius = min(w, h) * 0.45f * (0.12f + 0.88f * rippleProgress)
        val alpha = ((1f - rippleProgress) * 95f).toInt().coerceIn(0, 95)
        overlayPaint.shader = RadialGradient(cx, cy, radius.coerceAtLeast(1f), intArrayOf(Color.TRANSPARENT, Color.argb(alpha, 255, 255, 255), Color.argb((alpha * 0.6f).toInt(), Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)), Color.TRANSPARENT), floatArrayOf(0f, 0.65f, 0.86f, 1f), Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, radius, overlayPaint); overlayPaint.shader = null
    }

    private fun drawAmbientGlowOrb(canvas: Canvas, w: Float, h: Float, color: Int, normX: Float, normY: Float, normRadius: Float, alpha: Float) {
        if (alpha <= 0.01f) return
        val cx = w * normX; val cy = h * normY; val r = max(w, h) * normRadius
        overlayPaint.shader = RadialGradient(cx, cy, r, intArrayOf(Color.argb((alpha * 255).toInt().coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color)), Color.TRANSPARENT), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r, overlayPaint); overlayPaint.shader = null
    }

    private fun drawCenterCrop(canvas: Canvas, bitmap: Bitmap, viewW: Float, viewH: Float, scale: Float, dx: Float, dy: Float, paint: Paint) {
        val bw = bitmap.width.toFloat().coerceAtLeast(1f); val bh = bitmap.height.toFloat().coerceAtLeast(1f)
        val baseScale = max(viewW / bw, viewH / bh) * scale
        val drawW = bw * baseScale; val drawH = bh * baseScale
        srcRect.set(0, 0, bitmap.width, bitmap.height)
        dstRect.set((viewW - drawW) * 0.5f + dx, (viewH - drawH) * 0.5f + dy, (viewW + drawW) * 0.5f + dx, (viewH + drawH) * 0.5f + dy)
        canvas.drawBitmap(bitmap, srcRect, dstRect, paint)
    }

    private fun ensureBlurBitmaps(source: Bitmap?, pausedBlurIntensity: Float) {
        if (source == null || source.isRecycled) return
        val id = System.identityHashCode(source); val blurKey = (pausedBlurIntensity * 20).toInt()
        if (id == cachedSourceArtworkId && blurKey == cachedBlurIntensityKey) return
        cachedSourceArtworkId = id; cachedBlurIntensityKey = blurKey
        softBlurredArtwork = FastBlurUtil.createBlurredCopy(source, targetMaxDim = 136, radius = 9)
        heavyBlurredArtwork = FastBlurUtil.createBlurredCopy(source, targetMaxDim = 104, radius = (12 + pausedBlurIntensity * 16).toInt().coerceIn(10, 28))
    }
}
