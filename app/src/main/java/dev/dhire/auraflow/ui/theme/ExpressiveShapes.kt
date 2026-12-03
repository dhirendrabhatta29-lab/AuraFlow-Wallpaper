package dev.dhire.auraflow.ui.theme

import android.graphics.Matrix
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath

/**
 * Material 3 Expressive morphing polygon shape powered by androidx.graphics.shapes.
 * Smoothly morphs between an expressive rounded octagon/squircle (paused) and a
 * 10-petal scalloped floral burst (playing).
 */
class ExpressiveBurstMorphShape(
    private val progress: Float
) : Shape {

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val polyRest = RoundedPolygon(
            numVertices = 8,
            rounding = CornerRounding(radius = 0.42f, smoothing = 0.8f)
        )
        val polyActive = RoundedPolygon.star(
            numVerticesPerRadius = 10,
            innerRadius = 0.80f,
            rounding = CornerRounding(radius = 0.36f, smoothing = 0.7f),
            innerRounding = CornerRounding(radius = 0.36f, smoothing = 0.7f)
        )
        val morph = Morph(polyRest, polyActive)
        val androidPath = morph.toPath(progress.coerceIn(0f, 1f))
        val matrix = Matrix().apply {
            setScale(size.width * 0.5f, size.height * 0.5f)
            postTranslate(size.width * 0.5f, size.height * 0.5f)
        }
        androidPath.transform(matrix)
        return Outline.Generic(androidPath.asComposePath())
    }
}
