package com.evertahumanics.sefine.core.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Palette lifted from the web app's `app/globals.css` (Tailwind v4 tokens).
 * Values are converted from OKLCH to sRGB hex; keep them in sync with the web
 * so a screen looks the same in both places.
 */

// ---- Light ----
val LightPrimary = Color(0xFF2663EA)
val LightOnPrimary = Color(0xFFFCFCFC)
val LightBackground = Color(0xFFF9FCFE)
val LightForeground = Color(0xFF121921)
val LightSecondary = Color(0xFFEBF3FA)
val LightOnSecondary = Color(0xFF1F2E47)
val LightMuted = Color(0xFFEDF5FB)
val LightMutedForeground = Color(0xFF5A6472)
val LightAccent = Color(0xFFDCF2FF)
val LightOnAccent = Color(0xFF223251)
val LightDestructive = Color(0xFFE7000B)
val LightBorder = Color(0xFF92A0B1).copy(alpha = 0.28f)
val LightInput = Color(0xFF92A0B1).copy(alpha = 0.24f)

// ---- Dark ----
val DarkPrimary = Color(0xFF3581F6)
val DarkOnPrimary = Color(0xFF080E16)
val DarkBackground = Color(0xFF060D15)
val DarkForeground = Color(0xFFF0F6FA)
val DarkSecondary = Color(0xFF1C2738).copy(alpha = 0.60f)
val DarkOnSecondary = Color(0xFFF0F6FA)
val DarkMuted = Color(0xFF1C2738).copy(alpha = 0.60f)
val DarkMutedForeground = Color(0xFF92A0B1)
val DarkAccent = Color(0xFF1F3351).copy(alpha = 0.70f)
val DarkOnAccent = Color(0xFFE3F1FB)
val DarkDestructive = Color(0xFFFF6467)
val DarkBorder = Color(0xFFA2AFC1).copy(alpha = 0.16f)
val DarkInput = Color(0xFFA2AFC1).copy(alpha = 0.20f)

// ---- Semantic status (Tailwind defaults, same in both themes) ----
val IncomeGreen = Color(0xFF10B981)
val ExpenseRose = Color(0xFFF43F5E)
val WarningAmber = Color(0xFFF59E0B)
const val STATUS_TINT_ALPHA = 0.15f

// ---- Brand gradient (logo mark, FAB) ----
val BrandGradientStart = Color(0xFF38BDF8)
val BrandGradientEnd = Color(0xFF1D4ED8)

// ---- Chart series ----
val ChartLight = listOf(
    Color(0xFF2663EA), Color(0xFF008ECC), Color(0xFF6159E1),
    Color(0xFF00B9C3), Color(0xFF00A440),
)
val ChartDark = listOf(
    Color(0xFF3581F6), Color(0xFF00AEE9), Color(0xFF9076F3),
    Color(0xFF00D1DA), Color(0xFF22C373),
)

// ---- App background gradient stops (from --app-bg) ----
//
// The web declares these as oklch(); these are the sRGB conversions, not eyeballed.
// A circular-gradient approximation of the web's `radial-gradient(120% 120% at
// 80% -10%)` washes the wrong corner — see AppBackground for the ellipse handling.
val AppBgLight = listOf(Color(0xFFD0F0FF), Color(0xFFF9FCFE), Color(0xFFEFF8FF))
val AppBgDark = listOf(Color(0xFF0D1E3B), Color(0xFF050C14), Color(0xFF020511))

// ---- Background blobs (`.sefine-bg .blob-a/b/c`) ----
//
// Each blob is a CSS radial-gradient whose second stop is semi-transparent; the
// alpha lives on the second color so the fade shape matches the web exactly.
// Colors are identical in light and dark — the web only drops the opacity.
val BlobACyan = Color(0xFF00A6FF)
val BlobAIndigo = Color(0xFF2563EF).copy(alpha = 0.20f)
val BlobBTeal = Color(0xFF00C1CC)
val BlobBViolet = Color(0xFF6E69F3).copy(alpha = 0.18f)
val BlobCBlue = Color(0xFF5489FF)
val BlobCLagoon = Color(0xFF008FD5).copy(alpha = 0.12f)

const val BLOB_OPACITY_LIGHT = 0.70f
const val BLOB_OPACITY_DARK = 0.45f

// ---- Glass surfaces (translucent, emulating --glass-* since Android has no
// cheap backdrop blur of an animating layer behind a view) ----
val GlassLight = Color(0xFFFFFFFF).copy(alpha = 0.55f)
val GlassLightStrong = Color(0xFFFFFFFF).copy(alpha = 0.78f)
val GlassLightSubtle = Color(0xFFFFFFFF).copy(alpha = 0.35f)
val GlassLightBorder = Color(0xFFFFFFFF).copy(alpha = 0.50f)

val GlassDark = Color(0xFF1C2738).copy(alpha = 0.50f)
val GlassDarkStrong = Color(0xFF1F3351).copy(alpha = 0.78f)
val GlassDarkSubtle = Color(0xFF1C2738).copy(alpha = 0.30f)
val GlassDarkBorder = Color(0xFF8AA3CC).copy(alpha = 0.16f)
