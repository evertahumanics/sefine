package com.evertahumanics.sefine.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Radius scale from the web's `--radius: 0.9rem`, which drives every corner on
 * both platforms. Mapped onto Material 3's five slots plus named helpers for the
 * two sizes the web uses most (control vs. glass surface).
 */
object SefineShapes {
    val sm = RoundedCornerShape(8.64.dp)
    val md = RoundedCornerShape(11.52.dp)
    val lg = RoundedCornerShape(14.4.dp)
    val xl = RoundedCornerShape(20.16.dp)
    val xxl = RoundedCornerShape(25.92.dp)

    /** Buttons, inputs, selects — the web's `rounded-lg`. */
    val control = lg

    /** Cards — the web's `rounded-xl`. */
    val card = xl

    /** Glass cards and nav bars — the web's `rounded-2xl`. */
    val glass = xxl

    val pill = RoundedCornerShape(percent = 50)
}

val SefineM3Shapes = Shapes(
    extraSmall = SefineShapes.sm,
    small = SefineShapes.md,
    medium = SefineShapes.lg,
    large = SefineShapes.xl,
    extraLarge = SefineShapes.xxl,
)

/**
 * Colors that Material's ColorScheme has no slot for: semantic money states, the
 * glass surfaces, and the decorative background gradient.
 */
data class SefineColors(
    val income: Color,
    val expense: Color,
    val warning: Color,
    val incomeContainer: Color,
    val expenseContainer: Color,
    val warningContainer: Color,
    val glass: Color,
    val glassStrong: Color,
    val glassSubtle: Color,
    val glassBorder: Color,
    val appBackground: List<Color>,
    /** `.sefine-bg span { opacity }` — the blobs' only light/dark difference. */
    val blobOpacity: Float,
    val chart: List<Color>,
)

private fun sefineColors(dark: Boolean) = SefineColors(
    income = IncomeGreen,
    expense = ExpenseRose,
    warning = WarningAmber,
    incomeContainer = IncomeGreen.copy(alpha = STATUS_TINT_ALPHA),
    expenseContainer = ExpenseRose.copy(alpha = STATUS_TINT_ALPHA),
    warningContainer = WarningAmber.copy(alpha = STATUS_TINT_ALPHA),
    glass = if (dark) GlassDark else GlassLight,
    glassStrong = if (dark) GlassDarkStrong else GlassLightStrong,
    glassSubtle = if (dark) GlassDarkSubtle else GlassLightSubtle,
    glassBorder = if (dark) GlassDarkBorder else GlassLightBorder,
    appBackground = if (dark) AppBgDark else AppBgLight,
    blobOpacity = if (dark) BLOB_OPACITY_DARK else BLOB_OPACITY_LIGHT,
    chart = if (dark) ChartDark else ChartLight,
)

private val LightScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightAccent,
    onPrimaryContainer = LightOnAccent,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    background = LightBackground,
    onBackground = LightForeground,
    surface = LightBackground,
    onSurface = LightForeground,
    surfaceVariant = LightMuted,
    onSurfaceVariant = LightMutedForeground,
    error = LightDestructive,
    onError = LightOnPrimary,
    outline = LightBorder,
    outlineVariant = LightInput,
)

private val DarkScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkAccent,
    onPrimaryContainer = DarkOnAccent,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    background = DarkBackground,
    onBackground = DarkForeground,
    surface = DarkBackground,
    onSurface = DarkForeground,
    surfaceVariant = DarkMuted,
    onSurfaceVariant = DarkMutedForeground,
    error = DarkDestructive,
    onError = DarkOnPrimary,
    outline = DarkBorder,
    outlineVariant = DarkInput,
)

val LocalSefineColors = staticCompositionLocalOf { sefineColors(dark = false) }

/**
 * Theme choice, available to any screen that needs to toggle it (the top bar and
 * the Saya screen). Null until the host activity provides it.
 */
val LocalThemePreference = staticCompositionLocalOf<ThemePreference?> { null }

/**
 * Privacy toggle state. The web only masks amounts on the dashboard, so the
 * provider is scoped to that screen and defaults to "visible" everywhere else.
 */
val LocalHideAmounts = staticCompositionLocalOf { false }

/** Shorthand for the current theme's extra colors. */
object SefineTheme {
    val colors: SefineColors
        @Composable get() = LocalSefineColors.current

    val text get() = SefineText
}

@Composable
fun SefineTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    hideAmounts: Boolean = false,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalSefineColors provides sefineColors(darkTheme),
        LocalHideAmounts provides hideAmounts,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            typography = SefineTypography,
            shapes = SefineM3Shapes,
            content = content,
        )
    }
}
