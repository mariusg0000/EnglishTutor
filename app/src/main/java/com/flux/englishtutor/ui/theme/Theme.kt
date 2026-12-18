/*
 * App theme: the brand color schemes (light and dark), Plus Jakarta Sans typography, and shapes.
 * HOW: The brand scheme applies on every Android version; dynamic (wallpaper) color is not used, so
 * the app keeps its own colorful identity. The font is a bundled variable font (SIL OFL, license in
 * assets/licenses/); each declared weight selects that value on the font's weight axis.
 */
package com.flux.englishtutor.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.flux.englishtutor.R

// Deep teal, indigo and muted coral on cool neutral surfaces.
private val LightColors = lightColorScheme(
    primary = Color(0xFF0B6E66),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB4EFE6),
    onPrimaryContainer = Color(0xFF00201D),
    secondary = Color(0xFF4B5BB8),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDFE1FF),
    onSecondaryContainer = Color(0xFF0B1A63),
    tertiary = Color(0xFFA8503A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDBD1),
    onTertiaryContainer = Color(0xFF3B0A00),
    background = Color(0xFFF6F9F8),
    onBackground = Color(0xFF171D1C),
    surface = Color(0xFFF6F9F8),
    onSurface = Color(0xFF171D1C),
    surfaceVariant = Color(0xFFDAE5E2),
    onSurfaceVariant = Color(0xFF3F4947),
    outline = Color(0xFF6F7977),
    outlineVariant = Color(0xFFBEC9C6),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBFCFC),
    surfaceContainer = Color(0xFFEDF1F0),
    surfaceContainerHigh = Color(0xFFE6EBEA),
    surfaceContainerHighest = Color(0xFFDFE5E3),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7DD8CC),
    onPrimary = Color(0xFF003733),
    primaryContainer = Color(0xFF00504A),
    onPrimaryContainer = Color(0xFFA0F2E7),
    secondary = Color(0xFFBBC3FF),
    onSecondary = Color(0xFF1B2A80),
    secondaryContainer = Color(0xFF334298),
    onSecondaryContainer = Color(0xFFDFE1FF),
    tertiary = Color(0xFFFFB59F),
    onTertiary = Color(0xFF5E1703),
    tertiaryContainer = Color(0xFF853826),
    onTertiaryContainer = Color(0xFFFFDBD1),
    background = Color(0xFF0F1514),
    onBackground = Color(0xFFDEE4E2),
    surface = Color(0xFF0F1514),
    onSurface = Color(0xFFDEE4E2),
    surfaceVariant = Color(0xFF3F4947),
    onSurfaceVariant = Color(0xFFBEC9C6),
    outline = Color(0xFF899391),
    outlineVariant = Color(0xFF3F4947),
    surfaceContainerLowest = Color(0xFF0A0F0E),
    surfaceContainerLow = Color(0xFF171D1C),
    surfaceContainer = Color(0xFF1B2120),
    surfaceContainerHigh = Color(0xFF252B2A),
    surfaceContainerHighest = Color(0xFF303635),
)

// The variation settings are explicit: the overload without them leaves the variable font at its default weight.
private val PlusJakartaSans = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

private val Base = Typography()

// Material's default sizes with the brand font; display, headline and large titles in SemiBold.
private val AppTypography = Typography(
    displayLarge = Base.displayLarge.copy(fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold),
    displayMedium = Base.displayMedium.copy(fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold),
    displaySmall = Base.displaySmall.copy(fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold),
    headlineLarge = Base.headlineLarge.copy(fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold),
    headlineMedium = Base.headlineMedium.copy(fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold),
    headlineSmall = Base.headlineSmall.copy(fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold),
    titleLarge = Base.titleLarge.copy(fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold),
    titleMedium = Base.titleMedium.copy(fontFamily = PlusJakartaSans),
    titleSmall = Base.titleSmall.copy(fontFamily = PlusJakartaSans),
    bodyLarge = Base.bodyLarge.copy(fontFamily = PlusJakartaSans),
    bodyMedium = Base.bodyMedium.copy(fontFamily = PlusJakartaSans),
    bodySmall = Base.bodySmall.copy(fontFamily = PlusJakartaSans),
    labelLarge = Base.labelLarge.copy(fontFamily = PlusJakartaSans),
    labelMedium = Base.labelMedium.copy(fontFamily = PlusJakartaSans),
    labelSmall = Base.labelSmall.copy(fontFamily = PlusJakartaSans),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun EnglishTutorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
