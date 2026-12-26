package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private fun oledDarkScheme(pureBlack: Boolean) = darkColorScheme(
    primary = SaffronGold,
    onPrimary = OnSaffronGold,
    primaryContainer = SaffronGoldContainer,
    onPrimaryContainer = OnSaffronContainer,
    secondary = EmeraldSignal,
    onSecondary = OnEmeraldSignal,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = OnEmeraldContainer,
    tertiary = LiveCoral,
    onTertiary = OledBlack,
    tertiaryContainer = LiveCoralContainer,
    onTertiaryContainer = OnLiveCoralContainer,
    background = if (pureBlack) OledBlack else ObsidianBg,
    onBackground = OffWhiteText,
    surface = if (pureBlack) OledBlack else ObsidianBg,
    onSurface = OffWhiteText,
    surfaceVariant = if (pureBlack) ObsidianSurface else ObsidianSurfaceVariant,
    onSurfaceVariant = MutedSlateText,
    surfaceContainerLowest = OledBlack,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceVariant,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineStrong,
    error = LiveCoral,
    onError = OledBlack,
    errorContainer = LiveCoralContainer,
    onErrorContainer = OnLiveCoralContainer,
)

private val HighContrastLightScheme = lightColorScheme(
    primary = DaylightPrimary,
    onPrimary = DaylightOnPrimary,
    primaryContainer = DaylightPrimaryContainer,
    onPrimaryContainer = DaylightOnPrimaryContainer,
    secondary = DaylightSecondary,
    onSecondary = DaylightOnSecondary,
    secondaryContainer = DaylightSecondaryContainer,
    onSecondaryContainer = DaylightOnSecondaryContainer,
    tertiary = LiveCoral,
    onTertiary = DaylightSurface,
    tertiaryContainer = LiveCoralContainer,
    onTertiaryContainer = OnLiveCoralContainer,
    background = DaylightBg,
    onBackground = DaylightText,
    surface = DaylightSurface,
    onSurface = DaylightText,
    surfaceVariant = DaylightSurfaceVariant,
    onSurfaceVariant = DaylightMutedText,
    outline = DaylightOutline,
    outlineVariant = DaylightOutline,
)

val ZemaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ZemaLiveTheme(
    useHighContrastLight: Boolean = false,
    usePureOledBlack: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (useHighContrastLight) {
        HighContrastLightScheme
    } else {
        oledDarkScheme(pureBlack = usePureOledBlack)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ZemaTypography,
        shapes = ZemaShapes,
        content = content,
    )
}
