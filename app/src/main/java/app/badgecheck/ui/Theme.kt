package app.badgecheck.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.badgecheck.R

/** The app's colours, also used by the widget. The main action is ink, never pink. */
object Palette {
    val ink = Color(0xFF0D0C22)
    val white = Color(0xFFFFFFFF)
    val mist = Color(0xFFF8F7FA)
    val lilac = Color(0xFFECEBF0)
    val plum = Color(0xFF3A3546)
    val gray = Color(0xFF66647A)
    val hairline = Color(0xFFDEDCE6)
    val pink = Color(0xFFEA4C89)

    /** From the mascot's world: lilac is the office, sky is home. Pink is reserved for the clock-out time. */
    val mascot = Color(0xFFA797F2)
    val sun = Color(0xFFFFC845)
    val mascotLight = Color(0xFFDDD6FB)
    val sky = Color(0xFFD3EAFB)
    val nightMascot = Color(0xFF4B4383)
    val nightSky = Color(0xFF244676)

    val nightText = Color(0xFFF3F2F8)
    val nightCard = Color(0xFF1A1932)
    val nightLilac = Color(0xFF2C2B47)
    val nightGray = Color(0xFFABA9BF)
    val nightHairline = Color(0xFF3D3B5A)
    val nightPink = Color(0xFFFF7BAC)
}

/** All roles are explicit: forgotten ones would take the default purple. */
private val LightColors = lightColorScheme(
    primary = Palette.ink, onPrimary = Palette.white,
    primaryContainer = Palette.mascotLight, onPrimaryContainer = Palette.ink,
    secondary = Palette.plum, onSecondary = Palette.white,
    secondaryContainer = Palette.lilac, onSecondaryContainer = Palette.ink,
    tertiary = Palette.pink, onTertiary = Palette.white,
    tertiaryContainer = Palette.sky, onTertiaryContainer = Palette.ink,
    background = Palette.white, onBackground = Palette.ink,
    surface = Palette.white, onSurface = Palette.ink,
    surfaceVariant = Color(0xFFF1F0F4), onSurfaceVariant = Palette.gray,
    surfaceTint = Palette.white, surfaceBright = Palette.white, surfaceDim = Palette.lilac,
    surfaceContainerLowest = Palette.white, surfaceContainerLow = Palette.white, surfaceContainer = Palette.white,
    surfaceContainerHigh = Palette.white, surfaceContainerHighest = Palette.mist,
    outline = Color(0xFF8D8A9E), outlineVariant = Palette.hairline,
    inverseSurface = Palette.ink, inverseOnSurface = Palette.white, inversePrimary = Palette.nightText,
)

private val DarkColors = darkColorScheme(
    primary = Palette.nightText, onPrimary = Palette.ink,
    primaryContainer = Palette.nightMascot, onPrimaryContainer = Palette.nightText,
    secondary = Palette.nightGray, onSecondary = Palette.ink,
    secondaryContainer = Palette.nightLilac, onSecondaryContainer = Palette.nightText,
    tertiary = Palette.nightPink, onTertiary = Palette.ink,
    tertiaryContainer = Palette.nightSky, onTertiaryContainer = Palette.nightText,
    background = Palette.ink, onBackground = Palette.nightText,
    surface = Palette.ink, onSurface = Palette.nightText,
    surfaceVariant = Color(0xFF232240), onSurfaceVariant = Palette.nightGray,
    surfaceTint = Palette.ink, surfaceBright = Palette.nightLilac, surfaceDim = Palette.ink,
    surfaceContainerLowest = Palette.ink, surfaceContainerLow = Palette.nightCard, surfaceContainer = Palette.ink,
    surfaceContainerHigh = Palette.nightCard, surfaceContainerHighest = Palette.nightCard,
    outline = Color(0xFF7C799A), outlineVariant = Palette.nightHairline,
    inverseSurface = Palette.nightText, inverseOnSurface = Palette.ink, inversePrimary = Palette.ink,
)

@OptIn(ExperimentalTextApi::class)
private fun monaSans(weight: Int) = Font(
    R.font.mona_sans,
    FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(100f)),
)

private val MonaSans = FontFamily(monaSans(400), monaSans(500), monaSans(600), monaSans(700))

private fun textStyle(fontSize: Int, lineHeight: Int, weight: Int) = TextStyle(
    fontFamily = MonaSans,
    fontWeight = FontWeight(weight),
    fontSize = fontSize.sp,
    lineHeight = lineHeight.sp,
)

private val AppTypography = Typography(
    displayLarge = textStyle(52, 60, 600),
    displayMedium = textStyle(44, 52, 600),
    displaySmall = textStyle(38, 44, 600),
    headlineLarge = textStyle(32, 38, 600),
    headlineMedium = textStyle(28, 34, 600),
    headlineSmall = textStyle(24, 29, 700),
    titleLarge = textStyle(20, 26, 600),
    titleMedium = textStyle(16, 22, 700),
    titleSmall = textStyle(14, 20, 600),
    bodyLarge = textStyle(16, 23, 400),
    bodyMedium = textStyle(15, 21, 400),
    bodySmall = textStyle(14, 19, 400),
    labelLarge = textStyle(15, 20, 700),
    labelMedium = textStyle(13, 17, 500),
    labelSmall = textStyle(11, 14, 600),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Pink marks one thing per screen. It is not readable on small text: only from 20sp up. */
val ColorScheme.accent: Color get() = tertiary

@Composable
fun BippoTheme(content: @Composable () -> Unit) =
    MaterialTheme(if (isSystemInDarkTheme()) DarkColors else LightColors, shapes = AppShapes, typography = AppTypography, content = content)
