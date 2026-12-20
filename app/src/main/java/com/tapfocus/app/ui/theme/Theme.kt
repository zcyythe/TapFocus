package com.tapfocus.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.tapfocus.app.R
import com.tapfocus.app.data.ThemeMode

// Brand colours taken from the TapFocus logo.
val LogoBlack = Color(0xFF000000)
val LogoWhite = Color(0xFFF7F5EE)
val Lime = Color(0xFFC6F13A)
val OnLime = Color(0xFF0A0A0A)

// Fixed values (used by the always-dark pause overlay).
val Cream = LogoWhite
val DeepForest = LogoBlack
val Navy = Color(0xFF121210)
val Ice = Color(0xFFEEF7FA)

val ArchivoFamily = FontFamily(
    Font(R.font.archivo_400, FontWeight.W400),
    Font(R.font.archivo_500, FontWeight.W500),
    Font(R.font.archivo_600, FontWeight.W600),
    Font(R.font.archivo_700, FontWeight.W700),
    Font(R.font.archivo_800, FontWeight.W800),
    Font(R.font.archivo_900, FontWeight.W900),
)

val BarlowCondensedFamily = FontFamily(
    Font(R.font.barlow_condensed_600, FontWeight.W600),
    Font(R.font.barlow_condensed_700, FontWeight.W700),
)

val InstrumentSerifFamily = FontFamily(
    Font(R.font.instrument_serif_400, FontWeight.W400, FontStyle.Normal),
    Font(R.font.instrument_serif_italic, FontWeight.W400, FontStyle.Italic),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF4F6600),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6F6B0),
    onPrimaryContainer = Color(0xFF182200),
    secondary = Color(0xFF8A5A00),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFF0CF),
    onSecondaryContainer = Color(0xFF4A3200),
    background = LogoWhite,
    onBackground = Color(0xFF0A0A0A),
    surface = Color.White,
    onSurface = Color(0xFF0A0A0A),
    surfaceVariant = Color(0xFFEAE7DD),
    onSurfaceVariant = Color(0xFF5A5A52),
    outline = Color(0xFFD2CFC3),
    error = Color(0xFFB3261E),
    onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Lime,
    onPrimary = OnLime,
    primaryContainer = Color(0xFF232D0B),
    onPrimaryContainer = Color(0xFFD9F87A),
    secondary = Color(0xFFFFC24B),
    onSecondary = Color(0xFF201600),
    secondaryContainer = Color(0xFF2A210D),
    onSecondaryContainer = Color(0xFFFFD88A),
    background = LogoBlack,
    onBackground = LogoWhite,
    surface = Color(0xFF10100E),
    onSurface = LogoWhite,
    surfaceVariant = Color(0xFF1C1C18),
    onSurfaceVariant = Color(0xFFA6A69C),
    outline = Color(0xFF33332E),
    error = Color(0xFFFF6B5E),
    onError = Color(0xFF2A0000),
)

// Theme-aware tokens. Screens read these names so light and dark mode switch together.
val Paper: Color @Composable get() = MaterialTheme.colorScheme.background
val CardColor: Color @Composable get() = MaterialTheme.colorScheme.surface
val Ink: Color @Composable get() = MaterialTheme.colorScheme.onBackground
val Forest: Color @Composable get() = MaterialTheme.colorScheme.primary
val OnAccent: Color @Composable get() = MaterialTheme.colorScheme.onPrimary
val PrimaryContainer: Color @Composable get() = MaterialTheme.colorScheme.primaryContainer
val OnPrimaryContainer: Color @Composable get() = MaterialTheme.colorScheme.onPrimaryContainer
val Muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val Outline: Color @Composable get() = MaterialTheme.colorScheme.outline
val Sand: Color @Composable get() = MaterialTheme.colorScheme.surfaceVariant
val Amber: Color @Composable get() = MaterialTheme.colorScheme.secondary
val AmberContainer: Color @Composable get() = MaterialTheme.colorScheme.secondaryContainer
val WarningInk: Color @Composable get() = MaterialTheme.colorScheme.onSecondaryContainer
val ErrorRed: Color @Composable get() = MaterialTheme.colorScheme.error

private val AppTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = ArchivoFamily,
        fontWeight = FontWeight.W900,
        fontSize = 64.sp,
        lineHeight = 60.sp,
        letterSpacing = (-1.8).sp,
    ),
    displayMedium = TextStyle(
        fontFamily = ArchivoFamily,
        fontWeight = FontWeight.W900,
        fontSize = 48.sp,
        lineHeight = 45.sp,
        letterSpacing = (-1.2).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = ArchivoFamily,
        fontWeight = FontWeight.W800,
        fontSize = 38.sp,
        lineHeight = 39.sp,
        letterSpacing = (-0.7).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = ArchivoFamily,
        fontWeight = FontWeight.W800,
        fontSize = 30.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = ArchivoFamily,
        fontWeight = FontWeight.W800,
        fontSize = 23.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = ArchivoFamily,
        fontWeight = FontWeight.W700,
        fontSize = 20.sp,
        lineHeight = 25.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = ArchivoFamily,
        fontWeight = FontWeight.W700,
        fontSize = 16.sp,
        lineHeight = 21.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = ArchivoFamily,
        fontWeight = FontWeight.W400,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = ArchivoFamily,
        fontWeight = FontWeight.W400,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = ArchivoFamily,
        fontWeight = FontWeight.W400,
        fontSize = 12.sp,
        lineHeight = 18.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = BarlowCondensedFamily,
        fontWeight = FontWeight.W700,
        fontSize = 16.sp,
        lineHeight = 18.sp,
        letterSpacing = 1.8.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = BarlowCondensedFamily,
        fontWeight = FontWeight.W700,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        letterSpacing = 2.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = BarlowCondensedFamily,
        fontWeight = FontWeight.W600,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 2.sp,
    ),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(2.dp),
    medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(4.dp),
    extraLarge = RoundedCornerShape(4.dp),
)

/** Resolves the saved theme choice against the phone's current dark-mode setting. */
fun resolveDarkTheme(themeMode: ThemeMode, systemDark: Boolean): Boolean = when (themeMode) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    ThemeMode.SYSTEM -> systemDark
}

/** Matches the status and navigation bar icon colour to the app theme. */
@Composable
fun ApplySystemBars(darkTheme: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !darkTheme
            isAppearanceLightNavigationBars = !darkTheme
        }
    }
}

@Composable
fun TapFocusTheme(darkTheme: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
