package com.krish.pushhub.ui

import androidx.compose.ui.unit.sp
import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.krish.pushhub.data.ItemState
import com.krish.pushhub.data.Palette
import com.krish.pushhub.data.Settings
import com.krish.pushhub.data.ThemeMode

/** Open, merged and closed colours, matching github.com. */
data class StateColors(val open: Color, val merged: Color, val closed: Color, val neutral: Color) {
    fun of(state: ItemState): Color = when (state) {
        ItemState.OPEN -> open
        ItemState.MERGED -> merged
        ItemState.CLOSED -> closed
        ItemState.DRAFT, ItemState.NOT_PLANNED -> neutral
    }
}

private val LightStates = StateColors(Color(0xFF1A7F37), Color(0xFF8250DF), Color(0xFFCF222E), Color(0xFF59636E))
private val DarkStates = StateColors(Color(0xFF3FB950), Color(0xFFAB7DF8), Color(0xFFF85149), Color(0xFF9198A1))

val LocalStateColors = staticCompositionLocalOf { LightStates }

private val GitHubLight = lightColorScheme(
    primary = Color(0xFF0969DA), onPrimary = Color.White,
    primaryContainer = Color(0xFFDDF4FF), onPrimaryContainer = Color(0xFF0A3069),
    secondary = Color(0xFF59636E), onSecondary = Color.White,
    secondaryContainer = Color(0xFFEAEEF2), onSecondaryContainer = Color(0xFF1F2328),
    tertiary = Color(0xFF8250DF), tertiaryContainer = Color(0xFFFBEFFF), onTertiaryContainer = Color(0xFF3E1F79),
    background = Color.White, onBackground = Color(0xFF1F2328),
    surface = Color.White, onSurface = Color(0xFF1F2328), onSurfaceVariant = Color(0xFF59636E),
    surfaceVariant = Color(0xFFF0F3F6),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF6F8FA),
    surfaceContainer = Color(0xFFF0F3F6), surfaceContainerHigh = Color(0xFFEAEEF2),
    surfaceContainerHighest = Color(0xFFE6EAEF),
    outline = Color(0xFFD1D9E0), outlineVariant = Color(0xFFE1E6EB),
    error = Color(0xFFCF222E),
)

private val GitHubDark = darkColorScheme(
    primary = Color(0xFF4493F8), onPrimary = Color(0xFF051D4D),
    primaryContainer = Color(0xFF0C2D6B), onPrimaryContainer = Color(0xFFCAE8FF),
    secondary = Color(0xFF9198A1), onSecondary = Color(0xFF0D1117),
    secondaryContainer = Color(0xFF262C36), onSecondaryContainer = Color(0xFFF0F6FC),
    tertiary = Color(0xFFAB7DF8), tertiaryContainer = Color(0xFF3C1E70), onTertiaryContainer = Color(0xFFEBDCFF),
    background = Color(0xFF0D1117), onBackground = Color(0xFFF0F6FC),
    surface = Color(0xFF0D1117), onSurface = Color(0xFFF0F6FC), onSurfaceVariant = Color(0xFF9198A1),
    surfaceVariant = Color(0xFF212830),
    surfaceContainerLowest = Color(0xFF010409), surfaceContainerLow = Color(0xFF151B23),
    surfaceContainer = Color(0xFF1A2029), surfaceContainerHigh = Color(0xFF212830),
    surfaceContainerHighest = Color(0xFF262C36),
    outline = Color(0xFF3D444D), outlineVariant = Color(0xFF2F353D),
    error = Color(0xFFF85149),
)

private val GreenLight = lightColorScheme(
    primary = Color(0xFF1B6B4A), onPrimary = Color.White,
    primaryContainer = Color(0xFFA6F2C8), onPrimaryContainer = Color(0xFF002114),
    secondary = Color(0xFF4D6357), onSecondary = Color.White,
    secondaryContainer = Color(0xFFD0E8D8), onSecondaryContainer = Color(0xFF0B1F15),
    tertiary = Color(0xFF3C6471), tertiaryContainer = Color(0xFFBFE9F9), onTertiaryContainer = Color(0xFF001F28),
    background = Color(0xFFF6FBF5), onBackground = Color(0xFF171D19),
    surface = Color(0xFFF6FBF5), onSurface = Color(0xFF171D19),
    surfaceVariant = Color(0xFFDCE5DC), onSurfaceVariant = Color(0xFF404943),
    outline = Color(0xFF707972),
)

