package dev.dhire.auraflow.wallpaper

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import dev.dhire.auraflow.domain.model.PaletteColors
import kotlin.math.max

/**
 * Hardware-accelerated Android 13+ (API 33+) AGSL RuntimeShader engine.
 * Provides:
 *  1. Domain-warped 4-color Palette fluid mesh with subtle OLED anti-banding grain.
 *  2. Organic liquid-flow artwork distortion with gentle chromatic shimmer.
 *  3. Liquid-glass refractive squircle lens with edge dispersion & specular rim highlights.
 */
object AgslShaderEngine {

    val isSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    private const val FLUID_MESH_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float uActivity;
        uniform float uBrightness;
        uniform float4 uColBg;
        uniform float4 uColPrimary;
        uniform float4 uColSecondary;
        uniform float4 uColTertiary;

        float hash21(float2 p) {
            p = fract(p * float2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uResolution, float2(1.0));
            float aspect = uResolution.x / max(uResolution.y, 1.0);
            float2 p = float2((uv.x - 0.5) * aspect, uv.y - 0.5);

            float t = uTime * 0.55;
            float amp = 0.22 + 0.38 * uActivity;

            // Domain-warped fluid coordinates
            float2 q = float2(
                sin(p.y * 3.1 + t * 0.9) + cos(p.x * 2.4 - t * 0.7),
                cos(p.x * 3.0 + t * 0.8) + sin(p.y * 2.6 + t * 0.6)
            ) * amp;

            float2 r = float2(
                sin((p.x + q.x) * 2.8 - t * 0.65),
                cos((p.y + q.y) * 2.9 + t * 0.75)
            ) * (0.35 * amp);

            float f1 = smoothstep(-0.85, 0.95, p.x + q.x * 0.6 + r.x);
            float f2 = smoothstep(-0.75, 0.90, p.y + q.y * 0.6 + r.y);
            float ribbon = 0.5 + 0.5 * sin((p.x + p.y + q.x - q.y) * 3.4 + t);

            float4 c1 = mix(uColBg, uColSecondary, f1);
            float4 c2 = mix(uColPrimary, uColTertiary, f2);
            float4 col = mix(c1, c2, ribbon * (0.45 + 0.35 * uActivity));

            // Subtle radial vignette + OLED dithering grain
            float vig = 1.0 - smoothstep(0.35, 1.18, length(p));
            col.rgb *= (0.72 + 0.28 * vig) * uBrightness;
            float grain = (hash21(fragCoord + fract(uTime) * 37.0) - 0.5) * 0.018;
            col.rgb = clamp(col.rgb + grain, 0.0, 1.0);
            return half4(col.rgb, 1.0);
        }
    """

    private const val LIVING_ART_AGSL = """
        uniform shader uArtwork;
        uniform shader uBlurArt;
        uniform float2 uResolution;
        uniform float uTime;
        uniform float uActivity;
        uniform float uBrightness;
        uniform float uGlass;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uResolution, float2(1.0));
            float2 centered = uv - 0.5;

            float t = uTime * 0.62;
            float waveAmp = (0.008 + 0.014 * uGlass) * uActivity;

            // Smooth organic silk displacement
            float2 offset = float2(
                sin(uv.y * 6.5 + t) * cos(uv.x * 4.2 - t * 0.7),
                cos(uv.x * 6.0 + t * 0.85) * sin(uv.y * 4.5 + t * 0.6)
            ) * waveAmp;

            float2 sampleCoord = fragCoord + offset * uResolution;
            half4 sharp = uArtwork.eval(sampleCoord);
            half4 soft = uBlurArt.eval(fragCoord - offset * uResolution * 0.75);

            // Edge aura blend
            float edge = smoothstep(0.28, 0.74, length(centered));
            float auraMix = clamp(edge * (0.25 + 0.30 * uActivity), 0.0, 0.65);
            half4 color = mix(sharp, soft, half(auraMix));

            // Subtle breathing light sweep
            float sweep = 0.5 + 0.5 * sin((centered.x * 2.2 - centered.y * 1.8) + t * 0.9);
            color.rgb += half3(sweep * 0.045 * uActivity * uGlass);
            color.rgb *= half(uBrightness);
            return half4(clamp(color.rgb, half3(0.0), half3(1.0)), 1.0);
        }
    """

    private const val LIQUID_GLASS_LENS_AGSL = """
        uniform shader uBackdrop;
        uniform shader uArtwork;
        uniform float4 uRect;      // left, top, right, bottom
        uniform float uCorner;
        uniform float uTime;
        uniform float uActivity;
        uniform float uGlass;
        uniform float uBrightness;

        float sdRoundRect(float2 p, float2 halfSize, float r) {
            float2 q = abs(p) - halfSize + r;
            return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
        }

        half4 main(float2 fragCoord) {
            float2 center = 0.5 * (uRect.xy + uRect.zw);
            float2 halfSize = 0.5 * (uRect.zw - uRect.xy);
            float2 p = fragCoord - center;

            float dist = sdRoundRect(p, halfSize, uCorner);
            float insideMask = 1.0 - smoothstep(-2.0, 2.0, dist);

            // Normalized position inside card [-1..1]
            float2 n = p / max(halfSize, float2(1.0));
            float r2 = dot(n, n);

            // Refractive edge lens bend (strongest near squircle rim)
            float rimBand = smoothstep(0.45, 1.0, sqrt(r2));
            float2 refractShift = n * rimBand * (26.0 * uGlass);

            // Slow radial dissolution from crisp center art into blurred aura at edges
            float dissolvePulse = 0.5 + 0.5 * sin(uTime * 0.55);
            float edgeBlurFactor = smoothstep(0.48 - 0.12 * dissolvePulse * uActivity, 1.04, sqrt(r2));

            // Subtle chromatic dispersion on glass rim
            float disp = 4.5 * uGlass * rimBand;
            half4 artR = uArtwork.eval(fragCoord - refractShift - n * disp);
            half4 artG = uArtwork.eval(fragCoord - refractShift);
            half4 artB = uArtwork.eval(fragCoord - refractShift + n * disp);
            half4 refractedArt = half4(artR.r, artG.g, artB.b, 1.0);

            half4 bgBlur = uBackdrop.eval(fragCoord + refractShift * 0.5);
            half4 cardCol = mix(refractedArt, bgBlur, half(edgeBlurFactor * 0.72));

            // Specular liquid-glass rim highlight (top-left & bottom-right)
            float bevel = smoothstep(-14.0, 0.0, dist) * insideMask;
            float angleLight = clamp(dot(normalize(n + float2(0.0001)), normalize(float2(-0.7, -0.75))), 0.0, 1.0);
            float bottomBounce = clamp(dot(normalize(n + float2(0.0001)), normalize(float2(0.65, 0.75))), 0.0, 1.0);
            float specular = bevel * (pow(angleLight, 2.2) * 0.42 + pow(bottomBounce, 3.0) * 0.22) * uGlass;

            cardCol.rgb = cardCol.rgb * half(uBrightness) + half3(specular);

            // Outer soft glass drop shadow / halo
            float outerGlow = (1.0 - smoothstep(0.0, 28.0, dist)) * (1.0 - insideMask);
            half4 base = uBackdrop.eval(fragCoord);
            base.rgb *= half(1.0 - outerGlow * 0.22);

            return mix(base, half4(clamp(cardCol.rgb, half3(0.0), half3(1.0)), 1.0), half(insideMask));
        }
    """

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    class SessionShaders {
        private val fluidShader by lazy { RuntimeShader(FLUID_MESH_AGSL) }
        private val livingArtShader by lazy { RuntimeShader(LIVING_ART_AGSL) }
        private val liquidGlassShader by lazy { RuntimeShader(LIQUID_GLASS_LENS_AGSL) }

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val matrix = Matrix()

        fun drawFluidMesh(
            canvas: Canvas,
            w: Float,
            h: Float,
            timeSec: Float,
            activity: Float,
            brightness: Float,
            palette: PaletteColors
        ): Boolean {
            if (!canvas.isHardwareAccelerated) return false
            return runCatching {
                fluidShader.setFloatUniform("uResolution", w, h)
                fluidShader.setFloatUniform("uTime", timeSec)
                fluidShader.setFloatUniform("uActivity", activity)
                fluidShader.setFloatUniform("uBrightness", brightness)
                setColorUniform(fluidShader, "uColBg", palette.background)
                setColorUniform(fluidShader, "uColPrimary", palette.primary)
                setColorUniform(fluidShader, "uColSecondary", palette.secondary)
                setColorUniform(fluidShader, "uColTertiary", palette.tertiary)

                paint.shader = fluidShader
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.shader = null
                true
            }.getOrDefault(false)
        }

        fun drawLivingArtwork(
            canvas: Canvas,
            w: Float,
            h: Float,
            artwork: Bitmap,
            blurArt: Bitmap,
            timeSec: Float,
            activity: Float,
            brightness: Float,
            glassIntensity: Float,
            scale: Float,
            dx: Float,
            dy: Float
        ): Boolean {
            if (!canvas.isHardwareAccelerated || artwork.isRecycled || blurArt.isRecycled) return false
            return runCatching {
                val artShader = buildCenterCropShader(artwork, w, h, scale, dx, dy)
                val blurShader = buildCenterCropShader(blurArt, w, h, scale + 0.08f, -dx * 0.8f, -dy * 0.8f)

                livingArtShader.setInputShader("uArtwork", artShader)
                livingArtShader.setInputShader("uBlurArt", blurShader)
                livingArtShader.setFloatUniform("uResolution", w, h)
                livingArtShader.setFloatUniform("uTime", timeSec)
                livingArtShader.setFloatUniform("uActivity", activity)
                livingArtShader.setFloatUniform("uBrightness", brightness)
                livingArtShader.setFloatUniform("uGlass", glassIntensity)

                paint.shader = livingArtShader
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.shader = null
                true
            }.getOrDefault(false)
        }

        fun drawLiquidGlassCenterCard(
            canvas: Canvas,
            w: Float,
            h: Float,
            backdropBlur: Bitmap,
            artwork: Bitmap,
            cardRect: RectF,
            cornerRadius: Float,
            timeSec: Float,
            activity: Float,
            glassIntensity: Float,
            brightness: Float,
            bgScale: Float,
            bgDx: Float,
            bgDy: Float
        ): Boolean {
            if (!canvas.isHardwareAccelerated || backdropBlur.isRecycled || artwork.isRecycled) return false
            return runCatching {
                val bgShader = buildCenterCropShader(backdropBlur, w, h, bgScale, bgDx, bgDy)
                val artShader = buildRectFitShader(artwork, cardRect)

                liquidGlassShader.setInputShader("uBackdrop", bgShader)
                liquidGlassShader.setInputShader("uArtwork", artShader)
                liquidGlassShader.setFloatUniform(
                    "uRect",
                    cardRect.left,
                    cardRect.top,
                    cardRect.right,
                    cardRect.bottom
                )
                liquidGlassShader.setFloatUniform("uCorner", cornerRadius)
                liquidGlassShader.setFloatUniform("uTime", timeSec)
                liquidGlassShader.setFloatUniform("uActivity", activity)
                liquidGlassShader.setFloatUniform("uGlass", glassIntensity)
                liquidGlassShader.setFloatUniform("uBrightness", brightness)

                paint.shader = liquidGlassShader
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.shader = null
                true
            }.getOrDefault(false)
        }

        private fun buildCenterCropShader(
            bmp: Bitmap,
            viewW: Float,
            viewH: Float,
            scale: Float,
            dx: Float,
            dy: Float
        ): BitmapShader {
            val shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val bw = bmp.width.toFloat().coerceAtLeast(1f)
            val bh = bmp.height.toFloat().coerceAtLeast(1f)
            val s = max(viewW / bw, viewH / bh) * scale
            val tx = (viewW - bw * s) * 0.5f + dx
            val ty = (viewH - bh * s) * 0.5f + dy
            matrix.reset()
            matrix.setScale(s, s)
            matrix.postTranslate(tx, ty)
            shader.setLocalMatrix(matrix)
            return shader
        }

        private fun buildRectFitShader(bmp: Bitmap, rect: RectF): BitmapShader {
            val shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val bw = bmp.width.toFloat().coerceAtLeast(1f)
            val bh = bmp.height.toFloat().coerceAtLeast(1f)
            val s = max(rect.width() / bw, rect.height() / bh)
            val tx = rect.centerX() - (bw * s) * 0.5f
            val ty = rect.centerY() - (bh * s) * 0.5f
            matrix.reset()
            matrix.setScale(s, s)
            matrix.postTranslate(tx, ty)
            shader.setLocalMatrix(matrix)
            return shader
        }

        private fun setColorUniform(shader: RuntimeShader, name: String, color: Int) {
            shader.setFloatUniform(
                name,
                Color.red(color) / 255f,
                Color.green(color) / 255f,
                Color.blue(color) / 255f,
                1f
            )
        }
    }
}
