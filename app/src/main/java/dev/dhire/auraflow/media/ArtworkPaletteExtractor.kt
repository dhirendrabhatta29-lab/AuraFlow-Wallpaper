package dev.dhire.auraflow.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.palette.graphics.Palette
import dev.dhire.auraflow.domain.model.PaletteColors
import kotlin.math.max
import kotlin.math.min

object ArtworkPaletteExtractor {

    fun extract(bitmap: Bitmap?): PaletteColors {
        if (bitmap == null || bitmap.isRecycled) return PaletteColors()
        val palette = Palette.from(bitmap).maximumColorCount(16).generate()
        val dominant = palette.getDominantColor(Color.parseColor("#3B2B66"))
        val vibrant = palette.getVibrantColor(
            palette.getLightVibrantColor(dominant)
        )
        val darkVibrant = palette.getDarkVibrantColor(
            palette.getDarkMutedColor(darken(dominant, 0.42f))
        )
        val muted = palette.getMutedColor(
            palette.getLightMutedColor(lighten(vibrant, 0.18f))
        )
        val bg = darken(darkVibrant, 0.55f)
        return PaletteColors(
            primary = vibrant,
            secondary = darkVibrant,
            tertiary = muted,
            background = bg,
            onSurface = Color.WHITE
        )
    }

    fun normalizeArtwork(source: Bitmap, maxDimension: Int = 720): Bitmap {
        val w = source.width
        val h = source.height
        val largest = max(w, h)
        if (largest <= maxDimension && source.config == Bitmap.Config.ARGB_8888) {
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }
        val scale = min(1f, maxDimension.toFloat() / largest.toFloat())
        val targetW = max(1, (w * scale).toInt())
        val targetH = max(1, (h * scale).toInt())
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    fun createDemoArtwork(size: Int = 512): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, size.toFloat(), size.toFloat(),
                intArrayOf(
                    Color.parseColor("#1D1640"),
                    Color.parseColor("#6D3B8E"),
                    Color.parseColor("#D45B7A"),
                    Color.parseColor("#F2A65A")
                ),
                floatArrayOf(0f, 0.38f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        orbPaint.color = Color.argb(95, 114, 239, 221)
        canvas.drawCircle(size * 0.28f, size * 0.32f, size * 0.26f, orbPaint)

        orbPaint.color = Color.argb(120, 255, 220, 170)
        canvas.drawCircle(size * 0.74f, size * 0.68f, size * 0.22f, orbPaint)

        orbPaint.color = Color.argb(215, 18, 12, 34)
        canvas.drawCircle(size * 0.50f, size * 0.50f, size * 0.16f, orbPaint)

        orbPaint.color = Color.argb(230, 245, 240, 255)
        canvas.drawCircle(size * 0.50f, size * 0.50f, size * 0.045f, orbPaint)
        return bmp
    }

    private fun darken(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun lighten(color: Int, amount: Float): Int {
        val r = (Color.red(color) + (255 - Color.red(color)) * amount).toInt().coerceIn(0, 255)
        val g = (Color.green(color) + (255 - Color.green(color)) * amount).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) + (255 - Color.blue(color)) * amount).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}
