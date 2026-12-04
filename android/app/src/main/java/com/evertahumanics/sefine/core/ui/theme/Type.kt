package com.evertahumanics.sefine.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.evertahumanics.sefine.R

/**
 * Geist Sans — the only face the web app uses (`Geist` from next/font, mapped to
 * both --font-sans and --font-heading). Static per-weight TTFs, because a
 * variable font would not render on API 24–25.
 *
 * Money is always rendered with tabular figures so digits line up column-wise,
 * matching the web's `tabular-nums`.
 */
val GeistSans = FontFamily(
    Font(R.font.geist_regular, FontWeight.Normal),
    Font(R.font.geist_medium, FontWeight.Medium),
    Font(R.font.geist_semibold, FontWeight.SemiBold),
    Font(R.font.geist_bold, FontWeight.Bold),
)

/** Tabular figures — apply to any number the user compares vertically. */
const val TABULAR_NUMS = "tnum"

/** Roles actually used by the web UI, named after what they render. */
object SefineText {
    /** Hero balance: text-3xl font-semibold tracking-tight tabular-nums. */
    val hero = TextStyle(
        fontFamily = GeistSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.025).em,
        fontFeatureSettings = TABULAR_NUMS,
    )

    /** Page titles and the auth wordmark: text-xl font-semibold tracking-tight. */
    val pageTitle = TextStyle(
        fontFamily = GeistSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.02).em,
    )

    /** Auth card heading: text-lg font-semibold. */
    val cardTitle = TextStyle(
        fontFamily = GeistSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    )

    /** Stat-card values: text-lg font-semibold tabular-nums. */
    val value = TextStyle(
        fontFamily = GeistSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontFeatureSettings = TABULAR_NUMS,
    )

    /** Card / section headings: text-sm font-medium. */
    val sectionTitle = TextStyle(
        fontFamily = GeistSans,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    )

    /** Default list item / body text. */
    val body = TextStyle(
        fontFamily = GeistSans,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    )

    /** A transaction row's amount — tabular so the column reads cleanly. */
    val amount = TextStyle(
        fontFamily = GeistSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = TABULAR_NUMS,
    )

    /** Captions and secondary lines: text-xs. */
    val caption = TextStyle(
        fontFamily = GeistSans,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )

    /** Tiny card labels: text-[0.7rem]. */
    val tinyLabel = TextStyle(
        fontFamily = GeistSans,
        fontWeight = FontWeight.Normal,
        fontSize = 11.2.sp,
        lineHeight = 14.sp,
    )

    /** Bottom-nav labels: text-[0.65rem] font-medium. */
    val navLabel = TextStyle(
        fontFamily = GeistSans,
        fontWeight = FontWeight.Medium,
        fontSize = 10.4.sp,
        lineHeight = 12.sp,
    )

    /** Org avatar initials: text-[0.6rem] font-bold. */
    val orgInitials = TextStyle(
        fontFamily = GeistSans,
        fontWeight = FontWeight.Bold,
        fontSize = 9.6.sp,
        lineHeight = 12.sp,
    )
}

/** Material 3 baseline mapped onto Geist so unstyled text still looks right. */
val SefineTypography = Typography(
    displayLarge = SefineText.hero,
    headlineMedium = SefineText.pageTitle,
    headlineSmall = SefineText.pageTitle,
    titleLarge = SefineText.pageTitle,
    titleMedium = SefineText.sectionTitle,
    titleSmall = SefineText.sectionTitle,
    bodyLarge = SefineText.body,
    bodyMedium = SefineText.body,
    bodySmall = SefineText.caption,
    labelLarge = SefineText.sectionTitle,
    labelMedium = SefineText.caption,
    labelSmall = SefineText.tinyLabel,
)
