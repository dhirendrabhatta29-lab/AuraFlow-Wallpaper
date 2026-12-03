package dev.dhire.auraflow.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.dhire.auraflow.domain.model.PaletteColors

@Composable
fun AuraFlowExpressiveTheme(
    palette: PaletteColors,
    content: @Composable () -> Unit
) {
    val seedPrimary = Color(palette.primary)
    val seedSecondary = Color(palette.secondary)
    val seedTertiary = Color(palette.tertiary)
    val seedBg = Color(palette.background)

    val primary = lerp(seedPrimary, Color.White, 0.34f)
    val primaryContainer = lerp(seedPrimary, Color.Black, 0.48f)
    val surface = lerp(seedBg, Color(0xFF0E0D14), 0.58f)
    val surfaceHigh = lerp(seedSecondary, Color(0xFF1E1B2B), 0.55f)
    val surfaceHighest = lerp(seedPrimary, Color(0xFF2B263B), 0.72f)

    val colorScheme = darkColorScheme(
        primary = primary,
        onPrimary = Color(0xFF140D24),
        primaryContainer = primaryContainer,
        onPrimaryContainer = Color(0xFFF3EEFF),
        secondary = lerp(seedTertiary, Color.White, 0.30f),
        onSecondary = Color(0xFF1A1026),
        secondaryContainer = surfaceHigh,
        onSecondaryContainer = Color(0xFFEAE4F8),
        tertiary = lerp(seedTertiary, Color(0xFFFFD8E4), 0.25f),
        background = surface,
        onBackground = Color(0xFFF5F3FA),
        surface = surface,
        onSurface = Color(0xFFF5F3FA),
        surfaceVariant = surfaceHighest,
        onSurfaceVariant = Color(0xFFC9C2DA),
        outline = Color(0x44FFFFFF)
    )

    val expressiveShapes = Shapes(
        small = RoundedCornerShape(14.dp),
        medium = RoundedCornerShape(22.dp),
        large = RoundedCornerShape(30.dp),
        extraLarge = RoundedCornerShape(36.dp)
    )

    val expressiveTypography = Typography(
        headlineMedium = TextStyle(
            fontWeight = FontWeight.Bold,
            fontSize = 26.sp,
            letterSpacing = (-0.5).sp
        ),
        titleMedium = TextStyle(
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            letterSpacing = 0.sp
        ),
        labelLarge = TextStyle(
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            letterSpacing = 0.2.sp
        ),
        bodySmall = TextStyle(
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp
        )
    )

    MaterialTheme(
        colorScheme = colorScheme,
        shapes = expressiveShapes,
        typography = expressiveTypography,
        content = content
    )
}
