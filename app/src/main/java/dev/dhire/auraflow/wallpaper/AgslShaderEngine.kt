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
import dev.dhire.auraflow.domain.model.LivingArtMode
import dev.dhire.auraflow.domain.model.PaletteColors
import kotlin.math.max

/**
 * Hardware-accelerated Android 13+ (API 33+) AGSL RuntimeShader engine.
 * Designed specifically so low-resolution third-party MediaSession album covers
 * transform into crisp, intentional, artifact-free procedural visual art.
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

            float vig = 1.0 - smoothstep(0.35, 1.18, length(p));
            col.rgb *= (0.72 + 0.28 * vig) * uBrightness;
            float grain = (hash21(fragCoord + fract(uTime) * 37.0) - 0.5) * 0.018;
            col.rgb = clamp(col.rgb + grain, 0.0, 1.0);
            return half4(col.rgb, 1.0);
        }
    """

    /**
     * Multi-mode Living Art AGSL shader:
     * uMode == 0: Pixel Ripples (quantized pixel tiles moving & pulsing along interference ripples)
     * uMode == 1: Voronoi Glass (animated stained-glass cellular mosaic sampling the artwork)
     * uMode == 2: Halftone Pulse (pop-art / dot-matrix luminance-scaled circular dots with wave sweep)
     * uMode == 3: Chromatic Silk (domain-warped silk folds + subtle RGB prism dispersion)
     * uMode == 4: Fluid Lava (Apple-Music-inspired multi-orb metaball plasma + film grain)
     */
    private const val LIVING_ART_MULTI_AGSL = """
        uniform shader uArtwork;
        uniform shader uBlurArt;
        uniform float2 uResolution;
        uniform float uTime;
        uniform float uActivity;
        uniform float uBrightness;
        uniform float uDensity;
        uniform float uMode;
        uniform float4 uColPrimary;
        uniform float4 uColSecondary;
        uniform float4 uColTertiary;
        uniform float4 uColBg;

        float2 hash22(float2 p) {
            p = float2(dot(p, float2(127.1, 311.7)), dot(p, float2(269.5, 183.3)));
            return fract(sin(p) * 43758.5453);
        }

        float hash21(float2 p) {
            p = fract(p * float2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        half4 main(float2 fragCoord) {
            float2 res = max(uResolution, float2(1.0));
            float2 uv = fragCoord / res;
            float t = uTime;
            float act = uActivity;

            // Mode 0: PIXEL RIPPLES
            if (uMode < 0.5) {
                float cellPx = mix(54.0, 16.0, uDensity);
                float2 cellIdx = floor(fragCoord / cellPx);
                float2 cellCenter = (cellIdx + 0.5) * cellPx;
                float2 cellLocal = fract(fragCoord / cellPx) - 0.5;

                float2 normCenter = cellCenter / res - 0.5;
                float dist1 = length(normCenter - float2(-0.18 * sin(t * 0.45), -0.15 * cos(t * 0.38)));
                float dist2 = length(normCenter - float2(0.22 * cos(t * 0.35), 0.20 * sin(t * 0.42)));

                float wave1 = sin(dist1 * 18.0 - t * 3.2);
                float wave2 = cos(dist2 * 15.0 - t * 2.6);
                float ripple = (wave1 + wave2) * 0.5 * act;

                // Displace each pixel block along the ripple normal
                float2 dir = normalize(normCenter + float2(0.0001));
                float2 samplePt = cellCenter + dir * (ripple * cellPx * 1.35);
                half4 col = uArtwork.eval(samplePt);

                // Crisp rounded-square tile gap + dynamic ripple height shading
                float tileRadius = mix(0.45, 0.39, abs(ripple) * 0.65);
                float dBox = length(max(abs(cellLocal) - (tileRadius - 0.08), 0.0)) - 0.08;
                float tileMask = 1.0 - smoothstep(-0.04, 0.04, dBox);

                col.rgb *= half(0.88 + 0.24 * ripple);
                half3 gapCol = half3(uColBg.rgb * 0.55);
                half3 outRgb = mix(gapCol, col.rgb, half(tileMask)) * half(uBrightness);
                return half4(clamp(outRgb, half3(0.0), half3(1.0)), 1.0);
            }

            // Mode 1: VORONOI GLASS
            if (uMode < 1.5) {
                float gridScale = mix(6.5, 16.0, uDensity);
                float aspect = res.x / res.y;
                float2 st = float2(uv.x * aspect, uv.y) * gridScale;
                float2 iSt = floor(st);
                float2 fSt = fract(st);

                float minDist = 8.0;
                float2 bestCellPt = st;
                for (int y = -1; y <= 1; y++) {
                    for (int x = -1; x <= 1; x++) {
                        float2 neighbor = float2(float(x), float(y));
                        float2 rnd = hash22(iSt + neighbor);
                        float2 anim = 0.5 + 0.38 * sin(t * 0.85 * act + 6.2831 * rnd);
                        float2 diff = neighbor + anim - fSt;
                        float d = length(diff);
                        if (d < minDist) {
                            minDist = d;
                            bestCellPt = iSt + neighbor + anim;
                        }
                    }
                }

                float2 sampleUv = float2(bestCellPt.x / (gridScale * aspect), bestCellPt.y / gridScale);
                half4 cellCol = uArtwork.eval(sampleUv * res);

                // Subtle glass bevel glow near cell edges
                float edgeHighlight = smoothstep(0.42, 0.72, minDist);
                cellCol.rgb += half3(edgeHighlight * 0.14 * act);
                cellCol.rgb *= half(uBrightness);
                return half4(clamp(cellCol.rgb, half3(0.0), half3(1.0)), 1.0);
            }

            // Mode 2: HALFTONE PULSE
            if (uMode < 2.5) {
                float cellPx = mix(42.0, 14.0, uDensity);
                float2 cellIdx = floor(fragCoord / cellPx);
                float2 cellCenter = (cellIdx + 0.5) * cellPx;
                float2 local = (fragCoord - cellCenter) / (cellPx * 0.5);

                float2 normPos = cellCenter / res - 0.5;
                float wave = 0.5 + 0.5 * sin(length(normPos) * 14.0 - t * 2.8 * act);

                half4 col = uArtwork.eval(cellCenter);
                float luma = dot(float3(col.rgb), float3(0.299, 0.587, 0.114));
                float dotRadius = clamp(mix(0.32, 0.94, luma * 0.7 + wave * 0.3 * act), 0.22, 0.96);

                float dist = length(local);
                float dotMask = 1.0 - smoothstep(dotRadius - 0.10, dotRadius + 0.06, dist);

                half3 bgTone = half3(uColBg.rgb * 0.45);
                half3 dotTone = col.rgb * half(1.12);
                half3 outRgb = mix(bgTone, dotTone, half(dotMask)) * half(uBrightness);
                return half4(clamp(outRgb, half3(0.0), half3(1.0)), 1.0);
            }

            // Mode 3: CHROMATIC SILK
            if (uMode < 3.5) {
                float2 p = uv - 0.5;
                float freq = mix(3.2, 6.5, uDensity);
                float warpAmp = (0.025 + 0.035 * act);
                float2 flow = float2(
                    sin(p.y * freq + t * 0.85) + cos(p.x * (freq * 0.8) - t * 0.65),
                    cos(p.x * freq + t * 0.75) + sin(p.y * (freq * 0.85) + t * 0.60)
                ) * warpAmp;

                float disp = 0.012 * act;
                half4 cR = uBlurArt.eval((uv + flow + float2(disp, 0.0)) * res);
                half4 cG = uBlurArt.eval((uv + flow) * res);
                half4 cB = uBlurArt.eval((uv + flow - float2(disp, 0.0)) * res);
                half3 silk = half3(cR.r, cG.g, cB.b);

                float fold = 0.5 + 0.5 * sin((p.x + p.y + flow.x * 4.0) * 6.0 + t);
                silk += half3(pow(fold, 3.0) * 0.12 * act);
                silk *= half(uBrightness);
                return half4(clamp(silk, half3(0.0), half3(1.0)), 1.0);
            }

            // Mode 4: FLUID LAVA (Metaball Plasma using Album Palette + Blurred Art)
            float2 aspectUv = float2((uv.x - 0.5) * (res.x / res.y), uv.y - 0.5);
            float2 b1 = float2(0.26 * sin(t * 0.52), 0.24 * cos(t * 0.41));
            float2 b2 = float2(0.28 * cos(t * 0.44), -0.22 * sin(t * 0.57));
            float2 b3 = float2(-0.22 * sin(t * 0.37), 0.26 * sin(t * 0.48));

            float rScale = mix(0.28, 0.18, uDensity);
            float m1 = (rScale * rScale) / max(dot(aspectUv - b1, aspectUv - b1), 0.004);
            float m2 = (rScale * rScale) / max(dot(aspectUv - b2, aspectUv - b2), 0.004);
            float m3 = (rScale * rScale) / max(dot(aspectUv - b3, aspectUv - b3), 0.004);

            half4 artBase = uBlurArt.eval(fragCoord);
            float4 lava = uColBg;
            lava = mix(lava, uColSecondary, clamp(m1 * 0.45, 0.0, 1.0));
            lava = mix(lava, uColPrimary, clamp(m2 * 0.42, 0.0, 1.0));
            lava = mix(lava, uColTertiary, clamp(m3 * 0.38, 0.0, 1.0));

            half3 combined = mix(artBase.rgb, half3(lava.rgb), half(0.62));
            float grain = (hash21(fragCoord + fract(t) * 29.0) - 0.5) * 0.02;
            combined = clamp((combined + half3(grain)) * half(uBrightness), half3(0.0), half3(1.0));
            return half4(combined, 1.0);
        }
    """

    private const val LIQUID_GLASS_LENS_AGSL = """
        uniform shader uBackdrop;
        uniform shader uArtwork;
        uniform float4 uRect;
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

            float2 n = p / max(halfSize, float2(1.0));
            float r2 = dot(n, n);

            float rimBand = smoothstep(0.45, 1.0, sqrt(r2));
            float2 refractShift = n * rimBand * (26.0 * uGlass);

            float dissolvePulse = 0.5 + 0.5 * sin(uTime * 0.55);
            float edgeBlurFactor = smoothstep(0.48 - 0.12 * dissolvePulse * uActivity, 1.04, sqrt(r2));

            float disp = 4.5 * uGlass * rimBand;
            half4 artR = uArtwork.eval(fragCoord - refractShift - n * disp);
            half4 artG = uArtwork.eval(fragCoord - refractShift);
            half4 artB = uArtwork.eval(fragCoord - refractShift + n * disp);
            half4 refractedArt = half4(artR.r, artG.g, artB.b, 1.0);

            half4 bgBlur = uBackdrop.eval(fragCoord + refractShift * 0.5);
            half4 cardCol = mix(refractedArt, bgBlur, half(edgeBlurFactor * 0.72));

            float bevel = smoothstep(-14.0, 0.0, dist) * insideMask;
            float angleLight = clamp(dot(normalize(n + float2(0.0001)), normalize(float2(-0.7, -0.75))), 0.0, 1.0);
            float bottomBounce = clamp(dot(normalize(n + float2(0.0001)), normalize(float2(0.65, 0.75))), 0.0, 1.0);
            float specular = bevel * (pow(angleLight, 2.2) * 0.42 + pow(bottomBounce, 3.0) * 0.22) * uGlass;

            cardCol.rgb = cardCol.rgb * half(uBrightness) + half3(specular);

            float outerGlow = (1.0 - smoothstep(0.0, 28.0, dist)) * (1.0 - insideMask);
            half4 base = uBackdrop.eval(fragCoord);
            base.rgb *= half(1.0 - outerGlow * 0.22);

            return mix(base, half4(clamp(cardCol.rgb, half3(0.0), half3(1.0)), 1.0), half(insideMask));
        }
    """

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    class SessionShaders {
        private val fluidShader by lazy { RuntimeShader(FLUID_MESH_AGSL) }
        private val livingArtShader by lazy { RuntimeShader(LIVING_ART_MULTI_AGSL) }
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

        fun drawLivingArtMode(
            canvas: Canvas,
            w: Float,
            h: Float,
            artwork: Bitmap,
            blurArt: Bitmap,
            palette: PaletteColors,
            mode: LivingArtMode,
            density: Float,
            timeSec: Float,
            activity: Float,
            brightness: Float
        ): Boolean {
            if (!canvas.isHardwareAccelerated || artwork.isRecycled || blurArt.isRecycled) return false
            return runCatching {
                val artShader = buildCenterCropShader(artwork, w, h, 1.08f, 0f, 0f)
                val blurShader = buildCenterCropShader(blurArt, w, h, 1.12f, 0f, 0f)

                val modeIndex = when (mode) {
                    LivingArtMode.PIXEL_RIPPLES -> 0f
                    LivingArtMode.VORONOI_GLASS -> 1f
                    LivingArtMode.HALFTONE_WAVE -> 2f
                    LivingArtMode.CHROMATIC_SILK -> 3f
                    LivingArtMode.FLUID_LAVA -> 4f
                }

                livingArtShader.setInputShader("uArtwork", artShader)
                livingArtShader.setInputShader("uBlurArt", blurShader)
                livingArtShader.setFloatUniform("uResolution", w, h)
                livingArtShader.setFloatUniform("uTime", timeSec)
                livingArtShader.setFloatUniform("uActivity", activity)
                livingArtShader.setFloatUniform("uBrightness", brightness)
                livingArtShader.setFloatUniform("uDensity", density.coerceIn(0.2f, 1.0f))
                livingArtShader.setFloatUniform("uMode", modeIndex)
                setColorUniform(livingArtShader, "uColBg", palette.background)
                setColorUniform(livingArtShader, "uColPrimary", palette.primary)
                setColorUniform(livingArtShader, "uColSecondary", palette.secondary)
                setColorUniform(livingArtShader, "uColTertiary", palette.tertiary)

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
