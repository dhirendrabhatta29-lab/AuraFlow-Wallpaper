package dev.dhire.auraflow.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import dev.dhire.auraflow.domain.model.CalendarEventInfo
import dev.dhire.auraflow.domain.model.HealthStatsInfo
import dev.dhire.auraflow.domain.model.LockscreenClockStyle
import dev.dhire.auraflow.domain.model.PaletteColors
import dev.dhire.auraflow.domain.model.WallpaperSettings
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Renders freely-moveable Lockscreen Clocks (Pixel Stacked, Pixel Minimal,
 * XOS3 KWGT Bitmap Clock, Nothing Analog, Endurance Ring, Field Watch),
 * Upcoming Calendar Event pill, and Watch-Face Health/Battery stats.
 */
class LockscreenWidgetsRenderer(private val context: Context) {

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dialPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val srcRect = Rect()
    private val dstRect = RectF()

    private val dateFmt = SimpleDateFormat("EEE, d MMM", Locale.getDefault())
    private val eventTimeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())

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

    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        palette: PaletteColors,
        settings: WallpaperSettings,
        nextEvent: CalendarEventInfo?,
        stats: HealthStatsInfo
    ) {
        val cal = Calendar.getInstance()
        val scale = settings.clockScale.coerceIn(0.65f, 1.45f)

        // 1. Clock Widget (at user-dragged clockAnchorX / clockAnchorY)
        if (settings.lockscreenClockStyle != LockscreenClockStyle.NONE) {
            val cx = width * settings.clockAnchorX.coerceIn(0.18f, 0.82f)
            val cy = height * settings.clockAnchorY.coerceIn(0.12f, 0.82f)
            when (settings.lockscreenClockStyle) {
                LockscreenClockStyle.PIXEL_STACKED -> drawPixelStacked(canvas, cx, cy, min(width, height), scale, cal, settings.showClockDate)
                LockscreenClockStyle.PIXEL_PILL -> drawPixelMinimal(canvas, cx, cy, min(width, height), scale, cal, settings.showClockDate)
                LockscreenClockStyle.KWGT_XOS3 -> drawKwgtXos3Clock(canvas, cx, cy, min(width, height), scale, cal, settings.showClockDate)
                LockscreenClockStyle.NOTHING_ANALOG -> drawNothingAnalog(canvas, cx, cy, min(width, height), scale, cal, palette, settings.showClockDate)
                LockscreenClockStyle.ENDURANCE_RING -> drawEnduranceDial(canvas, cx, cy, min(width, height), scale, cal, palette, settings.showClockDate)
                LockscreenClockStyle.FIELD_WATCH -> drawFieldWatch(canvas, cx, cy, min(width, height), scale, cal, palette, settings.showClockDate)
                LockscreenClockStyle.NONE -> Unit
            }
        }

        // 2. Upcoming Calendar Event Widget (at user-dragged calendarAnchorX / calendarAnchorY)
        if (settings.enableCalendarWidget) {
            val ex = width * settings.calendarAnchorX.coerceIn(0.18f, 0.82f)
            val ey = height * settings.calendarAnchorY.coerceIn(0.14f, 0.88f)
            drawCalendarPill(canvas, ex, ey, min(width, height), nextEvent)
        }

        // 3. Independent Watch-Face Health / Battery Stats Pill
        if (settings.enableWatchStats) {
            val sx = width * settings.statsAnchorX.coerceIn(0.18f, 0.82f)
            val sy = height * settings.statsAnchorY.coerceIn(0.14f, 0.88f)
            drawStatsPill(canvas, sx, sy, min(width, height), stats, palette)
        }
    }

    private fun drawPixelStacked(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, showDate: Boolean) {
        val hr = String.format(Locale.getDefault(), "%02d", cal.get(Calendar.HOUR_OF_DAY))
        val mn = String.format(Locale.getDefault(), "%02d", cal.get(Calendar.MINUTE))
        val sz = minDim * 0.20f * scale

        textPaint.color = Color.argb(242, 255, 255, 255)
        textPaint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textPaint.textSize = sz
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.setShadowLayer(18f, 0f, 4f, Color.argb(95, 0, 0, 0))

        canvas.drawText(hr, cx, cy - sz * 0.08f, textPaint)
        canvas.drawText(mn, cx, cy + sz * 0.78f, textPaint)
        textPaint.clearShadowLayer()

        if (showDate) {
            drawDateLine(canvas, cx, cy - sz * 0.92f, minDim * 0.036f * scale, cal)
        }
    }

    private fun drawPixelMinimal(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, showDate: Boolean) {
        val timeStr = String.format(Locale.getDefault(), "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        val sz = minDim * 0.145f * scale
        textPaint.color = Color.argb(245, 255, 255, 255)
        textPaint.typeface = Typeface.create("sans-serif-light", Typeface.BOLD)
        textPaint.textSize = sz
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.setShadowLayer(14f, 0f, 3f, Color.argb(95, 0, 0, 0))
        canvas.drawText(timeStr, cx, cy + sz * 0.32f, textPaint)
        textPaint.clearShadowLayer()

        if (showDate) {
            drawDateLine(canvas, cx, cy - sz * 0.56f, minDim * 0.035f * scale, cal)
        }
    }

    /**
     * Native recreation of Homescreen_clock_IMG_xos3.kwgt:
     * Uses the 10 custom bitmap digits (0.png..9.png) from assets/kwgt_xos3/
     * with overlapping negative margins & subtle alternating tilt angles (+5°, -4°).
     */
    private fun drawKwgtXos3Clock(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, showDate: Boolean) {
        val h12 = cal.get(Calendar.HOUR).let { if (it == 0) 12 else it }
        val digits = String.format(Locale.getDefault(), "%02d%02d", h12, cal.get(Calendar.MINUTE))
        val digitW = minDim * 0.175f * scale
        val digitH = digitW * 1.28f
        val tilts = floatArrayOf(5f, -4f, 4f, -5f)

        if (xos3Digits.size == 10) {
            val stepInner = digitW * 0.68f
            val groupGap = digitW * 0.14f
            val totalW = stepInner * 3f + groupGap
            val startX = cx - totalW * 0.5f

            for (i in 0 until 4) {
                val bmp = xos3Digits[digits[i]] ?: continue
                val x = startX + i * stepInner + (if (i >= 2) groupGap else 0f)
                canvas.save()
                canvas.rotate(tilts[i], x, cy)
                srcRect.set(0, 0, bmp.width, bmp.height)
                dstRect.set(x - digitW * 0.5f, cy - digitH * 0.5f, x + digitW * 0.5f, cy + digitH * 0.5f)
                canvas.drawBitmap(bmp, srcRect, dstRect, bmpPaint)
                canvas.restore()
            }
        } else {
            // Stylized tilted fallback if assets/kwgt_xos3/*.png haven't been unpacked yet
            textPaint.color = Color.WHITE
            textPaint.typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            textPaint.textSize = digitH * 0.85f
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.setShadowLayer(16f, 0f, 4f, Color.argb(110, 0, 0, 0))
            val step = digitW * 0.72f
            val startX = cx - step * 1.5f
            for (i in 0 until 4) {
                val x = startX + i * step + (if (i >= 2) digitW * 0.12f else 0f)
                canvas.save()
                canvas.rotate(tilts[i], x, cy)
                canvas.drawText(digits[i].toString(), x, cy + digitH * 0.28f, textPaint)
                canvas.restore()
            }
            textPaint.clearShadowLayer()
        }

        if (showDate) {
            drawDateLine(canvas, cx, cy - digitH * 0.62f, minDim * 0.034f * scale, cal)
        }
    }

    /**
     * Nothing OS inspired analog dial: frosted dark circle, crisp dot-matrix ticks & signature red seconds hand.
     */
    private fun drawNothingAnalog(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, palette: PaletteColors, showDate: Boolean) {
        val r = minDim * 0.19f * scale
        dialPaint.style = Paint.Style.FILL
        dialPaint.color = Color.argb(95, 14, 14, 20)
        canvas.drawCircle(cx, cy, r, dialPaint)

        dialPaint.style = Paint.Style.STROKE
        dialPaint.strokeWidth = 2.4f
        dialPaint.color = Color.argb(120, 255, 255, 255)
        canvas.drawCircle(cx, cy, r, dialPaint)

        // 12 crisp dot-matrix hour markers
        dialPaint.style = Paint.Style.FILL
        for (i in 0 until 12) {
            val ang = (i * 30.0 - 90.0) * PI / 180.0
            val dotR = if (i % 3 == 0) r * 0.042f else r * 0.024f
            dialPaint.color = if (i == 0) Color.parseColor("#FF3B30") else Color.argb(215, 255, 255, 255)
            canvas.drawCircle(cx + (r * 0.84f) * cos(ang).toFloat(), cy + (r * 0.84f) * sin(ang).toFloat(), dotR, dialPaint)
        }

        drawAnalogHands(canvas, cx, cy, r, cal, Color.WHITE, Color.argb(215, 255, 255, 255), Color.parseColor("#FF3B30"))

        if (showDate) {
            drawDateLine(canvas, cx, cy + r + minDim * 0.055f, minDim * 0.034f * scale, cal)
        }
    }

    /**
     * Interstellar Endurance-inspired 12-module radial ring dial.
     */
    private fun drawEnduranceDial(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, palette: PaletteColors, showDate: Boolean) {
        val r = minDim * 0.19f * scale
        val curHour12 = cal.get(Calendar.HOUR)
        dialPaint.style = Paint.Style.STROKE
        dialPaint.strokeWidth = r * 0.05f
        dialPaint.color = Color.argb(70, 255, 255, 255)
        canvas.drawCircle(cx, cy, r * 0.86f, dialPaint)

        // 12 radial modules; active hour lights up in accent color
        dialPaint.style = Paint.Style.FILL
        for (i in 0 until 12) {
            val deg = i * 30f
            canvas.save()
            canvas.rotate(deg, cx, cy)
            dialPaint.color = if (i == curHour12) Color.parseColor("#FF3B30") else Color.argb(210, 245, 248, 255)
            val mw = r * 0.11f
            val mh = r * 0.17f
            dstRect.set(cx - mw * 0.5f, cy - r * 0.96f, cx + mw * 0.5f, cy - r * 0.96f + mh)
            canvas.drawRoundRect(dstRect, 4f, 4f, dialPaint)
            canvas.restore()
        }

        drawAnalogHands(canvas, cx, cy, r * 0.85f, cal, Color.WHITE, palette.primary, Color.parseColor("#FF3B30"))
        if (showDate) {
            drawDateLine(canvas, cx, cy + r + minDim * 0.055f, minDim * 0.034f * scale, cal)
        }
    }

    /**
     * Classic Field Watch (Murph-style) numbered dial.
     */
    private fun drawFieldWatch(canvas: Canvas, cx: Float, cy: Float, minDim: Float, scale: Float, cal: Calendar, palette: PaletteColors, showDate: Boolean) {
        val r = minDim * 0.19f * scale
        dialPaint.style = Paint.Style.FILL
        dialPaint.color = Color.argb(120, 10, 12, 16)
        canvas.drawCircle(cx, cy, r, dialPaint)

        dialPaint.style = Paint.Style.STROKE
        dialPaint.strokeWidth = 3f
        dialPaint.color = Color.argb(165, 240, 232, 210)
        canvas.drawCircle(cx, cy, r, dialPaint)

        subPaint.color = Color.argb(230, 246, 238, 215)
        subPaint.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        subPaint.textSize = r * 0.21f
        subPaint.textAlign = Paint.Align.CENTER
        for (i in 1..12) {
            val ang = (i * 30.0 - 90.0) * PI / 180.0
            val tx = cx + (r * 0.74f) * cos(ang).toFloat()
            val ty = cy + (r * 0.74f) * sin(ang).toFloat() + subPaint.textSize * 0.35f
            canvas.drawText(i.toString(), tx, ty, subPaint)
        }

        drawAnalogHands(canvas, cx, cy, r * 0.92f, cal, Color.parseColor("#F5EBD1"), Color.parseColor("#F5EBD1"), palette.primary)
        if (showDate) {
            drawDateLine(canvas, cx, cy + r + minDim * 0.055f, minDim * 0.034f * scale, cal)
        }
    }

    private fun drawAnalogHands(canvas: Canvas, cx: Float, cy: Float, r: Float, cal: Calendar, hourCol: Int, minCol: Int, secCol: Int) {
        val sec = cal.get(Calendar.SECOND) + cal.get(Calendar.MILLISECOND) / 1000f
        val minVal = cal.get(Calendar.MINUTE) + sec / 60f
        val hrVal = (cal.get(Calendar.HOUR) % 12) + minVal / 60f

        dialPaint.style = Paint.Style.STROKE
        dialPaint.strokeCap = Paint.Cap.ROUND

        // Hour hand
        val hrAng = (hrVal * 30.0 - 90.0) * PI / 180.0
        dialPaint.color = hourCol
        dialPaint.strokeWidth = (r * 0.058f).coerceAtLeast(4f)
        canvas.drawLine(cx, cy, cx + r * 0.48f * cos(hrAng).toFloat(), cy + r * 0.48f * sin(hrAng).toFloat(), dialPaint)

        // Minute hand
        val minAng = (minVal * 6.0 - 90.0) * PI / 180.0
        dialPaint.color = minCol
        dialPaint.strokeWidth = (r * 0.038f).coerceAtLeast(3f)
        canvas.drawLine(cx, cy, cx + r * 0.72f * cos(minAng).toFloat(), cy + r * 0.72f * sin(minAng).toFloat(), dialPaint)

        // Seconds hand
        val secAng = (sec * 6.0 - 90.0) * PI / 180.0
        dialPaint.color = secCol
        dialPaint.strokeWidth = (r * 0.020f).coerceAtLeast(2f)
        canvas.drawLine(cx, cy, cx + r * 0.80f * cos(secAng).toFloat(), cy + r * 0.80f * sin(secAng).toFloat(), dialPaint)

        dialPaint.style = Paint.Style.FILL
        dialPaint.color = secCol
        canvas.drawCircle(cx, cy, r * 0.055f, dialPaint)
    }

    private fun drawDateLine(canvas: Canvas, cx: Float, y: Float, size: Float, cal: Calendar) {
        subPaint.color = Color.argb(225, 245, 247, 255)
        subPaint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        subPaint.textSize = size
        subPaint.textAlign = Paint.Align.CENTER
        subPaint.setShadowLayer(10f, 0f, 2f, Color.argb(110, 0, 0, 0))
        canvas.drawText(dateFmt.format(cal.time), cx, y, subPaint)
        subPaint.clearShadowLayer()
    }

    private fun drawCalendarPill(canvas: Canvas, cx: Float, cy: Float, minDim: Float, event: CalendarEventInfo?) {
        val label = if (event != null) {
            val timeTag = if (event.isAllDay) "All day" else eventTimeFmt.format(Date(event.startTimeMs))
            "${event.title.take(26)} · $timeTag"
        } else {
            "No upcoming events"
        }

        subPaint.textSize = (minDim * 0.032f).coerceIn(22f, 36f)
        subPaint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        subPaint.textAlign = Paint.Align.CENTER
        val textW = subPaint.measureText(label)
        val padX = subPaint.textSize * 0.95f
        val padY = subPaint.textSize * 0.55f

        dstRect.set(cx - textW * 0.5f - padX, cy - padY * 1.45f, cx + textW * 0.5f + padX, cy + padY * 1.15f)
        pillPaint.style = Paint.Style.FILL
        pillPaint.color = Color.argb(95, 10, 12, 20)
        canvas.drawRoundRect(dstRect, dstRect.height() * 0.5f, dstRect.height() * 0.5f, pillPaint)

        pillPaint.style = Paint.Style.STROKE
        pillPaint.strokeWidth = 1.6f
        pillPaint.color = Color.argb(58, 255, 255, 255)
        canvas.drawRoundRect(dstRect, dstRect.height() * 0.5f, dstRect.height() * 0.5f, pillPaint)

        subPaint.color = Color.argb(235, 248, 250, 255)
        canvas.drawText(label, cx, cy + subPaint.textSize * 0.24f, subPaint)
    }

    private fun drawStatsPill(canvas: Canvas, cx: Float, cy: Float, minDim: Float, stats: HealthStatsInfo, palette: PaletteColors) {
        val label = "${stats.stepsToday} steps  ·  ${stats.batteryPercent}%"
        subPaint.textSize = (minDim * 0.030f).coerceIn(20f, 34f)
        subPaint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        subPaint.textAlign = Paint.Align.CENTER
        val textW = subPaint.measureText(label)
        val padX = subPaint.textSize * 0.9f
        val padY = subPaint.textSize * 0.52f

        dstRect.set(cx - textW * 0.5f - padX, cy - padY * 1.4f, cx + textW * 0.5f + padX, cy + padY * 1.1f)
        pillPaint.style = Paint.Style.FILL
        pillPaint.color = Color.argb(90, Color.red(palette.secondary), Color.green(palette.secondary), Color.blue(palette.secondary))
        canvas.drawRoundRect(dstRect, dstRect.height() * 0.5f, dstRect.height() * 0.5f, pillPaint)

        pillPaint.style = Paint.Style.STROKE
        pillPaint.strokeWidth = 1.6f
        pillPaint.color = Color.argb(65, 255, 255, 255)
        canvas.drawRoundRect(dstRect, dstRect.height() * 0.5f, dstRect.height() * 0.5f, pillPaint)

        subPaint.color = Color.argb(235, 245, 248, 255)
        canvas.drawText(label, cx, cy + subPaint.textSize * 0.24f, subPaint)
    }
}
