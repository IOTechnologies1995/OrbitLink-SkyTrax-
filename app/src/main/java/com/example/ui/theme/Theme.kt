package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val NightSkyColorScheme = darkColorScheme(
    primary = CyanElectric,
    onPrimary = PitchBlack,
    primaryContainer = CyanSubtleDark,
    onPrimaryContainer = CyanElectric,
    secondary = SlateLight,
    onSecondary = PitchBlack,
    secondaryContainer = CharcoalElevated,
    onSecondaryContainer = PureWhite,
    tertiary = CyanBright,
    onTertiary = PitchBlack,
    tertiaryContainer = CyanDarkTeal,
    onTertiaryContainer = PureWhite,
    background = PitchBlack,
    onBackground = PureWhite,
    surface = SpaceObsidian,
    onSurface = PureWhite,
    surfaceVariant = CharcoalSurface,
    onSurfaceVariant = SlateMid,
    surfaceContainerLowest = PitchBlack,
    surfaceContainerLow = SpaceObsidian,
    surfaceContainer = CharcoalSurface,
    surfaceContainerHigh = CharcoalElevated,
    surfaceContainerHighest = CharcoalHigh,
    outline = BorderDark,
    outlineVariant = SlateDim,
    error = PureWhite,
    onError = PitchBlack,
    errorContainer = CharcoalHigh,
    onErrorContainer = CyanElectric
)

private val DaylightColorScheme = lightColorScheme(
    primary = CyanDeep,
    onPrimary = PureWhite,
    primaryContainer = CyanSubtleLight,
    onPrimaryContainer = CyanDarkTeal,
    secondary = SlateDim,
    onSecondary = PureWhite,
    secondaryContainer = DaylightVariant,
    onSecondaryContainer = SpaceObsidian,
    tertiary = CyanBright,
    onTertiary = PitchBlack,
    tertiaryContainer = CyanSubtleLight,
    onTertiaryContainer = CyanDarkTeal,
    background = DaylightBg,
    onBackground = SpaceObsidian,
    surface = DaylightSurface,
    onSurface = SpaceObsidian,
    surfaceVariant = DaylightVariant,
    onSurfaceVariant = SlateDim,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = DaylightBg,
    surfaceContainer = DaylightSurface,
    surfaceContainerHigh = DaylightVariant,
    surfaceContainerHighest = DaylightHigh,
    outline = BorderLight,
    outlineVariant = SlateLight,
    error = PitchBlack,
    onError = PureWhite,
    errorContainer = DaylightHigh,
    onErrorContainer = CyanDeep
)

val OrbitLinkShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun OrbitLinkTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) NightSkyColorScheme else DaylightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = OrbitLinkTypography,
        shapes = OrbitLinkShapes,
        content = content
    )
}
