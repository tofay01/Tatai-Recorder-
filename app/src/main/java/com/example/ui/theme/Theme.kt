package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val TvStudioGoldColorScheme = darkColorScheme(
    primary = RecordCrimson,
    onPrimary = OnRecordCrimson,
    primaryContainer = RecordCrimsonDark,
    onPrimaryContainer = TextPrimary,
    secondary = LuxuryGold,
    onSecondary = OnGold,
    secondaryContainer = GoldContainer,
    onSecondaryContainer = GoldOuterHalo,
    tertiary = EmeraldReady,
    onTertiary = OnGold,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerHigh = ObsidianSurfaceBright,
    outline = ObsidianOutline,
    error = RecordCrimson,
    onError = OnRecordCrimson
)

private val TvShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TvScreenRecorderTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TvStudioGoldColorScheme,
        typography = TvTypography,
        shapes = TvShapes,
        content = content
    )
}
