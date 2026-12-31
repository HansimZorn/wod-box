package com.hansimzorn.wodbox

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF14181B)
private val Chalk = Color(0xFFF2F4F5)
private val Rubber = Color(0xFF1A1E22)

private val LightColors = lightColorScheme(
    primary = Ink, onPrimary = Color.White,
    background = Chalk, onBackground = Ink,
    surface = Chalk, onSurface = Ink,
    onSurfaceVariant = Color(0xFF465158),
    secondaryContainer = Ink, onSecondaryContainer = Color.White,
    surfaceContainer = Color.White, surfaceContainerHighest = Color(0xFFDFE4E7),
    outline = Color(0xFF6B777E),
    outlineVariant = Color(0xFFC3CBD0),
)

val DarkColors = darkColorScheme(
    primary = Chalk, onPrimary = Ink,
    background = Rubber, onBackground = Chalk,
    surface = Rubber, onSurface = Chalk,
    onSurfaceVariant = Color(0xFFB9C3C9),
    secondaryContainer = Chalk, onSecondaryContainer = Ink,
    surfaceContainer = Color(0xFF262C31), surfaceContainerHighest = Color(0xFF333B41),
    outline = Color(0xFF8C989F),
    outlineVariant = Color(0xFF3D474E),
)

/** Farben der Wettkampf-Hantelscheiben: je länger das WOD, desto schwerer die Scheibe. */
enum class Plate(val color: Color, val onColor: Color) {
    WHITE(Color.White, Ink),
    GREEN(Color(0xFF1B7F3B), Color.White),
    YELLOW(Color(0xFFF5C400), Ink),
    BLUE(Color(0xFF1D4FA3), Color.White),
    RED(Color(0xFFC62034), Color.White),
}

val TimeBucket.plate get() = Plate.entries[ordinal]

private val condensed = DeviceFontFamilyName("sans-serif-condensed")
private val Condensed = FontFamily(
    Font(condensed, FontWeight.Normal),
    Font(condensed, FontWeight.Medium),
    Font(condensed, FontWeight.Bold),
)

private fun condensed(size: Int, lineHeight: Int, weight: FontWeight) =
    TextStyle(fontFamily = Condensed, fontSize = size.sp, lineHeight = lineHeight.sp, fontWeight = weight)

private val WodTypography = Typography(
    // Name des WODs
    displaySmall = condensed(44, 46, FontWeight.Bold),
    // Workout-Text im laufenden Timer, aus zwei Metern lesbar
    headlineLarge = condensed(32, 38, FontWeight.Normal),
    // Workout-Text, kompakt: das ganze WOD auf einen Blick
    headlineMedium = condensed(18, 25, FontWeight.Normal),
    // Abschnitte unter dem Workout
    headlineSmall = condensed(20, 26, FontWeight.Bold),
    // Name in der Liste
    titleLarge = condensed(24, 28, FontWeight.Bold),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 24.sp),
)

@Composable
fun WodBoxTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
    typography = WodTypography,
    content = content,
)
