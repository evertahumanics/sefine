package com.evertahumanics.sefine.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.evertahumanics.sefine.core.ui.theme.BrandGradientEnd
import com.evertahumanics.sefine.core.ui.theme.BrandGradientStart
import com.evertahumanics.sefine.core.ui.theme.GeistSans

/**
 * The "S" mark: white letter on a sky→blue gradient square. The web uses this at
 * `size-7` in the top bar and `size-10` on the auth screens.
 */
@Composable
fun BrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    cornerRadius: Dp = 14.4.dp,
    fontSize: TextUnit = 14.sp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Brush.linearGradient(listOf(BrandGradientStart, BrandGradientEnd)))
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.30f),
                shape = RoundedCornerShape(cornerRadius),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "S",
            fontFamily = GeistSans,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            color = Color.White,
        )
    }
}

/** "Sefine" wordmark, optionally with the tagline underneath. */
@Composable
fun BrandWordmark(
    modifier: Modifier = Modifier,
    tagline: String? = null,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "Sefine",
            fontFamily = GeistSans,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            letterSpacing = (-0.02).em,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (tagline != null) {
            Text(
                text = tagline,
                fontFamily = GeistSans,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
