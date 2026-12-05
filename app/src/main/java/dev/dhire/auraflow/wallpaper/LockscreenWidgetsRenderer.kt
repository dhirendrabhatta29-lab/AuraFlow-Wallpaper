package dev.dhire.auraflow.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import dev.dhire.auraflow.domain.model.CalendarEventInfo
import dev.dhire.auraflow.domain.model.CalendarWidgetStyle
import dev.dhire.auraflow.domain.model.DateCalendarMode
import dev.dhire.auraflow.domain.model.HealthStatsInfo
import dev.dhire.auraflow.domain.model.LockscreenClockStyle
import dev.dhire.auraflow.domain.model.PaletteColors
import dev.dhire.auraflow.domain.model.WallpaperSettings
import dev.dhire.auraflow.media.BikramSambatCalendar
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class LockscreenWidgetsRenderer(private val context: Context) {

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val staticTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val dialPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val srcRect = Rect()
    private val dstRect = RectF()

    private val gregorianFmt = SimpleDateFormat("EEE, d MMM", Locale.getDefault())
    private val shortGregFmt = SimpleDateFormat("d MMM", Locale.getDefault())
    private val eventTimeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
    private var cachedDateKey: String = ""
    private var cachedDateText: String = ""

    private val xos3Digits: Map<Char, Bitmap> by lazy {
        val map = mutableMapOf<Char, Bitmap>()
        for (d in '0'..'9') {
            runCatching {
                context.assets.open("kwgt_xos3/$d.png").use { stream ->
                    BitmapFactory.decodeStream(stream)?.let { map[d] = it }
                }
            }
        }
        map
    }

    fun drawClockOnly(
        canvas: Canvas,
        width: Float,
        height: Float,
        palette: PaletteColors,
        settings: WallpaperSettings
    ) {
        if (settings.lockscreenClockStyle == LockscreenClockStyle.NONE) return
        val cal = Calendar.getInstance()
        val scale = settings.clockScale.coerceIn(0.65f, 1.45f)
        val cx = width * settings.clockAnchorX.coerceIn(0.18f, 0.82f)
        val cy = height * settings.clockAnchorY.coerceIn(0.12f, 0.82f)
        val minDim = min(width, height)

        when (settings.lockscreenClockStyle) {
            LockscreenClockStyle.IOS_26_GLASS -> drawIos26TallClock(canvas, cx, cy, minDim, scale, cal, settings, glassMode = true)
            LockscreenClockStyle.IOS_26_TALL -> drawIos26TallClock(canvas, cx, cy, minDim, scale, cal, settings, glassMode = false)
            LockscreenClockStyle.IOS_DEVANAGARI -> drawDevanagariClock(canvas, cx, cy, minDim, scale, cal, palette, settings)
            LockscreenClockStyle.IOS_RAILS -> drawIosRailsClock(canvas, cx, cy, minDim, scale, cal, settings)
            LockscreenClockStyle.COLOROS_BOLD -> drawColorOsBold(canvas, cx, cy, minDim, scale, cal, palette, settings)
            LockscreenClockStyle.PIXEL_STACKED -> drawPixelStacked(canvas, cx, cy, minDim, scale, cal, settings)
            LockscreenClockStyle.PIXEL_PILL -> drawPixelMinimal(canvas, cx, cy, minDim, scale, cal, settings)
            LockscreenClockStyle.KWGT_XOS3 -> drawKwgtXos3Clock(canvas, cx, cy, minDim, scale, cal, settings)
            LockscreenClockStyle.WORD_CLOCK -> drawWordClock(canvas, cx, cy, minDim, scale, cal, settings)
            LockscreenClockStyle.BUBBLE_POP -> drawBubblePop(canvas, cx, cy, minDim, scale, cal, palette, settings)
            LockscreenClockStyle.BINARY_MATRIX -> drawBinaryMatrix(canvas, cx, cy, minDim, scale, cal, palette, settings)
            LockscreenClockStyle.NEON_OUTLINE -> drawNeonOutline(canvas, cx, cy, minDim, scale, cal, palette, settings)
            LockscreenClockStyle.VERTICAL_SPLIT -> drawVerticalSplit(canvas, cx, cy, minDim, scale, cal, palette, settings)
            LockscreenClockStyle.RETRO_FLIP -> drawRetroFlip(canvas, cx, cy, minDim, scale, cal, settings)
            LockscreenClockStyle.DOT_MATRIX -> drawDotMatrix(canvas, cx, cy, minDim, scale, cal, palette, settings)
            LockscreenClockStyle.GLASS_CAPSULE -> drawGlassCapsule(canvas, cx, cy, minDim, scale, cal, palette, settings)
            LockscreenClockStyle.EDITORIAL_SERIF -> drawEditorialSerif(canvas, cx, cy, minDim, scale, cal, settings)
            LockscreenClockStyle.NOTHING_ANALOG -> drawNothingAnalog(canvas, cx, cy, minDim, scale, cal, palette, settings)
            LockscreenClockStyle.ENDURANCE_RING -> drawEnduranceDial(canvas, cx, cy, minDim, scale, cal, palette, settings)
            LockscreenClockStyle.FIELD_WATCH -> drawFieldWatch(canvas, cx, cy, minDim, scale, cal, palette, settings)
            LockscreenClockStyle.SWISS_RAIL -> drawSwissRail(canvas, cx, cy, minDim, scale, cal, settings)
            LockscreenClockStyle.ORBIT_SOLAR -> drawOrbitSolar(canvas, cx, cy, minDim, scale, cal, palette, settings)
            LockscreenClockStyle.NONE -> Unit
        }
    }

    fun drawOverlaysOnly(
        canvas: Canvas,
        width: Float,
        height: Float,
        palette: PaletteColors,
        settings: WallpaperSettings,
        nextEvent: CalendarEventInfo?,
        stats: HealthStatsInfo
    ) {
        val minDim = min(width, height)
        if (settings.enableCalendarWidget) {
            val ex = width * settings.calendarAnchorX.coerceIn(0.18f, 0.82f)
            val ey = height * settings.calendarAnchorY.coerceIn(0.14f, 0.88f)
            drawCalendarWidget(canvas, ex, ey, width, minDim, nextEvent, settings, palette)
        }
        if (settings.enableWatchStats) {
            val sx = width * settings.statsAnchorX.coerceIn(0.18f, 0.82f)
            val sy = height * settings.statsAnchorY.coerceIn(0.14f, 0.88f)
            drawStatsPill(canvas, sx, sy, minDim, stats, palette)
        }
    }

    // -----------------------------------------------------------------------
    // 1. iOS 26 Glass & iOS 26 Tall (Matches attached screenshots: ultra-tall
    //    condensed numerals like "7:18" / "6:07", translucent glass sheen + thin specular rim!)
    // -----------------------------------------------------------------------
    private fun drawIos26TallClock(
        canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float,
        cal: Calendar, settings: WallpaperSettings, glassMode: Boolean
    ) {
        val h12 = cal.get(Calendar.HOUR).let { if (it == 0) 12 else it }
        val minStr = String.format(Locale.getDefault(), "%02d", cal.get(Calendar.MINUTE))
        val hrStr = h12.toString() // No leading zero, matching iOS "7:18" / "6:07"

        // Ultra-tall condensed proportions (~2.15x vertical stretch)
        val baseSz = minDim * 0.275f * scale
        val sx = 0.56f
        val sy = 1.82f

        textPaint.typeface = Typeface.create("sans-serif-condensed-light", Typeface.NORMAL)
        textPaint.textSize = baseSz
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.letterSpacing = -0.04f

        val hrW = textPaint.measureText(hrStr) * sx
        val minW = textPaint.measureText(minStr) * sx
        val colonW = baseSz * 0.24f * sx
        val totalW = hrW + colonW + minW
        val leftX = cx - totalW * 0.5f
        val hrCenterX = leftX + hrW * 0.5f
        val colonX = leftX + hrW + colonW * 0.5f
        val minCenterX = leftX + hrW + colonW + minW * 0.5f
        val visualH = baseSz * 0.72f * sy

        // Draw stretched hour and minute digits
        fun drawTallText(str: String, targetX: Float) {
            canvas.save()
            canvas.translate(targetX, cy)
            canvas.scale(sx, sy)
            val baseline = baseSz * 0.35f
            if (glassMode) {
                // Translucent frosted liquid-glass fill (bright top sheen, glassy mid, luminous bottom)
                textPaint.style = Paint.Style.FILL
                textPaint.shader = LinearGradient(
                    0f, -baseSz * 0.45f, 0f, baseSz * 0.42f,
                    intArrayOf(
                        Color.argb(175, 255, 255, 255),
                        Color.argb(95, 232, 240, 255),
                        Color.argb(145, 255, 255, 255)
                    ),
                    floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP
                )
                canvas.drawText(str, 0f, baseline, textPaint)
                textPaint.shader = null

                // Crisp thin specular liquid-glass border
                textPaint.style = Paint.Style.STROKE
                textPaint.strokeWidth = 2.6f
                textPaint.shader = LinearGradient(
                    0f, -baseSz * 0.45f, 0f, baseSz * 0.42f,
                    intArrayOf(Color.argb(210, 255, 255, 255), Color.argb(75, 255, 255, 255), Color.argb(185, 255, 255, 255)),
                    floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
                )
                canvas.drawText(str, 0f, baseline, textPaint)
                textPaint.shader = null
                textPaint.style = Paint.Style.FILL
            } else {
                // Crisp solid white-to-soft-sky-white fade (matching 7:18 screenshot)
                textPaint.style = Paint.Style.FILL
                textPaint.shader = LinearGradient(
                    0f, -baseSz * 0.45f, 0f, baseSz * 0.42f,
                    intArrayOf(Color.argb(230, 240, 248, 255), Color.argb(248, 255, 255, 255)),
                    floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
                )
                textPaint.setShadowLayer(12f, 0f, 3f, Color.argb(55, 0, 0, 0))
                canvas.drawText(str, 0f, baseline, textPaint)
                textPaint.shader = null
                textPaint.clearShadowLayer()
            }
            canvas.restore()
        }

        drawTallText(hrStr, hrCenterX)
        drawTallText(minStr, minCenterX)

        // Draw crisp circular (un-stretched!) colon dots in the center
        val dotR = (minDim * 0.017f * scale).coerceAtLeast(5f)
        val dotOffsetY = visualH * 0.21f
        dialPaint.style = Paint.Style.FILL
        dialPaint.color = if (glassMode) Color.argb(145, 255, 255, 255) else Color.argb(235, 255, 255, 255)
        canvas.drawCircle(colonX, cy - dotOffsetY, dotR, dialPaint)
        canvas.drawCircle(colonX, cy + dotOffsetY, dotR, dialPaint)
        if (glassMode) {
            dialPaint.style = Paint.Style.STROKE; dialPaint.strokeWidth = 1.8f; dialPaint.color = Color.argb(190, 255, 255, 255)
            canvas.drawCircle(colonX, cy - dotOffsetY, dotR, dialPaint)
            canvas.drawCircle(colonX, cy + dotOffsetY, dotR, dialPaint)
            dialPaint.style = Paint.Style.FILL
        }

        textPaint.letterSpacing = 0f

        if (settings.showClockDate) {
            drawDateLine(canvas, cx, cy - visualH * 0.58f - minDim * 0.02f, minDim * 0.036f * scale, cal, settings)
        }
    }

    // -----------------------------------------------------------------------
    // 2. iOS Devanagari Clock ("२०:५२" matching attached screenshot!)
    // -----------------------------------------------------------------------
    private fun drawDevanagariClock(
        canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float,
        cal: Calendar, palette: PaletteColors, settings: WallpaperSettings
    ) {
        val raw = String.format(Locale.getDefault(), "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        val npTime = BikramSambatCalendar.toDevanagariString(raw)
        val sz = minDim * 0.195f * scale

        textPaint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textPaint.textSize = sz
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.argb(245, 250, 252, 230)
        textPaint.setShadowLayer(16f, 0f, 4f, Color.argb(95, 0, 0, 0))
        canvas.drawText(npTime, cx, cy + sz * 0.34f, textPaint)
        textPaint.clearShadowLayer()

        if (settings.showClockDate) {
            drawDateLine(canvas, cx, cy - sz * 0.62f, minDim * 0.036f * scale, cal, settings)
        }
    }

    // -----------------------------------------------------------------------
    // 3. iOS Rails Clock ("10:52" hollow double-stroke geometric numerals)
    // -----------------------------------------------------------------------
    private fun drawIosRailsClock(
        canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float,
        cal: Calendar, settings: WallpaperSettings
    ) {
        val timeStr = String.format(Locale.getDefault(), "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        val sz = minDim * 0.185f * scale
        textPaint.typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
        textPaint.textSize = sz
        textPaint.textAlign = Paint.Align.CENTER

        // Outer wide stroke + inner thin cutout illusion
        textPaint.style = Paint.Style.STROKE
        textPaint.strokeWidth = (sz * 0.048f).coerceAtLeast(5f)
        textPaint.color = Color.argb(235, 252, 244, 232)
        canvas.drawText(timeStr, cx, cy + sz * 0.34f, textPaint)

        textPaint.strokeWidth = (sz * 0.018f).coerceAtLeast(2f)
        textPaint.color = Color.argb(210, 14, 16, 24)
        canvas.drawText(timeStr, cx, cy + sz * 0.34f, textPaint)

        textPaint.style = Paint.Style.FILL

        if (settings.showClockDate) {
            drawDateLine(canvas, cx, cy - sz * 0.65f, minDim * 0.036f * scale, cal, settings)
        }
    }

    // -----------------------------------------------------------------------
    // Remaining Clocks
    // -----------------------------------------------------------------------
    private fun drawColorOsBold(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, palette: PaletteColors, settings: WallpaperSettings) {
        val hr = String.format(Locale.getDefault(), "%02d", cal.get(Calendar.HOUR_OF_DAY))
        val mn = String.format(Locale.getDefault(), "%02d", cal.get(Calendar.MINUTE))
        val sz = minDim * 0.21f * scale
        textPaint.typeface = Typeface.create("sans-serif", Typeface.BOLD); textPaint.textSize = sz; textPaint.textAlign = Paint.Align.CENTER
        textPaint.setShadowLayer(16f, 0f, 4f, Color.argb(95, 0, 0, 0))
        textPaint.color = Color.parseColor("#FF453A"); canvas.drawText(hr, cx, cy - sz * 0.06f, textPaint)
        textPaint.color = Color.WHITE; canvas.drawText(mn, cx, cy + sz * 0.78f, textPaint)
        textPaint.clearShadowLayer()
        if (settings.showClockDate) drawDateLine(canvas, cx, cy - sz * 0.92f, minDim * 0.036f * scale, cal, settings)
    }

    private fun drawWordClock(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, settings: WallpaperSettings) {
        val hours = arrayOf("TWELVE", "ONE", "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN", "EIGHT", "NINE", "TEN", "ELEVEN")
        val ones = arrayOf("", "ONE", "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN", "EIGHT", "NINE", "TEN", "ELEVEN", "TWELVE", "THIRTEEN", "FOURTEEN", "FIFTEEN", "SIXTEEN", "SEVENTEEN", "EIGHTEEN", "NINETEEN")
        val tens = arrayOf("", "", "TWENTY", "THIRTY", "FORTY", "FIFTY")
        val hWord = hours[cal.get(Calendar.HOUR) % 12]; val m = cal.get(Calendar.MINUTE)
        val lines = when {
            m == 0 -> listOf(hWord, "O'CLOCK"); m < 10 -> listOf(hWord, "OH ${ones[m]}")
            m < 20 -> listOf(hWord, ones[m]); m % 10 == 0 -> listOf(hWord, tens[m / 10])
            else -> listOf(hWord, tens[m / 10], ones[m % 10])
        }
        val sz = minDim * 0.095f * scale
        textPaint.typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD); textPaint.textSize = sz; textPaint.textAlign = Paint.Align.CENTER
        textPaint.setShadowLayer(12f, 0f, 3f, Color.argb(100, 0, 0, 0))
        val startY = cy - (lines.size - 1) * sz * 0.52f
        lines.forEachIndexed { idx, w -> textPaint.color = if (idx == 0) Color.WHITE else Color.argb(210, 230, 235, 255); canvas.drawText(w, cx, startY + idx * sz * 1.06f, textPaint) }
        textPaint.clearShadowLayer()
        if (settings.showClockDate) drawDateLine(canvas, cx, startY - sz * 1.05f, minDim * 0.034f * scale, cal, settings)
    }

    private fun drawBubblePop(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, palette: PaletteColors, settings: WallpaperSettings) {
        val digits = String.format(Locale.getDefault(), "%02d%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        val r = minDim * 0.088f * scale
        val offsets = arrayOf(Pair(-1.62f, -0.15f), Pair(-0.54f, 0.15f), Pair(0.54f, -0.15f), Pair(1.62f, 0.15f))
        textPaint.typeface = Typeface.create("sans-serif", Typeface.BOLD); textPaint.textSize = r * 1.15f; textPaint.textAlign = Paint.Align.CENTER
        for (i in 0 until 4) {
            val bx = cx + offsets[i].first * r * 1.12f; val by = cy + offsets[i].second * r
            dialPaint.style = Paint.Style.FILL
            dialPaint.shader = RadialGradient(bx - r * 0.3f, by - r * 0.3f, r * 1.3f, intArrayOf(Color.argb(190, 255, 255, 255), Color.argb(115, Color.red(palette.primary), Color.green(palette.primary), Color.blue(palette.primary)), Color.argb(165, 255, 255, 255)), floatArrayOf(0f, 0.65f, 1f), Shader.TileMode.CLAMP)
            canvas.drawCircle(bx, by, r, dialPaint); dialPaint.shader = null
            dialPaint.style = Paint.Style.STROKE; dialPaint.strokeWidth = 2.2f; dialPaint.color = Color.argb(165, 255, 255, 255); canvas.drawCircle(bx, by, r, dialPaint)
            textPaint.color = Color.WHITE; canvas.drawText(digits[i].toString(), bx, by + r * 0.40f, textPaint)
        }
        if (settings.showClockDate) drawDateLine(canvas, cx, cy - r * 1.55f, minDim * 0.034f * scale, cal, settings)
    }

    private fun drawBinaryMatrix(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, palette: PaletteColors, settings: WallpaperSettings) {
        val h = cal.get(Calendar.HOUR_OF_DAY); val m = cal.get(Calendar.MINUTE)
        val cols = intArrayOf(h / 10, h % 10, m / 10, m % 10)
        val step = minDim * 0.072f * scale; val dotR = step * 0.32f; val startX = cx - step * 1.5f; val startY = cy - step * 1.5f
        dialPaint.style = Paint.Style.FILL
        for (c in 0 until 4) {
            val v = cols[c]
            for (bit in 0 until 4) {
                val isOn = ((v shr (3 - bit)) and 1) == 1
                val px = startX + c * step + (if (c >= 2) step * 0.25f else 0f); val py = startY + bit * step
                dialPaint.color = if (isOn) Color.WHITE else Color.argb(55, 255, 255, 255)
                if (isOn) dialPaint.setShadowLayer(12f, 0f, 0f, palette.primary) else dialPaint.clearShadowLayer()
                canvas.drawCircle(px, py, dotR, dialPaint)
            }
        }
        dialPaint.clearShadowLayer()
        if (settings.showClockDate) drawDateLine(canvas, cx, startY - step * 0.85f, minDim * 0.034f * scale, cal, settings)
    }

    private fun drawNeonOutline(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, palette: PaletteColors, settings: WallpaperSettings) {
        val timeStr = String.format(Locale.getDefault(), "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        val sz = minDim * 0.175f * scale
        textPaint.typeface = Typeface.create("sans-serif", Typeface.BOLD); textPaint.textSize = sz; textPaint.textAlign = Paint.Align.CENTER
        textPaint.style = Paint.Style.STROKE; textPaint.strokeWidth = 4.5f; textPaint.color = Color.WHITE
        textPaint.setShadowLayer(18f, 0f, 0f, palette.primary); canvas.drawText(timeStr, cx, cy + sz * 0.34f, textPaint)
        textPaint.style = Paint.Style.FILL; textPaint.clearShadowLayer()
        if (settings.showClockDate) drawDateLine(canvas, cx, cy - sz * 0.65f, minDim * 0.034f * scale, cal, settings)
    }

    private fun drawVerticalSplit(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, palette: PaletteColors, settings: WallpaperSettings) {
        val hr = String.format(Locale.getDefault(), "%02d", cal.get(Calendar.HOUR_OF_DAY))
        val mn = String.format(Locale.getDefault(), "%02d", cal.get(Calendar.MINUTE))
        val sz = minDim * 0.16f * scale
        textPaint.typeface = Typeface.create("sans-serif-light", Typeface.BOLD); textPaint.textSize = sz
        textPaint.color = Color.WHITE; textPaint.textAlign = Paint.Align.RIGHT; canvas.drawText(hr, cx - sz * 0.18f, cy + sz * 0.34f, textPaint)
        textPaint.color = Color.argb(205, 235, 240, 255); textPaint.textAlign = Paint.Align.LEFT; canvas.drawText(mn, cx + sz * 0.18f, cy + sz * 0.34f, textPaint)
        dialPaint.style = Paint.Style.FILL; dialPaint.color = palette.primary
        dstRect.set(cx - 3f, cy - sz * 0.45f, cx + 3f, cy + sz * 0.45f); canvas.drawRoundRect(dstRect, 3f, 3f, dialPaint)
        if (settings.showClockDate) drawDateLine(canvas, cx, cy - sz * 0.72f, minDim * 0.034f * scale, cal, settings)
    }

    private fun drawRetroFlip(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, settings: WallpaperSettings) {
        val hr = String.format(Locale.getDefault(), "%02d", cal.get(Calendar.HOUR_OF_DAY))
        val mn = String.format(Locale.getDefault(), "%02d", cal.get(Calendar.MINUTE))
        val cardW = minDim * 0.24f * scale; val cardH = cardW * 1.08f; val gap = cardW * 0.12f
        for ((idx, pair) in listOf(hr, mn).withIndex()) {
            val left = if (idx == 0) cx - gap * 0.5f - cardW else cx + gap * 0.5f
            dstRect.set(left, cy - cardH * 0.5f, left + cardW, cy + cardH * 0.5f)
            pillPaint.style = Paint.Style.FILL; pillPaint.color = Color.argb(180, 18, 18, 24); canvas.drawRoundRect(dstRect, 22f, 22f, pillPaint)
            pillPaint.style = Paint.Style.STROKE; pillPaint.strokeWidth = 2f; pillPaint.color = Color.argb(75, 255, 255, 255); canvas.drawRoundRect(dstRect, 22f, 22f, pillPaint)
            textPaint.color = Color.WHITE; textPaint.typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD); textPaint.textSize = cardH * 0.68f; textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(pair, dstRect.centerX(), cy + textPaint.textSize * 0.35f, textPaint)
            dialPaint.color = Color.argb(165, 0, 0, 0); dialPaint.strokeWidth = 3f; canvas.drawLine(dstRect.left, cy, dstRect.right, cy, dialPaint)
        }
        if (settings.showClockDate) drawDateLine(canvas, cx, cy - cardH * 0.72f, minDim * 0.034f * scale, cal, settings)
    }

    private fun drawDotMatrix(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, palette: PaletteColors, settings: WallpaperSettings) {
        val glyphs = mapOf('0' to intArrayOf(7, 5, 5, 5, 7), '1' to intArrayOf(2, 6, 2, 2, 7), '2' to intArrayOf(7, 1, 7, 4, 7), '3' to intArrayOf(7, 1, 7, 1, 7), '4' to intArrayOf(5, 5, 7, 1, 1), '5' to intArrayOf(7, 4, 7, 1, 7), '6' to intArrayOf(7, 4, 7, 5, 7), '7' to intArrayOf(7, 1, 1, 2, 2), '8' to intArrayOf(7, 5, 7, 5, 7), '9' to intArrayOf(7, 5, 7, 1, 7), ':' to intArrayOf(0, 2, 0, 2, 0))
        val str = String.format(Locale.getDefault(), "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        val dotStep = minDim * 0.025f * scale; val dotR = dotStep * 0.36f; val charW = dotStep * 4f
        val startX = cx - (str.length * charW - dotStep) * 0.5f; val startY = cy - dotStep * 2f
        dialPaint.style = Paint.Style.FILL
        str.forEachIndexed { idx, ch ->
            val rows = glyphs[ch] ?: return@forEachIndexed; val baseX = startX + idx * charW
            for (r in 0 until 5) for (c in 0 until 3) if (((rows[r] shr (2 - c)) and 1) == 1) {
                dialPaint.color = if (ch == ':') palette.primary else Color.WHITE
                canvas.drawCircle(baseX + c * dotStep, startY + r * dotStep, dotR, dialPaint)
            }
        }
        if (settings.showClockDate) drawDateLine(canvas, cx, startY - dotStep * 2.1f, minDim * 0.034f * scale, cal, settings)
    }

    private fun drawGlassCapsule(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, palette: PaletteColors, settings: WallpaperSettings) {
        val timeStr = String.format(Locale.getDefault(), "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        val sz = minDim * 0.13f * scale
        textPaint.typeface = Typeface.create("sans-serif", Typeface.BOLD); textPaint.textSize = sz; textPaint.textAlign = Paint.Align.CENTER
        val tw = textPaint.measureText(timeStr)
        dstRect.set(cx - tw * 0.66f, cy - sz * 0.68f, cx + tw * 0.66f, cy + sz * 0.68f)
        pillPaint.style = Paint.Style.FILL; pillPaint.color = Color.argb(72, 255, 255, 255); canvas.drawRoundRect(dstRect, dstRect.height() * 0.5f, dstRect.height() * 0.5f, pillPaint)
        pillPaint.style = Paint.Style.STROKE; pillPaint.strokeWidth = 2.5f; pillPaint.color = Color.argb(150, 255, 255, 255); canvas.drawRoundRect(dstRect, dstRect.height() * 0.5f, dstRect.height() * 0.5f, pillPaint)
        textPaint.color = Color.WHITE; canvas.drawText(timeStr, cx, cy + sz * 0.34f, textPaint)
        if (settings.showClockDate) drawDateLine(canvas, cx, dstRect.top - sz * 0.32f, minDim * 0.034f * scale, cal, settings)
    }

    private fun drawEditorialSerif(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, settings: WallpaperSettings) {
        val timeStr = String.format(Locale.getDefault(), "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        val sz = minDim * 0.175f * scale
        textPaint.typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC); textPaint.textSize = sz; textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.argb(245, 255, 250, 240); textPaint.setShadowLayer(16f, 0f, 4f, Color.argb(100, 0, 0, 0))
        canvas.drawText(timeStr, cx, cy + sz * 0.34f, textPaint); textPaint.clearShadowLayer()
        if (settings.showClockDate) drawDateLine(canvas, cx, cy - sz * 0.68f, minDim * 0.034f * scale, cal, settings)
    }

    private fun drawSwissRail(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, settings: WallpaperSettings) {
        val r = minDim * 0.19f * scale
        dialPaint.style = Paint.Style.FILL; dialPaint.color = Color.argb(225, 248, 248, 246); canvas.drawCircle(cx, cy, r, dialPaint)
        dialPaint.style = Paint.Style.STROKE; dialPaint.strokeWidth = 4f; dialPaint.color = Color.rgb(30, 30, 34); canvas.drawCircle(cx, cy, r, dialPaint)
        for (i in 0 until 60) {
            val ang = (i * 6.0 - 90.0) * PI / 180.0; val isHr = i % 5 == 0
            val inner = if (isHr) r * 0.72f else r * 0.85f
            dialPaint.strokeWidth = if (isHr) r * 0.055f else r * 0.018f; dialPaint.color = Color.rgb(18, 18, 22)
            canvas.drawLine(cx + inner * cos(ang).toFloat(), cy + inner * sin(ang).toFloat(), cx + r * 0.92f * cos(ang).toFloat(), cy + r * 0.92f * sin(ang).toFloat(), dialPaint)
        }
        drawAnalogHands(canvas, cx, cy, r, cal, Color.rgb(18, 18, 22), Color.rgb(18, 18, 22), Color.parseColor("#E53935"))
        if (settings.showClockDate) drawDateLine(canvas, cx, cy + r + minDim * 0.055f, minDim * 0.034f * scale, cal, settings)
    }

    private fun drawOrbitSolar(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, palette: PaletteColors, settings: WallpaperSettings) {
        val r = minDim * 0.19f * scale
        val sec = cal.get(Calendar.SECOND) + cal.get(Calendar.MILLISECOND) / 1000f
        val minVal = cal.get(Calendar.MINUTE) + sec / 60f; val hrVal = (cal.get(Calendar.HOUR) % 12) + minVal / 60f
        dialPaint.style = Paint.Style.STROKE; dialPaint.strokeWidth = 2f; dialPaint.color = Color.argb(90, 255, 255, 255)
        canvas.drawCircle(cx, cy, r * 0.45f, dialPaint); canvas.drawCircle(cx, cy, r * 0.72f, dialPaint); canvas.drawCircle(cx, cy, r * 0.98f, dialPaint)
        dialPaint.style = Paint.Style.FILL; dialPaint.color = Color.WHITE; canvas.drawCircle(cx, cy, r * 0.11f, dialPaint)
        val hrAng = (hrVal * 30.0 - 90.0) * PI / 180.0; val minAng = (minVal * 6.0 - 90.0) * PI / 180.0; val secAng = (sec * 6.0 - 90.0) * PI / 180.0
        dialPaint.color = Color.WHITE; canvas.drawCircle(cx + r * 0.45f * cos(hrAng).toFloat(), cy + r * 0.45f * sin(hrAng).toFloat(), r * 0.085f, dialPaint)
        dialPaint.color = palette.primary; canvas.drawCircle(cx + r * 0.72f * cos(minAng).toFloat(), cy + r * 0.72f * sin(minAng).toFloat(), r * 0.068f, dialPaint)
        dialPaint.color = Color.parseColor("#FF5C8A"); canvas.drawCircle(cx + r * 0.98f * cos(secAng).toFloat(), cy + r * 0.98f * sin(secAng).toFloat(), r * 0.045f, dialPaint)
        if (settings.showClockDate) drawDateLine(canvas, cx, cy + r + minDim * 0.055f, minDim * 0.034f * scale, cal, settings)
    }

    private fun drawPixelStacked(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, settings: WallpaperSettings) {
        val hr = String.format(Locale.getDefault(), "%02d", cal.get(Calendar.HOUR_OF_DAY))
        val mn = String.format(Locale.getDefault(), "%02d", cal.get(Calendar.MINUTE))
        val sz = minDim * 0.20f * scale
        textPaint.color = Color.argb(242, 255, 255, 255); textPaint.typeface = Typeface.create("sans-serif", Typeface.BOLD); textPaint.textSize = sz; textPaint.textAlign = Paint.Align.CENTER
        textPaint.setShadowLayer(18f, 0f, 4f, Color.argb(95, 0, 0, 0))
        canvas.drawText(hr, cx, cy - sz * 0.08f, textPaint); canvas.drawText(mn, cx, cy + sz * 0.78f, textPaint); textPaint.clearShadowLayer()
        if (settings.showClockDate) drawDateLine(canvas, cx, cy - sz * 0.92f, minDim * 0.036f * scale, cal, settings)
    }

    private fun drawPixelMinimal(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, settings: WallpaperSettings) {
        val timeStr = String.format(Locale.getDefault(), "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        val sz = minDim * 0.145f * scale
        textPaint.color = Color.argb(245, 255, 255, 255); textPaint.typeface = Typeface.create("sans-serif-light", Typeface.BOLD); textPaint.textSize = sz; textPaint.textAlign = Paint.Align.CENTER
        textPaint.setShadowLayer(14f, 0f, 3f, Color.argb(95, 0, 0, 0)); canvas.drawText(timeStr, cx, cy + sz * 0.32f, textPaint); textPaint.clearShadowLayer()
        if (settings.showClockDate) drawDateLine(canvas, cx, cy - sz * 0.56f, minDim * 0.035f * scale, cal, settings)
    }

    private fun drawKwgtXos3Clock(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, settings: WallpaperSettings) {
        val h12 = cal.get(Calendar.HOUR).let { if (it == 0) 12 else it }
        val digits = String.format(Locale.getDefault(), "%02d%02d", h12, cal.get(Calendar.MINUTE))
        val digitW = minDim * 0.175f * scale; val digitH = digitW * 1.28f; val tilts = floatArrayOf(5f, -4f, 4f, -5f)
        if (xos3Digits.size == 10) {
            val stepInner = digitW * 0.68f; val groupGap = digitW * 0.14f; val startX = cx - (stepInner * 3f + groupGap) * 0.5f
            for (i in 0 until 4) {
                val bmp = xos3Digits[digits[i]] ?: continue; val x = startX + i * stepInner + (if (i >= 2) groupGap else 0f)
                canvas.save(); canvas.rotate(tilts[i], x, cy); srcRect.set(0, 0, bmp.width, bmp.height)
                dstRect.set(x - digitW * 0.5f, cy - digitH * 0.5f, x + digitW * 0.5f, cy + digitH * 0.5f); canvas.drawBitmap(bmp, srcRect, dstRect, bmpPaint); canvas.restore()
            }
        } else {
            textPaint.color = Color.WHITE; textPaint.typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD); textPaint.textSize = digitH * 0.85f; textPaint.textAlign = Paint.Align.CENTER
            val step = digitW * 0.72f; val startX = cx - step * 1.5f
            for (i in 0 until 4) {
                val x = startX + i * step + (if (i >= 2) digitW * 0.12f else 0f)
                canvas.save(); canvas.rotate(tilts[i], x, cy); canvas.drawText(digits[i].toString(), x, cy + digitH * 0.28f, textPaint); canvas.restore()
            }
        }
        if (settings.showClockDate) drawDateLine(canvas, cx, cy - digitH * 0.62f, minDim * 0.034f * scale, cal, settings)
    }

    private fun drawNothingAnalog(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, palette: PaletteColors, settings: WallpaperSettings) {
        val r = minDim * 0.19f * scale
        dialPaint.style = Paint.Style.FILL; dialPaint.color = Color.argb(95, 14, 14, 20); canvas.drawCircle(cx, cy, r, dialPaint)
        dialPaint.style = Paint.Style.STROKE; dialPaint.strokeWidth = 2.4f; dialPaint.color = Color.argb(120, 255, 255, 255); canvas.drawCircle(cx, cy, r, dialPaint)
        dialPaint.style = Paint.Style.FILL
        for (i in 0 until 12) {
            val ang = (i * 30.0 - 90.0) * PI / 180.0; dialPaint.color = if (i == 0) Color.parseColor("#FF3B30") else Color.argb(215, 255, 255, 255)
            canvas.drawCircle(cx + (r * 0.84f) * cos(ang).toFloat(), cy + (r * 0.84f) * sin(ang).toFloat(), if (i % 3 == 0) r * 0.042f else r * 0.024f, dialPaint)
        }
        drawAnalogHands(canvas, cx, cy, r, cal, Color.WHITE, Color.argb(215, 255, 255, 255), Color.parseColor("#FF3B30"))
        if (settings.showClockDate) drawDateLine(canvas, cx, cy + r + minDim * 0.055f, minDim * 0.034f * scale, cal, settings)
    }

    private fun drawEnduranceDial(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, palette: PaletteColors, settings: WallpaperSettings) {
        val r = minDim * 0.19f * scale; val curHour12 = cal.get(Calendar.HOUR)
        dialPaint.style = Paint.Style.STROKE; dialPaint.strokeWidth = r * 0.05f; dialPaint.color = Color.argb(70, 255, 255, 255); canvas.drawCircle(cx, cy, r * 0.86f, dialPaint)
        dialPaint.style = Paint.Style.FILL
        for (i in 0 until 12) {
            canvas.save(); canvas.rotate(i * 30f, cx, cy); dialPaint.color = if (i == curHour12) Color.parseColor("#FF3B30") else Color.argb(210, 245, 248, 255)
            dstRect.set(cx - r * 0.055f, cy - r * 0.96f, cx + r * 0.055f, cy - r * 0.79f); canvas.drawRoundRect(dstRect, 4f, 4f, dialPaint); canvas.restore()
        }
        drawAnalogHands(canvas, cx, cy, r * 0.85f, cal, Color.WHITE, palette.primary, Color.parseColor("#FF3B30"))
        if (settings.showClockDate) drawDateLine(canvas, cx, cy + r + minDim * 0.055f, minDim * 0.034f * scale, cal, settings)
    }

    private fun drawFieldWatch(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, palette: PaletteColors, settings: WallpaperSettings) {
        val r = minDim * 0.19f * scale
        dialPaint.style = Paint.Style.FILL; dialPaint.color = Color.argb(120, 10, 12, 16); canvas.drawCircle(cx, cy, r, dialPaint)
        dialPaint.style = Paint.Style.STROKE; dialPaint.strokeWidth = 3f; dialPaint.color = Color.argb(165, 240, 232, 210); canvas.drawCircle(cx, cy, r, dialPaint)
        subPaint.color = Color.argb(230, 246, 238, 215); subPaint.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); subPaint.textSize = r * 0.21f; subPaint.textAlign = Paint.Align.CENTER
        for (i in 1..12) {
            val ang = (i * 30.0 - 90.0) * PI / 180.0
            canvas.drawText(i.toString(), cx + (r * 0.74f) * cos(ang).toFloat(), cy + (r * 0.74f) * sin(ang).toFloat() + subPaint.textSize * 0.35f, subPaint)
        }
        drawAnalogHands(canvas, cx, cy, r * 0.92f, cal, Color.parseColor("#F5EBD1"), Color.parseColor("#F5EBD1"), palette.primary)
        if (settings.showClockDate) drawDateLine(canvas, cx, cy + r + minDim * 0.055f, minDim * 0.034f * scale, cal, settings)
    }

    private fun drawAnalogHands(canvas: Canvas, cx: Float, cy: Float, r: Float, cal: Calendar, hourCol: Int, minCol: Int, secCol: Int) {
        val sec = cal.get(Calendar.SECOND) + cal.get(Calendar.MILLISECOND) / 1000f
        val minVal = cal.get(Calendar.MINUTE) + sec / 60f; val hrVal = (cal.get(Calendar.HOUR) % 12) + minVal / 60f
        dialPaint.style = Paint.Style.STROKE; dialPaint.strokeCap = Paint.Cap.ROUND
        val hrAng = (hrVal * 30.0 - 90.0) * PI / 180.0; dialPaint.color = hourCol; dialPaint.strokeWidth = (r * 0.058f).coerceAtLeast(4f)
        canvas.drawLine(cx, cy, cx + r * 0.48f * cos(hrAng).toFloat(), cy + r * 0.48f * sin(hrAng).toFloat(), dialPaint)
        val minAng = (minVal * 6.0 - 90.0) * PI / 180.0; dialPaint.color = minCol; dialPaint.strokeWidth = (r * 0.038f).coerceAtLeast(3f)
        canvas.drawLine(cx, cy, cx + r * 0.72f * cos(minAng).toFloat(), cy + r * 0.72f * sin(minAng).toFloat(), dialPaint)
        val secAng = (sec * 6.0 - 90.0) * PI / 180.0; dialPaint.color = secCol; dialPaint.strokeWidth = (r * 0.020f).coerceAtLeast(2f)
        canvas.drawLine(cx, cy, cx + r * 0.80f * cos(secAng).toFloat(), cy + r * 0.80f * sin(secAng).toFloat(), dialPaint)
        dialPaint.style = Paint.Style.FILL; dialPaint.color = secCol; canvas.drawCircle(cx, cy, r * 0.055f, dialPaint)
    }

    private fun drawDateLine(canvas: Canvas, cx: Float, y: Float, size: Float, cal: Calendar, settings: WallpaperSettings) {
        val dateKey = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}:${settings.dateCalendarMode}:${settings.bsDayOffset}"
        if (dateKey != cachedDateKey) {
            cachedDateText = when (settings.dateCalendarMode) {
                DateCalendarMode.BS_ENGLISH -> BikramSambatCalendar.formatToday(nepaliScript = false, dayOffset = settings.bsDayOffset)
                DateCalendarMode.BS_NEPALI -> BikramSambatCalendar.formatToday(nepaliScript = true, dayOffset = settings.bsDayOffset)
                DateCalendarMode.GREGORIAN -> gregorianFmt.format(cal.time)
            }
            cachedDateKey = dateKey
        }
        val dateText = cachedDateText
        subPaint.color = Color.argb(232, 248, 250, 255); subPaint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        subPaint.textSize = size; subPaint.textAlign = Paint.Align.CENTER
        subPaint.setShadowLayer(10f, 0f, 2f, Color.argb(120, 0, 0, 0))
        canvas.drawText(dateText, cx, y, subPaint); subPaint.clearShadowLayer()
    }

    /**
     * Smart relative date formatting for upcoming events:
     * - Today -> "Today · All day" or "Today · 3:00 PM"
     * - Tomorrow -> "Tomorrow · All day" or "Tomorrow · 3:00 PM"
     * - Later -> "<BS or Gregorian date> · All day / 3:00 PM"
     */
    private fun formatEventTiming(event: CalendarEventInfo?, settings: WallpaperSettings): String {
        if (event == null) return ""
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        // Android all-day calendar instances are stored at UTC midnight
        val eventDate = if (event.isAllDay) {
            Instant.ofEpochMilli(event.startTimeMs).atZone(ZoneId.of("UTC")).toLocalDate()
        } else {
            Instant.ofEpochMilli(event.startTimeMs).atZone(zone).toLocalDate()
        }

        val dayLabel = when {
            eventDate == today -> "Today"
            eventDate == today.plusDays(1) -> "Tomorrow"
            else -> when (settings.dateCalendarMode) {
                DateCalendarMode.BS_ENGLISH -> BikramSambatCalendar.formatLocalDate(eventDate.plusDays(settings.bsDayOffset.toLong()), nepaliScript = false, includeDayOfWeek = false)
                DateCalendarMode.BS_NEPALI -> BikramSambatCalendar.formatLocalDate(eventDate.plusDays(settings.bsDayOffset.toLong()), nepaliScript = true, includeDayOfWeek = false)
                DateCalendarMode.GREGORIAN -> shortGregFmt.format(Date(event.startTimeMs))
            }
        }

        return if (event.isAllDay) dayLabel else "$dayLabel · ${eventTimeFmt.format(Date(event.startTimeMs))}"
    }

    private fun drawCalendarWidget(
        canvas: Canvas, cx: Float, cy: Float, screenW: Float, minDim: Float,
        event: CalendarEventInfo?, settings: WallpaperSettings, palette: PaletteColors
    ) {
        val title = event?.title?.ifBlank { "Upcoming Event" } ?: "No upcoming events"
        val timeTag = formatEventTiming(event, settings)
        val baseSize = (minDim * 0.032f).coerceIn(22f, 36f)
        val fullLine = if (timeTag.isNotEmpty()) "$title · $timeTag" else title

        when (settings.calendarWidgetStyle) {
            CalendarWidgetStyle.BORDERLESS -> {
                staticTextPaint.color = Color.argb(240, 248, 250, 255)
                staticTextPaint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                staticTextPaint.textSize = baseSize
                staticTextPaint.setShadowLayer(12f, 0f, 2f, Color.argb(145, 0, 0, 0))
                val maxW = (screenW * 0.84f).toInt().coerceAtLeast(160)
                val layout = StaticLayout.Builder.obtain(fullLine, 0, fullLine.length, staticTextPaint, maxW)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(2).build()
                canvas.save(); canvas.translate(cx - maxW * 0.5f, cy - layout.height * 0.5f); layout.draw(canvas); canvas.restore()
                staticTextPaint.clearShadowLayer()
            }

            CalendarWidgetStyle.STACKED_GLASS -> {
                val maxTextW = (screenW * 0.68f).toInt().coerceAtLeast(180)
                staticTextPaint.color = Color.WHITE; staticTextPaint.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); staticTextPaint.textSize = baseSize
                val titleLayout = StaticLayout.Builder.obtain(title, 0, title.length, staticTextPaint, maxTextW)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(2).build()
                val headerH = if (timeTag.isNotEmpty()) baseSize * 1.15f else 0f
                val contentW = (0 until titleLayout.lineCount).maxOfOrNull { titleLayout.getLineWidth(it) }?.coerceAtLeast(baseSize * 6f) ?: (baseSize * 6f)
                val padX = baseSize * 0.85f; val padY = baseSize * 0.62f
                val boxW = contentW + padX * 2f; val boxH = headerH + titleLayout.height + padY * 2f
                dstRect.set(cx - boxW * 0.5f, cy - boxH * 0.5f, cx + boxW * 0.5f, cy + boxH * 0.5f)
                pillPaint.style = Paint.Style.FILL; pillPaint.color = Color.argb(95, 16, 18, 28); canvas.drawRoundRect(dstRect, 28f, 28f, pillPaint)
                pillPaint.style = Paint.Style.STROKE; pillPaint.strokeWidth = 1.8f; pillPaint.color = Color.argb(65, 255, 255, 255); canvas.drawRoundRect(dstRect, 28f, 28f, pillPaint)
                if (timeTag.isNotEmpty()) {
                    subPaint.color = Color.argb(215, 225, 232, 255); subPaint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); subPaint.textSize = baseSize * 0.82f; subPaint.textAlign = Paint.Align.LEFT
                    canvas.drawText("📅  $timeTag", dstRect.left + padX, dstRect.top + padY + subPaint.textSize * 0.85f, subPaint)
                }
                canvas.save(); canvas.translate(dstRect.left + padX, dstRect.top + padY + headerH); titleLayout.draw(canvas); canvas.restore()
            }

            CalendarWidgetStyle.COMPACT_PILL -> {
                val label = fullLine.take(48)
                subPaint.textSize = baseSize; subPaint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); subPaint.textAlign = Paint.Align.CENTER
                val tw = subPaint.measureText(label); val padX = baseSize * 0.9f; val padY = baseSize * 0.55f
                dstRect.set(cx - tw * 0.5f - padX, cy - padY * 1.45f, cx + tw * 0.5f + padX, cy + padY * 1.15f)
                pillPaint.style = Paint.Style.FILL; pillPaint.color = Color.argb(95, 10, 12, 20); canvas.drawRoundRect(dstRect, dstRect.height() * 0.5f, dstRect.height() * 0.5f, pillPaint)
                pillPaint.style = Paint.Style.STROKE; pillPaint.strokeWidth = 1.6f; pillPaint.color = Color.argb(58, 255, 255, 255); canvas.drawRoundRect(dstRect, dstRect.height() * 0.5f, dstRect.height() * 0.5f, pillPaint)
                subPaint.color = Color.argb(238, 248, 250, 255); canvas.drawText(label, cx, cy + baseSize * 0.24f, subPaint)
            }

            CalendarWidgetStyle.MINIMAL_ACCENT -> {
                val maxW = (screenW * 0.72f).toInt().coerceAtLeast(160)
                staticTextPaint.color = Color.WHITE; staticTextPaint.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); staticTextPaint.textSize = baseSize
                staticTextPaint.setShadowLayer(10f, 0f, 2f, Color.argb(135, 0, 0, 0))
                val layout = StaticLayout.Builder.obtain(title, 0, title.length, staticTextPaint, maxW).setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(2).build()
                val actualW = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) } ?: baseSize * 4f
                val totalH = layout.height + (if (timeTag.isNotEmpty()) baseSize * 1.05f else 0f)
                val startX = cx - actualW * 0.5f; val startY = cy - totalH * 0.5f
                pillPaint.style = Paint.Style.FILL; pillPaint.color = palette.primary
                dstRect.set(startX - 16f, startY + 4f, startX - 9f, startY + totalH - 4f); canvas.drawRoundRect(dstRect, 4f, 4f, pillPaint)
                canvas.save(); canvas.translate(startX, startY); layout.draw(canvas); canvas.restore()
                if (timeTag.isNotEmpty()) {
                    subPaint.color = Color.argb(200, 225, 232, 255); subPaint.textSize = baseSize * 0.80f; subPaint.textAlign = Paint.Align.LEFT
                    canvas.drawText(timeTag, startX, startY + layout.height + baseSize * 0.85f, subPaint)
                }
                staticTextPaint.clearShadowLayer()
            }
        }
    }

    private fun drawStatsPill(canvas: Canvas, cx: Float, cy: Float, minDim: Float, stats: HealthStatsInfo, palette: PaletteColors) {
        val label = "${stats.stepsToday} steps  ·  ${stats.batteryPercent}%"
        subPaint.textSize = (minDim * 0.030f).coerceIn(20f, 34f)
        subPaint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); subPaint.textAlign = Paint.Align.CENTER
        val tw = subPaint.measureText(label); val padX = subPaint.textSize * 0.9f; val padY = subPaint.textSize * 0.52f
        dstRect.set(cx - tw * 0.5f - padX, cy - padY * 1.4f, cx + tw * 0.5f + padX, cy + padY * 1.1f)
        pillPaint.style = Paint.Style.FILL; pillPaint.color = Color.argb(90, Color.red(palette.secondary), Color.green(palette.secondary), Color.blue(palette.secondary))
        canvas.drawRoundRect(dstRect, dstRect.height() * 0.5f, dstRect.height() * 0.5f, pillPaint)
        pillPaint.style = Paint.Style.STROKE; pillPaint.strokeWidth = 1.6f; pillPaint.color = Color.argb(65, 255, 255, 255)
        canvas.drawRoundRect(dstRect, dstRect.height() * 0.5f, dstRect.height() * 0.5f, pillPaint)
        subPaint.color = Color.argb(235, 245, 248, 255); canvas.drawText(label, cx, cy + subPaint.textSize * 0.24f, subPaint)
    }
}