private val GreenDark = darkColorScheme(
    primary = Color(0xFF8AD5AD), onPrimary = Color(0xFF00391F),
    primaryContainer = Color(0xFF00522F), onPrimaryContainer = Color(0xFFA6F2C8),
    secondary = Color(0xFFB4CCBC), onSecondary = Color(0xFF203529),
    secondaryContainer = Color(0xFF364B3F), onSecondaryContainer = Color(0xFFD0E8D8),
    tertiary = Color(0xFFA3CDDD), tertiaryContainer = Color(0xFF224C5A), onTertiaryContainer = Color(0xFFBFE9F9),
    background = Color(0xFF0F1511), onBackground = Color(0xFFDFE4DD),
    surface = Color(0xFF0F1511), onSurface = Color(0xFFDFE4DD),
    surfaceVariant = Color(0xFF404943), onSurfaceVariant = Color(0xFFC0C9C1),
    outline = Color(0xFF8A938B),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

fun isDarkTheme(settings: Settings, system: Boolean): Boolean = when (settings.theme) {
    ThemeMode.SYSTEM -> system
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
private fun schemeFor(palette: Palette, dark: Boolean): ColorScheme {
    val context = LocalContext.current
    return when {
        palette == Palette.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        palette == Palette.GREEN -> if (dark) GreenDark else GreenLight
        else -> if (dark) GitHubDark else GitHubLight
    }
}

/** True when the compact list density is on. */
val LocalCompact = staticCompositionLocalOf { false }

@Composable
fun PushHubTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = isDarkTheme(settings, isSystemInDarkTheme())
    val base = schemeFor(settings.palette, dark)
    val scheme = if (dark && settings.amoled) {
        // True black: every surface role that paints a large area (app bars, navigation bar, screens) is #000000,
        // so AMOLED pixels are really off. Only small raised things (cards, code blocks) get a hint of grey.
        base.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceDim = Color.Black,
            surfaceBright = Color(0xFF141414),
            surfaceTint = Color.Transparent,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF080808),
            surfaceContainer = Color(0xFF0A0A0A),
            surfaceContainerHigh = Color(0xFF121212),
            surfaceContainerHighest = Color(0xFF1A1A1A),
            surfaceVariant = Color(0xFF121212),
            outlineVariant = Color(0xFF2A2A2A),
            inverseOnSurface = Color.Black,
        )
    } else {
        base
    }
    val density = LocalDensity.current

    // Status bar and navigation bar icons follow the app theme, not the system one.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
                @Suppress("DEPRECATION")
                if (dark && settings.amoled) {
                    window.statusBarColor = android.graphics.Color.BLACK
                    window.navigationBarColor = android.graphics.Color.BLACK
                    window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalStateColors provides (if (dark) DarkStates else LightStates),
        LocalDensity provides Density(density.density, density.fontScale * settings.textScale.factor),
        LocalCompact provides settings.compact,
    ) {
        MaterialTheme(colorScheme = scheme, shapes = AppShapes, typography = AppTypography, content = content)
    }
}


/** Nunito everywhere. Only the Bold file was supplied, so both weights currently use it. */
val Nunito = androidx.compose.ui.text.font.FontFamily(
    androidx.compose.ui.text.font.Font(com.krish.pushhub.R.font.nunito_regular, androidx.compose.ui.text.font.FontWeight.Normal),
    androidx.compose.ui.text.font.Font(com.krish.pushhub.R.font.nunito_bold, androidx.compose.ui.text.font.FontWeight.Medium),
    androidx.compose.ui.text.font.Font(com.krish.pushhub.R.font.nunito_bold, androidx.compose.ui.text.font.FontWeight.SemiBold),
    androidx.compose.ui.text.font.Font(com.krish.pushhub.R.font.nunito_bold, androidx.compose.ui.text.font.FontWeight.Bold),
)

private fun ts(size: Int, line: Int, weight: androidx.compose.ui.text.font.FontWeight = androidx.compose.ui.text.font.FontWeight.Normal) =
    androidx.compose.ui.text.TextStyle(
        fontFamily = Nunito,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = line.sp,
    )

/** Larger than the Material defaults: body text is 16sp instead of 14sp. */
val AppTypography = androidx.compose.material3.Typography(
    displayLarge = ts(57, 64), displayMedium = ts(45, 52), displaySmall = ts(36, 44),
    headlineLarge = ts(32, 40), headlineMedium = ts(28, 36), headlineSmall = ts(26, 34),
    titleLarge = ts(24, 30), titleMedium = ts(19, 26), titleSmall = ts(16, 22),
    bodyLarge = ts(18, 27), bodyMedium = ts(16, 24), bodySmall = ts(14, 20),
    labelLarge = ts(16, 22), labelMedium = ts(14, 20), labelSmall = ts(12, 16),
)

/** True when the AMOLED scheme is active. */
@Composable
fun isTrueBlack(): Boolean = MaterialTheme.colorScheme.background == Color.Black

/** App bar colours: pure black (also while scrolled) on AMOLED, Material defaults otherwise. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun appBarColors(): androidx.compose.material3.TopAppBarColors =
    if (isTrueBlack()) {
        androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Black,
            scrolledContainerColor = Color.Black,
        )
    } else {
        androidx.compose.material3.TopAppBarDefaults.topAppBarColors()
    }

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun largeAppBarColors(): androidx.compose.material3.TopAppBarColors =
    if (isTrueBlack()) {
        androidx.compose.material3.TopAppBarDefaults.largeTopAppBarColors(
            containerColor = Color.Black,
            scrolledContainerColor = Color.Black,
        )
    } else {
        androidx.compose.material3.TopAppBarDefaults.largeTopAppBarColors()
    }
