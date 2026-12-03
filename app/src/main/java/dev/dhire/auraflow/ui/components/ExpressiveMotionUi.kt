package dev.dhire.auraflow.ui.components

import android.graphics.Bitmap
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import dev.dhire.auraflow.domain.model.PaletteColors
import dev.dhire.auraflow.wallpaper.FastBlurUtil

object AuraHaptics {
    fun click(view: View, enabled: Boolean) {
        if (!enabled) return
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else HapticFeedbackConstants.CONTEXT_CLICK
        view.performHapticFeedback(code)
    }

    fun tick(view: View, enabled: Boolean) {
        if (!enabled) return
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
        } else HapticFeedbackConstants.CLOCK_TICK
        view.performHapticFeedback(code)
    }
}

/**
 * Full-bleed live blurred album-art atmospheric backdrop behind the entire app UI.
 */
@Composable
fun LiveBlurredAppBackdrop(
    artwork: Bitmap?,
    palette: PaletteColors,
    modifier: Modifier = Modifier
) {
    val blurredBmp = remember(artwork) {
        artwork?.takeIf { !it.isRecycled }?.let { FastBlurUtil.createBlurredCopy(it, 96, 18) }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (blurredBmp != null) {
            Image(
                bitmap = blurredBmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(42.dp) else Modifier)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(palette.secondary), Color(palette.background))
                        )
                    )
            )
        }

        // Translucent deep smoked veil for crisp Material 3 Expressive contrast
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xA60B0A12),
                            Color(0xCC0D0C15),
                            Color(0xE00A0910)
                        )
                    )
                )
        )
    }
}

/**
 * Tactile Material 3 Expressive Frosted Tile with spring-press physics + haptic feedback.
 */
@Composable
fun ExpressiveGlassTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    hapticsEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
        label = "tileScale"
    )

    val bg = if (highlighted) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    } else {
        Color.White.copy(alpha = 0.075f)
    }

    val borderBrush = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = if (highlighted) 0.34f else 0.16f),
            Color.White.copy(alpha = 0.04f)
        )
    )

    Column(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(26.dp))
            .background(bg)
            .border(1.dp, borderBrush, RoundedCornerShape(26.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                AuraHaptics.click(view, hapticsEnabled)
                onClick()
            }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                    else Color.White.copy(alpha = 0.10f)
                )
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) MaterialTheme.colorScheme.primary else Color.White,
                modifier = Modifier.size(20.dp)
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.68f),
                maxLines = 1
            )
        }
    }
}

/**
 * Tactile Slider that emits crisp haptic detent ticks as you scrub across values.
 */
@Composable
fun TactileExpressiveSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    hapticsEnabled: Boolean,
    onValueChange: (Float) -> Unit,
    icon: ImageVector? = null,
    steps: Int = 0
) {
    val view = LocalView.current
    var lastBucket by remember { mutableIntStateOf(-1) }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(label, style = MaterialTheme.typography.titleMedium, color = Color.White)
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = { next ->
                val norm = ((next - range.start) / (range.endInclusive - range.start).coerceAtLeast(0.001f))
                val bucket = (norm * 20f).toInt()
                if (bucket != lastBucket) {
                    lastBucket = bucket
                    AuraHaptics.tick(view, hapticsEnabled)
                }
                onValueChange(next)
            },
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = Color.White.copy(alpha = 0.16f)
            )
        )
    }
}
