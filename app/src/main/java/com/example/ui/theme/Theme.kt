package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val IroncrownDarkColorScheme = darkColorScheme(
    primary = BurnishedGold,
    onPrimary = ObsidianNight,
    primaryContainer = WornLeather,
    onPrimaryContainer = PaleGold,
    secondary = CrimsonBanner,
    onSecondary = WarmParchment,
    secondaryContainer = DeepCrimson,
    onSecondaryContainer = WarmParchment,
    tertiary = RoyalBlue,
    onTertiary = WarmParchment,
    background = ObsidianNight,
    onBackground = WarmParchment,
    surface = ForgedIron,
    onSurface = WarmParchment,
    surfaceVariant = SmokedBronze,
    onSurfaceVariant = AgedScroll,
    surfaceContainerLowest = ObsidianNight,
    surfaceContainerLow = ForgedIron,
    surfaceContainer = SmokedBronze,
    surfaceContainerHigh = WornLeather,
    surfaceContainerHighest = IronBorder,
    outline = IronBorder,
    outlineVariant = Color(0xFF332B23),
    error = CrimsonBanner,
    onError = WarmParchment
)

val IroncrownShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun IroncrownTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = IroncrownDarkColorScheme,
        typography = IroncrownTypography,
        shapes = IroncrownShapes,
        content = content
    )
}
