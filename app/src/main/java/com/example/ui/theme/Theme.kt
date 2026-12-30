package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val InfernalColorScheme = darkColorScheme(
    primary = InfernalEmber,
    onPrimary = AbyssBlack,
    primaryContainer = ObsidianElevated,
    onPrimaryContainer = BoneIvory,
    secondary = BloodGem,
    onSecondary = BoneIvory,
    tertiary = InfernalGold,
    onTertiary = AbyssBlack,
    background = AbyssBlack,
    onBackground = BoneIvory,
    surface = ObsidianSurface,
    onSurface = BoneIvory,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = AshBone,
    outline = ObsidianBorder
)

private val InfernalShapes = Shapes(
    small = RoundedCornerShape(2.dp),
    medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(6.dp)
)

@Composable
fun InfernalWaveTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = InfernalColorScheme,
        typography = AppTypography,
        shapes = InfernalShapes,
        content = content
    )
}
